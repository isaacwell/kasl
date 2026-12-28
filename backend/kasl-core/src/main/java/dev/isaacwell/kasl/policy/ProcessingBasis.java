package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 개인정보를 수집·이용하는 법적 근거(「개인정보 보호법」 제15조 ① 각 호). {@link PersonalDataProcessing}으로 선언한 처리의 근거를 처리방침의 표에 적는다. 공공기관만 쓰는 3호는
 * 없다.
 */
public enum ProcessingBasis {

    /** 정보주체의 동의(1호). 기능이 화면에서 실제로 동의를 받고, 동의하지 않을 수도 있을 때만 고른다. */
    CONSENT("consent"),

    /** 법률의 특별한 규정이나 법령상 의무의 준수(2호). 근거 법령과 조문을 문구 {@code <접두어>.law}에 적는다. */
    LEGAL_OBLIGATION("law"),

    /** 정보주체와 맺은 계약의 이행, 정보주체의 요청에 따른 계약 체결의 조치(4호). 회원이 쓰는 기능, 신청을 받아 처리하는 기능이 흔한 예다. */
    CONTRACT("contract"),

    /** 정보주체나 제3자의 급박한 생명·신체·재산의 이익(5호). */
    VITAL_INTEREST("vital-interest"),

    /** 명백하게 정보주체의 권리보다 우선하는 개인정보처리자의 정당한 이익(6호). */
    LEGITIMATE_INTEREST("legitimate-interest"),

    /** 공중위생 등 공공의 안전과 안녕을 위한 긴급한 필요(7호). */
    PUBLIC_SAFETY("public-safety");

    private final String code;

    ProcessingBasis(String code) {
        this.code = code;
    }

    /** 처리방침의 사실에 적는 값. */
    @ModuleApi
    public String code() {
        return code;
    }
}
