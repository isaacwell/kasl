package dev.isaacwell.kasl.files;

/**
 * 파일의 공개 상태. 연결에서 계산한 값이다: 공개된 글에 하나라도 연결되면 공개, 아니면 비공개.
 */
public enum FileVisibility {

    /** media 주소로 누구나 받을 수 있다. */
    PUBLIC,

    /** media 주소로는 404다. 서명된 임시 주소로만 받는다. */
    PRIVATE
}
