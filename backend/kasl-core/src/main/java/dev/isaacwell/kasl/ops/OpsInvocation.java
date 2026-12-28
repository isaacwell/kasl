package dev.isaacwell.kasl.ops;

import dev.isaacwell.kasl.core.ModuleApi;
import java.io.PrintStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 서버 명령 한 번의 실행: 인자와 출력.
 */
@ModuleApi
public final class OpsInvocation {

    private final String command;

    private final @Nullable String reason;

    private final Map<String, List<String>> options;

    private final PrintStream out;

    private final MessageSource messages;

    private final Locale locale;

    OpsInvocation(String command, @Nullable String reason, Map<String, List<String>> options, PrintStream out,
            MessageSource messages, Locale locale) {
        this.command = command;
        this.reason = reason;
        this.options = Collections.unmodifiableMap(new LinkedHashMap<>(options));
        this.out = out;
        this.messages = messages;
        this.locale = locale;
    }

    /**
     * 명령 이름.
     */
    public String command() {
        return command;
    }

    /**
     * 사유({@code --reason}). 상태를 바꾸는 명령에서는 항상 있다.
     */
    public @Nullable String reason() {
        return reason;
    }

    /**
     * 인자의 값. 주지 않았으면 {@code null}. 여러 번 줬으면 첫 값이다.
     */
    public @Nullable String option(String name) {
        List<String> values = options.get(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.get(0);
    }

    /**
     * 여러 번 준 인자의 값 모두(예: {@code --exclude=a --exclude=b}). 쉼표로 이어 준 값도 나눈다.
     */
    public List<String> optionValues(String name) {
        List<String> values = options.get(name);
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .flatMap(value -> List.of(value.split(","))
                        .stream())
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    /**
     * 값 없이 쓰는 인자를 줬는지(예: {@code --dry-run}). 값을 붙인 모양({@code --dry-run=false})은 실행기가 먼저 거부하므로 여기까지 오지 않는다.
     */
    public boolean flag(String name) {
        return options.containsKey(name);
    }

    /**
     * 표준 출력. 명령의 결과는 여기에만 쓴다. 터미널에만 보이고 로그로 가지 않는다.
     */
    public PrintStream out() {
        return out;
    }

    /**
     * 메시지 키로 문장을 만들어 표준 출력에 한 줄 쓴다.
     */
    public void println(String messageKey, Object... args) {
        out.println(message(messageKey, args));
    }

    /**
     * 메시지 키로 문장을 만든다. 키가 없으면 키를 그대로 돌려준다.
     */
    public String message(String messageKey, Object... args) {
        String text = messages.getMessage(messageKey, args, messageKey, locale);
        return text == null ? messageKey : text;
    }
}
