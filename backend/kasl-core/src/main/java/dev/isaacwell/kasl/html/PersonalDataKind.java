package dev.isaacwell.kasl.html;

/**
 * 글에서 찾는 개인정보 패턴의 종류 ({@link PersonalDataPatterns}). AI로 보내기 전의 검사와 댓글의 개인정보 경고가 함께 쓴다.
 */
public enum PersonalDataKind {

    /** 주민등록번호(고유식별정보). 확인해도 AI 공급자에 보내지 않는다. */
    RESIDENT_NUMBER(true),

    /** 외국인등록번호(고유식별정보). 확인해도 AI 공급자에 보내지 않는다. */
    FOREIGNER_NUMBER(true),

    /** 여권번호(고유식별정보). 확인해도 AI 공급자에 보내지 않는다. */
    PASSPORT_NUMBER(true),

    /** 운전면허번호(고유식별정보). 확인해도 AI 공급자에 보내지 않는다. */
    DRIVER_LICENSE(true),

    /** 카드번호. 확인해도 AI 공급자에 보내지 않는다. */
    CARD_NUMBER(true),

    /** 전화번호. 사람이 확인하면 AI 공급자에 보낼 수 있다. */
    PHONE(false),

    /** 이메일 주소. 사람이 확인하면 AI 공급자에 보낼 수 있다. */
    EMAIL(false);

    private final boolean neverSent;

    PersonalDataKind(boolean neverSent) {
        this.neverSent = neverSent;
    }

    /** 사람이 확인해도 공급자에 보내지 않는 종류인지. */
    public boolean neverSent() {
        return neverSent;
    }
}
