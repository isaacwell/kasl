package dev.isaacwell.kasl.ai;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * {@link AiTool}을 람다로 만드는 도우미.
 */
public final class AiTools {

    private AiTools() {
    }

    /** 도구의 실행 본문. */
    @FunctionalInterface
    public interface Body {

        /** 실행한다. 실패는 {@link AiToolException}으로 알린다. */
        String run(AiToolContext context, Map<String, Object> arguments);
    }

    /** 조회 도구. 방문자 도구면 {@code permission}은 쓰이지 않는다. */
    public static AiTool read(String name, AiToolAudience audience, String description, String inputSchema,
            String labelKey, AiTaskPermission permission, Body body) {
        return new Simple(name, audience, AiToolRisk.READ, description, inputSchema, labelKey, permission, body,
                (context, arguments) -> new AiToolSummary(labelKey, List.of()));
    }

    /** 변경 도구(관리자 전용). 관리자가 [실행]을 누른 뒤에만 실행된다. */
    public static AiTool write(String name, String description, String inputSchema, String labelKey,
            AiTaskPermission permission, BiFunction<AiToolContext, Map<String, Object>, AiToolSummary> describe,
            Body body) {
        return new Simple(name, AiToolAudience.ADMIN, AiToolRisk.WRITE, description, inputSchema, labelKey,
                permission, body, describe);
    }

    private record Simple(String name, AiToolAudience audience, AiToolRisk risk, String description,
            String inputSchema, String labelKey, AiTaskPermission permission, Body body,
            BiFunction<AiToolContext, Map<String, Object>, AiToolSummary> summary) implements AiTool {

        @Override
        public String execute(AiToolContext context, Map<String, Object> arguments) {
            return body.run(context, arguments);
        }

        @Override
        public AiToolSummary describe(AiToolContext context, Map<String, Object> arguments) {
            return summary.apply(context, arguments);
        }
    }
}
