package dev.isaacwell.kasl.exposure;

/**
 * 노출 점검이 찾는 개인정보의 종류. 개인정보 보호법 제34조의2 ①이 든 고유식별정보(시행령 제19조: 주민등록번호, 여권번호, 운전면허의 면허번호, 외국인등록번호), 계좌정보, 신용카드정보와, 명단일 때만
 * 올리는 전화번호·이메일이다.
 */
public enum ExposureKind {

    /** 주민등록번호. */
    RESIDENT_NUMBER,

    /** 외국인등록번호. */
    FOREIGNER_NUMBER,

    /** 여권번호. 문맥어가 있을 때만 찾는다. */
    PASSPORT_NUMBER,

    /** 운전면허의 면허번호. 문맥어가 있을 때만 찾는다. */
    DRIVER_LICENSE,

    /** 신용카드번호. */
    CARD_NUMBER,

    /** 계좌번호. 문맥어가 있을 때만 찾는다. */
    ACCOUNT_NUMBER,

    /** 전화번호. 명단일 때만 올린다. */
    PHONE,

    /** 이메일 주소. 명단일 때만 올린다. */
    EMAIL;

    /** 화면에 보일 이름의 메시지 키. */
    public String messageKey() {
        return "kasl.exposure.kind." + name();
    }
}
