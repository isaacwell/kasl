package dev.isaacwell.kasl.ai.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.isaacwell.kasl.ai.AiApiKeys;
import dev.isaacwell.kasl.ai.AiImage;
import dev.isaacwell.kasl.ai.AiKeyScope;
import dev.isaacwell.kasl.ai.AiMessage;
import dev.isaacwell.kasl.ai.AiProviderException;
import dev.isaacwell.kasl.ai.AiProviderRequest;
import dev.isaacwell.kasl.ai.AiProviderResponse;
import dev.isaacwell.kasl.ai.AiProviderSettings;
import dev.isaacwell.kasl.ai.AiStopReason;
import dev.isaacwell.kasl.ai.AiToolCall;
import dev.isaacwell.kasl.ai.AiToolResult;
import dev.isaacwell.kasl.ai.AiToolSpec;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * OpenAI 공급자(공식 Java SDK)의 요청·응답 모양과 재시도 규칙. SDK의 기본 주소를 로컬 HTTP 서버로 바꿔 확인한다: <b>실제 API는 부르지 않는다</b>. 키는 지어낸 값이다.
 */
class OpenAiProviderTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String ADMIN_KEY = "test-admin-key-not-real";

    private static final String VISITOR_KEY = "test-visitor-key-not-real";

    private static final String SCHEMA = "{\"type\":\"object\",\"properties\":{\"title\":{\"type\":\"string\"}},"
            + "\"required\":[\"title\"],\"additionalProperties\":false}";

    private static final String OK_RESPONSE = """
            {"id":"chatcmpl-test","object":"chat.completion","created":1,"model":"test-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":"답한 글","refusal":null},"finish_reason":"stop"}],
             "usage":{"prompt_tokens":90,"completion_tokens":25,"total_tokens":115}}
            """;

    private static final AiToolSpec SPEC = new AiToolSpec("lookup", "찾는다", "{\"type\":\"object\",\"properties\":{"
            + "\"word\":{\"type\":\"string\"}},\"required\":[\"word\"],\"additionalProperties\":false}");

    private static AiProviderRequest createRequest(@Nullable String schema, @Nullable String effort,
            List<AiImage> images) {
        return new AiProviderRequest("test-model", "시스템 지시", List.of(AiMessage.user("사용자 글", images)), schema, 800,
                effort, Duration.ofSeconds(5));
    }

    private static AiProviderRequest createToolRequest() {
        List<AiToolCall> calls = List.of(new AiToolCall("call_1", "lookup", "{\"word\":\"가\"}"), new AiToolCall(
                "call_2", "lookup", "{\"word\":\"나\"}"));
        List<AiMessage> messages = List.of(AiMessage.user("찾아 줘"), AiMessage.assistant("", calls), AiMessage
                .toolResults(List.of(new AiToolResult("call_1", "결과 가", false), new AiToolResult("call_2", "실패",
                        true))));
        return new AiProviderRequest("test-model", "시스템", messages, null, 500, null, Duration.ofSeconds(5), List.of(
                SPEC), AiKeyScope.VISITOR);
    }

    private static AiProviderRequest createTimedRequest(Duration timeout) {
        return new AiProviderRequest("test-model", null, List.of(AiMessage.user("글")), null, 100, null, timeout);
    }

    private static OpenAiProvider createProvider(ProviderStub stub, int maxRetries) {
        // 지어낸 키와 오류 본문에 되돌아온 글이 테스트의 로그 어디에도 나오지 않아야 한다
        LogLeakMarkers.register(ADMIN_KEY, VISITOR_KEY, "echo of user text 1234");
        return new OpenAiProvider(new AiProviderSettings(stub.baseUrl(), AiApiKeys.of(Map.of(AiKeyScope.ADMIN,
                ADMIN_KEY, AiKeyScope.VISITOR, VISITOR_KEY)), maxRetries));
    }

    private static JsonNode sentBody(ProviderStub stub) {
        return JSON.readTree(stub.received()
                .getFirst()
                .body());
    }

    @Nested
    @DisplayName("generate 요청 모양 테스트")
    class RequestShapeTest {

        @Test
        @DisplayName("Chat Completions의 주소로 그 쓰임의 Bearer 키를 붙여 보낸다")
        void generate_anyRequest_postsWithBearerKey() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                ProviderStub.Received received = stub.received()
                        .getFirst();
                assertThat(List.of(received.method(), received.path(), String.valueOf(received
                        .authorizationHeader()))).containsExactly("POST", "/v1/chat/completions", "Bearer "
                                + ADMIN_KEY);
            }
        }

        @Test
        @DisplayName("시스템 프롬프트는 system 메시지로, 보관은 끄고(store: false) 출력 상한을 붙여 보낸다")
        void generate_textRequest_sendsChatShape() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                JsonNode body = sentBody(stub);
                assertThat(List.of(body.at("/model")
                        .asString(),
                        body.at("/store")
                                .toString(),
                        body.at("/max_completion_tokens")
                                .toString(),
                        body.at("/messages/0/role")
                                .asString(),
                        body.at("/messages/0/content")
                                .asString(),
                        body.at("/messages/1/role")
                                .asString(),
                        body.at("/messages/1/content/0/text")
                                .asString()))
                        .containsExactly("test-model", "false", "800", "system", "시스템 지시", "user", "사용자 글");
            }
        }

        @Test
        @DisplayName("구조화 출력은 strict json_schema로, 추론 강도는 reasoning_effort로 보낸다")
        void generate_schemaAndEffort_sendsResponseFormat() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(SCHEMA, "low", List.of()));

                // Then
                JsonNode body = sentBody(stub);
                assertThat(List.of(body.at("/reasoning_effort")
                        .asString(),
                        body.at("/response_format/type")
                                .asString(),
                        body.at("/response_format/json_schema/strict")
                                .toString(),
                        body.at("/response_format/json_schema/schema/required/0")
                                .asString()))
                        .containsExactly("low", "json_schema", "true", "title");
            }
        }

        @Test
        @DisplayName("이미지는 data URL로 보낸다")
        void generate_imageRequest_sendsDataUrl() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);
                AiImage image = AiImage.of("image/png", new byte[]{1, 2, 3});

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of(image)));

                // Then
                assertThat(sentBody(stub).at("/messages/1/content/1/image_url/url")
                        .asString()).isEqualTo("data:image/png;base64,AQID");
            }
        }

        @Test
        @DisplayName("도구는 function으로, 도구를 부른 메시지는 tool_calls로, 결과는 호출마다 tool 메시지로 보낸다(방문자 키)")
        void generate_toolRequest_sendsFunctionShape() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createToolRequest());

                // Then
                JsonNode body = sentBody(stub);
                assertThat(List.of(body.at("/tools/0/type")
                        .asString(),
                        body.at("/tools/0/function/name")
                                .asString(),
                        body.at("/tools/0/function/parameters/type")
                                .asString(),
                        body.at("/messages/2/role")
                                .asString(),
                        Integer.toString(body.at("/messages/2/tool_calls")
                                .size()),
                        body.at("/messages/3/role")
                                .asString(),
                        body.at("/messages/4/tool_call_id")
                                .asString(),
                        Integer.toString(body.at("/messages")
                                .size()),
                        String.valueOf(stub.received()
                                .getFirst()
                                .authorizationHeader())))
                        .containsExactly("function", "lookup", "object", "assistant", "2", "tool", "call_2", "5",
                                "Bearer " + VISITOR_KEY);
            }
        }
    }

    @Nested
    @DisplayName("generate 응답 해석 테스트")
    class ResponseTest {

        @Test
        @DisplayName("응답의 글과 토큰 수를 읽는다")
        void generate_okResponse_readsTextAndTokens() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                AiProviderResponse response = createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(response).isEqualTo(new AiProviderResponse("답한 글", AiStopReason.COMPLETE, 90, 25));
            }
        }

        @Test
        @DisplayName("message.refusal이 있으면 거절로 돌려준다")
        void generate_refusal_returnsRefusal() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200,
                        """
                                {"id":"c","object":"chat.completion","created":1,"model":"m",
                                 "choices":[{"index":0,"finish_reason":"stop","message":{"role":"assistant","content":null,"refusal":"안 됩니다"}}],
                                 "usage":{"prompt_tokens":10,"completion_tokens":1,"total_tokens":11}}""");

                // When
                AiProviderResponse response = createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(response.stopReason()).isEqualTo(AiStopReason.REFUSAL);
            }
        }

        @Test
        @DisplayName("tool_calls로 끝난 응답에서 병렬 호출 모두를 읽는다")
        void generate_toolCalls_readsAllCalls() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200,
                        """
                                {"id":"c","object":"chat.completion","created":1,"model":"m",
                                 "choices":[{"index":0,"finish_reason":"tool_calls","message":{"role":"assistant","content":null,
                                 "refusal":null,"tool_calls":[
                                 {"id":"call_a","type":"function","function":{"name":"lookup","arguments":"{\\"word\\":\\"가\\"}"}},
                                 {"id":"call_b","type":"function","function":{"name":"lookup","arguments":"{\\"word\\":\\"나\\"}"}}]}}],
                                 "usage":{"prompt_tokens":10,"completion_tokens":5,"total_tokens":15}}""");

                // When
                AiProviderResponse called = createProvider(stub, 0).generate(createToolRequest());

                // Then
                assertThat(List.of(called.stopReason()
                        .name(),
                        Integer.toString(called.toolCalls()
                                .size()),
                        called.toolCalls()
                                .get(1)
                                .id(),
                        called.toolCalls()
                                .get(1)
                                .arguments()))
                        .containsExactly("TOOL_USE", "2", "call_b", "{\"word\":\"나\"}");
            }
        }

        @Test
        @DisplayName("finish_reason이 length면 잘린 응답이고 도구 호출은 버린다")
        void generate_length_returnsMaxTokensWithoutCalls() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200,
                        """
                                {"id":"c","object":"chat.completion","created":1,"model":"m",
                                 "choices":[{"index":0,"finish_reason":"length","message":{"role":"assistant","content":"앞부분",
                                 "refusal":null,"tool_calls":[{"id":"call_a","type":"function","function":{"name":"lookup","arguments":"{}"}}]}}],
                                 "usage":{"prompt_tokens":10,"completion_tokens":5,"total_tokens":15}}""");

                // When
                AiProviderResponse cut = createProvider(stub, 0).generate(createToolRequest());

                // Then
                assertThat(List.of(cut.stopReason()
                        .name(),
                        Integer.toString(cut.toolCalls()
                                .size())))
                        .containsExactly("MAX_TOKENS", "0");
            }
        }

        @Test
        @DisplayName("usage에 토큰 수가 없으면 읽지 못한 응답(MALFORMED)이다")
        void generate_missingUsage_failsMalformed() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200,
                        """
                                {"id":"c","object":"chat.completion","created":1,"model":"m",
                                 "choices":[{"index":0,"finish_reason":"stop","message":{"role":"assistant","content":"글","refusal":null}}]}""");
                OpenAiProvider provider = createProvider(stub, 0);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(failure.kind()).isEqualTo(AiProviderException.Kind.MALFORMED);
            }
        }
    }

    @Nested
    @DisplayName("generate 실패와 재시도 테스트")
    class FailureTest {

        @Test
        @DisplayName("5xx는 다시 보낸다(SDK의 재시도는 끄고 게이트웨이의 규칙으로)")
        void generate_serverErrorThenOk_retries() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(502, "{}", Map.of("retry-after", "0"));
                stub.reply(200, OK_RESPONSE);

                // When
                AiProviderResponse response = createProvider(stub, 2).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(List.of(response.text(), String.valueOf(stub.received()
                        .size()))).containsExactly("답한 글", "2");
            }
        }

        @Test
        @DisplayName("시간 제한을 넘긴 요청은 다시 보내지 않는다")
        void generate_slowResponse_timesOutWithoutResend() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.slowReply(200, OK_RESPONSE, 3_000);
                stub.reply(200, OK_RESPONSE);
                OpenAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createTimedRequest(Duration.ofMillis(500))));

                // Then
                assertThat(List.of(failure.kind()
                        .name(),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("TIMEOUT", "1");
            }
        }

        @Test
        @DisplayName("머리만 보내고 본문에서 멈춘 응답도 시도 전체의 시간 제한에 끝난다")
        void generate_stalledBody_timesOut() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.stalledReply(200, "{\"id\":\"c\",");
                OpenAiProvider provider = createProvider(stub, 0);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createTimedRequest(Duration.ofMillis(800))));

                // Then
                assertThat(failure.kind()).isEqualTo(AiProviderException.Kind.TIMEOUT);
            }
        }

        @Test
        @DisplayName("응답을 받다가 연결이 끊긴 요청은 다시 보내지 않는다(이미 과금됐을 수 있다)")
        void generate_brokenBody_isNotResent() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.brokenReply(200, "{\"id\":\"m\",");
                stub.reply(200, OK_RESPONSE);
                OpenAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createTimedRequest(Duration.ofSeconds(5))));

                // Then
                assertThat(List.of(String.valueOf(failure.retryable()),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("false", "1");
            }
        }

        @Test
        @DisplayName("연결하지 못한 요청은 다시 보내도 되는 실패다(공급자가 받지 않았다)")
        void generate_connectionRefused_isRetryable() {
            // Given
            ProviderStub stub = new ProviderStub();
            OpenAiProvider provider = createProvider(stub, 0);
            stub.close();

            // When
            AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                    createTimedRequest(Duration.ofSeconds(5))));

            // Then
            assertThat(failure.retryable()).isTrue();
        }

        @Test
        @DisplayName("리다이렉트를 따르지 않는다")
        void generate_redirect_isNotFollowed() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(307, "", Map.of("location", stub.baseUrl() + "/elsewhere"));
                stub.reply(200, OK_RESPONSE);
                OpenAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(List.of(failure.kind()
                        .name(),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("REJECTED", "1");
            }
        }

        @Test
        @DisplayName("받지 않은 요청(400)은 다시 보내지 않고 오류 본문을 예외 메시지에 옮기지 않는다")
        void generate_badRequest_rejectsWithoutBody() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(400,
                        "{\"error\":{\"message\":\"echo of user text 1234\",\"type\":\"invalid_request_error\"}}");
                OpenAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(List.of(failure.kind()
                        .name(),
                        String.valueOf(String.valueOf(failure.getMessage())
                                .contains("echo")),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("REJECTED", "false", "1");
            }
        }

        @Test
        @DisplayName("insufficient_quota의 429는 그 키의 사용 한도(QUOTA)이고 다시 보내지 않는다")
        void generate_insufficientQuota_failsQuota() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(429, """
                        {"error":{"message":"x","type":"insufficient_quota","code":"insufficient_quota"}}""", Map.of(
                        "retry-after", "0"));
                OpenAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(List.of(failure.kind()
                        .name(),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("QUOTA", "1");
            }
        }

        @Test
        @DisplayName("retry-after가 없는 요청 수 제한의 429는 다시 보내지 않는다")
        void generate_rateLimitWithoutRetryAfter_doesNotRetry() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(429,
                        "{\"error\":{\"message\":\"x\",\"type\":\"requests\",\"code\":\"rate_limit_exceeded\"}}");
                stub.reply(200, OK_RESPONSE);
                OpenAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(List.of(failure.kind()
                        .name(),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("UNAVAILABLE", "1");
            }
        }
    }
}
