package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.security.RekeyResult;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.data.domain.PageRequest;

/**
 * 마스터 키 변경의 뒷일: 시작할 때 필요한 예전 키가 있는지 보고, 예전 키로 잠근 값을 지금 키로 다시 잠그고, 예전 키를 지워도 되는 때를 알린다.
 *
 * <p>
 * 어느 키가 아직 필요한지는 따로 적어 두지 않고 <b>자료에서 그때그때 센다</b>(잠근 값의 앞머리에 지문이 있다). 그래서 중간에 멈추거나 예전 백업을 복원해도 답이 자료와 어긋나지 않는다.
 *
 * <p>
 * 로그·감사 기록·알림·예외에는 지문과 건수, 자료의 종류만 나온다. 키와 잠근 값은 나오지 않는다.
 */
public class MasterKeyRekeying {

    /** 대상 하나에서 한 번에 다시 잠글 행의 상한. 남은 것은 다음 시각에 잇는다. */
    static final int MAX_ROWS = 20_000;

    /** 상태가 이어지는 동안 운영 알림 메일을 다시 보내는 간격. */
    static final Duration ALERT_INTERVAL = Duration.ofDays(7);

    /** 매시 작업의 실행 시각이 조금 달라도 알림이 한 시간 밀리지 않게 이만큼 일찍 "간격이 지났다"고 본다. */
    private static final Duration ALERT_SLACK = Duration.ofMinutes(30);

    /** 운영 알림의 종류: 예전 키를 지워도 된다. */
    static final String REMOVABLE_KIND = "master-key-removable";

    /** 운영 알림의 종류: 예전 키가 있는데도 열리지 않는 값이 있다. */
    static final String UNOPENABLE_KIND = "master-key-unopenable";

    private static final String ACTOR = "master-key-rekey";

    private static final String KEY_IDS = "key_ids";

    private static final Logger log = LoggerFactory.getLogger(MasterKeyRekeying.class);

    private final ServerKeys keys;

    private final Map<String, String> previousLabels;

    private final Set<String> lostKeyIds;

    private final Supplier<List<RekeyTarget>> targets;

    private final AuditLog auditLog;

    private final Supplier<@Nullable RepeatedOpsAlerts> alerts;

    private final MessageSource messages;

    private final Clock clock;

    /**
     * @param keys
     *            서버 키
     * @param previousLabels
     *            예전 키의 지문마다 설정의 라벨. 운영자가 어느 설정을 지울지 알게 로그와 알림에 함께 적는다
     * @param lostKeyIds
     *            잃어버렸다고 적은 키의 지문({@code kasl.security.lost-master-key-ids})
     * @param targets
     *            다시 잠글 대상
     * @param auditLog
     *            감사 로그
     * @param alerts
     *            운영 알림 메일. 없으면 알리지 않는다
     * @param messages
     *            대상의 이름
     * @param clock
     *            현재 시각의 출처
     */
    public MasterKeyRekeying(ServerKeys keys, Map<String, String> previousLabels, Collection<String> lostKeyIds,
            Supplier<List<RekeyTarget>> targets, AuditLog auditLog, Supplier<@Nullable RepeatedOpsAlerts> alerts,
            MessageSource messages, Clock clock) {
        this.keys = keys;
        this.previousLabels = Map.copyOf(previousLabels);
        this.lostKeyIds = Set.copyOf(lostKeyIds);
        this.targets = targets;
        this.auditLog = auditLog;
        this.alerts = alerts;
        this.messages = messages;
        this.clock = clock;
    }

