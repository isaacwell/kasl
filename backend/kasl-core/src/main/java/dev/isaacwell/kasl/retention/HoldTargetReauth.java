package dev.isaacwell.kasl.retention;

/**
 * 보류 대상의 내용을 원래 보이는 관리자 화면이 재인증을 받는지. {@link RetentionHoldType#of}의 필수 인자라 종류를 등록하며 정하지 않으면 컴파일되지 않는다.
 *
 * <p>
 * 대상 찾기는 보류 화면 말고도 감사 로그처럼 재인증을 받지 않는 화면이 함께 쓴다. 원래 화면이 재인증을 받는 기록을 그 화면에서 재인증 없이 이름·연락처로 찾을 수 있으면 원래 화면의 재인증이 뜻을 잃으므로,
 * {@link #REQUIRED}인 종류는 찾기도 재인증한 관리자에게만 결과를 준다.
 */
public enum HoldTargetReauth {

    /** 원래 화면이 재인증을 받는다({@code @RequiresReauth}). 관리자 화면이 없는 기록이면 구매자 정보처럼 재인증 없이 보이지 않을 것에 정한다. */
    REQUIRED,

    /** 원래 화면이 재인증을 받지 않는다. */
    NOT_REQUIRED
}
