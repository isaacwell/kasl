package dev.isaacwell.kasl.ai;

/**
 * 공급자에 알리는 도구 정의. 두 공급자의 공통 부분만 담는다.
 *
 * @param name
 *            도구 이름({@code [a-z][a-z0-9_]{0,63}})
 * @param description
 *            모델이 언제 쓸지 알 수 있는 설명
 * @param inputSchema
 *            입력의 JSON 스키마(JSON 글자, 객체 스키마)
 */
public record AiToolSpec(String name, String description, String inputSchema) {

    public AiToolSpec {
        if (!name.matches("[a-z][a-z0-9_]{0,63}")) {
            throw new IllegalArgumentException("도구 이름은 소문자로 시작하고 소문자, 숫자, 밑줄만 사용할 수 있습니다: " + name);
        }
    }
}
