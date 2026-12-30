package dev.isaacwell.kasl.compliance;

import java.time.Duration;

/**
 * KASL 보안 기준: 법령은 방향만 정하고 숫자는 KASL이 정한 값.
 *
 * <p>
 * 안전성 확보조치 기준(R-SAFE)은 "일정 횟수 이상 인증에 실패하면 접근을 제한한다"(제5조 ⑥), "일정 시간 이상 업무 처리를 하지 않으면 자동으로 접속을 차단한다"(제6조 ④)처럼 조치만 요구하고
 * 숫자는 정하지 않는다. 여기의 숫자는 KASL이 정했고, 비밀번호 길이는 NIST SP 800-63B(T-NIST-63B)와 OWASP(T-OWASP-PW)의 권고를 따른다.
 *
 * <p>
 * 이 값들은 법정 값({@link ComplianceDefaults})은 아니지만 보안의 최저선이다. 사이트가 느슨하게 바꾸면 법정 값처럼 앱이 시작하지 않는다
 * ({@link ComplianceCheck.Level#SECURITY_BASELINE}). 더 엄격하게는 바꿀 수 있다.
 */
public final class SecurityBaseline {

    // ---- 관리자 ----

    /**
     * 이 횟수만큼 연속으로 로그인에 실패하면 계정을 잠근다. 더 큰 값으로 바꿀 수 없다. 방향: R-SAFE 제5조 ⑥. 회원에게도 같은 값을 쓴다.
     */
    public static final int LOGIN_FAILURE_LIMIT = 5;

    /**
     * 인증 실패로 잠근 뒤 다시 시도할 수 있을 때까지의 시간. 더 짧게 바꿀 수 없다. 방향: R-SAFE 제5조 ⑥. 회원에게도 같은 값을 쓴다.
     */
    public static final Duration LOGIN_LOCK_DURATION = Duration.ofMinutes(30);

    /**
     * 관리자 세션의 비활동 만료. 이 시간 동안 업무 처리가 없으면 접속을 끊는다. 더 길게 바꿀 수 없다. 방향: R-SAFE 제6조 ④.
     */
    public static final Duration SESSION_IDLE_TIMEOUT = Duration.ofMinutes(15);

    /**
     * 활동이 이어져도 관리자 세션을 유지하는 최대 시간. 더 길게 바꿀 수 없다. 방향: R-SAFE 제6조 ④.
     */
    public static final Duration SESSION_MAX_LIFETIME = Duration.ofHours(8);

    // ---- 회원 (선택 모듈 kasl-member) ----

    /**
     * 회원 세션의 비활동 만료(관리자보다 길다). 더 길게 바꿀 수 없다. 방향: R-SAFE 제6조 ④.
     */
    public static final Duration MEMBER_SESSION_IDLE_TIMEOUT = Duration.ofMinutes(60);

    /**
     * 회원 비밀번호의 최소 길이. 더 짧게 바꿀 수 없다. 근거: T-NIST-63B(길이 권고), T-OWASP-PW. 법령에는 비밀번호 길이의 숫자가 없다.
     */
    public static final int MEMBER_PASSWORD_MIN_LENGTH = 15;

    // ---- 비밀번호 (회원, 비회원 댓글) ----

    /**
     * 비밀번호의 최대 길이. 해시 계산에 들어가는 입력을 제한한다. 회원 비밀번호와 비회원 댓글 비밀번호가 같이 쓴다.
     */
    public static final int PASSWORD_MAX_LENGTH = 128;

    /**
     * 비회원 댓글 비밀번호의 최소 길이. 회원 비밀번호의 기준({@link #MEMBER_PASSWORD_MIN_LENGTH})과 같은 값이고, 회원 모듈이 없는 사이트에서도 같다. 근거는 회원과
     * 같다(T-NIST-63B, T-OWASP-PW). 사이트가 회원의 최소 길이를 더 늘려도 이 값은 따라가지 않는다.
     */
    public static final int GUEST_COMMENT_PASSWORD_MIN_LENGTH = MEMBER_PASSWORD_MIN_LENGTH;

    // ---- 사이트의 비회원 쓰기 API (@PublicWrite) ----

    /**
     * 짧은 구간 횟수 제한의 구간 길이(분) 상한. 더 길면 하루 한도와 다를 것이 없어 몰아서 보내는 것을 막지 못한다.
     */
    public static final int PUBLIC_WRITE_MAX_WINDOW_MINUTES = 60;

    /**
     * 짧은 구간의 횟수를 분당으로 고친 상한. 초당 한 번보다 잦은 쓰기는 사람이 화면에서 보내는 것이 아니다.
     */
    public static final int PUBLIC_WRITE_MAX_PER_MINUTE = 60;

    /**
     * 방문자 IP 하나의 하루 횟수 상한. 큰 학교나 회사가 IP 하나를 함께 써도 닿지 않을 만큼 넉넉하고, 한 곳에서 테이블이나 CPU를 끝없이 쓰지는 못할 만큼으로 정했다.
     */
    public static final int PUBLIC_WRITE_MAX_DAILY = 5000;

    /**
     * 본문 크기(KB)의 상한. 글과 선택지에는 충분하고, 파일을 본문에 넣어 보내기에는 작다.
     */
    public static final int PUBLIC_WRITE_MAX_BODY_KB = 256;

    private SecurityBaseline() {
    }
}
