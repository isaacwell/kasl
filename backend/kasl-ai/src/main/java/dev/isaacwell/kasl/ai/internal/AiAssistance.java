package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.publishing.AiAssistMarks;

/**
 * 글마다 AI 도움 여부를 기록하고 읽는다. 글 테이블에 열을 두지 않고 소유자(종류, id)로 잇는다. 코어의 {@link AiAssistMarks}를 이 모듈이 구현한 빈이다.
 *
 * <p>
 * 기능(게시판, 사이트의 글)은 이 모듈을 직접 알지 않고 코어의 {@link AiAssistMarks}를 {@code ObjectProvider}로 받아 쓴다: 저장 요청의 {@code aiAssist}를
 * 반영하고, 관리자 목록·상세와 공개 응답에 값을 싣는다. 영구 삭제는 코어의 휴지통이 기록을 지운다.
 */
public interface AiAssistance extends AiAssistMarks {
}
