package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.core.internal.ShortCache;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

/**
 * 웹 접근성 품질인증 마크.
 *
 * <p>
 * 인증마크는 인증을 받은 사이트만 붙인다. 인증을 받지 않고 붙이거나 비슷한 표시를 하면 과태료 대상이다(디지털포용법 제22조 ③, 제37조 ② 3호). 표시 방법을 지키지 않으면 인증이 취소될 수 있다(제22조
 * ④ 2호). 그래서 KASL은 마크 그림을 넣어 두지 않는다. 최고관리자가 인증기관에서 받은 마크 파일을 올리고 인증기관·인증일·만료일·인증 범위를 적는다.
 *
 * <ul>
 * <li>정보는 한 번에 하나다. 고칠 때는 읽었을 때의 버전을 보낸다(동시 수정 409).
 * <li>만료일은 인증일 뒤이고 인증일부터 1년({@link #VALIDITY})을 넘지 않는다(시행령 제21조).
 * <li>공개 화면에는 유효기간(인증일부터 만료일까지, 한국 날짜) 안에만 나오고, 만료일이 지나면 저절로 빠진다(심사지침: 만료일 이후 마크 제거).
 * <li>만료되면 마크 그림 파일도 공개에서 내린다(파일 소유자를 비공개로, {@link #unpublishExpired()}). 마크에는 유효기간이 그려져 있어 만료된 그림은 다시 쓸 일이 없다. 관리자 화면은
 * 서명된 주소로 계속 본다. 그림을 바꾸거나 정보를 지우면 연결이 끊긴 이전 그림 파일도 지워진다.
 * <li>만료 {@value #ALERT_DAYS_BEFORE}일 전부터 점검 알림과 운영 알림 메일로 갱신을 알린다(갱신 심사는 만료일 전에 신청해야 한다).
 * <li>적기·고치기·지우기는 감사 로그에 남는다({@link AccessibilityMarkAuditAction}).
 * <li>공개 마크({@link #notice()})는 모든 공개 페이지의 첫 HTML을 만들 때 읽으므로 {@value #CACHE_SECONDS}초 동안 캐시한다. 이 인스턴스에서 바꾸면 커밋 뒤 바로
 * 비운다.
 * </ul>
 */
public class AccessibilityMarks {

    /** 파일 소유자 종류이자 감사 기록의 대상 종류. */
    public static final String TYPE = "accessibility-mark";

    /** 마크 이미지가 연결되는 자리. */
    public static final String IMAGE_ROLE = "mark";

    /** 마크 그림의 파일 소유자. 정보는 하나뿐이라 id는 늘 1이다. */
    public static final Owner OWNER = Owner.of(TYPE, 1);

    /** 인증의 유효기간 (시행령 제21조: 인증을 받은 날부터 1년). */
    public static final Period VALIDITY = Period.ofYears(1);

    /** 만료 며칠 전부터 갱신을 알릴지. 갱신 심사는 만료일 전에 신청하고 만료일 전후 1개월 안에 끝나야 해(심사지침 7쪽) 넉넉히 둔다. */
    public static final int ALERT_DAYS_BEFORE = 60;

    /** 만료가 지난 뒤에도 운영 알림 메일을 보내는 날 수. 그 뒤로는 대시보드의 점검 알림만 남는다. */
    public static final int MAIL_DAYS_AFTER = 30;

    /** 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(7);

    /** 운영 알림의 종류. 메일 종류는 {@code ops.accessibility-mark-expiring}이다. */
    public static final String ALERT_KIND = "accessibility-mark-expiring";

    /** 인증기관 이름의 최대 길이(글자 수). */
    public static final int MAX_CERTIFIER_LENGTH = 100;

    /** 인증 범위의 최대 길이(글자 수). */
    public static final int MAX_SCOPE_LENGTH = 300;

    static final int CACHE_SECONDS = 10;

    private static final Duration CACHE_TTL = Duration.ofSeconds(CACHE_SECONDS);

    private static final Duration SLACK = Duration.ofHours(1);

    private static final String MAIL = "kasl.mail.ops.accessibility-mark-expiring.";

    private static final String ERROR = "kasl.accessibility.mark.error.";

    private final AccessibilityMarkRepository repository;

    private final StoredFiles files;

    private final LinkedImages images;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Clock clock;

    private final ShortCache<Optional<AccessibilityMarkNotice>> cache = new ShortCache<>(CACHE_TTL);

