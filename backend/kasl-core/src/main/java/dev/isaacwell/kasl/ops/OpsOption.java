package dev.isaacwell.kasl.ops;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 서버 명령이 받는 인자 하나({@code --이름=값}).
 *
 * @param name
 *            인자 이름. 소문자와 붙임표만 쓴다(점이 들어간 인자는 Spring 설정으로 본다)
 * @param descriptionKey
 *            설명의 메시지 키
 * @param required
 *            꼭 줘야 하는지
 * @param flag
 *            값 없이 쓰는 인자인지(예: {@code --dry-run})
 * @param sensitive
 *            감사 로그에 값을 남기지 않을 인자인지
 */
@ModuleApi
public record OpsOption(String name, String descriptionKey, boolean required, boolean flag, boolean sensitive) {

    /**
     * 꼭 줘야 하는 인자.
     */
    public static OpsOption required(String name, String descriptionKey) {
        return new OpsOption(name, descriptionKey, true, false, false);
    }

    /**
     * 줘도 되고 안 줘도 되는 인자.
     */
    public static OpsOption optional(String name, String descriptionKey) {
        return new OpsOption(name, descriptionKey, false, false, false);
    }

    /**
     * 값 없이 쓰는 인자.
     */
    public static OpsOption flag(String name, String descriptionKey) {
        return new OpsOption(name, descriptionKey, false, true, false);
    }

    /**
     * 감사 로그에 값을 남기지 않게 한다.
     */
    public OpsOption asSensitive() {
        return new OpsOption(name, descriptionKey, required, flag, true);
    }
}
