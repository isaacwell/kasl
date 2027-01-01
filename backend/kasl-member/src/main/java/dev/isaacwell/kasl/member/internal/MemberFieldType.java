package dev.isaacwell.kasl.member.internal;

/**
 * 사이트 부가 정보({@code MemberExtension})의 칸을 화면이 받는 모양. record 항목의 타입으로 정한다({@link MemberExtensionFields}).
 */
public enum MemberFieldType {

    /** 한 줄 글({@code String}). */
    TEXT,

    /** 여러 줄 글({@code String}, {@code @MemberField(multiline = true)}). */
    MULTILINE,

    /** 정해진 값 가운데 하나({@code enum}). */
    SELECT,

    /** 날짜({@code LocalDate}). */
    DATE,

    /** 예/아니요({@code boolean}, {@code Boolean}). 체크하지 않아도 된다. */
    CHECKBOX,

    /** 정수({@code Integer}, {@code Long}). */
    NUMBER
}
