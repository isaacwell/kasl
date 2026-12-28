package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.AccountReviewDueReason;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewCurrent;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewItem;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewSchedule;
import dev.isaacwell.kasl.review.ReviewViews.ReviewAccount;
import dev.isaacwell.kasl.review.internal.AccountReviewRequest.AccountDecisionRequest;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.AccountRow;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정기 권한 점검 (R-SAFE 제5조 ①·②).
 *
 * <p>
 * 최고관리자가 중지되지 않은 모든 계정을 보고 계정마다 유지·권한 변경·중지를 정한다. 변경과 중지는 {@link AdminAccounts}의 메소드를 <b>같은 트랜잭션</b>에서 불러 적용하므로 세션 종료,
 * 감사 기록, 다시 적용 기록과 보호 규칙(자기 자신, 마지막 최고관리자)이 계정 관리 화면에서 할 때와 같다. 하나라도 거부되면 점검 전체가 저장되지 않는다. 결과는
 * {@code kasl_audit.account_review}와 계정별 {@code account_review_item}에 남는다.
 *
 * <p>
 * 점검이 필요한 때: 지정한 날짜(한국 시간)가 됐는데 그 날짜부터의 점검이 없거나, 마지막 점검 뒤 최대 간격이 지났을 때. 한 번도 점검하지 않았으면 첫 계정을 만든 날을 마지막 점검으로 본다.
 */
public class AccountReviews {

    private final ReviewRecordRepository repository;

    private final AdminAccounts accounts;

    private final Settings settingStore;

    private final AuditLog auditLog;

    private final ReviewSettings settings;

    private final Clock clock;

