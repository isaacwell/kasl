package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.internal.ShortCache;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시스템 점검 예정 안내 ({@code docs/manual/operator/04-deploy.md} "3. 점검 예정 알리기").
 *
 * <p>
 * 최고관리자가 다가오는 점검 하나(시작, 끝 예정, 언어별 짧은 내용)를 적으면, 시작 전 {@link #leadTime()}부터 끝 예정 시각까지 공개 화면과 관리자 화면의 머리글 아래 안내 자리에 보인다. 끝
 * 예정 시각이 지나면 저절로 사라진다. 서버의 점검 모드(앞단의 503 안내, {@code maint on})를 켜거나 끄지 않는다: 그것은 운영자가 서버에서 한다.
 *
 * <ul>
 * <li>일정은 한 번에 하나다. 고칠 때는 읽었을 때의 버전을 보낸다(동시 수정 409).
 * <li>적기·고치기·지우기는 감사 로그에 남는다({@link MaintenanceAuditAction}).
 * <li>안내 기간은 법이 정한 값이 아니라 KASL이 고른 기본값이라 {@code ComplianceDefaults}가 아니라 설정({@code kasl.maintenance.notice-lead-time})에
 * 둔다.
 * <li>공개 안내({@link #notice})는 모든 공개 페이지의 첫 HTML이 묻는다: 일정을 {@value #CACHE_SECONDS}초 동안 캐시하고, 이 인스턴스에서 바꾸면 커밋 뒤 바로 비운다.
 * </ul>
 */
public class MaintenanceSchedules {

    /** 감사 기록의 대상 종류. */
    public static final String TARGET = "maintenance-schedule";

    /** 내용의 최대 길이(글자 수). */
    public static final int MAX_REASON_LENGTH = 100;

    /** 점검 한 번의 최대 길이. 서버의 {@code maint on --until}과 같다. */
    public static final Duration MAX_DURATION = Duration.ofDays(7);

    static final int CACHE_SECONDS = 10;

    private static final Duration CACHE_TTL = Duration.ofSeconds(CACHE_SECONDS);

    private final MaintenanceScheduleRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final KaslLocales locales;

    private final Duration leadTime;

    private final Clock clock;

    private final ShortCache<Optional<MaintenanceScheduleRepository.Row>> cache = new ShortCache<>(CACHE_TTL);

    /**
     * @param repository
     *            일정 저장소
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금의 행위자
     * @param locales
     *            켠 언어. 내용은 켠 언어마다 적는다
     * @param leadTime
     *            시작 전 안내를 보이기 시작하는 시간
     * @param clock
     *            현재 시각의 출처
     */
    public MaintenanceSchedules(MaintenanceScheduleRepository repository, AuditLog auditLog,
            AuditContextProvider contextProvider, KaslLocales locales, Duration leadTime, Clock clock) {
        if (leadTime.isNegative()) {
            throw new IllegalArgumentException("kasl.maintenance.notice-lead-time은 0 이상이어야 합니다: " + leadTime);
        }
        this.repository = repository;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.locales = locales;
        this.leadTime = leadTime;
        this.clock = clock;
    }

    /** 시작 전 안내를 보이기 시작하는 시간. */
    public Duration leadTime() {
        return leadTime;
    }

    /** 적은 일정(끝난 것도). 없으면 빈 값. */
    public Optional<MaintenanceSchedule> current() {
        Instant now = clock.instant();
        return repository.find()
                .map(row -> toSchedule(row, now));
    }

    /**
     * 지금 보일 안내. 안내 기간(시작 전 {@link #leadTime()}부터 끝 예정 시각 전까지)이 아니면 빈 값.
     *
     * @param locale
     *            보는 화면의 언어. 내용은 이 언어로 적은 것만 낸다
     */
    public Optional<MaintenanceNotice> notice(Locale locale) {
        Instant now = clock.instant();
        Optional<MaintenanceScheduleRepository.Row> row = cached(now);
        return row.filter(found -> !now.isBefore(found.startsAt()
                .minus(leadTime)) && now.isBefore(found.endsAt()))
                .map(found -> new MaintenanceNotice(found.startsAt(), found.endsAt(), found.reasons()
                        .get(locale.toLanguageTag())));
    }

    /**
     * 일정을 적는다. 없으면 새로 적고, 있으면 고친다.
     *
     * @param draft
     *            적을 값
     * @param version
     *            고칠 때 읽었을 때의 버전. 새로 적을 때는 {@code null}
     * @throws InvalidInputException
     *             끝 예정이 지났거나, 시작이 끝보다 늦거나, {@link #MAX_DURATION}보다 길거나, 내용이 길거나 여러 줄이거나 켜지 않은 언어의 것일 때(400)
     * @throws ConflictException
     *             버전이 맞지 않거나, 새로 적는데 이미 있거나, 고치는데 없을 때(409)
     */
    @Transactional
    public MaintenanceSchedule save(Draft draft, @Nullable Long version) {
        Instant now = clock.instant();
        if (!draft.endsAt()
                .isAfter(now)) {
            throw InvalidInputException.of("endsAt", "kasl.maintenance.schedule.error.ended");
        }
        if (!draft.startsAt()
                .isBefore(draft.endsAt())) {
            throw InvalidInputException.of("endsAt", "kasl.maintenance.schedule.error.order");
        }
        if (Duration.between(draft.startsAt(), draft.endsAt())
                .compareTo(MAX_DURATION) > 0) {
            throw InvalidInputException.of("endsAt", "kasl.maintenance.schedule.error.too-long", MAX_DURATION
                    .toDays());
        }
        Map<String, String> reasons = reasons(draft.reasons());
        AuditActor actor = contextProvider.current()
                .actor();
        Long actorId = actor.type() == AuditActorType.ADMIN ? actor.id() : null;
        String actorName = repository.recorderName(actor);
        Optional<MaintenanceScheduleRepository.Row> before = repository.lock();
        if (before.isEmpty()) {
            if (version != null) {
                throw new ConflictException();
            }
            try {
                repository.insert(draft.startsAt(), draft.endsAt(), reasons, actorId, actorName, now);
            } catch (DuplicateKeyException e) {
                throw new ConflictException();
            }
        } else {
            if (version == null || repository.update(draft.startsAt(), draft.endsAt(), reasons, actorId, actorName,
                    now, version) == 0) {
                throw new ConflictException();
            }
        }
        MaintenanceScheduleRepository.Row saved = repository.find()
                .orElseThrow();
        AuditEntry.Builder entry = entry(before.isEmpty()
                ? MaintenanceAuditAction.SCHEDULE_CREATE
                : MaintenanceAuditAction.SCHEDULE_UPDATE, saved);
        before.ifPresent(old -> entry.detail("starts_at_before", old.startsAt()
                .toString())
                .detail("ends_at_before", old.endsAt()
                        .toString())
                .detail("reasons_before", old.reasons()));
        auditLog.record(entry.build());
        cache.invalidateAfterCompletion();
        return toSchedule(saved, now);
    }

    /**
     * 일정을 지운다. 안내가 바로 사라진다.
     *
     * @throws NotFoundException
     *             적은 일정이 없을 때(404)
     */
    @Transactional
    public void delete() {
        MaintenanceScheduleRepository.Row row = repository.lock()
                .orElseThrow(NotFoundException::new);
        repository.delete();
        auditLog.record(entry(MaintenanceAuditAction.SCHEDULE_DELETE, row).build());
        cache.invalidateAfterCompletion();
    }

    /** 캐시를 바로 비운다. 다른 길(테스트의 표 비우기 등)로 일정이 바뀌었을 때 쓴다. */
    public void invalidate() {
        cache.invalidate();
    }

    /** 언어별 내용을 다듬는다: 켠 언어의 것만 받고, 빈 글은 뺀다. 차례는 켠 언어의 차례다. */
    private Map<String, String> reasons(Map<String, @Nullable String> values) {
        for (String tag : values.keySet()) {
            if (locales.find(tag)
                    .isEmpty()) {
                throw InvalidInputException.of("reasons." + tag, "kasl.error.unknown-locale");
            }
        }
        Map<String, String> reasons = new LinkedHashMap<>();
        for (Locale locale : locales.locales()) {
            String tag = locale.toLanguageTag();
            String reason = reason("reasons." + tag, values.get(tag));
            if (reason != null) {
                reasons.put(tag, reason);
            }
        }
        return reasons;
    }

    private static @Nullable String reason(String field, @Nullable String value) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.codePointCount(0, text.length()) > MAX_REASON_LENGTH) {
            throw InvalidInputException.of(field, "kasl.maintenance.schedule.error.reason-length",
                    MAX_REASON_LENGTH);
        }
        boolean control = text.codePoints()
                .anyMatch(Character::isISOControl);
        if (control) {
            throw InvalidInputException.of(field, "kasl.maintenance.schedule.error.reason-line");
        }
        return text;
    }

    private Optional<MaintenanceScheduleRepository.Row> cached(Instant now) {
        return cache.get(now, repository::find);
    }

    private static MaintenanceSchedule toSchedule(MaintenanceScheduleRepository.Row row, Instant now) {
        return new MaintenanceSchedule(row.startsAt(), row.endsAt(), row.reasons(), !now.isBefore(row.endsAt()),
                row.updatedByName(), row.updatedAt(), row.version());
    }

    private static AuditEntry.Builder entry(MaintenanceAuditAction action, MaintenanceScheduleRepository.Row row) {
        return AuditEntry.builder(action)
                .target(TARGET, null)
                .detail("starts_at", row.startsAt()
                        .toString())
                .detail("ends_at", row.endsAt()
                        .toString())
                .detail("reasons", row.reasons());
    }

    /**
     * 적을 일정.
     *
     * @param startsAt
     *            시작 예정 시각
     * @param endsAt
     *            끝 예정 시각
     * @param reasons
     *            방문자에게 보일 짧은 내용(한 줄, {@value #MAX_REASON_LENGTH}자 이하): 언어(BCP 47) → 글. 적지 않은 언어의 화면에는 일시만 보인다
     */
    public record Draft(Instant startsAt, Instant endsAt, Map<String, @Nullable String> reasons) {
    }
}