    /**
     * 만들어진 {@code Sealer}가 잠근 값을 두는 열마다 다시 잠글 대상이 등록됐는지 본다. 등록을 잊은 열은 시작 검사에도 세어지지 않아 예전 키를 지울 때 조용히 잃는다.
     *
     * @throws IllegalStateException
     *             등록되지 않은 열이 있을 때
     */
    public void requireRegisteredColumns() {
        Set<String> missing = unregisteredColumns();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Sealer로 잠근 값을 두는 열 " + missing + "에 다시 잠글 대상이 등록되지 않았습니다. "
                    + "등록하지 않으면 마스터 키를 변경한 뒤 그 값을 잃습니다. 잠근 값을 두는 열마다 SealedColumn을 만들어 "
                    + "RekeyTargetProvider 빈으로 등록하세요");
        }
    }

    private Set<String> unregisteredColumns() {
        Set<String> missing = new TreeSet<>();
        keys.sealedColumns()
                .forEach((purpose, columns) -> columns.forEach(column -> missing.add(place(column, purpose))));
        targets.get()
                .forEach(target -> missing.remove(place(target.column(), target.purpose())));
        return missing;
    }

    /** 열과 용도. 다른 용도의 Sealer로 등록하면 그 열의 값을 풀지 못하므로 둘 다 맞아야 한다. */
    private static String place(String column, String purpose) {
        return column + "(용도 " + purpose + ")";
    }

    /**
     * 앱을 시작할 때 설정에 없는 키로 잠근 값이 남아 있는지 본다. 잃어버렸다고 적은 키의 값은 시작을 막지 않고 로그와 감사 기록에 남긴다.
     *
     * @param production
     *            운영 환경인지. 개발 환경에서는 막지 않고 경고만 한다
     * @throws IllegalStateException
     *             운영 환경에서 설정에 없는 키로 잠근 값이 남아 있을 때
     */
    public void checkAtStart(boolean production) {
        Counts counts = count();
        log.info("마스터 키: {}", describeKeys(counts));
        if (counts.total("") > 0) {
            log.warn("잠근 값의 모양이 아니어서 열 수 없는 값이 있습니다: {}", describe(counts.byTarget("")));
        }
        List<String> problems = new ArrayList<>();
        for (String keyId : counts.keyIds()) {
            if (keyId.isEmpty() || keys.keyIds()
                    .contains(keyId)) {
                continue;
            }
            Map<String, Long> remaining = counts.byTarget(keyId);
            if (lostKeyIds.contains(keyId)) {
                log.warn("잃어버린 것으로 적은 마스터 키(지문 {})로 암호화해 열 수 없는 값이 있습니다: {}. 그 키를 찾으면 "
                        + "kasl.security.previous-master-keys.<라벨>로 넣으세요", keyId, describe(remaining));
                auditLog.recordInNewTransaction(AuditEntry.builder(SecurityAuditAction.MASTER_KEY_LOST)
                        .actor(AuditActor.system(ACTOR))
                        .detail(KEY_IDS, List.of(keyId))
                        .detail("remaining", remaining)
                        .build());
            } else {
                problems.add("지문 " + keyId + "의 예전 마스터 키로 암호화한 값이 남아 있습니다: " + describe(remaining) + ".");
            }
        }
        if (problems.isEmpty()) {
            return;
        }
        String message = String.join("\n", problems) + "\n지금 설정된 키: " + describeKeys(null)
                + ".\n그 키를 kasl.security.previous-master-keys.<라벨>로 추가하세요. 값을 분실했다면 운영자 설명서 \"비밀 값 넣기와 변경하기\"의 "
                + "\"예전 키를 잃었을 때\"를 보세요.";
        if (production) {
            throw new IllegalStateException(message);
        }
        log.warn("{}", message);
    }

    /**
     * 예전 키로 잠근 값을 지금 키로 다시 잠그고, 예전 키를 지워도 되거나 열리지 않는 값이 있으면 운영자에게 알린다. 설정에 예전 키가 없으면 아무것도 조회하지 않는다.
     */
    public void rekey() {
        if (keys.previousKeyIds()
                .isEmpty()) {
            return;
        }
        Map<String, Integer> resealed = new LinkedHashMap<>();
        Map<String, Integer> unopenable = new LinkedHashMap<>();
        for (RekeyTarget target : targets.get()) {
            try {
                RekeyResult result = target.rekey(MAX_ROWS);
                if (result.resealed() > 0) {
                    resealed.merge(name(target), result.resealed(), Integer::sum);
                }
                if (result.unopenable() > 0) {
                    unopenable.merge(name(target), result.unopenable(), Integer::sum);
                }
            } catch (RuntimeException e) {
                // 한 대상이 실패해도 나머지는 옮긴다. 실패한 대상의 값은 남은 건수로 세어져 예전 키를 지우라고 알리지 않는다
                log.error("예전 마스터 키로 암호화한 값을 다시 암호화하지 못했습니다: {}. 다음 시각에 다시 합니다", name(target), e);
            }
        }
        Counts counts = count();
        if (!resealed.isEmpty()) {
            log.info("예전 마스터 키로 암호화한 값을 지금 키로 다시 암호화했습니다: {}. 마스터 키: {}", resealed, describeKeys(counts));
            auditLog.recordInNewTransaction(AuditEntry.builder(SecurityAuditAction.MASTER_KEY_REKEY)
                    .actor(AuditActor.system(ACTOR))
                    .detail("key_id", keys.keyId())
                    .detail("previous_key_ids", List.copyOf(keys.previousKeyIds()))
                    .detail("resealed", resealed)
                    .build());
        }
        alertRemovable(counts);
        alertUnopenable(counts, unopenable);
    }

    private void alertRemovable(Counts counts) {
        List<String> removable = keys.previousKeyIds()
                .stream()
                .filter(keyId -> counts.total(keyId) == 0)
                .toList();
        if (removable.isEmpty()) {
            return;
        }
        // 시작 검사가 끝난 뒤에 처음 만들어진 용도의 값은 세어지지 않는다. 지우라고 알리면 그 값을 잃는다
        Set<String> unregistered = unregisteredColumns();
        if (!unregistered.isEmpty()) {
            log.error("Sealer로 잠근 값을 두는 열 {}에 다시 잠글 대상이 등록되지 않아 예전 마스터 키를 지워도 되는지 알 수 없습니다", unregistered);
            return;
        }
        String mail = "kasl.mail.ops." + REMOVABLE_KIND + ".";
        send(SecurityAuditAction.MASTER_KEY_REMOVABLE_ALERT, REMOVABLE_KIND, removable,
                MailTemplate.builder(mail + "subject")
                        .paragraph(mail + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(mail + "keys", removable.stream()
                                .map(this::withLabel)
                                .collect(Collectors.joining(", ")))
                        .paragraph(mail + "action")
                        .paragraph(mail + "vault")
                        .paragraph(mail + "leaked")
                        .build(),
                Map.of());
    }

    /** 예전 키가 설정에 있는데도 열리지 않는 값과, 잠근 값의 모양이 아닌 값. 잃어버렸다고 적은 키의 값은 운영자가 이미 아는 것이라 뺀다. */
    private void alertUnopenable(Counts counts, Map<String, Integer> unopenable) {
        Map<String, Long> found = new TreeMap<>(counts.byTarget(""));
        Set<String> keyIds = new TreeSet<>();
        unopenable.forEach((target, count) -> {
            long remaining = 0;
            for (String keyId : keys.previousKeyIds()) {
                Long left = lostKeyIds.contains(keyId)
                        ? null
                        : counts.byTarget(keyId)
                                .get(target);
                if (left != null) {
                    remaining += left;
                    keyIds.add(keyId);
                }
            }
            long known = Math.min(count, remaining);
            if (known > 0) {
                found.merge(target, known, Long::sum);
            }
        });
        if (found.isEmpty()) {
            return;
        }
        String mail = "kasl.mail.ops." + UNOPENABLE_KIND + ".";
        send(SecurityAuditAction.MASTER_KEY_UNOPENABLE_ALERT, UNOPENABLE_KIND, keyIds,
                MailTemplate.builder(mail + "subject")
                        .paragraph(mail + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(mail + "values", describe(found))
                        .fact(mail + "keys", keyIds.isEmpty()
                                ? "-"
                                : keyIds.stream()
                                        .map(this::withLabel)
                                        .collect(Collectors.joining(", ")))
                        .paragraph(mail + "action")
                        .build(),
                Map.of("remaining", found));
    }

    /** 처음 한 번, 그 뒤로는 간격마다 보낸다. 지난번에 알리지 않은 지문이 생겼으면 간격과 관계없이 보낸다(연달아 변경한 때). */
    private void send(SecurityAuditAction action, String kind, Collection<String> keyIds, MailTemplate template,
            Map<String, Object> more) {
        RepeatedOpsAlerts sender = alerts.get();
        if (sender == null || !sender.enabled()) {
            return;
        }
        Map<String, Object> details = new LinkedHashMap<>(more);
        details.put(KEY_IDS, List.copyOf(keyIds));
        if (alreadyAlerted(action, keyIds)) {
            sender.sendIfDue(action, ACTOR, kind, ALERT_INTERVAL, ALERT_SLACK, template, details);
        } else {
            sender.sendIfDueOrNew(action, ACTOR, kind, ALERT_INTERVAL, ALERT_SLACK, Instant.MAX, template, details);
        }
    }

    private boolean alreadyAlerted(SecurityAuditAction action, Collection<String> keyIds) {
        return auditLog.find(AuditLogQuery.builder()
                .action(action)
                .build(), PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .map(last -> last.detail()
                        .get(KEY_IDS) instanceof Collection<?> alerted && alerted.containsAll(keyIds))
                .orElse(false);
    }

    /** "지금 3fa91c02, 예전 [b7e410aa(20261224): 남은 값 15건]". 건수를 주지 않으면 지문만. */
    private String describeKeys(@Nullable Counts counts) {
        String previous = keys.previousKeyIds()
                .stream()
                .map(keyId -> {
                    if (counts == null) {
                        return withLabel(keyId);
                    }
                    long remaining = counts.total(keyId);
                    return withLabel(keyId) + ": " + (remaining == 0
                            ? "남은 값 없음, 삭제해도 됩니다"
                            : "남은 값 " + remaining + "건");
                })
                .collect(Collectors.joining(", "));
        return "지금 " + keys.keyId() + ", 예전 " + (previous.isEmpty() ? "없음" : "[" + previous + "]");
    }

    private String withLabel(String keyId) {
        String label = previousLabels.get(keyId);
        return label == null ? keyId : keyId + "(" + label + ")";
    }

    private static String describe(Map<String, Long> byTarget) {
        return byTarget.entrySet()
                .stream()
                .map(entry -> entry.getKey() + " " + entry.getValue() + "건")
                .collect(Collectors.joining(", "));
    }

    private String name(RekeyTarget target) {
        String name = messages.getMessage(target.nameKey(), null, target.nameKey(), Locale.KOREAN);
        return name == null ? target.nameKey() : name;
    }

    private Counts count() {
        Map<String, Map<String, Long>> byKeyId = new TreeMap<>();
        for (RekeyTarget target : targets.get()) {
            target.countByKeyId()
                    .forEach((keyId, count) -> byKeyId.computeIfAbsent(keyId, id -> new LinkedHashMap<>())
                            .merge(name(target), count, Long::sum));
        }
        return new Counts(byKeyId);
    }

    /** 지문마다, 자료의 종류마다 남은 값의 수. */
    private record Counts(Map<String, Map<String, Long>> byKeyId) {

        Set<String> keyIds() {
            return byKeyId.keySet();
        }

        Map<String, Long> byTarget(String keyId) {
            return byKeyId.getOrDefault(keyId, Map.of());
        }

        long total(String keyId) {
            return byTarget(keyId).values()
                    .stream()
                    .mapToLong(Long::longValue)
                    .sum();
        }
    }
}
