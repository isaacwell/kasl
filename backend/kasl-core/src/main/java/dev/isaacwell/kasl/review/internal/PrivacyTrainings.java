package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.AdminRole;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingOverview;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingPerson;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingRecord;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingSchedule;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.AccountRow;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개인정보취급자 교육 (R-PIPA 제28조 ②, R-SAFE 제4조 ②): 교육 일정, 관리자마다의 마지막 교육일과 기한, 교육 기록, 점검 알림.
 *
 * <p>
 * 교육 대상은 정지되거나 만료되지 않은 계정 가운데 역할에 개인정보를 다루는 메뉴({@link AdminMenu#personalData()})의 권한이 하나라도 있는 관리자와 최고관리자다. 초대만 받고 아직
 * 설정하지 않은 계정도 넣는다: 개인정보를 다루기 전에 교육하려면 그때 알려야 한다. 교육 기록이 없는 사람은 정한 첫 교육 시기를, 있는 사람은 마지막 교육일부터 정한 주기를 기한으로 센다. 상태는 저장하지
 * 않는다.
 *
 * <p>
 * 교육 기록은 보관 기간이 지나면 마지막 한 건까지 모두 파기한다. 그래서 기록이 없다는 것만으로 첫 교육이라고 할 수 없다: 계정을 만든 지 기록의 보관 하한보다 오래되었으면 첫 교육의 기한을 세지 않고 보관
 * 중인 기록이 없다고만 알린다({@link PrivacyTrainingState#NO_RECORD}). 앞서 교육했는지를 따로 저장하지는 않는다.
 *
 * <p>
 * 교육의 내용은 운영 주체가 정하고, 기록은 고치거나 지우지 않는다.
 */
public class PrivacyTrainings {

    /** 다음 정기 교육의 기한을 미리 알리기 시작하는 때: 기한 한 달 전. 이 사이트의 값이고 법정 값이 아니다. */
    static final Period NOTICE_BEFORE = Period.ofMonths(1);

    /** 알림에 이름을 적는 사람의 수. 넘는 사람은 "외 N명"으로 센다. */
    private static final int MAX_NAMES = 5;

    private final ReviewRecordRepository repository;

    private final AdminRoles roles;

    private final Set<String> personalDataMenus;

    private final Settings settings;

    private final AuditLog auditLog;

    private final Supplier<PrivacyTrainingDuty.Operation> operation;

    private final MessageSource messages;

    private final Clock clock;

    /**
     * @param repository
     *            점검 기록 저장소(교육 기록과 계정)
     * @param roles
     *            역할의 권한
     * @param menus
     *            관리자 메뉴(개인정보를 다루는 메뉴인지)
     * @param settings
     *            설정 저장소(교육 일정)
     * @param auditLog
     *            감사 로그
     * @param operation
     *            누가 사이트를 운영하는지에 대한 답
     * @param messages
     *            문구 사전
     * @param clock
     *            현재 시각의 출처
     */
    public PrivacyTrainings(ReviewRecordRepository repository, AdminRoles roles, AdminMenus menus, Settings settings,
            AuditLog auditLog, Supplier<PrivacyTrainingDuty.Operation> operation, MessageSource messages,
            Clock clock) {
        this.repository = repository;
        this.roles = roles;
        this.personalDataMenus = menus.all()
                .stream()
                .filter(AdminMenu::personalData)
                .map(AdminMenu::key)
                .collect(Collectors.toUnmodifiableSet());
        this.settings = settings;
        this.auditLog = auditLog;
        this.operation = operation;
        this.messages = messages;
        this.clock = clock;
    }

    /** 지금의 교육 일정. */
    public PrivacyTrainingSchedule schedule() {
        return new PrivacyTrainingSchedule(settings.get(PrivacyTrainingSettingKeys.INTERVAL),
                settings.get(PrivacyTrainingSettingKeys.FIRST_TRAINING),
                settings.get(PrivacyTrainingSettingKeys.METHODS));
    }

    /**
     * 교육 일정을 바꾼다. 바뀐 값만 저장하고, 변경 전후 값이 감사 로그({@code setting.change})에 남는다.
     */
    @Transactional
    public PrivacyTrainingSchedule changeSchedule(PrivacyTrainingScheduleRequest request) {
        PrivacyTrainingSchedule now = schedule();
        if (now.interval() != request.interval()) {
            settings.set(PrivacyTrainingSettingKeys.INTERVAL, request.interval(), SettingChange.withoutReason());
        }
        if (now.firstTraining() != request.firstTraining()) {
            settings.set(PrivacyTrainingSettingKeys.FIRST_TRAINING, request.firstTraining(),
                    SettingChange.withoutReason());
        }
        // 고른 차례와 관계없이 정한 차례로 저장한다: 같은 방법을 다시 골라도 바뀐 것으로 보지 않는다
        List<PrivacyTrainingMethod> methods = request.methods()
                .stream()
                .sorted()
                .toList();
        if (!now.methods()
                .equals(methods)) {
            settings.set(PrivacyTrainingSettingKeys.METHODS, methods, SettingChange.withoutReason());
        }
        return schedule();
    }

    /** 화면의 첫 자료: 교육 일정, 법정 의무인지, 관리자마다의 교육 현황. */
    @Transactional(readOnly = true)
    public PrivacyTrainingOverview overview() {
        PrivacyTrainingSchedule schedule = schedule();
        return new PrivacyTrainingOverview(schedule, duty(), people(schedule));
    }

    /** 이 사이트에서 교육이 법정 의무인지. */
    public PrivacyTrainingDuty duty() {
        return PrivacyTrainingDuty.of(repository.usableAccountCount(), operation.get());
    }

    /** 보관 중인 교육 기록이 하나라도 있는지. 사이트 공개 준비가 교육을 했는지 본다. */
    public boolean recorded() {
        return repository.lastPrivacyTrainedOn()
                .isPresent();
    }

    /**
     * 보관 중인 교육 기록이 없지만, 관리자 계정을 처음 만든 지 오래되어 교육한 기록이 파기되었을 수 있는지. 사이트 공개 준비가 끝낸 교육을 다시 할 일로 되돌리지 않게 본다.
     */
    public boolean recordsMayBePurged() {
        LocalDate today = KstTime.today(clock);
        return !recorded() && repository.accounts()
                .stream()
                .anyMatch(account -> recordMayBePurged(account, today));
    }

    /** 그 계정을 만든 뒤에 한 교육의 기록이 보관 기간이 지나 파기되었을 수 있는지: 기록은 보관 하한이 지나야 파기된다. */
    private static boolean recordMayBePurged(AccountRow account, LocalDate today) {
        return !KstTime.toDate(account.createdAt())
                .plus(ReviewRecordKind.PRIVACY_TRAINING.floor())
                .isAfter(today);
    }

    /** 개인정보를 다루는 관리자 가운데 교육 기록이 없거나 정기 교육의 기한이 지난 사람의 수. 이행 점검이 교육을 확인하는 문장 옆에 알린다. */
    @Transactional(readOnly = true)
    public int untrainedCount() {
        return (int) people(schedule()).stream()
                .map(PrivacyTrainingPerson::state)
                .filter(state -> state != null && state.untrained())
                .count();
    }

    private List<PrivacyTrainingPerson> people(PrivacyTrainingSchedule schedule) {
        LocalDate today = KstTime.today(clock);
        Set<Long> handlingRoles = handlingRoles();
        Map<Long, LocalDate> lastTrained = repository.lastTrainedOnByAccount();
        return repository.accounts()
                .stream()
                .filter(account -> usable(account, today))
                .map(account -> person(account, handlingRoles.contains(account.roleId()),
                        lastTrained.get(account.id()), schedule, today))
                .sorted(Comparator.comparing(PrivacyTrainingPerson::state,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PrivacyTrainingPerson::dueOn, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(PrivacyTrainingPerson::displayName)
                        .thenComparingLong(PrivacyTrainingPerson::accountId))
                .toList();
    }

    private static boolean usable(AccountRow account, LocalDate today) {
        LocalDate expiresOn = account.expiresOn();
        return account.status() != AdminAccountStatus.DISABLED && (expiresOn == null || !expiresOn.isBefore(today));
    }

    /** 개인정보를 다루는 역할: 최고관리자와, 개인정보를 다루는 메뉴의 권한(동작을 가리지 않는다)이 있는 역할. */
    private Set<Long> handlingRoles() {
        return roles.list()
                .stream()
                .filter(role -> role.system() || role.permissions()
                        .stream()
                        .anyMatch(permission -> personalDataMenus.contains(permission.menu())))
                .map(AdminRole::id)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static PrivacyTrainingPerson person(AccountRow account, boolean handles, @Nullable LocalDate lastTrainedOn,
            PrivacyTrainingSchedule schedule, LocalDate today) {
        LocalDate dueOn = null;
        PrivacyTrainingState state = null;
        if (handles && lastTrainedOn == null && recordMayBePurged(account, today)) {
            state = PrivacyTrainingState.NO_RECORD;
        } else if (handles && lastTrainedOn == null) {
            dueOn = schedule.firstTraining()
                    .dueOn(KstTime.toDate(account.createdAt()));
            if (dueOn == null) {
                state = PrivacyTrainingState.FIRST_NEEDED;
            } else {
                state = dueOn.isBefore(today) ? PrivacyTrainingState.FIRST_OVERDUE : PrivacyTrainingState.FIRST_SOON;
            }
        } else if (handles && lastTrainedOn != null) {
            dueOn = lastTrainedOn.plus(schedule.interval()
                    .period());
            if (dueOn.isBefore(today)) {
                state = PrivacyTrainingState.OVERDUE;
            } else {
                state = today.isBefore(dueOn.minus(NOTICE_BEFORE))
                        ? PrivacyTrainingState.DONE
                        : PrivacyTrainingState.SOON;
            }
        }
        return new PrivacyTrainingPerson(account.id(), account.displayName(), account.username(), account.roleName(),
                handles, lastTrainedOn, dueOn, state);
    }

    /**
     * 교육 한 번을 적는다. 교육한 날짜, 교육받은 관리자와 계정이 없는 대상, 내용 요약, 적은 관리자를 남긴다.
     *
     * @throws InvalidInputException
     *             교육받은 사람이 아무도 없거나, 없는 계정이 있거나, 내용 요약이 없거나, 날짜가 오늘보다 뒤이거나 받는 범위(10년,
     *             {@link ReviewSettings#DATE_INPUT_MAX_AGE})보다 앞일 때
     */
    @Transactional
    public PrivacyTrainingRecord save(AdminPrincipal admin, PrivacyTrainingRequest request) {
        LocalDate today = KstTime.today(clock);
        LocalDate trainedOn = request.trainedOn() == null ? today : request.trainedOn();
        if (trainedOn.isAfter(today)) {
            throw InvalidInputException.of("trainedOn", "kasl.review.error.date-future");
        }
        if (trainedOn.isBefore(today.minus(ReviewSettings.DATE_INPUT_MAX_AGE))) {
            throw InvalidInputException.of("trainedOn", "kasl.review.error.period-too-old");
        }
        List<AccountRow> attendees = attendees(request.accountIds());
        String otherAudience = request.otherAudience() == null || request.otherAudience()
                .isBlank()
                        ? null
                        : request.otherAudience()
                                .strip();
        if (attendees.isEmpty() && otherAudience == null) {
            throw InvalidInputException.of("accountIds", "kasl.review.error.training-audience-required");
        }
        String summary = request.summary()
                .strip();
        if (summary.isEmpty()) {
            throw InvalidInputException.of("summary", "kasl.review.error.required");
        }
        long id = repository.insertPrivacyTraining(Reviewer.of(admin), trainedOn, attendees, otherAudience, summary);
        auditLog.record(AuditEntry.builder(ReviewAuditAction.TRAINING_SAVE)
                .target("privacy-training", id)
                .detail("trained_on", trainedOn.toString())
                .detail("trained_admins", attendees.size())
                .build());
        return repository.findPrivacyTraining(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 교육 기록이 없습니다: " + id));
    }

    private List<AccountRow> attendees(@Nullable List<Long> accountIds) {
        if (accountIds == null || accountIds.isEmpty()) {
            return List.of();
        }
        Map<Long, AccountRow> accounts = repository.accounts()
                .stream()
                .collect(Collectors.toMap(AccountRow::id, Function.identity()));
        List<AccountRow> attendees = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(accountIds)) {
            AccountRow account = accounts.get(id);
            if (account == null) {
                throw InvalidInputException.of("accountIds", "kasl.review.error.training-account-unknown");
            }
            attendees.add(account);
        }
        return attendees;
    }

    /**
     * 교육 기록(교육한 날짜가 최근인 것부터).
     */
    @Transactional(readOnly = true)
    public PageResponse<PrivacyTrainingRecord> list(PageRequestParams page) {
        return PageResponse.of(repository.listPrivacyTrainings(page.offset(), page.size()), page,
                repository.countPrivacyTrainings());
    }

    /**
     * 점검 알림: 교육 상태마다 하나. 사람 수, 이름({@value #MAX_NAMES}명까지)과 가장 이른 기한을 담는다. 대표자 혼자 운영해 법정 의무가 아닌 사이트에는 교육을 권하는 글로 알린다.
     */
    @Transactional(readOnly = true)
    public List<ReviewAlert> alerts() {
        List<PrivacyTrainingPerson> people = people(schedule());
        boolean recommended = duty() == PrivacyTrainingDuty.RECOMMENDED;
        List<ReviewAlert> alerts = new ArrayList<>();
        for (PrivacyTrainingState state : PrivacyTrainingState.values()) {
            String reason = recommended ? state.recommendedReason() : state.alertReason();
            List<PrivacyTrainingPerson> found = people.stream()
                    .filter(person -> person.state() == state)
                    .toList();
            if (reason == null || found.isEmpty()) {
                continue;
            }
            LocalDate earliest = found.stream()
                    .map(PrivacyTrainingPerson::dueOn)
                    .filter(Objects::nonNull)
                    .min(Comparator.naturalOrder())
                    .orElse(null);
            alerts.add(new ReviewAlert(CoreReviewAlertType.PRIVACY_TRAINING_DUE, reason, found.size(), earliest,
                    List.of(found.size(), names(found))));
        }
        return List.copyOf(alerts);
    }

    private String names(List<PrivacyTrainingPerson> people) {
        String names = people.stream()
                .limit(MAX_NAMES)
                .map(PrivacyTrainingPerson::displayName)
                .collect(Collectors.joining(", "));
        return people.size() <= MAX_NAMES
                ? names
                : messages.getMessage("kasl.review.alert.privacy-training-due.names-more",
                        new Object[]{names, people.size() - MAX_NAMES}, KaslLocales.ADMIN_LOCALE);
    }
}