    /**
     * @param repository
     *            저장소
     * @param files
     *            파일 연결과 공개 이미지
     * @param images
     *            이미지 자리와 설명
     * @param auditLog
     *            감사 로그
     * @param messages
     *            대체 텍스트와 메일의 문구
     * @param opsAlerts
     *            운영 알림 메일. 없으면 보내지 않는다
     * @param clock
     *            현재 시각의 출처
     */
    public AccessibilityMarks(AccessibilityMarkRepository repository, StoredFiles files, LinkedImages images,
            AuditLog auditLog, MessageSource messages, @Nullable RepeatedOpsAlerts opsAlerts, Clock clock) {
        this.repository = repository;
        this.files = files;
        this.images = images;
        this.auditLog = auditLog;
        this.messages = messages;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /** 적은 마크 정보(만료된 것도). 없으면 빈 값. */
    @Transactional(readOnly = true)
    public Optional<AccessibilityMark> current() {
        LocalDate today = KstTime.today(clock);
        return repository.find()
                .map(row -> toMark(row, today));
    }

    /**
     * 지금 공개 화면에 보일 마크. 적은 것이 없거나, 유효기간(인증일부터 만료일까지) 밖이거나, 그림이 없으면 빈 값.
     */
    public Optional<AccessibilityMarkNotice> notice() {
        Instant now = clock.instant();
        LocalDate today = KstTime.toDate(now);
        return cache.get(now, this::load)
                .filter(found -> !today.isBefore(found.certifiedOn()) && !today.isAfter(found.expiresOn()));
    }

    /**
     * 정보를 적는다. 없으면 새로 적고, 있으면 고친다.
     *
     * @param admin
     *            적는 최고관리자(그림 파일을 붙일 수 있는지 본다)
     * @param draft
     *            적을 값
     * @param version
     *            고칠 때 읽었을 때의 버전. 새로 적을 때는 {@code null}
     * @throws InvalidInputException
     *             빈 칸, 긴 글, 여러 줄, 만료일이 인증일 뒤가 아니거나 1년을 넘을 때, 붙일 수 없는 그림일 때(400)
     * @throws ConflictException
     *             버전이 맞지 않거나, 새로 적는데 이미 있거나, 고치는데 없을 때(409)
     */
    @Transactional
    public AccessibilityMark save(AdminPrincipal admin, Draft draft, @Nullable Long version) {
        String certifier = line(draft.certifier(), "certifier", MAX_CERTIFIER_LENGTH);
        String scope = line(draft.scope(), "scope", MAX_SCOPE_LENGTH);
        if (!draft.expiresOn()
                .isAfter(draft.certifiedOn())) {
            throw InvalidInputException.of("expiresOn", ERROR + "order");
        }
        if (draft.expiresOn()
                .isAfter(draft.certifiedOn()
                        .plus(VALIDITY))) {
            throw InvalidInputException.of("expiresOn", ERROR + "too-long");
        }
        AccessibilityMarkRepository.Values values = new AccessibilityMarkRepository.Values(certifier,
                draft.certifiedOn(), draft.expiresOn(), scope);
        Instant now = clock.instant();
        Optional<AccessibilityMarkRepository.Row> before = repository.lock();
        if (before.isEmpty()) {
            if (version != null) {
                throw new ConflictException();
            }
            try {
                repository.insert(values, admin.id(), admin.displayName(), now);
            } catch (DuplicateKeyException e) {
                throw new ConflictException();
            }
        } else if (version == null || repository.update(values, admin.id(), admin.displayName(), now, version) == 0) {
            throw new ConflictException();
        }
        // 공개 여부는 만료 여부로 정한다: 만료되지 않았으면 공개, 만료됐으면 비공개다. 그림을 붙이기 전에 알린다
        files.setOwnerVisibility(OWNER, visibility(values, KstTime.toDate(now)));
        images.save(admin, OWNER, IMAGE_ROLE, "imageFileId", List.of(new ImageDescriptionRequest(draft
                .imageFileId(), AltState.DESCRIBED, altText(values), null)));
        AuditEntry.Builder entry = entry(before.isEmpty()
                ? AccessibilityMarkAuditAction.CREATE
                : AccessibilityMarkAuditAction.UPDATE, values).detail("file_id", draft.imageFileId());
        before.ifPresent(old -> entry.detail("certifier_before", old.values()
                .certifier())
                .detail("certified_on_before", old.values()
                        .certifiedOn()
                        .toString())
                .detail("expires_on_before", old.values()
                        .expiresOn()
                        .toString())
                .detail("scope_before", old.values()
                        .scope()));
        auditLog.record(entry.build());
        cache.invalidateAfterCompletion();
        AccessibilityMarkRepository.Row saved = repository.find()
                .orElseThrow();
        return toMark(saved, KstTime.toDate(now));
    }

    /**
     * 정보와 그림을 지운다. 공개 화면에서 바로 빠진다.
     *
     * @throws NotFoundException
     *             적은 정보가 없을 때(404)
     */
    @Transactional
    public void delete() {
        AccessibilityMarkRepository.Row row = repository.lock()
                .orElseThrow(NotFoundException::new);
        repository.delete();
        files.unlinkAll(OWNER);
        auditLog.record(entry(AccessibilityMarkAuditAction.DELETE, row.values()).build());
        cache.invalidateAfterCompletion();
    }

    /**
     * 만료일이 지났는데 마크 그림이 아직 공개면 비공개로 내리고 감사 로그({@code accessibility.mark.expire})에 남긴다. 공개 화면은 만료일 다음 날(한국 날짜)부터 마크를 그리지
     * 않고, 이 작업이 그 뒤 처음 돌 때 파일도 공개 media 주소에서 내린다(캐시에서도 지운다). 예약 작업이 매시 부른다.
     *
     * @return 이번에 내렸으면 참
     */
    @Transactional
    public boolean unpublishExpired() {
        Optional<AccessibilityMarkRepository.Row> row = repository.lock();
        if (row.isEmpty()) {
            return false;
        }
        AccessibilityMarkRepository.Values values = row.get()
                .values();
        if (visibility(values, KstTime.today(clock)) != OwnerVisibility.PRIVATE || files.links(OWNER)
                .stream()
                .allMatch(link -> link.ownerVisibility() == OwnerVisibility.PRIVATE)) {
            return false;
        }
        files.setOwnerVisibility(OWNER, OwnerVisibility.PRIVATE);
        auditLog.record(AuditEntry.builder(AccessibilityMarkAuditAction.EXPIRE)
                .target(TYPE, null)
                .detail("expires_on", values.expiresOn()
                        .toString())
                .build());
        cache.invalidateAfterCompletion();
        return true;
    }

    /** 캐시를 바로 비운다. 이 서비스를 거치지 않고(테스트의 테이블 비우기 등) 정보가 바뀌었을 때 쓴다. */
    public void invalidate() {
        cache.invalidate();
    }

    /**
     * 점검 알림: 만료가 {@value #ALERT_DAYS_BEFORE}일 안으로 다가왔거나(사유 {@code expiring}) 지났으면({@code expired}) 하나. 글의 값은 만료일과 남은
     * 날이다.
     */
    @Transactional(readOnly = true)
    public List<ReviewAlert> reviewAlerts() {
        LocalDate today = KstTime.today(clock);
        Optional<AccessibilityMarkRepository.Row> row = repository.find();
        if (row.isEmpty()) {
            return List.of();
        }
        LocalDate expiresOn = row.get()
                .values()
                .expiresOn();
        AccessibilityMarkStatus status = status(row.get()
                .values(), today);
        if (status == AccessibilityMarkStatus.EXPIRING) {
            return List.of(new ReviewAlert(CoreReviewAlertType.ACCESSIBILITY_MARK_EXPIRING, "expiring", null,
                    expiresOn, List.of(expiresOn, ChronoUnit.DAYS.between(today, expiresOn))));
        }
        if (status == AccessibilityMarkStatus.EXPIRED) {
            return List.of(new ReviewAlert(CoreReviewAlertType.ACCESSIBILITY_MARK_EXPIRING, "expired", null,
                    expiresOn, List.of(expiresOn)));
        }
        return List.of();
    }

    /**
     * 만료가 다가왔거나 지난 지 {@value #MAIL_DAYS_AFTER}일이 안 됐으면 운영 알림 메일로 갱신을 알린다. 처음 한 번, 그 뒤로는 {@link #MAIL_INTERVAL}마다 한
     * 번이다(감사 기록 {@code accessibility.mark.expiry-alert}의 발송 시각으로 판단한다). 매일 작업이 부른다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        LocalDate today = KstTime.today(clock);
        Optional<AccessibilityMarkRepository.Row> row = repository.find();
        if (row.isEmpty()) {
            return false;
        }
        AccessibilityMarkRepository.Values values = row.get()
                .values();
        AccessibilityMarkStatus status = status(values, today);
        boolean expired = status == AccessibilityMarkStatus.EXPIRED;
        if (status != AccessibilityMarkStatus.EXPIRING && !(expired && !today.isAfter(values.expiresOn()
                .plusDays(MAIL_DAYS_AFTER)))) {
            return false;
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("expires_on", values.expiresOn()
                .toString());
        return alerts.sendIfDue(AccessibilityMarkAuditAction.EXPIRY_ALERT, "accessibility-mark-alert", ALERT_KIND,
                MAIL_INTERVAL, SLACK, MailTemplate.builder(MAIL + "subject")
                        .paragraph(MAIL + (expired ? "body-expired" : "body"))
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(MAIL + "certifier", values.certifier())
                        .fact(MAIL + "expires-on", KstTime.formatDate(values.expiresOn(), Locale.KOREAN))
                        .paragraph(MAIL + "renewal")
                        .paragraph(MAIL + "action")
                        .build(),
                details);
    }

    // ---- 내부 ----

    private Optional<AccessibilityMarkNotice> load() {
        return repository.find()
                .flatMap(row -> {
                    List<PublicImage> linked = files.publicImages(OWNER, IMAGE_ROLE);
                    if (linked.isEmpty()) {
                        return Optional.empty();
                    }
                    AccessibilityMarkRepository.Values values = row.values();
                    return Optional.of(new AccessibilityMarkNotice(values.certifier(), values.certifiedOn(), values
                            .expiresOn(), values.scope(), linked.get(0)));
                });
    }

    private AccessibilityMark toMark(AccessibilityMarkRepository.Row row, LocalDate today) {
        AccessibilityMarkRepository.Values values = row.values();
        List<ImageDescriptionView> linked = images.forEdit(OWNER, IMAGE_ROLE);
        return new AccessibilityMark(values.certifier(), values.certifiedOn(), values.expiresOn(), values.scope(),
                linked.isEmpty() ? null : linked.get(0), altText(values), status(values, today), ChronoUnit.DAYS
                        .between(today, values.expiresOn()),
                row.updatedByName(), row.updatedAt(), row.version());
    }

    /** 공개 화면의 대체 텍스트(한국어). 화면은 방문자의 언어로 같은 글을 다시 만든다. */
    private String altText(AccessibilityMarkRepository.Values values) {
        return messages.getMessage("kasl.accessibility.mark.alt", new Object[]{values.certifier(),
                KstTime.formatDate(values.expiresOn(), KaslLocales.ADMIN_LOCALE)}, KaslLocales.ADMIN_LOCALE);
    }

    /** 마크 그림 파일의 공개 범위: 만료됐으면 비공개, 아니면 공개(인증일 전에도 공개다. 화면이 그리지 않을 뿐이다). */
    private static OwnerVisibility visibility(AccessibilityMarkRepository.Values values, LocalDate today) {
        return status(values, today) == AccessibilityMarkStatus.EXPIRED
                ? OwnerVisibility.PRIVATE
                : OwnerVisibility.PUBLIC;
    }

    static AccessibilityMarkStatus status(AccessibilityMarkRepository.Values values, LocalDate today) {
        if (today.isAfter(values.expiresOn())) {
            return AccessibilityMarkStatus.EXPIRED;
        }
        if (today.isBefore(values.certifiedOn())) {
            return AccessibilityMarkStatus.NOT_STARTED;
        }
        if (!today.isBefore(values.expiresOn()
                .minusDays(ALERT_DAYS_BEFORE))) {
            return AccessibilityMarkStatus.EXPIRING;
        }
        return AccessibilityMarkStatus.SHOWN;
    }

    private static String line(String value, String field, int max) {
        String text = value.strip();
        if (text.isEmpty()) {
            throw InvalidInputException.of(field, ERROR + field + "-required");
        }
        if (text.codePointCount(0, text.length()) > max) {
            throw InvalidInputException.of(field, ERROR + "length", max);
        }
        if (!TextInputs.isSingleLine(text)) {
            throw InvalidInputException.of(field, ERROR + "line");
        }
        return text;
    }

    private static AuditEntry.Builder entry(AccessibilityMarkAuditAction action,
            AccessibilityMarkRepository.Values values) {
        return AuditEntry.builder(action)
                .target(TYPE, null)
                .detail("certifier", values.certifier())
                .detail("certified_on", values.certifiedOn()
                        .toString())
                .detail("expires_on", values.expiresOn()
                        .toString())
                .detail("scope", values.scope());
    }

    /**
     * 적을 정보.
     *
     * @param certifier
     *            인증기관(한 줄, {@value #MAX_CERTIFIER_LENGTH}자 이하)
     * @param certifiedOn
     *            인증일(한국 날짜)
     * @param expiresOn
     *            만료일(한국 날짜, 이날까지 보인다)
     * @param scope
     *            인증 범위(한 줄, {@value #MAX_SCOPE_LENGTH}자 이하)
     * @param imageFileId
     *            올린 마크 그림의 파일 id
     */
    public record Draft(String certifier, LocalDate certifiedOn, LocalDate expiresOn, String scope,
            String imageFileId) {
    }
}
