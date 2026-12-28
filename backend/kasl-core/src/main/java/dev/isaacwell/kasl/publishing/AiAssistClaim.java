package dev.isaacwell.kasl.publishing;

/**
 * 글 저장 요청의 {@code aiAssist} 필드: 화면이 "이 저장본에 AI 제안을 썼다"를 서버에 알리는 약속.
 *
 * <p>
 * 필드를 보내지 않으면({@code null}) 기록을 그대로 둔다. 편집 화면이 다른 글자만 고쳐도 기존 기록이 사라지지 않게 하기 위해서다.
 */
public enum AiAssistClaim {

    /** AI의 작성 보조 제안을 받아 저장한다. 도움 기록을 {@link AiAssistKind#WRITING}으로 남긴다(AI 번역 기록은 낮추지 않는다). */
    WRITING,

    /** 사람이 전부 다시 썼다. 작성 보조 기록을 지운다. AI 번역 기록은 지우지 않는다. */
    NONE
}
