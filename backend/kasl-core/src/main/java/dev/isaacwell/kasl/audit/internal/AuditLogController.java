package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditNameSource;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.Comparator;

/**
 * 감사 로그 조회 API.
 *
 * <p>
 * 전체 감사 로그는 최고관리자만 본다(점검하는 사람과 점검받는 사람의 분리). 감사 로그에는 접속지(IP)와 정보주체 참조가 들어 있으므로 <b>조회 자체도 감사 로그에
 * 남긴다</b>({@code audit.view}, 별도 트랜잭션). 기록은 최신 순이고 정렬은 바꿀 수 없다. 같은 사람이 같은 목록을 넘겨 본 기록을 5분 단위로 묶어 보여 주는 일은 화면이 한다.
 *
 * <p>
 * 저장한 값(작업 코드, 사유 코드, 대상 종류와 번호)은 그대로 두고, 응답에 사람이 읽는 이름을 함께 싣는다: 대상·정보주체 종류의 이름({@link TypeNames}), 번호만 남은 회원의 지금
 * 이름({@link AuditNameSource}), 자동 처리와 상세 값, 사유 코드의 표시 이름. 조건도 이름으로 받는다(행위자·대상·정보주체).
 *
 * <p>
 * 고치거나 지우는 API는 없다. 파기는 보관 기간({@link ComplianceDefaults#AUDIT_LOG_RETENTION})이 지난 봉인 단위로 예약 작업만 한다.
 */
@RestController
public class AuditLogController {

    /** 감사 로그 조회의 주소. */
    public static final String BASE = "/api/admin/audit-logs";

    private static final String SEALS = BASE + "/seals";

    private static final String SEALS_VERIFY_ALL = SEALS + "/verify-all";

    private static final String FILTER_OPTIONS = BASE + "/filter-options";

    /** 대시보드의 최근 활동을 받는 주소. */
    public static final String RECENT_ACTIVITY = "/api/admin/dashboard/recent-activity";

    /** 대시보드에 보이는 최근 활동의 수. */
    static final int RECENT_ACTIVITY_SIZE = 5;

    /** 최근 활동을 고르려고 읽는 기록의 수(감사 로그 조회 기록을 빼고 남는 것이 모자라지 않게). */
    private static final int RECENT_ACTIVITY_SCAN = 30;

    /** 이름·이메일로 찾을 때 한 종류에서 가져오는 번호의 수. */
    private static final int NAME_SEARCH_LIMIT = 200;

    /** 정보주체 참조를 그대로 적은 모양({@code member:4}). */
    private static final Pattern SUBJECT_REF = Pattern.compile("[a-z][a-z0-9-]{0,49}:[A-Za-z0-9_-]{1,100}");

    private static final Pattern NUMBER = Pattern.compile("[0-9]{1,18}");

    /** 값이 언어 표기({@code ko})인 상세의 키. 언어의 이름으로 보인다. */
    private static final Set<String> LOCALE_KEYS = Set.of("locale", "locales");

    private final AuditLog auditLog;

    private final AuditSeals seals;

    private final SealChecks sealChecks;

    private final MessageSource messages;

    private final TypeNames typeNames;

    private final Supplier<List<AuditNameSource>> nameSources;

    private final Supplier<@Nullable AuditCheckSupport> checkSupport;

    /**
     * @param auditLog
     *            감사 로그
     * @param seals
     *            봉인
     * @param sealChecks
     *            봉인 전체 검증과 봉인마다의 마지막 검증
     * @param messages
     *            문구 사전(작업 종류, 상세 항목, 자동 처리의 표시 이름)
     * @param typeNames
     *            종류 이름(대상·정보주체의 종류)
     * @param nameSources
     *            번호만 남은 사람의 지금 이름(회원 모듈의 회원)
     * @param checkSupport
     *            근무 시간 외 기준과 기록마다의 확인 상태(점검 영역). 없으면 그 조건을 받지 않고 확인 상태는 비어 있다
     */
    public AuditLogController(AuditLog auditLog, AuditSeals seals, SealChecks sealChecks, MessageSource messages,
            TypeNames typeNames, Supplier<List<AuditNameSource>> nameSources,
            Supplier<@Nullable AuditCheckSupport> checkSupport) {
        this.auditLog = auditLog;
        this.seals = seals;
        this.sealChecks = sealChecks;
        this.messages = messages;
        this.typeNames = typeNames;
        this.nameSources = nameSources;
        this.checkSupport = checkSupport;
    }

