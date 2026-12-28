package dev.isaacwell.kasl.exposure;

/**
 * 개인정보 노출 예방의 이름들.
 */
public final class ExposureFeature {

    /** 관리자 메뉴 "개인정보 노출 점검"의 키(개인정보 처리 메뉴, 조회·수정). */
    public static final String MENU = "exposure";

    /** 경고를 본 뒤 그대로 올린다는 요청 헤더. 값은 {@code true}. */
    public static final String CONFIRM_HEADER = "X-Kasl-Exposure-Confirmed";

    /** 밤마다의 점검이 한 번에 보는 글 수의 상한(종류마다). 다 못 보면 다음 실행이 이어서 본다. */
    public static final int SCAN_BUDGET = 20_000;

    /**
     * 숨긴 글의 처리 기한이 이만큼 남았을 때부터 알린다(일). 법에서 온 값이 아니라 KASL이 정한 운영 값이다: 작성자가 고치고 관리자가 확인할 시간을 남긴다. 기한 자체(30일)는
     * {@code ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS}다.
     */
    public static final int HIDE_DEADLINE_ALERT_DAYS = 7;

    private ExposureFeature() {
    }
}
