package dev.isaacwell.kasl.moderation.internal;

/**
 * 조치에 대한 게시자의 의견을 받는 방법.
 */
public enum ReportObjectionChannel {

    /** 이용약관이나 사이트에 안내된 문의처로 받는다. */
    CONTACT,

    /** 의견 제출 화면에서 받는다. 화면의 경로({@code kasl.report.objection.page-path})를 설정한 사이트만 선택할 수 있다. */
    FORM
}
