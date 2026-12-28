package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.DormantKind;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewViews.DormantAccount;
import dev.isaacwell.kasl.review.ReviewViews.DormantAccountList;
import dev.isaacwell.kasl.review.ReviewViews.DormantKeepRecord;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.AccountRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 장기 미사용 계정 안내 (R-SAFE 제5조 ② 지원).
 *
 * <p>
 * 마지막 로그인 뒤 안내 기간(기본 90일)이 지난 계정과, 초대·재설정 링크가 만료됐는데 설정을 마치지 않은 계정을 최고관리자에게 보여 준다. 최고관리자는 정지하거나(계정 API) 사유를 적고 유지한다.
 * 유지하면 다시 안내 기간이 지날 때까지 숨긴다. 자동 중지는 설정({@code kasl.admin.dormant-auto-suspend})으로만 켠다.
 *
 * <p>
 * <b>기준 시각</b>: 마지막 로그인. 한 번도 로그인하지 않은 계정은 설정을 마친 때(첫 패스키를 등록한 때)이고, 그것도 없으면 계정을 만든 때다.
 */
public class DormantAccounts {

    /** 링크를 발급한 적 없는 설정 대기 계정을 "설정을 마치지 않음"으로 보기까지의 시간. 초대 링크의 유효 시간과 같다. */
    static final Duration SETUP_GRACE = Duration.ofDays(2);

    private static final Logger log = LoggerFactory.getLogger(DormantAccounts.class);

    private final ReviewRecordRepository repository;

    private final AdminAccounts accounts;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final ReviewSettings settings;

    private final Clock clock;

