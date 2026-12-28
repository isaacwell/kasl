package dev.isaacwell.kasl.publishing;

/**
 * 글이 받은 AI 도움의 종류. 기록이 없으면 도움 없음이다. 기록과 읽기는 AI 모듈({@code kasl-ai})이 {@link AiAssistMarks}로 한다.
 */
public enum AiAssistKind {

    /** 작성 보조(초안, 다듬기, 요약, 제목·설명 제안)를 썼다. */
    WRITING,

    /** AI가 번역한 글이다. 사이트가 켜면({@code kasl.ai.disclose-translation}, 기본 끔) 공개 화면에 "AI 번역"을 표시한다. */
    TRANSLATION
}
