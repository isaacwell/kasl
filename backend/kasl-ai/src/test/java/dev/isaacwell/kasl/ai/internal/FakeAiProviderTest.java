package dev.isaacwell.kasl.ai.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.AiKeyScope;
import dev.isaacwell.kasl.ai.AiMessage;
import dev.isaacwell.kasl.ai.AiProviderRequest;
import dev.isaacwell.kasl.ai.AiProviderResponse;
import dev.isaacwell.kasl.ai.AiTask;
import dev.isaacwell.kasl.ai.AiToolCall;
import dev.isaacwell.kasl.ai.AiToolResult;
import dev.isaacwell.kasl.ai.AiToolSpec;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 가짜 공급자: 바깥으로 보내지 않고 정해진 답을 낸다.
 */
class FakeAiProviderTest {

    @Nested
    @DisplayName("generate 테스트")
    class GenerateTest {

        @Test
        @DisplayName("구조화 출력을 받는 코어 작업 모두에 스키마에 맞는 답을 낸다")
        void generate_builtinTaskSchemas_returnsConformingJson() {
            // Given
            FakeAiProvider provider = new FakeAiProvider();
            List<AiTask> structured = BuiltinTasks.all()
                    .stream()
                    .filter(task -> task.outputSchema() != null)
                    .toList();

            // When
            List<String> violations = structured.stream()
                    .map(task -> {
                        String schema = String.valueOf(task.outputSchema());
                        AiProviderResponse response = provider.generate(new AiProviderRequest("fake-model", task
                                .system(), List.of(AiMessage.user("입력")), schema, 100, null, Duration.ofSeconds(1)));
                        return AiSchemas.violation(AiSchemas.load(schema), response.text())
                                .map(violation -> task.key() + ": " + violation)
                                .orElse("");
                    })
                    .filter(violation -> !violation.isEmpty())
                    .toList();

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("글로 답하는 요청에는 실제 AI의 답이 아님을 알 수 있는 글을 낸다")
        void generate_textRequest_returnsMarkedText() {
            // Given
            FakeAiProvider provider = new FakeAiProvider();

            // When
            AiProviderResponse response = provider.generate(new AiProviderRequest("fake-model", "시스템", List.of(AiMessage
                    .user("입력")), null, 100, null, Duration.ofSeconds(1)));

            // Then: 꾸밈 없는 글이다(대화의 답에 "<p>"가 글자로 보이지 않게)
            assertThat(response.text()).isEqualTo(FakeAiProvider.TEXT);
        }

        @Test
        @DisplayName("각본(/tool 이름 인자)이 있고 그 도구가 요청에 실려 있으면 그 도구를 부르겠다고 답한다")
        void generate_toolScript_returnsToolUse() {
            // Given
            FakeAiProvider provider = new FakeAiProvider();
            AiToolSpec tool = new AiToolSpec("hide_post", "글을 숨긴다", "{\"type\":\"object\"}");

            // When
            AiProviderResponse response = provider.generate(new AiProviderRequest("fake-model", "시스템", List.of(AiMessage
                    .user("이 글을 숨겨 주세요 /tool hide_post {\"id\":3}")), null, 100, null, Duration.ofSeconds(1), List
                            .of(tool),
                    AiKeyScope.ADMIN));

            // Then
            assertThat(List.of(response.stopReason()
                    .name(),
                    response.toolCalls()
                            .getFirst()
                            .name(),
                    response.toolCalls()
                            .getFirst()
                            .arguments()))
                    .containsExactly("TOOL_USE", "hide_post", "{\"id\":3}");
        }

        @Test
        @DisplayName("요청에 없는 도구를 가리키는 각본은 따르지 않고 정해진 글로 답한다")
        void generate_toolScriptForUnknownTool_returnsText() {
            // Given
            FakeAiProvider provider = new FakeAiProvider();

            // When
            AiProviderResponse response = provider.generate(new AiProviderRequest("fake-model", "시스템", List.of(AiMessage
                    .user("/tool hide_post {\"id\":3}")), null, 100, null, Duration.ofSeconds(1)));

            // Then
            assertThat(List.of(response.stopReason()
                    .name(),
                    Integer.toString(response.toolCalls()
                            .size())))
                    .containsExactly("COMPLETE", "0");
        }

        @Test
        @DisplayName("도구 결과를 돌려받은 차례에는 결과를 덧붙인 글로 답한다")
        void generate_afterToolResult_repliesWithResult() {
            // Given
            FakeAiProvider provider = new FakeAiProvider();
            List<AiMessage> messages = List.of(AiMessage.user("/tool hide_post {\"id\":3}"),
                    AiMessage.assistant("", List
                            .of(new AiToolCall("call-1", "hide_post", "{\"id\":3}"))),
                    AiMessage.toolResults(List.of(
                            new AiToolResult("call-1", "숨겼습니다", false))));

            // When
            AiProviderResponse response = provider.generate(new AiProviderRequest("fake-model", "시스템", messages, null,
                    100, null, Duration.ofSeconds(1)));

            // Then
            assertThat(response.text()).isEqualTo(FakeAiProvider.TEXT + " " + FakeAiProvider.TOOL_RESULT_PREFIX
                    + "숨겼습니다");
        }
    }
}
