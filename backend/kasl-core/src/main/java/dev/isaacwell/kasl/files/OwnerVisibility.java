package dev.isaacwell.kasl.files;

/**
 * 파일을 쓰는 글의 공개 범위.
 */
public enum OwnerVisibility {

    /** 임시, 숨김, 예약, 휴지통. 파일을 공개하지 않는다. */
    PRIVATE,

    /** 회원에게만 공개한 글. 파일은 공개로 보지 않고 서명된 임시 주소로 내보낸다. */
    MEMBER,

    /** 공개한 글. 이 글에 연결된 파일은 공개된다. */
    PUBLIC
}
