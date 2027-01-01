package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.publishing.BlockedSchedule;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertType;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.review.ReviewViews.BlockedScheduleView;
import dev.isaacwell.kasl.review.ReviewViews.ImageSlotChange;
import dev.isaacwell.kasl.review.ReviewViews.OperatorTaskView;
import dev.isaacwell.kasl.review.ReviewViews.ReviewAlertView;
import dev.isaacwell.kasl.review.ReviewViews.WeeklyCountView;
import dev.isaacwell.kasl.review.ReviewViews.WeeklyCountsView;
import dev.isaacwell.kasl.review.WeeklyCount;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 대시보드의 조회: 점검 알림, 메뉴 담당자의 알림, 예약 공개 실패, 이미지 슬롯 변경, 운영자 정기 작업.
 *
 * <p>
 * 대시보드를 열 때마다 부르므로 모두 <b>재인증 없이</b> 부른다. "역할에 배정되지 않은 메뉴"의 목록은 인증 영역의 {@code /api/admin/dashboard/unassigned-menus}가
 * 주고, 점검 알림에는 그 건수만 실린다.
 */
@RestController
public class ReviewDashboardController {

    /** 점검 알림을 받는 주소. */
    public static final String REVIEW_ALERTS_PATH = "/api/admin/dashboard/review-alerts";

    /** 메뉴 담당자가 볼 알림(점검 알림 가운데 그 메뉴의 일)을 받는 주소. */
    public static final String MENU_ALERTS_PATH = "/api/admin/dashboard/menu-alerts";

    /** 예약 공개 실패를 받는 주소. */
    public static final String BLOCKED_SCHEDULES_PATH = "/api/admin/dashboard/blocked-schedules";

    /** 이미지 슬롯 변경을 받는 주소. */
    public static final String IMAGE_SLOT_CHANGES_PATH = "/api/admin/dashboard/image-slot-changes";

    /** "이번 주" 숫자를 받는 주소. */
    public static final String WEEKLY_COUNTS_PATH = "/api/admin/dashboard/weekly-counts";

    /** 운영자 정기 작업(서버 접속기록 점검, 복원 연습)을 받는 주소. */
    public static final String OPERATOR_TASKS_PATH = "/api/admin/dashboard/operator-tasks";

    private final ReviewAlerts alerts;

    private final Publishing publishing;

    private final ContentTypes contentTypes;

    private final ImageSlotChanges imageSlotChanges;

    private final MessageSource messages;

    private final @Nullable OperatorTasks operatorTasks;

    private final List<WeeklyCountProvider> weeklyCounts;

    private final LaunchChecklist launchChecklist;

    private final PolicyFacts facts;

    private final Clock clock;

    /**
     * @param alerts
     *            점검 알림
     * @param publishing
     *            공개 상태 서비스(예약 공개 실패)
     * @param contentTypes
     *            콘텐츠 종류(메뉴와 표시 이름)
     * @param imageSlotChanges
     *            정의가 바뀐 이미지 슬롯
     * @param messages
     *            문구 사전
     * @param operatorTasks
     *            운영자 정기 작업. 운영 알림을 쓰지 않는 구성이면 {@code null}(빈 목록을 준다)
     * @param weeklyCounts
     *            "이번 주" 숫자의 제공자들
     * @param launchChecklist
     *            사이트 공개 준비. 그 목록이 맡은 알림은 최고관리자의 점검 알림에서 뺀다
     * @param facts
     *            사이트 설정의 사실. 알림과 단계마다 묻는 것을 요청에 한 번만 모은다
     * @param clock
     *            현재 시각의 출처
     */
    public ReviewDashboardController(ReviewAlerts alerts, Publishing publishing, ContentTypes contentTypes,
            ImageSlotChanges imageSlotChanges, MessageSource messages, @Nullable OperatorTasks operatorTasks,
            List<WeeklyCountProvider> weeklyCounts, LaunchChecklist launchChecklist, PolicyFacts facts,
            Clock clock) {
        this.weeklyCounts = List.copyOf(weeklyCounts);
        this.launchChecklist = launchChecklist;
        this.facts = facts;
        this.clock = clock;
        this.operatorTasks = operatorTasks;
        this.alerts = alerts;
        this.publishing = publishing;
        this.contentTypes = contentTypes;
        this.imageSlotChanges = imageSlotChanges;
        this.messages = messages;
    }

    /**
     * 지금 필요한 점검. 화면은 이것을 "점검 알림" 창 하나에 모아 보여 주고, [나중에]는 이번 로그인 동안만 화면이 숨긴다(서버에는 상태가 없다). 없으면 빈 목록이다. 사이트 공개 준비가 맡은
     * 종류(미룬 단계의 것 포함)는 뺀다: 같은 일이 두 곳에 나오지 않게 한다. 메뉴 담당자의 알림({@link #MENU_ALERTS_PATH})에서는 빼지 않는다.
     */
    @GetMapping(REVIEW_ALERTS_PATH)
    @SuperAdminOnly
    List<ReviewAlertView> reviewAlerts(@CurrentAdmin AdminPrincipal admin) {
        return facts.reusing(() -> alertsOutsideChecklist(admin));
    }

    private List<ReviewAlertView> alertsOutsideChecklist(AdminPrincipal admin) {
        Set<String> covered = launchChecklist.coveredAlertKinds();
        List<ReviewAlert> found = new ArrayList<>(alerts.current()
                .stream()
                .filter(alert -> !covered.contains(alert.type()
                        .code()))
                .toList());
        found.addAll(alerts.forAdmin(admin));
        return found.stream()
                .map(this::toView)
                .toList();
    }

