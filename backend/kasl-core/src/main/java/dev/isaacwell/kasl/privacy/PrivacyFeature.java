package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Duration;
import java.time.Period;

/**
 * 개인정보 처리자의 기록의 이름과 값.
 */
@ModuleApi
public final class PrivacyFeature {

    /** 정보주체 요구 메뉴의 키(메뉴 권한, 개인정보 처리 메뉴). */
    public static final String REQUESTS_MENU = "privacy-requests";

    /** 정보주체 요구의 기록 종류(보류 종류, 감사 대상). */
    public static final String REQUEST_TYPE = "privacy-request";

    /** 유출 사고의 기록 종류. */
    public static final String INCIDENT_TYPE = "privacy-incident";

    /** 유출 통지 하나의 감사 대상 종류. */
    public static final String INCIDENT_NOTICE_TYPE = "privacy-incident-notice";

    /** 제공 기록·대장의 기록 종류. */
    public static final String PROVISION_TYPE = "privacy-provision";

    /** 제공받는 자 목록의 기록 종류. */
    public static final String RECIPIENT_TYPE = "privacy-recipient";

    /** 정보주체 요구의 기한 며칠 전부터 점검 알림을 띄울지 (KASL 값). */
    public static final int REQUEST_ALERT_DAYS_BEFORE = 3;

    /** 이보다 오래 열린 요구를 점검 알림으로 알린다 (KASL 값). */
    public static final Period REQUEST_LONG_OPEN = Period.ofYears(1);

    /** 메일 채널이 한 번에 고를 수 있는 대상의 상한 (KASL 값). 넘으면 기간을 나눈다. */
    public static final int MAIL_CHANNEL_MAX = 10_000;

    /** 감사 로그 한 행에 넣는 정보주체 참조의 수. */
    public static final int SUBJECTS_PER_RECORD = 100;

    /** 제공 대장 한 행의 대상 구역 수의 상한 (KASL 값). */
    public static final int PROVISION_MAX_SCOPES = 10;

    /** 고른 사람 구역 하나의 인원 상한 (KASL 값). 더 많으면 묶음을 쓴다. 유출 통지의 회원 번호 상한과 같다. */
    public static final int PROVISION_MAX_PICKED = 1_000;

    /** 정보주체 요구 하나에 고를 수 있는 정보주체 기록의 수 (KASL 값). */
    public static final int REQUEST_MAX_SUBJECTS = 100;

    /** 방문자의 요구 화면 주소(언어 접두어 제외). 프론트 {@code PRIVACY_REQUEST_PATH}와 같은 글자다. */
    public static final String REQUEST_PAGE = "/privacy-request";

    /** 홈페이지 요구 제출의 IP별 횟수 제한: 창 안에서 허용하는 횟수 (KASL 값, 법정 값 아님). */
    public static final int ONLINE_REQUEST_LIMIT = 3;

    /** 홈페이지 요구 제출의 횟수 제한 창 (KASL 값). */
    public static final Duration ONLINE_REQUEST_WINDOW = Duration.ofMinutes(10);

    /** 홈페이지 요구 제출의 횟수 제한 종류 이름. */
    public static final String ONLINE_REQUEST_LIMIT_KIND = "privacy-request";

    private PrivacyFeature() {
    }

    /** 정보주체 요구의 정보주체 참조. */
    public static String requestRef(long id) {
        return REQUEST_TYPE + ":" + id;
    }
}
