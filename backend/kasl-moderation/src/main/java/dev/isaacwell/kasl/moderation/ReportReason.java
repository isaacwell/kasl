package dev.isaacwell.kasl.moderation;

/**
 * 신고 사유. 신고한 사람이나 요청을 등록한 관리자가 선택한 값이다. 이용 환경에 따라 값이 추가될 수 있으므로 {@code switch}에는 {@code default}를 둔다.
 */
public enum ReportReason {

    /** 권리침해(사생활 침해, 명예훼손 등)를 이유로 한 삭제 요청. 정보통신망법 제44조의2. */
    RIGHTS_INFRINGEMENT,

    /** 불법촬영물 등. 신고가 들어오면 바로 차단한다. */
    ILLEGAL_FILMING,

    /** 그 밖의 불법 정보. */
    ILLEGAL_CONTENT,

    /** 광고·도배. */
    SPAM,

    /** 욕설·혐오 표현. */
    ABUSE,

    /** 그 밖의 사유. */
    OTHER
}