    /**
     * @param repository
     *            점검 기록 저장소
     * @param accounts
     *            계정 관리(역할 변경, 중지)
     * @param settingStore
     *            설정 저장소(점검 날짜)
     * @param auditLog
     *            감사 로그
     * @param settings
     *            점검 설정
     * @param clock
     *            현재 시각의 출처
     */
    public AccountReviews(ReviewRecordRepository repository, AdminAccounts accounts, Settings settingStore,
            AuditLog auditLog, ReviewSettings settings, Clock clock) {
        this.repository = repository;
        this.accounts = accounts;
        this.settingStore = settingStore;
        this.auditLog = auditLog;
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * 점검이 필요한 이유와 필요해진 날짜.
     *
     * @param reason
     *            지정한 날짜가 됐는지, 마지막 점검 뒤 최대 간격이 지났는지
     * @param since
     *            점검이 필요해진 날짜(한국 시간)
     */
    public record Due(AccountReviewDueReason reason, LocalDate since) {
    }

    /**
     * 점검 화면의 자료: 중지되지 않은 모든 계정의 역할, 마지막 로그인, 생성일, 사용 기간. 역할별 메뉴×동작 표는 역할 API({@code /api/admin/roles})가 준다.
     */
    @Transactional(readOnly = true)
    public AccountReviewCurrent current() {
        Optional<Due> due = due();
        List<ReviewAccount> items = repository.accounts()
                .stream()
                .filter(row -> row.status() != AdminAccountStatus.DISABLED)
                .map(row -> new ReviewAccount(row.id(), row.username(), row.displayName(), row.roleId(),
                        row.roleName(), row.superAdmin(), row.status(), row.lastLoginAt(), row.createdAt(),
                        row.expiresOn(), row.passkeyCount()))
                .toList();
        return new AccountReviewCurrent(repository.lastAccountReviewAt()
                .orElse(null), due.isPresent(),
                due.map(Due::reason)
                        .orElse(null),
                due.map(Due::since)
                        .orElse(null),
                items);
    }

    /**
     * 점검을 저장하고 결정을 적용한다.
     *
     * @throws InvalidInputException
     *             결정이 빠진 계정이 있거나, 없는 계정·중지된 계정·같은 계정이 두 번 들어 있거나, 역할 변경에 역할이 없거나 지금 역할과 같을 때
     * @throws dev.isaacwell.kasl.core.ForbiddenException
     *             자기 자신을 중지하거나 자기 역할을 바꾸려 할 때
     * @throws dev.isaacwell.kasl.core.ConflictException
     *             마지막 최고관리자를 중지하거나 다른 역할로 바꾸려 할 때
     */
    @Transactional
    public AccountReviewRecord save(AdminPrincipal admin, AccountReviewRequest request) {
        Map<Long, AccountRow> reviewable = new LinkedHashMap<>();
        for (AccountRow row : repository.accounts()) {
            if (row.status() != AdminAccountStatus.DISABLED) {
                reviewable.put(row.id(), row);
            }
        }
        Map<Long, AccountDecisionRequest> decisions = new LinkedHashMap<>();
        for (AccountDecisionRequest decision : request.decisions()) {
            if (!reviewable.containsKey(decision.accountId())) {
                throw InvalidInputException.of("decisions", "kasl.review.error.unknown-account");
            }
            if (decisions.put(decision.accountId(), decision) != null) {
                throw InvalidInputException.of("decisions", "kasl.review.error.duplicate-account");
            }
        }
        if (decisions.size() != reviewable.size()) {
            throw InvalidInputException.of("decisions", "kasl.review.error.decisions-incomplete",
                    reviewable.size() - decisions.size());
        }
        List<AccountReviewItem> items = new ArrayList<>();
        int kept = 0;
        int changed = 0;
        int suspended = 0;
        for (AccountRow row : reviewable.values()) {
            AccountDecisionRequest decision = decisions.get(row.id());
            if (decision == null) {
                throw new IllegalStateException("결정이 없는 계정: " + row.id());
            }
            String reason = decision.reason()
                    .strip();
            String newRoleName = null;
            switch (decision.decision()) {
                case KEEP -> kept++;
                case CHANGE_ROLE -> {
                    newRoleName = changeRole(row, decision.roleId(), reason);
                    changed++;
                }
                case SUSPEND -> {
                    accounts.suspend(row.id(), reason);
                    suspended++;
                }
            }
            items.add(new AccountReviewItem(row.id(), row.username(), row.displayName(), row.roleName(),
                    decision.decision(), newRoleName, reason));
        }
        Instant now = clock.instant();
        String opinion = request.opinion() == null || request.opinion()
                .isBlank()
                        ? null
                        : request.opinion()
                                .strip();
        long id = repository.insertAccountReview(now, Reviewer.of(admin), opinion, kept, changed, suspended);
        for (AccountReviewItem item : items) {
            repository.insertAccountReviewItem(id, item);
        }
        auditLog.record(AuditEntry.builder(ReviewAuditAction.ACCOUNT_SAVE)
                .target("account-review", id)
                .detail("accounts", items.size())
                .detail("kept", kept)
                .detail("role_changed", changed)
                .detail("suspended", suspended)
                .build());
        return repository.findAccountReview(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 점검 기록이 없습니다: " + id));
    }

    /**
     * 점검 기록(최근 것부터, 계정별 결정 포함).
     */
    @Transactional(readOnly = true)
    public PageResponse<AccountReviewRecord> list(PageRequestParams page) {
        return PageResponse.of(repository.listAccountReviews(page.offset(), page.size()), page,
                repository.countAccountReviews());
    }

    /**
     * 지금 점검이 필요한지.
     */
    @Transactional(readOnly = true)
    public Optional<Due> due() {
        LocalDate today = KstTime.today(clock);
        Optional<LocalDate> baseline = repository.lastAccountReviewAt()
                .or(repository::firstAccountCreatedAt)
                .map(KstTime::toDate);
        if (baseline.isEmpty()) {
            return Optional.empty();
        }
        LocalDate last = baseline.get();
        LocalDate latest = latestOccurrence(dates(), today);
        if (latest != null && last.isBefore(latest)) {
            return Optional.of(new Due(AccountReviewDueReason.DATE_PASSED, latest));
        }
        LocalDate limit = last.plus(settings.accountReviewMaxInterval());
        if (limit.isBefore(today)) {
            return Optional.of(new Due(AccountReviewDueReason.MAX_INTERVAL, limit));
        }
        return Optional.empty();
    }

    /**
     * 점검 알림. 중지되지 않은 계정이 하나뿐이면 알리지 않는다.
     */
    public List<ReviewAlert> alerts() {
        if (repository.usableAccountCount() <= 1) {
            return List.of();
        }
        return due().map(due -> List.of(ReviewAlert.dated(CoreReviewAlertType.ACCOUNT_REVIEW_DUE, due.reason()
                .code(), due.since())))
                .orElse(List.of());
    }

    /**
     * 지금 쓰는 점검 날짜(순서대로). 최고관리자가 저장한 값이 있으면 그 값, 없거나 비었으면 yaml의 기본값이다. 기본값은 키의 기본값 공급자가 읽은 값이라 사이트 설정 화면이 보이는 값과 같다.
     */
    public List<MonthDay> dates() {
        List<String> stored = settingStore.get(ReviewSettingKeys.ACCOUNT_REVIEW_DATES);
        if (stored.isEmpty()) {
            return ReviewSettings.parseDates(settingStore.defaultValue(ReviewSettingKeys.ACCOUNT_REVIEW_DATES));
        }
        return ReviewSettings.parseDates(stored);
    }

    /**
     * 점검 날짜 설정.
     */
    public AccountReviewSchedule schedule() {
        SettingValue<List<String>> stored = settingStore.find(ReviewSettingKeys.ACCOUNT_REVIEW_DATES, null);
        boolean customized = stored.stored() && !stored.value()
                .isEmpty();
        return new AccountReviewSchedule(format(dates()), customized, format(settings.accountReviewDates()),
                settings.accountReviewMaxInterval()
                        .toString(),
                stored.version());
    }

    /**
     * 점검 날짜를 바꾼다. 변경 전후 값이 감사 로그({@code setting.change})에 남는다. 빈 목록이면 yaml의 기본값으로 돌아간다.
     *
     * @throws InvalidInputException
     *             날짜의 모양이 틀렸거나, 달력에 없는 날짜거나, 2월 29일이거나, 너무 많을 때
     */
    public AccountReviewSchedule changeSchedule(AccountReviewScheduleRequest request) {
        if (request.dates()
                .size() > ReviewSettingKeys.MAX_ACCOUNT_REVIEW_DATES) {
            throw InvalidInputException.of("dates", "kasl.review.error.too-many-dates",
                    ReviewSettingKeys.MAX_ACCOUNT_REVIEW_DATES);
        }
        List<MonthDay> parsed;
        try {
            parsed = ReviewSettings.parseDates(request.dates());
        } catch (IllegalArgumentException e) {
            throw InvalidInputException.of("dates", "kasl.review.error.invalid-date");
        }
        SettingChange change = new SettingChange(blankToNull(request.reason()), request.version());
        settingStore.set(ReviewSettingKeys.ACCOUNT_REVIEW_DATES, format(parsed), change);
        return schedule();
    }

    private String changeRole(AccountRow row, @Nullable Long roleId, String reason) {
        if (roleId == null) {
            throw InvalidInputException.of("decisions", "kasl.review.error.role-required", row.displayName());
        }
        if (roleId == row.roleId()) {
            throw InvalidInputException.of("decisions", "kasl.review.error.same-role", row.displayName());
        }
        AdminAccount after = accounts.changeRole(row.id(), roleId, reason);
        return after.roleName();
    }

    /** 오늘이거나 그 전인 가장 가까운 지정 날짜. 날짜가 없으면 {@code null}. */
    private static @Nullable LocalDate latestOccurrence(List<MonthDay> dates, LocalDate today) {
        LocalDate latest = null;
        for (MonthDay date : dates) {
            LocalDate occurrence = date.atYear(today.getYear());
            if (occurrence.isAfter(today)) {
                occurrence = date.atYear(today.getYear() - 1);
            }
            if (latest == null || occurrence.isAfter(latest)) {
                latest = occurrence;
            }
        }
        return latest;
    }

    private static List<String> format(List<MonthDay> dates) {
        return dates.stream()
                .map(ReviewSettings::formatDate)
                .toList();
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
