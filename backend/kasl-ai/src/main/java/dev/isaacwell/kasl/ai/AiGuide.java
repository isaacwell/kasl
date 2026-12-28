package dev.isaacwell.kasl.ai;

/**
 * 관리자 챗봇의 시스템 질문에 더하는 사이트의 사용 안내(사이트 고유 기능의 사용법 등). 코어의 기본 안내서에 이어 붙는다. 빈으로 등록한다.
 */
@FunctionalInterface
interface AiGuide {

    /** 안내 글(꾸밈 없는 글이나 간단한 마크다운). 매 요청에 들어가므로 짧게 쓴다. */
    String text();
}
