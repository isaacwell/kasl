package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import java.time.DateTimeException;
import java.time.MonthDay;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 정기 점검이 쓰는 설정을 {@code kasl.account-review.*}·{@code kasl.review.*} 속성에서 풀어 검증한 값.
 *
 * @param accountReviewDates
 *            정기 권한 점검 날짜의 기본값(한국 시간). 최고관리자가 설정 저장소({@link ReviewSettingKeys#ACCOUNT_REVIEW_DATES})에 저장한 값이 있으면 그 값이
 *            우선한다
 * @param accountReviewMaxInterval
 *            마지막 권한 점검 뒤 이 기간이 지나면 점검이 필요하다
 * @param accessAlertDay
 *            지난달 접속기록의 점검 알림을 시작하는 날(매월)
 * @param dormantDays
 *            마지막 로그인 뒤 이 일수가 지난 계정이 장기 미사용이다
 * @param dormantAutoSuspend
 *            장기 미사용 계정을 자동으로 중지하는지
 * @param workStartHour
 *            근무 시간의 시작(한국 시간의 시)
 * @param workEndHour
 *            근무 시간의 끝(한국 시간의 시)
 * @param weekendOffHours
 *            주말의 로그인을 근무 시간 외로 보는지
 * @param repeatedFailureCount
 *            "반복 실패"의 기준: 같은 IP의 하루 인증 실패 횟수
 * @param bulkViewSubjects
 *            "대량 조회"의 기준: 한 관리자가 하루에 열람한 정보주체 수
 */
public record ReviewSettings(List<MonthDay> accountReviewDates, Period accountReviewMaxInterval, int accessAlertDay,
        int dormantDays, boolean dormantAutoSuspend, int workStartHour, int workEndHour,
        boolean weekendOffHours, boolean holidayOffHours, int repeatedFailureCount, int bulkViewSubjects) {

    /**
     * 정기 권한 점검 사이의 최대 간격의 권장 값(연 2회). R-SAFE 제5조 ①·②는 권한을 업무에 필요한 최소한으로 주고 바뀌면 지체 없이 고치라고만 하고 점검 주기의 숫자는 없다. 더 길게 두어도
     * 시작을 막지 않고 경고만 한다.
     */
    public static final Period ACCOUNT_REVIEW_MAX_INTERVAL_RECOMMENDED = Period.ofMonths(6);

    /**
     * 장기 미사용으로 안내하는 일수의 권장 값. R-SAFE 제5조 ②(인사이동 시 지체 없이 권한 변경·말소)를 돕는 안내이고 법령에 숫자는 없다. 더 길게 두어도 시작을 막지 않고 경고만 한다.
     */
    public static final int DORMANT_DAYS_RECOMMENDED = 90;

    /**
     * 점검일·교육일·통지일과 내보내기 시작일로 받는 가장 오래된 날(오늘부터 거슬러). 보관 기간과 묶지 않은 고정 범위다: 파기는 기록을 남긴 시각 기준이라 날짜 칸과 상관이 없다.
     */
    public static final Period DATE_INPUT_MAX_AGE = Period.ofYears(10);

    private static final String RECOMMENDED_BASIS = "KASL 권장 값(법령에 숫자 없음)";

    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd");

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public ReviewSettings {
        accountReviewDates = List.copyOf(accountReviewDates);
    }

    /**
     * 설정에서 값을 푼다.
     *
     * @throws IllegalStateException
     *             날짜가 달력에 없거나 2월 29일일 때, 근무 시간의 시작이 끝보다 늦을 때. 앱이 시작하지 않는다
     */
    public static ReviewSettings from(KaslProperties properties) {
        KaslProperties.AccountReview accountReview = properties.accountReview();
        KaslProperties.Review review = properties.review();
        KaslProperties.Admin admin = properties.admin();
        KaslProperties.Anomaly anomaly = review.anomaly();
        List<MonthDay> dates;
        try {
            dates = parseDates(accountReview.dates());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "kasl.account-review.dates의 값이 잘못됐습니다(MM-dd, 2월 29일은 사용할 수 없습니다): " + accountReview.dates(), e);
        }
        if (anomaly.workStartHour() >= anomaly.workEndHour()) {
            throw new IllegalStateException("kasl.review.anomaly.work-start-hour는 work-end-hour보다 앞이어야 합니다");
        }
        Period maxInterval = accountReview.maxInterval();
        if (maxInterval.isZero() || maxInterval.isNegative()) {
            throw new IllegalStateException("kasl.account-review.max-interval은 0보다 커야 합니다");
        }
        return new ReviewSettings(dates, maxInterval, review.accessAlertDay(), admin.dormantDays(),
                admin.dormantAutoSuspend(), anomaly.workStartHour(), anomaly.workEndHour(),
                anomaly.weekendOffHours(), anomaly.holidayOffHours(), anomaly.repeatedFailureCount(),
                anomaly.bulkViewSubjects());
    }

    /**
     * {@code MM-dd} 글자들을 날짜로 읽는다. 순서를 맞추고 겹친 것은 하나로 한다.
     *
     * @throws IllegalArgumentException
     *             모양이 틀렸거나, 달력에 없는 날짜거나, 2월 29일일 때(평년에는 그날이 오지 않아 점검을 건너뛰게 된다)
     */
    public static List<MonthDay> parseDates(List<String> values) {
        List<MonthDay> dates = new ArrayList<>();
        for (String value : values) {
            MonthDay date;
            try {
                date = MonthDay.parse(value.strip(), MONTH_DAY);
            } catch (DateTimeException e) {
                throw new IllegalArgumentException("날짜가 아닙니다: " + value, e);
            }
            if (!date.format(MONTH_DAY)
                    .equals(value.strip())) {
                // 02-30처럼 달력에 없는 날짜는 읽을 때 다른 날로 바뀐다.
                throw new IllegalArgumentException("달력에 없는 날짜입니다: " + value);
            }
            if (date.getMonthValue() == 2 && date.getDayOfMonth() == 29) {
                throw new IllegalArgumentException("2월 29일은 쓸 수 없습니다");
            }
            if (!dates.contains(date)) {
                dates.add(date);
            }
        }
        dates.sort(null);
        return List.copyOf(dates);
    }

    /**
     * 날짜를 {@code MM-dd} 글자로 쓴다.
     */
    public static String formatDate(MonthDay date) {
        return date.format(MONTH_DAY);
    }

    /**
     * 권장 값 검사: 권한 점검의 최대 간격과 장기 미사용 안내 기간이 권장 값보다 길면 시작 로그와 점검 알림으로 경고한다. 시작은 막지 않는다.
     */
    public List<ComplianceCheck> complianceChecks() {
        return List.of(
                ComplianceCheck.atMost("kasl.account-review.max-interval", RECOMMENDED_BASIS + ", 방향: R-SAFE 제5조 ①·②",
                        accountReviewMaxInterval, ACCOUNT_REVIEW_MAX_INTERVAL_RECOMMENDED)
                        .recommended(),
                ComplianceCheck.atMost("kasl.admin.dormant-days", RECOMMENDED_BASIS + ", 방향: R-SAFE 제5조 ②",
                        Period.ofDays(dormantDays), Period.ofDays(DORMANT_DAYS_RECOMMENDED))
                        .recommended());
    }
}
