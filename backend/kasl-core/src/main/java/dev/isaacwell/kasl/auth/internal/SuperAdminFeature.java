package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenu;
import java.util.Arrays;
import java.util.List;

/**
 * 최고관리자 전용 기능.
 *
 * <p>
 * 권한을 받은 사람이 스스로 권한을 키우거나 흔적을 지우지 못하게, 이 기능들은 역할로 나눠 줄 수 없다. 그래서 메뉴 × 동작 권한의 대상이 아니고 {@link AdminMenu}로 등록하지 않는다. API는
 * {@code @SuperAdminOnly}로 선언하고, 화면은 현재 사용자가 최고관리자일 때만 이 메뉴들을 그린다.
 */
public enum SuperAdminFeature {

    /** 계정 관리: 생성, 수정, 중지·재개, 링크 발급, 세션 종료. */
    ACCOUNTS("accounts"),

    /** 역할과 권한 편집. */
    ROLES("roles"),

    /** 전체 감사 로그. */
    AUDIT_LOG("audit-log"),

    /** 접속기록 점검과 정기 권한 점검. */
    REVIEWS("reviews"),

    /** 사이트 보안 설정: IP 접근 제어 등. */
    SECURITY_SETTINGS("security-settings"),

    /** 영구 삭제(휴지통 비우기). */
    PERMANENT_DELETE("permanent-delete"),

    /** 개인정보 처리방침과 아동용 개인정보 안내의 작성·시행. */
    POLICY_DOCUMENTS("policy-documents"),

    /** 내부 관리계획의 작성·시행. 시행 중인 버전을 읽는 것은 모든 관리자가 한다. */
    INTERNAL_PLAN_DOCUMENTS("internal-plan-documents"),

    /**
     * 사이트 설정 화면. 설정 API 자체는 키마다 권한이 달라 로그인한 관리자가 부를 수 있지만, 메뉴는 최고관리자에게만 보인다.
     */
    SITE_SETTINGS("site-settings"),

    /** 버전 정보와 오픈소스 고지: KASL 버전, 사이트 버전, 릴리스 태그·커밋. */
    SYSTEM_INFO("system-info"),

    /** 자동 삭제 보류: 기한이 지나도 지우면 안 되는 대상의 등록·연장·해제. */
    RETENTION_HOLDS("retention-holds"),

    /** 시스템 점검 예정 안내: 다가오는 점검의 시작·끝 예정과 내용을 적어 공개·관리자 화면에 미리 알린다. */
    MAINTENANCE_NOTICE("maintenance-notice"),

    /** 운영 주체의 법적 성격: 운영 주체의 종류 등 일곱 질문의 답. 기능의 기본값과 처리방침 항목이 이 답으로 바뀐다. */
    LEGAL_PROFILE("legal-profile"),

    /** 웹 접근성 인증마크: 인증기관이 준 마크 파일과 인증 정보를 적어 공개 화면의 푸터에 보인다. */
    ACCESSIBILITY_MARK("accessibility-mark"),

    /** 개인정보 유출 사고: 사고 기록, 신고, 경로별 통지(회원·폼·댓글 메일, 직접 알림, 게시). */
    PRIVACY_INCIDENTS("privacy-incidents"),

    /** 침해사고 기록: 화면 변조, 서비스 거부 공격, 악성코드 같은 침해사고의 신고, 이용자 통지, 피해구제 사항 제출. */
    INTRUSION_INCIDENTS("intrusion-incidents"),

    /** 개인정보 제공 기록: 목적 외 이용·제3자 제공 대장. */
    PRIVACY_PROVISIONS("privacy-provisions"),

    /** 개인정보 이용·제공 내역 통지: 정보주체에게 알릴 의무가 있는지의 해마다의 답과 알린 기록. */
    USAGE_NOTICES("usage-notices"),

    /** 사업자 정보: 방문자에게 표시하는 판매자의 정보. 물건이나 유료 서비스를 파는 사이트에만 있다. */
    BUSINESS_INFO("business-info", true),

    /** 분리 보관한 거래 기록: 탈퇴한 구매자와 가입하지 않은 구매자의 끝난 거래의 기록을 찾고 연다. 물건이나 유료 서비스를 파는 사이트에만 있다. */
    TRADE_RECORDS("trade-records", true);

    private final String key;

    private final boolean sellingOnly;

    SuperAdminFeature(String key) {
        this(key, false);
    }

    SuperAdminFeature(String key, boolean sellingOnly) {
        this.key = key;
        this.sellingOnly = sellingOnly;
    }

    /**
     * 이 사이트에 있는 기능들.
     *
     * @param selling
     *            물건이나 유료 서비스를 파는 사이트인지. 거짓이면 파는 사이트에만 있는 기능을 뺀다
     */
    public static List<SuperAdminFeature> available(boolean selling) {
        return Arrays.stream(values())
                .filter(feature -> selling || !feature.sellingOnly)
                .toList();
    }

    /**
     * 화면이 메뉴를 구별하는 키.
     */
    public String key() {
        return key;
    }

    /**
     * 표시 이름의 메시지 키.
     */
    public String labelKey() {
        return "kasl.auth.feature." + key;
    }
}
