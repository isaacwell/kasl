package dev.isaacwell.kasl.compliance;

import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Period;

/**
 * 설정 값 하나가 기준을 지키는지 검사한 결과.
 *
 * <p>
 * 기능마다 자기 설정을 기준 값({@link ComplianceDefaults}의 법정 값, {@link SecurityBaseline}의 보안 기준, 각 영역의 권장 값)과 비교해 이 객체를 만들고
 * {@link ComplianceCheckProvider}로 내놓는다. 기준의 등급({@link Level})에 따라 {@link ComplianceValidator}가 시작을 막거나 경고만 한다.
 *
 * @param property
 *            설정 이름(예: {@code kasl.auth.login-failure-limit})
 * @param basis
 *            근거의 식별자({@link ComplianceDefaults})와 조항(예: {@code R-SAFE 제5조 ⑥})
 * @param configured
 *            설정한 값
 * @param limit
 *            기준 값
 * @param bound
 *            기준의 방향
 * @param satisfied
 *            기준을 지키는지
 * @param level
 *            기준의 등급. 지키지 않았을 때 시작을 막는지가 이것으로 정해진다
 */
public record ComplianceCheck(String property, String basis, String configured, String limit, Bound bound,
        boolean satisfied, Level level) {

    /** 달력 기간을 비교할 때 기준으로 삼는 날짜. 윤년이 아닌 해의 1월 1일. */
    private static final LocalDate REFERENCE_DATE = LocalDate.of(2001, 1, 1);

    /**
     * 기준의 방향.
     */
    public enum Bound {

        /** 설정이 기준 값 이하여야 한다(예: 실패 허용 횟수, 비활동 시간). */
        AT_MOST,

        /** 설정이 기준 값 이상이어야 한다(예: 잠금 시간, 기록 보관 기간). */
        AT_LEAST
    }

    /**
     * 기준의 등급.
     */
    public enum Level {

        /** 법령이 숫자를 정한 값(법정 상한·하한). 어기면 앱이 시작하지 않는다. */
        LEGAL(true),

        /** 법령은 방향만 정하고 숫자는 KASL이 정한 보안 기준({@link SecurityBaseline}). 어기면 앱이 시작하지 않는다. */
        SECURITY_BASELINE(true),

        /** 법령에 숫자가 없는 KASL의 권장 값. 어겨도 시작을 막지 않고 시작 로그의 경고와 점검 알림만 낸다. */
        RECOMMENDED(false);

        private final boolean enforced;

        Level(boolean enforced) {
            this.enforced = enforced;
        }

        /**
         * 어기면 시작을 막는지.
         */
        public boolean enforced() {
            return enforced;
        }
    }

    /**
     * 횟수가 기준 이하인지 검사한다.
     */
    public static ComplianceCheck atMost(String property, String basis, long configured, long limit) {
        return new ComplianceCheck(property, basis, Long.toString(configured), Long.toString(limit), Bound.AT_MOST,
                configured <= limit, Level.LEGAL);
    }

    /**
     * 횟수가 기준 이상인지 검사한다.
     */
    public static ComplianceCheck atLeast(String property, String basis, long configured, long limit) {
        return new ComplianceCheck(property, basis, Long.toString(configured), Long.toString(limit), Bound.AT_LEAST,
                configured >= limit, Level.LEGAL);
    }

    /**
     * 시간이 기준 이하인지 검사한다.
     */
    public static ComplianceCheck atMost(String property, String basis, Duration configured, Duration limit) {
        return new ComplianceCheck(property, basis, configured.toString(), limit.toString(), Bound.AT_MOST,
                configured.compareTo(limit) <= 0, Level.LEGAL);
    }

    /**
     * 시간이 기준 이상인지 검사한다.
     */
    public static ComplianceCheck atLeast(String property, String basis, Duration configured, Duration limit) {
        return new ComplianceCheck(property, basis, configured.toString(), limit.toString(), Bound.AT_LEAST,
                configured.compareTo(limit) >= 0, Level.LEGAL);
    }

    /**
     * 달력 기간이 기준 이하인지 검사한다. 달의 길이가 달라 기간끼리는 바로 비교할 수 없으므로, 같은 기준 날짜에 더한 결과를 비교한다.
     */
    public static ComplianceCheck atMost(String property, String basis, Period configured, Period limit) {
        return new ComplianceCheck(property, basis, configured.toString(), limit.toString(), Bound.AT_MOST,
                compare(configured, limit) <= 0, Level.LEGAL);
    }

    /**
     * 달력 기간이 기준 이상인지 검사한다. 비교 방법은 {@link #atMost(String, String, Period, Period)}와 같다.
     */
    public static ComplianceCheck atLeast(String property, String basis, Period configured, Period limit) {
        return new ComplianceCheck(property, basis, configured.toString(), limit.toString(), Bound.AT_LEAST,
                compare(configured, limit) >= 0, Level.LEGAL);
    }

    /**
     * 같은 검사를 KASL 보안 기준({@link Level#SECURITY_BASELINE})으로 바꾼다. 어기면 시작을 막는 것은 법정 값과 같다.
     */
    public ComplianceCheck securityBaseline() {
        return new ComplianceCheck(property, basis, configured, limit, bound, satisfied, Level.SECURITY_BASELINE);
    }

    /**
     * 같은 검사를 권장 값({@link Level#RECOMMENDED})으로 바꾼다. 어겨도 시작을 막지 않는다.
     */
    public ComplianceCheck recommended() {
        return new ComplianceCheck(property, basis, configured, limit, bound, satisfied, Level.RECOMMENDED);
    }

    /**
     * 위반을 설명하는 개발자용 문장.
     */
    public String describe() {
        String direction = bound == Bound.AT_MOST ? "이하" : "이상";
        String kind = switch (level) {
            case LEGAL -> "법정 기준";
            case SECURITY_BASELINE -> "KASL 보안 기준";
            case RECOMMENDED -> "권장 값";
        };
        return property + "=" + configured + " (" + kind + ": " + limit + " " + direction + ", " + basis + ")";
    }

    private static int compare(Period left, Period right) {
        return REFERENCE_DATE.plus(left)
                .compareTo(REFERENCE_DATE.plus(right));
    }
}
