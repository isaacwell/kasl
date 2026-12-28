package dev.isaacwell.kasl.files;

/**
 * 글에 연결된 이미지의 설명 상태. 값은 연결마다 따로 갖는다.
 */
public enum AltState {

    /** 대체 텍스트를 입력했다. */
    DESCRIBED,

    /** 장식용이다({@code alt=""}). */
    DECORATIVE,

    /** 설명 요청. 이미지를 볼 수 없는 관리자가 다른 관리자에게 설명을 맡겼다. 이 상태의 이미지가 있는 글은 공개할 수 없다. */
    REQUESTED
}
