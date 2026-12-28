package dev.isaacwell.kasl.files;

/**
 * 파일의 종류.
 */
public enum FileKind {

    /** 이미지. imaging을 거친 보관본과 사본을 저장한다. */
    IMAGE,

    /** 문서 첨부. 올린 그대로 저장하고 다운로드로만 내준다. */
    DOCUMENT
}