    /**
     * @param repository
     *            점검 기록 저장소
     * @param accounts
     *            계정 관리(자동 중지)
     * @param auditLog
     *            감사 로그
     * @param messages
     *            문구 사전(자동 중지의 사유)
     * @param settings
     *            점검 설정
     * @param clock
     *            현재 시각의 출처
     */
    public DormantAccounts(ReviewRecordRepository repository, AdminAccounts accounts, AuditLog auditLog,
            MessageSource messages, ReviewSettings settings, Clock clock) {
        this.repository = repository;
        this.accounts = accounts;
        this.auditLog = auditLog;
        this.messages = messages;
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * 안내할 계정(오래 쓰지 않은 것부터). 유지 사유로 숨긴 계정과 정지된 계정은 없다.
     */
    @Transactional(readOnly = true)
    public DormantAccountList list() {
        return new DormantAccountList(settings.dormantDays(), settings.dormantAutoSuspend(), find());
    }

    /**
     * 계정을 유지하기로 하고 사유를 남긴다. 그 계정은 안내 기간이 다시 지날 때까지 안내에 나오지 않는다.
     *
     * @throws NotFoundException
     *             그런 계정이 없을 때
     * @throws ConflictException
     *             지금 안내 대상이 아닌 계정일 때(이미 유지했거나, 그 사이에 로그인했거나, 중지됐다)
     * @throws InvalidInputException
     *             사유가 없을 때
     */
    @Transactional
    public DormantKeepRecord keep(AdminPrincipal admin, long accountId, DormantKeepRequest request) {
        String reason = request.reason()
                .strip();
        if (reason.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.review.error.required");
        }
        AccountRow row = repository.accounts()
                .stream()
                .filter(account -> account.id() == accountId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        Instant now = clock.instant();
        boolean hidden = row.hiddenUntil() != null && row.hiddenUntil()
                .isAfter(now);
        if (hidden || classify(row, now) == null) {
            throw new ConflictException("kasl.review.error.not-dormant");
        }
        Instant nextNoticeAt = KstTime.toDateTime(now)
                .plusDays(settings.dormantDays())
                .toInstant();
        long id = repository.insertDormantKeep(now, row, reason, nextNoticeAt, Reviewer.of(admin));
        auditLog.record(AuditEntry.builder(ReviewAuditAction.DORMANT_KEEP)
                .target("admin", row.id(), row.username())
                .detail("reason", reason)
                .detail("next_notice_at", nextNoticeAt.toString())
                .build());
        return repository.findDormantKeep(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 유지 사유가 없습니다: " + id));
    }

    /**
     * 자동 중지: 설정이 켜져 있으면 안내 기간이 지난 계정(유지 사유로 숨긴 것 제외)을 중지한다. 야간 작업이 부른다.
     *
     * <p>
     * 중지는 계정 관리의 중지와 같다(세션 종료, 감사 기록 {@code auth.account.suspend}에 사유 "장기 미사용 자동 정지", 다시 적용 기록). 마지막 최고관리자는 건너뛴다. 설정을
     * 마치지 않은 계정은 안내만 하고 중지하지 않는다.
     *
     * @return 중지한 계정 수. 설정이 꺼져 있으면 0
     */
    public int autoSuspend() {
        if (!settings.dormantAutoSuspend()) {
            return 0;
        }
        String reason = messages.getMessage("kasl.review.dormant.auto-suspend-reason", null, "장기 미사용 자동 정지",
                KaslLocales.ADMIN_LOCALE);
        int suspended = 0;
        for (DormantAccount account : find()) {
            if (account.kind() != DormantKind.DORMANT) {
                continue;
            }
            try {
                accounts.suspend(account.id(), reason == null ? "장기 미사용 자동 정지" : reason);
                suspended++;
            } catch (ConflictException e) {
                // 마지막 최고관리자는 중지하지 않는다. 안내에는 계속 나온다.
                log.warn("장기 미사용 자동 중지를 건너뜁니다(마지막 최고관리자라 중지할 수 없습니다): admin={}", account.id());
            }
        }
        return suspended;
    }

    /**
     * 점검 알림. 중지되지 않은 계정이 하나뿐이면 알리지 않는다.
     */
    public List<ReviewAlert> alerts() {
        if (repository.usableAccountCount() <= 1) {
            return List.of();
        }
        int count = find().size();
        if (count == 0) {
            return List.of();
        }
        return List.of(ReviewAlert.counted(CoreReviewAlertType.DORMANT_ACCOUNTS, "found", count));
    }

    private List<DormantAccount> find() {
        Instant now = clock.instant();
        List<DormantAccount> found = new ArrayList<>();
        for (AccountRow row : repository.accounts()) {
            if (row.hiddenUntil() != null && row.hiddenUntil()
                    .isAfter(now)) {
                continue;
            }
            Found match = classify(row, now);
            if (match != null) {
                found.add(new DormantAccount(row.id(), row.username(), row.displayName(), row.roleName(),
                        row.superAdmin(), row.status(), match.kind(), row.lastLoginAt(), match.since(),
                        row.version()));
            }
        }
        found.sort(Comparator.comparing(DormantAccount::since)
                .thenComparing(DormantAccount::username));
        return List.copyOf(found);
    }

    /** 안내 대상이면 이유와 기준 시각, 아니면 {@code null}. 유지 사유로 숨긴 것은 따지지 않는다. */
    private @Nullable Found classify(AccountRow row, Instant now) {
        if (row.status() == AdminAccountStatus.ACTIVE) {
            Instant since = row.lastLoginAt();
            if (since == null) {
                since = row.firstPasskeyAt() == null ? row.createdAt() : row.firstPasskeyAt();
            }
            Instant dormantFrom = KstTime.toDateTime(since)
                    .plusDays(settings.dormantDays())
                    .toInstant();
            return dormantFrom.isBefore(now) ? new Found(DormantKind.DORMANT, since) : null;
        }
        if (row.status() == AdminAccountStatus.PENDING) {
            Instant expiredAt = row.linkExpiresAt() == null
                    ? row.createdAt()
                            .plus(SETUP_GRACE)
                    : row.linkExpiresAt();
            return expiredAt.isBefore(now) ? new Found(DormantKind.SETUP_EXPIRED, expiredAt) : null;
        }
        return null;
    }

    private record Found(DormantKind kind, Instant since) {
    }
}