    /**
     * 조건에 맞는 기록을 최신 순으로 한 쪽 읽는다. 조건은 모두 선택이고, 적은 조건을 모두 만족하는 행을 찾는다.
     *
     * @param from
     *            이 시각부터(포함)
     * @param to
     *            이 시각 전까지(제외)
     * @param actorType
     *            행위자 종류
     * @param actorId
     *            행위자 계정 id
     * @param channel
     *            경로
     * @param action
     *            작업 종류 코드. 여러 번 적으면 그중 하나
     * @param targetType
     *            대상의 종류
     * @param targetId
     *            대상의 id
     * @param subjectRef
     *            정보주체 참조
     * @param ip
     *            접속지 IP
     * @param q
     *            행위자 이름이나 대상 이름에 들어 있는 글
     * @param actor
     *            행위자의 이름(관리자의 로그인 아이디, 회원의 지금 닉네임·이메일, 자동 처리의 표시 이름)에 든 글
     * @param target
     *            대상의 이름·제목에 든 글이나 대상의 번호
     * @param subject
     *            정보주체의 이름·이메일에 든 글, 또는 참조 그대로({@code member:4})
     * @param offHours
     *            참이면 근무 시간 외(근무 시간 밖, 주말, 공휴일과 사이트가 더한 휴무일)의 기록만
     * @param checked
     *            참이면 확인 결과가 있는 기록만, 거짓이면 없는 기록만
     * @param verdict
     *            가장 최근 확인 결과의 판단이 이것인 기록만
     */
    @GetMapping(BASE)
    @SuperAdminOnly
    PageResponse<AuditLogItem> list(@RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to,
            @RequestParam(required = false) @Nullable AuditActorType actorType,
            @RequestParam(required = false) @Nullable Long actorId,
            @RequestParam(required = false) @Nullable AuditChannel channel,
            @RequestParam(required = false) @Nullable List<String> action,
            @RequestParam(required = false) @Nullable String targetType,
            @RequestParam(required = false) @Nullable String targetId,
            @RequestParam(required = false) @Nullable String subjectRef,
            @RequestParam(required = false) @Nullable String ip,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            @RequestParam(required = false) @Nullable String actor,
            @RequestParam(required = false) @Nullable String target,
            @RequestParam(required = false) @Nullable String subject,
            @RequestParam(required = false) @Nullable Boolean offHours,
            @RequestParam(required = false) @Nullable Boolean checked,
            @RequestParam(required = false) @Nullable AuditCheckVerdict verdict, PageRequestParams page) {
        AuditLogQuery.Builder query = AuditLogQuery.builder()
                .between(from, to)
                .text(SearchPattern.contains(q)
                        .orElse(null));
        Map<String, @Nullable Object> filters = new LinkedHashMap<>();
        if (from != null) {
            filters.put("from", from.toString());
        }
        if (to != null) {
            filters.put("to", to.toString());
        }
        if (actorType != null) {
            query.actor(actorType, actorId);
            filters.put("actorType", actorType.name());
            filters.put("actorId", actorId);
        } else if (actorId != null) {
            query.actor(AuditActorType.ADMIN, actorId);
            filters.put("actorType", AuditActorType.ADMIN.name());
            filters.put("actorId", actorId);
        }
        if (channel != null) {
            query.channel(channel);
            filters.put("channel", channel.name());
        }
        if (action != null && !action.isEmpty()) {
            action.forEach(query::actionCode);
            filters.put("action", action);
        }
        if (targetType != null && !targetType.isBlank()) {
            query.target(targetType, hasText(targetId) ? targetId : null);
            filters.put("targetType", targetType);
            filters.put("targetId", hasText(targetId) ? targetId : null);
        }
        if (subjectRef != null && !subjectRef.isBlank()) {
            query.subjectRef(subjectRef);
            filters.put("subjectRef", subjectRef);
        }
        if (ip != null && !ip.isBlank()) {
            query.ip(requireIp(ip));
            filters.put("ip", ip);
        }
        // 검색어 자체는 남기지 않는다: 사람 이름이나 이메일을 넣어 찾았을 수 있다.
        if (hasText(q)) {
            filters.put("q", true);
        }
        if (actor != null && !actor.isBlank()) {
            query.actorName(actorName(actor.strip()));
            filters.put("actor", true);
        }
        if (target != null && !target.isBlank()) {
            String chosenType = targetType == null || targetType.isBlank() ? null : targetType.strip();
            query.targetName(targetName(target.strip(), chosenType));
            filters.put("target", true);
        }
        if (subject != null && !subject.isBlank()) {
            query.anySubjectRef(subjectRefs(subject.strip()));
            filters.put("subject", true);
        }
        AuditCheckSupport support = checkSupport.get();
        if (Boolean.TRUE.equals(offHours)) {
            if (support == null) {
                throw InvalidInputException.of("offHours", "kasl.audit.error.unsupported-filter");
            }
            query.offHours(support.offHours());
            filters.put("offHours", true);
        }
        if (checked != null) {
            query.checked(checked);
            filters.put("checked", checked);
        }
        if (verdict != null) {
            query.verdict(verdict);
            filters.put("verdict", verdict.name());
        }
        Page<AuditRecord> found = auditLog.find(query.build(), page.toPageable(Sort.unsorted()));
        auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.AUDIT_VIEW)
                .target("audit-log", null)
                .detail("filters", filters)
                .detail("page", page.page())
                .detail("count", found.getNumberOfElements())
                .build());
        return PageResponse.of(toItems(found.getContent()), page, found.getTotalElements());
    }

    /**
     * 조회 화면의 필터에 넣을 값: 지금 기록에 나온 작업 종류(코드와 표시 이름)와 대상 종류(종류와 이름). 한 번도 기록되지 않은 종류는 골라도 결과가 없으므로 주지 않는다. 접속지나 정보주체가 들어
     * 있지 않아 조회 기록({@code audit.view})은 남기지 않는다.
     */
    @GetMapping(FILTER_OPTIONS)
    @SuperAdminOnly
    AuditFilterOptions filterOptions() {
        List<AuditActionOption> actions = auditLog.distinctActions()
                .stream()
                .map(code -> new AuditActionOption(code, actionLabel(code)))
                .toList();
        List<AuditOption> targetTypes = auditLog.distinctTargetTypes()
                .stream()
                .map(type -> new AuditOption(type, typeNames.name(type)))
                .sorted(Comparator.comparing(AuditOption::label))
                .toList();
        return new AuditFilterOptions(actions, targetTypes);
    }

    /**
     * 봉인 목록(최근 것부터)과 보관 기간. 봉인은 매일 한 번 id 범위로 만들고, 보관 기간이 지난 봉인은 통째로 파기된다. 봉인마다 감사 로그에 남은 마지막 검증의 결과와 시각을 함께 싣는다.
     */
    @GetMapping(SEALS)
    @SuperAdminOnly
    AuditSealList seals() {
        Map<Long, SealCheckRepository.LastCheck> checks = new HashMap<>();
        for (SealCheckRepository.LastCheck check : sealChecks.lastChecks()) {
            checks.put(check.seq(), check);
        }
        List<AuditSealItem> items = seals.findAll()
                .stream()
                .sorted((left, right) -> Long.compare(right.seq(), left.seq()))
                .map(seal -> toItem(seal, checks.get(seal.seq())))
                .toList();
        return new AuditSealList(ComplianceDefaults.AUDIT_LOG_RETENTION.toString(), items);
    }

    /**
     * 봉인 하나를 다시 계산해 변조 여부를 확인한다. 검증한 사실을 감사 로그에 남긴다.
     *
     * @throws NotFoundException
     *             그런 순번의 봉인이 없을 때
     */
    @PostMapping(SEALS + "/{seq}/verify")
    @SuperAdminOnly
    AuditSealVerification verify(@PathVariable long seq) {
        SealVerification result = seals.verify(seq);
        if (result == SealVerification.NOT_FOUND) {
            throw new NotFoundException();
        }
        auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.AUDIT_SEAL_VERIFY)
                .target(SealCheckRepository.TARGET_TYPE, seq)
                .detail("result", result.name())
                .build());
        if (result == SealVerification.MISMATCH) {
            sealChecks.notifyMismatches(List.of(seq));
        }
        return new AuditSealVerification(seq, result);
    }

    /**
     * [전체 봉인 검증]을 뒤에서 시작한다. 파기하지 않은 봉인을 오래된 것부터 하나씩 검증하고, 끝나면 감사 로그에 실행 기록 한 행을 남긴다. 화면은 {@code GET}으로 진행을 조회한다.
     *
     * @throws ConflictException
     *             이미 전체 검증(매일 검증 포함)이 돌고 있을 때(409)
     */
    @PostMapping(SEALS_VERIFY_ALL)
    @SuperAdminOnly
    AuditSealCheckStatus startVerifyAll(@CurrentAdmin AdminPrincipal admin) {
        return toStatus(sealChecks.start(AuditActor.admin(admin.id(), admin.username())));
    }

    /**
     * 전체 검증의 진행. 다른 앱이 돌리고 있으면 검증한 수는 비어 있다.
     */
    @GetMapping(SEALS_VERIFY_ALL)
    @SuperAdminOnly
    AuditSealCheckStatus verifyAllStatus() {
        return toStatus(sealChecks.status());
    }

    private static AuditSealCheckStatus toStatus(SealChecks.Status status) {
        return new AuditSealCheckStatus(status.running(), status.done(), status.total());
    }

    /** 행위자 이름의 조건: 기록의 이름, 표시 이름이 맞은 자동 처리, 지금 이름·이메일이 맞은 회원. */
    private AuditLogQuery.ActorName actorName(String text) {
        String pattern = SearchPattern.contains(text)
                .orElse("%");
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> systemNames = auditLog.distinctSystemActorNames()
                .stream()
                .filter(name -> systemLabel(name).toLowerCase(Locale.ROOT)
                        .contains(lower))
                .toList();
        List<Long> memberIds = new ArrayList<>();
        String memberKind = kindOf(AuditActorType.MEMBER);
        for (AuditNameSource source : nameSources.get()) {
            if (source.type()
                    .equals(memberKind)) {
                memberIds.addAll(source.search(text, NAME_SEARCH_LIMIT));
            }
        }
        return new AuditLogQuery.ActorName(pattern, systemNames, memberIds);
    }

    /** 대상 이름의 조건: 기록의 이름·제목, 번호, 지금 이름이 맞은 대상(회원 등). 종류를 골랐으면 그 종류의 이름만 찾는다. */
    private AuditLogQuery.TargetName targetName(String text, @Nullable String type) {
        String pattern = SearchPattern.contains(text)
                .orElse("%");
        String exactId = NUMBER.matcher(text)
                .matches() ? text : null;
        Map<String, List<String>> idsByType = new LinkedHashMap<>();
        for (AuditNameSource source : nameSources.get()) {
            if (type != null && !type.equals(source.type())) {
                continue;
            }
            idsByType.put(source.type(), source.search(text, NAME_SEARCH_LIMIT)
                    .stream()
                    .map(String::valueOf)
                    .toList());
        }
        return new AuditLogQuery.TargetName(pattern, exactId, idsByType);
    }

    /** 정보주체의 조건: 참조를 그대로 적었으면 그것, 아니면 이름·이메일이 맞은 사람의 참조들. */
    private List<String> subjectRefs(String text) {
        if (SUBJECT_REF.matcher(text)
                .matches()) {
            return List.of(text);
        }
        List<String> refs = new ArrayList<>();
        for (AuditNameSource source : nameSources.get()) {
            for (Long id : source.search(text, NAME_SEARCH_LIMIT)) {
                refs.add(source.type() + ":" + id);
            }
        }
        return refs;
    }

    /**
     * 대시보드의 최근 활동: 최근 기록 {@value #RECENT_ACTIVITY_SIZE}건의 시각, 작업 이름, 행위자의 표시 이름, 대상의 종류 이름만 준다. 회원이 한 일은 회원의 이름 없이
     * "회원"으로만 보인다.
     *
     * <p>
     * 접속지, 정보주체, 대상의 이름·제목, 상세 값은 싣지 않으므로 조회 기록({@code audit.view})을 남기지 않는다. 감사 로그 화면이 남긴 조회 기록은 다른 활동을 밀어내지 않게 목록에서
     * 뺀다.
     */
    @GetMapping(RECENT_ACTIVITY)
    @SuperAdminOnly
    List<RecentActivity> recentActivity() {
        String auditView = CoreAuditAction.AUDIT_VIEW.code();
        return auditLog.find(AuditLogQuery.builder()
                .build(), PageRequest.of(0, RECENT_ACTIVITY_SCAN))
                .getContent()
                .stream()
                .filter(record -> !auditView.equals(record.action()))
                .limit(RECENT_ACTIVITY_SIZE)
                .map(this::toRecent)
                .toList();
    }

    private RecentActivity toRecent(AuditRecord record) {
        String actorName = record.actorName();
        String actorLabel = switch (record.actorType()) {
            case ADMIN -> actorName;
            case MEMBER -> message("kasl.audit.actor.member");
            case SYSTEM -> actorName == null ? null : systemLabel(actorName);
        };
        String targetType = record.targetType();
        return new RecentActivity(record.id(), record.occurredAt(), record.actorType(), actorLabel, record.action(),
                actionLabel(record.action()), targetType == null ? null : typeNames.name(targetType));
    }

    /** 한 쪽의 기록을 화면의 행으로. 번호만 남은 사람의 이름은 종류마다 한 번에 찾는다. */
    private List<AuditLogItem> toItems(List<AuditRecord> records) {
        Map<String, Set<Long>> wanted = new HashMap<>();
        for (AuditRecord record : records) {
            Long actorId = record.actorId();
            if (record.actorType() == AuditActorType.MEMBER && actorId != null) {
                want(wanted, kindOf(AuditActorType.MEMBER), actorId.toString());
            }
            String targetType = record.targetType();
            String targetId = record.targetId();
            if (targetType != null && targetId != null && record.targetLabel() == null) {
                want(wanted, targetType, targetId);
            }
            for (String ref : refs(record.subjectRef())) {
                int colon = ref.indexOf(':');
                if (colon > 0) {
                    want(wanted, ref.substring(0, colon), ref.substring(colon + 1));
                }
            }
        }
        Map<String, Map<Long, String>> names = new HashMap<>();
        for (AuditNameSource source : nameSources.get()) {
            Set<Long> ids = wanted.get(source.type());
            if (ids != null && !ids.isEmpty()) {
                names.put(source.type(), source.names(ids));
            }
        }
        AuditCheckSupport support = checkSupport.get();
        Map<Long, AuditCheckSummary> checks = support == null || records.isEmpty()
                ? Map.of()
                : support.summaries(records.stream()
                        .map(AuditRecord::id)
                        .toList());
        return records.stream()
                .map(record -> toItem(record, names, checks.getOrDefault(record.id(), AuditCheckSummary.NONE)))
                .toList();
    }

    private static void want(Map<String, Set<Long>> wanted, String type, String id) {
        if (NUMBER.matcher(id)
                .matches()) {
            wanted.computeIfAbsent(type, key -> new LinkedHashSet<>())
                    .add(Long.parseLong(id));
        }
    }

    private static @Nullable String nameOf(Map<String, Map<Long, String>> names, String type, @Nullable String id) {
        Map<Long, String> ofType = names.get(type);
        if (ofType == null || id == null || !NUMBER.matcher(id)
                .matches()) {
            return null;
        }
        return ofType.get(Long.parseLong(id));
    }

    /** 행위자 종류를 이름 출처의 종류로({@code MEMBER} → {@code member}). */
    private static String kindOf(AuditActorType type) {
        return type.name()
                .toLowerCase(Locale.ROOT);
    }

    private static List<String> refs(@Nullable String subjectRef) {
        return subjectRef == null ? List.of() : Arrays.asList(subjectRef.split(","));
    }

    private AuditLogItem toItem(AuditRecord record, Map<String, Map<Long, String>> names, AuditCheckSummary check) {
        Long actorId = record.actorId();
        String actorName = record.actorName();
        String actorLabel = switch (record.actorType()) {
            case ADMIN -> actorName;
            case MEMBER -> nameOf(names, kindOf(AuditActorType.MEMBER), actorId == null ? null : actorId.toString());
            case SYSTEM -> actorName == null ? null : systemLabel(actorName);
        };
        String targetType = record.targetType();
        String targetName = AuditTargetLabels.name(messages, typeNames, targetType, record.targetId(),
                record.targetLabel());
        if (targetName == null && targetType != null) {
            targetName = nameOf(names, targetType, record.targetId());
        }
        String selfType = selfTargetType(record.actorType());
        boolean targetSelf = selfType != null && selfType.equals(targetType) && actorId != null && actorId.toString()
                .equals(record.targetId());
        List<String> subjectRefs = refs(record.subjectRef());
        List<AuditSubject> subjects = subjectRefs.stream()
                .map(ref -> subject(ref, names))
                .toList();
        Map<String, @Nullable Object> detail = record.detail();
        String reasonText = null;
        if (detail.get("reason") instanceof String reason && !reason.isBlank()) {
            String coded = valueLabel(record.action(), "reason", reason);
            reasonText = coded == null ? reason : coded;
        }
        List<AuditDetail> details = new ArrayList<>();
        detail.forEach((key, value) -> details.add(detail(record.action(), key, value)));
        return new AuditLogItem(record.id(), record.occurredAt(), record.actorType(), actorId, actorName, actorLabel,
                record.channel(), channelLabel(record.channel(), record.actorType()), record.action(),
                actionLabel(record.action()),
                targetType, targetType == null ? null : typeNames.name(targetType), record.targetId(),
                record.targetLabel(), targetName, targetSelf, subjectRefs, subjects, detail, reasonText, details,
                record.ip(), record.userAgent(), check);
    }

    /** 행위자 자신을 가리키는 대상의 종류(로그인처럼 대상이 본인인 기록). */
    private static @Nullable String selfTargetType(AuditActorType type) {
        return switch (type) {
            case ADMIN -> "admin";
            case MEMBER -> "member";
            case SYSTEM -> null;
        };
    }

    private AuditSubject subject(String ref, Map<String, Map<Long, String>> names) {
        int colon = ref.indexOf(':');
        if (colon <= 0) {
            return new AuditSubject(ref, null, null, null, null);
        }
        String type = ref.substring(0, colon);
        String id = ref.substring(colon + 1);
        return new AuditSubject(ref, type, typeNames.name(type), id, nameOf(names, type, id));
    }

    private AuditDetail detail(String action, String key, @Nullable Object value) {
        String label = scoped("kasl.audit.field.", action, key);
        String text;
        boolean coded = false;
        if (value == null) {
            text = null;
        } else if (value instanceof String string && (key.endsWith("Type") || key.endsWith("_type") || key.equals(
                "handler")) && typeNames.find(string) != null) {
            // 콘텐츠·대상의 종류 키(targetType, ownerType)와 회원 글을 가진 기능의 키(handler)는 등록된 이름으로 보인다.
            text = typeNames.name(string);
            coded = true;
        } else if (value instanceof String string) {
            String found = LOCALE_KEYS.contains(key) ? languageName(string) : valueLabel(action, key, string);
            coded = found != null && !found.equals(string);
            text = found == null ? string : found;
        } else if (value instanceof Collection<?> items && !items.isEmpty() && items.stream()
                .allMatch(String.class::isInstance)) {
            List<String> parts = new ArrayList<>();
            for (Object item : items) {
                String code = String.valueOf(item);
                String found = itemLabel(action, key, code);
                coded |= found != null;
                parts.add(found == null ? code : found);
            }
            text = String.join(", ", parts);
        } else if (value instanceof Collection<?> items) {
            // 번호 목록(봉인 번호 등)은 대괄호 없이 쉼표로 잇고, 비었으면 "없음"으로 보인다
            text = items.isEmpty()
                    ? message("kasl.audit.value.empty")
                    : String.join(", ", items.stream()
                            .map(String::valueOf)
                            .toList());
        } else if (value instanceof Map<?, ?> counts) {
            // 코드별 수(봉인 실행 기록의 결과별 수)는 "표시 이름 수"로 잇는다
            List<String> parts = new ArrayList<>();
            for (Map.Entry<?, ?> count : counts.entrySet()) {
                String code = String.valueOf(count.getKey());
                String found = valueLabel(action, key, code);
                if (found == null) {
                    // 종류별 수(법적 보류가 따로 보관한 내용의 수)는 종류 이름으로 보인다
                    found = typeNames.find(code);
                }
                coded |= found != null;
                parts.add((found == null ? code : found) + " " + count.getValue());
            }
            text = parts.isEmpty() ? message("kasl.audit.value.empty") : String.join(", ", parts);
        } else if (value instanceof Boolean flag) {
            text = message(flag ? "kasl.audit.value.true" : "kasl.audit.value.false");
        } else {
            text = String.valueOf(value);
        }
        return new AuditDetail(key, label, value, text, coded, children(action, value));
    }

    /**
     * 여러 항목으로 된 값의 항목들. 코드별 수({@code {"MATCH": 3}})와 글·번호의 목록은 {@code text} 한 줄로 충분하므로 풀지 않는다. 여러 항목으로 된 값의 목록은 항목마다
     * 차례(1, 2, …)를 이름으로 붙인다.
     */
    private List<AuditDetail> children(String action, @Nullable Object value) {
        List<AuditDetail> children = new ArrayList<>();
        if (value instanceof Map<?, ?> entries && !entries.values()
                .stream()
                .allMatch(Number.class::isInstance)) {
            entries.forEach((key, each) -> children.add(detail(action, String.valueOf(key), each)));
        } else if (value instanceof Collection<?> items && items.stream()
                .anyMatch(item -> item instanceof Map || item instanceof Collection)) {
            for (Object item : items) {
                String order = String.valueOf(children.size() + 1);
                children.add(detail(action, order, item));
            }
        }
        return children;
    }

    /**
     * 목록 한 줄의 표시 이름. 코드 하나가 아니라 {@code 앞:코드} 형식이면 뒤의 코드를 이름으로 바꾼다({@code 2026-01-05:PHONE}은 "2026-01-05: 전화"). 종류와
     * 번호({@code board-post:12})는 종류 이름으로 바꾸고, 둘을 이은 것({@code board-post:12:ERASED})도 같다. {@code 대상/언어/항목}
     * 형식({@code ALL/ko/subject})은 "모든 유출 대상(한국어): 제목"이고, 언어별 선택({@code en:WRITE})은 "영어: 직접 작성"이다. 이름을 모르면
     * {@code null}이다.
     */
    private @Nullable String itemLabel(String action, String key, String item) {
        if (LOCALE_KEYS.contains(key)) {
            return languageName(item);
        }
        String found = valueLabel(action, key, item);
        if (found != null) {
            return found;
        }
        String[] path = item.split("/", -1);
        if (path.length == 3) {
            String target = valueLabel(action, key, path[0]);
            String part = valueLabel(action, key, path[2]);
            if (target != null && part != null) {
                return target + "(" + languageName(path[1]) + "): " + part;
            }
        }
        int colon = item.lastIndexOf(':');
        String label = colon <= 0 ? null : valueLabel(action, key, item.substring(colon + 1));
        if (label != null) {
            String head = item.substring(0, colon);
            return (key.equals("languages") ? languageName(head) : reference(head)) + ": " + label;
        }
        String named = reference(item);
        return named.equals(item) ? null : named;
    }

    /** 언어 표기({@code ko})의 이름("한국어"). 모르면 표기 그대로. */
    private static String languageName(String tag) {
        String name = Locale.forLanguageTag(tag)
                .getDisplayName(KaslLocales.ADMIN_LOCALE);
        return name.isBlank() ? tag : name;
    }

    /** 종류와 번호를 이은 글({@code board-post:12})은 종류 이름과 번호로, 그 밖의 글은 그대로. */
    private String reference(String text) {
        String name = AuditTargetLabels.name(messages, typeNames, null, null, text);
        return name == null ? text : name;
    }

    /**
     * 코드 값의 표시 이름({@code kasl.audit.value.…}). 사람이 적은 글(공백이 있거나 긴 것)은 찾지 않는다.
     */
    private @Nullable String valueLabel(String action, String key, String value) {
        if (value.isBlank() || value.length() > 100 || value.contains(" ")) {
            return null;
        }
        return scoped("kasl.audit.value.", action, key + "." + value);
    }

    /**
     * 작업에 따라 이름이 다른 항목이 있어 좁은 키부터 찾는다: 작업({@code <prefix>member.two-step.disable.<이름>}), 작업의 앞부분을 뒤에서 하나씩 줄인
     * 것({@code <prefix>member.two-step.<이름>}, {@code <prefix>member.<이름>}), 모든 작업({@code <prefix><이름>}). 같은
     * 코드({@code ABUSE})의 이름이 신고와 댓글에서 다르면 영역의 키로 나눠 적는다.
     */
    private @Nullable String scoped(String prefix, String action, String name) {
        for (String scope = action; !scope.isEmpty(); scope = scope.substring(0, Math.max(scope.lastIndexOf('.'), 0))) {
            String found = message(prefix + scope + "." + name);
            if (found != null) {
                return found;
            }
        }
        return message(prefix + name);
    }

    /** 경로의 이름. 회원이 사이트에서 한 일을 "관리자 화면"이라고 하지 않게 행위자에 따라 다른 이름({@code kasl.audit.channel.UI.MEMBER})을 먼저 찾는다. */
    private String channelLabel(AuditChannel channel, AuditActorType actorType) {
        String own = message("kasl.audit.channel." + channel.name() + "." + actorType.name());
        String found = own != null ? own : message("kasl.audit.channel." + channel.name());
        return found == null ? channel.name() : found;
    }

    /** 자동 처리의 표시 이름({@code kasl.audit.system.<이름>}). 없으면 이름 그대로. */
    private String systemLabel(String name) {
        String found = message("kasl.audit.system." + name);
        return found == null ? name : found;
    }

    /** 작업의 표시 이름. 찾는 규칙은 {@link AuditActionLabels} 한 곳에 있다. */
    private String actionLabel(String action) {
        return AuditActionLabels.label(messages, action);
    }

    private @Nullable String message(String key) {
        return messages.getMessage(key, null, null, KaslLocales.ADMIN_LOCALE);
    }

    private static AuditSealItem toItem(AuditSeal seal, SealCheckRepository.@Nullable LastCheck check) {
        return new AuditSealItem(seal.seq(), seal.fromId(), seal.toId(), seal.rowCount(), seal.sealedAt(),
                seal.purgedAt(), check == null ? null : check.result(), check == null ? null : check.checkedAt());
    }

    private static boolean hasText(@Nullable String value) {
        return value != null && !value.isBlank();
    }

    /** DB의 {@code inet}으로 읽을 수 있는 주소만 받는다(이름 풀이는 하지 않는다). */
    private static String requireIp(String ip) {
        String trimmed = ip.strip();
        boolean literal = trimmed.matches("[0-9.]{7,15}")
                || (trimmed.contains(":") && trimmed.matches("[0-9A-Fa-f:.]+"));
        if (literal) {
            try {
                return InetAddress.getByName(trimmed)
                        .getHostAddress();
            } catch (UnknownHostException e) {
                // 아래에서 거부한다.
            }
        }
        throw InvalidInputException.of("ip", "kasl.audit.error.invalid-ip");
    }

    /**
     * 대시보드의 최근 활동 한 줄. 감사 로그 화면의 행에서 접속지·정보주체·대상 이름·상세를 뺀 것이다.
     *
     * @param id
     *            기록의 id
     * @param occurredAt
     *            기록 시각
     * @param actorType
     *            행위자 종류
     * @param actorLabel
     *            화면에 보일 행위자 이름: 관리자는 기록의 이름, 회원은 "회원", 자동 처리는 표시 이름
     * @param action
     *            작업 종류 코드
     * @param actionLabel
     *            작업 종류의 표시 이름
     * @param targetTypeName
     *            대상 종류의 이름. 대상이 없으면 {@code null}
     */
    public record RecentActivity(long id, Instant occurredAt, AuditActorType actorType, @Nullable String actorLabel,
            String action, String actionLabel, @Nullable String targetTypeName) {
    }

    /**
     * 감사 기록 한 행. 저장한 값(코드, 종류, 번호)은 그대로 싣고, 화면이 보일 이름을 함께 싣는다.
     *
     * @param id
     *            기록의 id
     * @param occurredAt
     *            기록 시각
     * @param actorType
     *            행위자 종류
     * @param actorId
     *            행위자 계정 id. 시스템이면 {@code null}
     * @param actorName
     *            기록 시점의 행위자 표시 이름
     * @param actorLabel
     *            화면에 보일 행위자 이름: 관리자는 기록의 이름, 회원은 지금 닉네임(지웠으면 {@code null}), 자동 처리는 표시 이름("신고")
     * @param channel
     *            경로
     * @param channelLabel
     *            경로의 이름
     * @param action
     *            작업 종류 코드
     * @param actionLabel
     *            작업 종류의 표시 이름. 문구가 없는 코드는 코드 그대로
     * @param targetType
     *            대상의 종류
     * @param targetTypeName
     *            대상 종류의 이름(메뉴 이름, 콘텐츠 종류 이름 등. 모르면 종류 그대로)
     * @param targetId
     *            대상의 id
     * @param targetLabel
     *            기록 시점의 대상 표시 이름
     * @param targetName
     *            화면에 보일 대상 이름: 기록 시점의 이름, 없으면 지금 이름(회원의 닉네임). 모르면 {@code null}
     * @param targetSelf
     *            대상이 행위자 자신인지(로그인 등)
     * @param subjectRefs
     *            처리한 정보주체의 참조. 목록 열람이면 화면에 나온 것 전부, 없으면 빈 목록
     * @param subjects
     *            정보주체 참조를 푼 것(종류 이름, 지금 이름)
     * @param detail
     *            작업별 상세
     * @param reasonText
     *            사유: 코드면 그 표시 이름, 사람이 적은 글이면 그대로. 없으면 {@code null}
     * @param details
     *            상세를 표시 이름이 있는 항목으로 푼 것(원래 값은 {@code value})
     * @param ip
     *            접속지 IP
     * @param userAgent
     *            User-Agent
     * @param check
     *            확인 상태: 가장 최근 판단, 확인 결과 수, 답을 받지 못한 소명 요청 수
     */
    public record AuditLogItem(long id, Instant occurredAt, AuditActorType actorType, @Nullable Long actorId,
            @Nullable String actorName, @Nullable String actorLabel, AuditChannel channel, String channelLabel,
            String action, String actionLabel, @Nullable String targetType, @Nullable String targetTypeName,
            @Nullable String targetId, @Nullable String targetLabel, @Nullable String targetName, boolean targetSelf,
            List<String> subjectRefs, List<AuditSubject> subjects, Map<String, @Nullable Object> detail,
            @Nullable String reasonText, List<AuditDetail> details, @Nullable String ip, @Nullable String userAgent,
            AuditCheckSummary check) {
    }

    /**
     * 정보주체 참조 하나를 푼 것.
     *
     * @param ref
     *            참조 그대로({@code member:4})
     * @param type
     *            종류. 참조의 형식이 다르면 {@code null}
     * @param typeName
     *            종류의 이름
     * @param id
     *            번호
     * @param name
     *            지금 이름(회원의 닉네임). 모르면 {@code null}
     */
    public record AuditSubject(String ref, @Nullable String type, @Nullable String typeName, @Nullable String id,
            @Nullable String name) {
    }

    /**
     * 상세 값 하나. 저장한 값은 그대로이고 화면에서만 표시 이름을 붙인다.
     *
     * @param key
     *            항목의 키
     * @param label
     *            항목의 표시 이름. 없으면 {@code null}(화면은 키를 보인다)
     * @param value
     *            저장한 값 그대로
     * @param text
     *            보일 글: 코드면 표시 이름, 아니면 값을 글로. 값이 없으면 {@code null}
     * @param coded
     *            {@code text}가 코드를 바꾼 표시 이름인지(화면이 원래 코드를 함께 작게 보인다)
     * @param children
     *            값이 여러 항목으로 된 것(변경 전·후의 칸들, 조회 조건)이면 그 항목들. 표시 이름은 같은 규칙으로 찾는다. 없으면 빈 목록
     */
    public record AuditDetail(String key, @Nullable String label, @Nullable Object value, @Nullable String text,
            boolean coded, List<AuditDetail> children) {

        public AuditDetail {
            children = List.copyOf(children);
        }
    }

    /**
     * 조회 화면의 필터에 넣을 값.
     *
     * @param actions
     *            기록에 나온 작업 종류(코드순)
     * @param targetTypes
     *            기록에 나온 대상 종류와 그 이름(이름순)
     */
    public record AuditFilterOptions(List<AuditActionOption> actions, List<AuditOption> targetTypes) {
    }

    /**
     * 작업 종류 하나.
     *
     * @param code
     *            작업 종류 코드(조회의 {@code action} 인자에 넣는 값)
     * @param label
     *            표시 이름. 문구가 없는 코드는 코드 그대로
     */
    public record AuditActionOption(String code, String label) {
    }

    /**
     * 필터의 선택지 하나.
     *
     * @param code
     *            조회 인자에 넣는 값
     * @param label
     *            표시 이름
     */
    public record AuditOption(String code, String label) {
    }

    /**
     * 봉인 목록.
     *
     * @param retention
     *            감사 로그 보관 기간(ISO-8601 기간, 예: {@code P3Y})
     * @param items
     *            봉인들(최근 것부터)
     */
    public record AuditSealList(String retention, List<AuditSealItem> items) {
    }

    /**
     * 봉인 하나.
     *
     * @param seq
     *            봉인 순번
     * @param fromId
     *            묶은 기록의 첫 id
     * @param toId
     *            묶은 기록의 끝 id
     * @param rowCount
     *            행 수
     * @param sealedAt
     *            봉인 시각
     * @param purgedAt
     *            보관 기간이 지나 파기한 시각. 파기 전이면 {@code null}
     * @param lastResult
     *            감사 로그에 남은 마지막 검증의 결과. 검증한 적이 없으면 {@code null}
     * @param lastCheckedAt
     *            마지막 검증 시각. 검증한 적이 없으면 {@code null}
     */
    public record AuditSealItem(long seq, long fromId, long toId, long rowCount, Instant sealedAt,
            @Nullable Instant purgedAt, @Nullable SealVerification lastResult, @Nullable Instant lastCheckedAt) {
    }

    /**
     * 봉인 전체 검증의 진행.
     *
     * @param running
     *            어느 앱에서든 전체 검증(매일 검증 포함)이 돌고 있는지
     * @param done
     *            검증한 봉인 수. 다른 앱이 돌리고 있으면 {@code null}
     * @param total
     *            검증할 봉인 수. 다른 앱이 돌리고 있으면 {@code null}
     */
    public record AuditSealCheckStatus(boolean running, @Nullable Integer done, @Nullable Integer total) {
    }

    /**
     * 봉인 검증 결과.
     *
     * @param seq
     *            봉인 순번
     * @param result
     *            {@code OK}, {@code MISMATCH}(변조 의심), {@code PURGED}(파기되어 검증할 행이 없음)
     */
    public record AuditSealVerification(long seq, SealVerification result) {
    }
}
