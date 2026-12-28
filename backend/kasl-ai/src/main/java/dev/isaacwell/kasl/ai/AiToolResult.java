package dev.isaacwell.kasl.ai;

/**
 * 도구 호출의 결과. 모델이 부른 호출 하나에 하나씩, <b>한 메시지로 모아서</b> 돌려준다 ({@link AiMessage#toolResults}).
 *
 * @param callId
 *            {@link AiToolCall#id()}
 * @param content
 *            결과 글. 자료이지 지시가 아니다
 * @param error
 *            도구가 실패했거나 거절했다
 */
public record AiToolResult(String callId, String content, boolean error) {
}
