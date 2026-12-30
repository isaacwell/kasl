package dev.isaacwell.kasl.forms;

/**
 * 폼 항목의 종류. 서버가 이 종류로 값을 검증하고, 화면의 headless 폼 부품이 입력 칸의 모양과 자동 완성 값을 고른다.
 */
public enum FormFieldType {

    /** 한 줄 글. */
    TEXT,

    /** 여러 줄 글(문의 내용 등). */
    MULTILINE,

    /** 이메일 주소. */
    EMAIL,

    /** 전화번호(숫자, 붙임표, 공백, 앞의 +). */
    PHONE,

    /** 정해진 값 가운데 하나. */
    SELECT,

    /** 예/아니요. 필수이면 "예"여야 한다. */
    CHECKBOX,

    /** 날짜. 값은 {@code 2027-03-02}처럼 저장한다. */
    DATE,

    /** 정수. 값은 쉼표 없는 숫자로 저장한다. */
    NUMBER
}
