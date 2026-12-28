package dev.isaacwell.kasl.ai;

/**
 * 모델이 부르겠다고 한 도구 하나.
 *
 * @param id
 *            공급자가 붙인 호출 id(결과를 돌려줄 때 쓴다)
 * @param name
 *            도구 이름
 * @param arguments
 *            인자(JSON 객체 글자)
 */
public record AiToolCall(String id, String name, String arguments) {
}