    /**
     * 점검 알림 가운데 메뉴가 정해진 것({@link ReviewAlert#effectiveMenu()}: 알림 하나에 준 메뉴, 없으면 종류의 메뉴)을 그 메뉴를 볼 수 있는 관리자에게 준다(고칠 수 있는
     * 사람만 끝낼 일은 수정 권한으로 거른다: {@link ReviewAlertType#menuAction()}). 신고의 처리 기한, 폼마다의 처리하지 않은 제출처럼 맡은 담당자가 알아야 하는 일이다.
     * 최고관리자는 같은 알림을 "점검 알림"({@link #REVIEW_ALERTS_PATH})에서 모두 보므로 화면은 최고관리자에게 이것을 부르지 않는다.
     */
    @GetMapping(MENU_ALERTS_PATH)
    @AuthenticatedOnly
    List<ReviewAlertView> menuAlerts(@CurrentAdmin AdminPrincipal admin) {
        List<ReviewAlert> found = new ArrayList<>(facts.reusing(alerts::current)
                .stream()
                .filter(alert -> {
                    String menu = alert.effectiveMenu();
                    return menu != null && admin.has(menu, alert.type()
                            .menuAction());
                })
                .toList());
        // 그 관리자 한 사람의 일(새로 시행된 내부 관리계획 읽기 등)은 메뉴로 거르지 않는다
        found.addAll(alerts.forAdmin(admin));
        return found.stream()
                .map(this::toView)
                .toList();
    }

    /**
     * 예약 시각이 됐지만 공개하지 못한 글(설명이 필요한 이미지가 남았다). 그 글의 메뉴를 볼 수 있는 관리자에게만 보인다: 예약한 담당자가 자기 글이 공개되지 않은 것을 알아야 하기 때문이다. 최고관리자는
     * 모두 본다.
     */
    @GetMapping(BLOCKED_SCHEDULES_PATH)
    @AuthenticatedOnly
    List<BlockedScheduleView> blockedSchedules(@CurrentAdmin AdminPrincipal admin) {
        List<BlockedScheduleView> views = new ArrayList<>();
        for (BlockedSchedule blocked : publishing.blockedSchedules()) {
            Optional<ContentType<?>> type = contentTypes.find(blocked.type());
            if (type.isEmpty() || !admin.has(type.get()
                    .menu(), PermissionAction.VIEW)) {
                continue;
            }
            views.add(new BlockedScheduleView(blocked.type(), text(type.get()
                    .labelKey()),
                    type.get()
                            .menu(),
                    blocked.id(), publishing.titleOf(type.get(), blocked.id()), blocked.failedAt(),
                    blocked.imageCount()));
        }
        return views;
    }

    /**
     * 정의가 바뀌어 사본을 다시 만들어야 하는 이미지 슬롯. 운영자가 서버 명령({@code regenerate-images})을 실행하면 풀린다.
     */
    @GetMapping(IMAGE_SLOT_CHANGES_PATH)
    @SuperAdminOnly
    List<ImageSlotChange> imageSlotChanges() {
        return imageSlotChanges.current();
    }

    /**
     * 운영자 정기 작업의 마지막 실시와 다음 기한. 결과 파일 폴더가 없는 구성(개발)과 자체 구성으로 바꾼 역할의 작업은 빠진다. 밀린 것은 점검 알림에도 나온다.
     */
    @GetMapping(OPERATOR_TASKS_PATH)
    @SuperAdminOnly
    List<OperatorTaskView> operatorTasks() {
        if (operatorTasks == null) {
            return List.of();
        }
        return operatorTasks.current()
                .stream()
                .map(status -> {
                    String problemKey = status.problemLabelKey();
                    return new OperatorTaskView(status.job(), text(status.jobLabelKey()), status.lastDoneAt(),
                            status.result(), status.message(), status.dueBy(), status.problem(), problemKey == null
                                    ? null
                                    : text(problemKey));
                })
                .toList();
    }

    /**
     * 이번 주(한국 시간 월요일 0시부터) 들어온 일의 건수. 그 관리자가 볼 수 있는 메뉴의 것만 온다(제공자가 거른다). 건수뿐이라 개인정보가 없다.
     */
    @GetMapping(WEEKLY_COUNTS_PATH)
    @AuthenticatedOnly
    WeeklyCountsView weeklyCounts(@CurrentAdmin AdminPrincipal admin) {
        LocalDate monday = KstTime.today(clock)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Instant since = KstTime.startOfDay(monday);
        List<WeeklyCountView> items = new ArrayList<>();
        for (WeeklyCountProvider provider : weeklyCounts) {
            for (WeeklyCount count : provider.weeklyCounts(admin, since)) {
                items.add(new WeeklyCountView(count.key(), text(count.labelKey()), count.count(), count.link()));
            }
        }
        return new WeeklyCountsView(since, items);
    }

    private ReviewAlertView toView(ReviewAlert alert) {
        String key = alert.type()
                .messageKey();
        // 날짜 값은 화면과 같은 날짜 표기로 바꿔 넣는다(같은 카드의 "기한:"과 한 표기)
        Object[] arguments = alert.messageArguments()
                .stream()
                .map(value -> value instanceof LocalDate date
                        ? KstTime.formatDate(date, KaslLocales.ADMIN_LOCALE)
                        : value)
                .toArray();
        String message = messages.getMessage(key + "." + alert.reason(), arguments, key + "." + alert.reason(),
                KaslLocales.ADMIN_LOCALE);
        return new ReviewAlertView(alert.type()
                .code(), text(key + ".label"), alert.reason(), message == null ? alert.reason() : message,
                alert.count(), alert.dueOn(), alert.type()
                        .link(),
                alert.effectiveMenu());
    }

    private String text(String key) {
        String value = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }
}
