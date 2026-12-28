package dev.isaacwell.kasl.ai.anthropic;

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
 * Anthropic 공급자(공식 Java SDK)의 요청·응답 모양과 재시도 규칙. SDK의 기본 주소를 로컬 HTTP 서버로 바꿔 확인한다: <b>실제 API는 부르지 않는다</b>. 키는 지어낸 값이다.
 */
class AnthropicAiProviderTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String ADMIN_KEY = "test-admin-key-not-real";

    private static final String VISITOR_KEY = "test-visitor-key-not-real";

    private static final String SCHEMA = "{\"type\":\"object\",\"properties\":{\"title\":{\"type\":\"string\"}},"
            + "\"required\":[\"title\"],\"additionalProperties\":false}";

    private static final String OK_RESPONSE = """
            {"id":"msg_test","type":"message","role":"assistant","model":"test-model",
             "content":[{"type":"thinking","thinking":"","signature":"sig"},{"type":"text","text":"첫 문장. "},
             {"type":"text","text":"둘째 문장."}],
             "stop_reason":"end_turn",
             "usage":{"input_tokens":120,"cache_creation_input_tokens":30,"cache_read_input_tokens":50,"output_tokens":40}}
            """;

    private static final AiToolSpec SPEC = new AiToolSpec("lookup", "찾는다", "{\"type\":\"object\",\"properties\":{"
            + "\"word\":{\"type\":\"string\"}},\"required\":[\"word\"],\"additionalProperties\":false}");

    private static AiProviderRequest createRequest(@Nullable String schema, @Nullable String effort,
            List<AiImage> images) {
        return new AiProviderRequest("test-model", "시스템 지시", List.of(AiMessage.user("사용자 글", images)), schema, 800,
                effort, Duration.ofSeconds(5));
    }

    private static AiProviderRequest createVisitorRequest() {
        return new AiProviderRequest("test-model", "시스템 지시", List.of(AiMessage.user("방문자 질문")), null, 800, null,
                Duration.ofSeconds(5), List.of(), AiKeyScope.VISITOR);
    }

    private static AiProviderRequest createToolRequest() {
        List<AiToolCall> calls = List.of(new AiToolCall("call_1", "lookup", "{\"word\":\"가\"}"), new AiToolCall(
                "call_2", "lookup", "{\"word\":\"나\"}"));
        List<AiMessage> messages = List.of(AiMessage.user("찾아 줘"), AiMessage.assistant("", calls), AiMessage
                .toolResults(List.of(new AiToolResult("call_1", "결과 가", false), new AiToolResult("call_2", "실패",
                        true))));
        return new AiProviderRequest("test-model", "시스템", messages, null, 500, null, Duration.ofSeconds(5), List.of(
                SPEC), AiKeyScope.ADMIN);
    }

    private static AiProviderRequest createTimedRequest(Duration timeout) {
        return new AiProviderRequest("test-model", null, List.of(AiMessage.user("글")), null, 100, null, timeout);
    }

    private static AnthropicAiProvider createProvider(ProviderStub stub, int maxRetries) {
        // 지어낸 키와 오류 본문에 되돌아온 글이 테스트의 로그 어디에도 나오지 않아야 한다
        LogLeakMarkers.register(ADMIN_KEY, VISITOR_KEY, "echo of user text 1234");
        return new AnthropicAiProvider(new AiProviderSettings(stub.baseUrl(), AiApiKeys.of(Map.of(AiKeyScope.ADMIN,
                ADMIN_KEY, AiKeyScope.VISITOR, VISITOR_KEY)), maxRetries));
    }

    private static JsonNode sentBody(ProviderStub stub, int index) {
        return JSON.readTree(stub.received()
                .get(index)
                .body());
    }

    @Nested
    @DisplayName("generate 요청 모양 테스트")
    class RequestShapeTest {

        @Test
        @DisplayName("Messages API의 주소로 관리자 키와 API 버전 헤더를 붙여 보낸다(SDK 3.x는 키를 Authorization: Bearer로 보낸다)")
        void generate_adminRequest_postsToMessagesWithAdminKey() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                ProviderStub.Received received = stub.received()
                        .getFirst();
                assertThat(List.of(received.method(), received.path(), String.valueOf(received.authorizationHeader()),
                        String.valueOf(received.versionHeader() != null))).containsExactly("POST", "/v1/messages",
                                "Bearer " + ADMIN_KEY, "true");
            }
        }

        @Test
        @DisplayName("방문자 AI의 요청은 방문자 키로 보낸다")
        void generate_visitorRequest_usesVisitorKey() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createVisitorRequest());

                // Then
                assertThat(stub.received()
                        .getFirst()
                        .authorizationHeader()).isEqualTo("Bearer " + VISITOR_KEY);
            }
        }

        @Test
        @DisplayName("모델, 출력 상한, 시스템 프롬프트, 사용자 글을 Messages API의 모양으로 보낸다")
        void generate_textRequest_sendsMessagesShape() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                JsonNode body = sentBody(stub, 0);
                assertThat(List.of(body.at("/model")
                        .asString(),
                        body.at("/max_tokens")
                                .toString(),
                        body.at("/system")
                                .asString(),
                        body.at("/messages/0/role")
                                .asString(),
                        body.at("/messages/0/content/0/type")
                                .asString(),
                        body.at("/messages/0/content/0/text")
                                .asString()))
                        .containsExactly("test-model", "800", "시스템 지시", "user", "text", "사용자 글");
            }
        }

        @Test
        @DisplayName("샘플링 값, thinking, 도구, 서버 측 대체 모델은 보내지 않는다")
        void generate_textRequest_omitsSamplingThinkingToolsAndFallbacks() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(sentBody(stub, 0).propertyNames()).containsExactlyInAnyOrder("model", "max_tokens",
                        "system", "messages");
            }
        }

        @Test
        @DisplayName("구조화 출력과 추론 강도는 output_config에 넣는다")
        void generate_schemaAndEffort_sendsOutputConfig() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createRequest(SCHEMA, "low", List.of()));

                // Then
                JsonNode config = sentBody(stub, 0).at("/output_config");
                assertThat(List.of(config.at("/effort")
                        .asString(),
                        config.at("/format/type")
                                .asString(),
                        config.at("/format/schema/required/0")
                                .asString()))
                        .containsExactly("low", "json_schema", "title");
            }
        }

        @Test
        @DisplayName("이미지는 base64 블록으로 글 앞에 넣는다")
        void generate_imageRequest_sendsBase64ImageBeforeText() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);
                AiImage image = AiImage.of("image/png", new byte[]{1, 2, 3});

                // When
                createProvider(stub, 0).generate(createRequest(null, null, List.of(image)));

                // Then
                JsonNode content = sentBody(stub, 0).at("/messages/0/content");
                assertThat(List.of(content.at("/0/type")
                        .asString(),
                        content.at("/0/source/type")
                                .asString(),
                        content.at("/0/source/media_type")
                                .asString(),
                        content.at("/0/source/data")
                                .asString(),
                        content.at("/1/type")
                                .asString()))
                        .containsExactly("image", "base64", "image/png", "AQID", "text");
            }
        }

        @Test
        @DisplayName("도구 정의는 input_schema로, 도구를 부른 메시지는 tool_use 블록으로 보낸다(빈 글 블록 없음)")
        void generate_toolRequest_sendsToolUseBlocks() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createToolRequest());

                // Then
                JsonNode body = sentBody(stub, 0);
                assertThat(List.of(body.at("/tools/0/name")
                        .asString(),
                        body.at("/tools/0/input_schema/type")
                                .asString(),
                        body.at("/tools/0/input_schema/required/0")
                                .asString(),
                        body.at("/messages/1/role")
                                .asString(),
                        Integer.toString(body.at("/messages/1/content")
                                .size()),
                        body.at("/messages/1/content/0/type")
                                .asString(),
                        body.at("/messages/1/content/1/input/word")
                                .asString()))
                        .containsExactly("lookup", "object", "word", "assistant", "2", "tool_use", "나");
            }
        }

        @Test
        @DisplayName("병렬 호출의 결과는 사용자 메시지 하나에 tool_result 블록으로 모아 보내고 실패는 is_error를 붙인다")
        void generate_parallelResults_sendsOneUserMessage() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                createProvider(stub, 0).generate(createToolRequest());

                // Then
                JsonNode results = sentBody(stub, 0).at("/messages/2");
                assertThat(List.of(results.at("/role")
                        .asString(),
                        Integer.toString(results.at("/content")
                                .size()),
                        results.at("/content/0/type")
                                .asString(),
                        results.at("/content/0/tool_use_id")
                                .asString(),
                        results.at("/content/1/is_error")
                                .toString()))
                        .containsExactly("user", "2", "tool_result", "call_1", "true");
            }
        }
    }

    @Nested
    @DisplayName("generate 응답 해석 테스트")
    class ResponseTest {

        @Test
        @DisplayName("응답의 글 블록만 이어 붙이고 토큰 수는 캐시 토큰까지 더한다")
        void generate_okResponse_joinsTextAndSumsTokens() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, OK_RESPONSE);

                // When
                AiProviderResponse response = createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(response).isEqualTo(new AiProviderResponse("첫 문장. 둘째 문장.", AiStopReason.COMPLETE, 200, 40));
            }
        }

        @Test
        @DisplayName("stop_reason이 refusal이면 거절로 돌려준다")
        void generate_refusalResponse_returnsRefusal() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, """
                        {"id":"m","type":"message","role":"assistant","model":"test-model","content":[],
                         "stop_reason":"refusal","stop_details":{"type":"refusal","category":"cyber"},
                         "usage":{"input_tokens":10,"output_tokens":0}}
                        """);

                // When
                AiProviderResponse response = createProvider(stub, 0).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(response.stopReason()).isEqualTo(AiStopReason.REFUSAL);
            }
        }

        @Test
        @DisplayName("tool_use 중단 응답에서 병렬 호출 모두와 글을 읽는다")
        void generate_toolUseResponse_readsAllCalls() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, """
                        {"id":"m","type":"message","role":"assistant","model":"test-model",
                         "content":[{"type":"text","text":"찾아 보겠습니다."},
                         {"type":"tool_use","id":"toolu_1","name":"lookup","input":{"word":"가"}},
                         {"type":"tool_use","id":"toolu_2","name":"lookup","input":{"word":"나"}}],
                         "stop_reason":"tool_use","usage":{"input_tokens":10,"output_tokens":5}}""");

                // When
                AiProviderResponse parsed = createProvider(stub, 0).generate(createToolRequest());

                // Then
                assertThat(List.of(parsed.stopReason()
                        .name(), parsed.text(),
                        Integer.toString(parsed.toolCalls()
                                .size()),
                        parsed.toolCalls()
                                .get(1)
                                .id(),
                        parsed.toolCalls()
                                .get(1)
                                .arguments()))
                        .containsExactly("TOOL_USE", "찾아 보겠습니다.", "2", "toolu_2", "{\"word\":\"나\"}");
            }
        }

        @Test
        @DisplayName("max_tokens로 잘린 응답의 도구 호출은 버린다")
        void generate_truncatedResponse_dropsCalls() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, """
                        {"id":"m","type":"message","role":"assistant","model":"test-model",
                         "content":[{"type":"tool_use","id":"toolu_1","name":"lookup","input":{"word":"가"}}],
                         "stop_reason":"max_tokens","usage":{"input_tokens":10,"output_tokens":5}}""");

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
        @DisplayName("쓴 토큰 수가 없는 응답은 읽지 못한 응답(MALFORMED)이다")
        void generate_unexpectedResponse_failsMalformed() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(200, "{\"unexpected\":true}");
                AnthropicAiProvider provider = createProvider(stub, 0);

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
                stub.reply(503, "{}", Map.of("retry-after", "0"));
                stub.reply(200, OK_RESPONSE);

                // When
                AiProviderResponse response = createProvider(stub, 2).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(List.of(response.text(), String.valueOf(stub.received()
                        .size()))).containsExactly("첫 문장. 둘째 문장.", "2");
            }
        }

        @Test
        @DisplayName("시간 제한을 넘긴 요청은 다시 보내지 않는다(이미 과금됐을 수 있다)")
        void generate_slowResponse_timesOutWithoutResend() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.slowReply(200, OK_RESPONSE, 3_000);
                stub.reply(200, OK_RESPONSE);
                AnthropicAiProvider provider = createProvider(stub, 2);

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
                stub.stalledReply(200, "{\"id\":\"m\",");
                AnthropicAiProvider provider = createProvider(stub, 0);

                // When
                long started = System.nanoTime();
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createTimedRequest(Duration.ofMillis(800))));
                long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

                // Then
                assertThat(List.of(failure.kind()
                        .name(), String.valueOf(elapsedMillis < 10_000))).containsExactly("TIMEOUT", "true");
            }
        }

        @Test
        @DisplayName("응답을 받다가 연결이 끊긴 요청은 다시 보내지 않는다(이미 과금됐을 수 있다)")
        void generate_brokenBody_isNotResent() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.brokenReply(200, "{\"id\":\"m\",");
                stub.reply(200, OK_RESPONSE);
                AnthropicAiProvider provider = createProvider(stub, 2);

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
            AnthropicAiProvider provider = createProvider(stub, 0);
            stub.close();

            // When
            AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                    createTimedRequest(Duration.ofSeconds(5))));

            // Then
            assertThat(failure.retryable()).isTrue();
        }

        @Test
        @DisplayName("리다이렉트를 따르지 않는다(키가 든 요청이 다른 주소로 가지 않게)")
        void generate_redirect_isNotFollowed() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(307, "", Map.of("location", stub.baseUrl() + "/elsewhere"));
                stub.reply(200, OK_RESPONSE);
                AnthropicAiProvider provider = createProvider(stub, 2);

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
                        """
                                {"type":"error","error":{"type":"invalid_request_error","message":"echo of user text 1234"}}""");
                AnthropicAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(List.of(failure.kind()
                        .name(),
                        String.valueOf(String.valueOf(failure.getMessage())
                                .contains("echo")),
                        String.valueOf(failure.getCause() == null), String.valueOf(stub
                                .received()
                                .size())))
                        .containsExactly("REJECTED", "false", "true", "1");
            }
        }

        @Test
        @DisplayName("402(결제 문제)는 그 키의 사용 한도(QUOTA)다")
        void generate_paymentRequired_failsQuota() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(402, "{\"type\":\"error\",\"error\":{\"type\":\"billing_error\",\"message\":\"x\"}}");
                AnthropicAiProvider provider = createProvider(stub, 2);

                // When
                AiProviderException failure = catchThrowableOfType(AiProviderException.class, () -> provider.generate(
                        createRequest(null, null, List.of())));

                // Then
                assertThat(failure.kind()).isEqualTo(AiProviderException.Kind.QUOTA);
            }
        }

        @Test
        @DisplayName("retry-after 없는 429(지출 한도)는 그 키의 사용 한도(QUOTA)이고 다시 보내지 않는다")
        void generate_spendLimit_failsQuotaWithoutRetry() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(429, """
                        {"type":"error","error":{"type":"rate_limit_error","message":"x",
                         "details":{"error_code":"enforced_spend_limit_reached"}}}""");
                AnthropicAiProvider provider = createProvider(stub, 2);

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
        @DisplayName("retry-after가 있는 429(요청 수 제한)는 기다렸다가 다시 보낸다")
        void generate_rateLimitWithRetryAfter_retries() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(429, "{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\",\"message\":\"x\"}}", Map
                        .of("retry-after", "0"));
                stub.reply(200, OK_RESPONSE);

                // When
                AiProviderResponse response = createProvider(stub, 1).generate(createRequest(null, null, List.of()));

                // Then
                assertThat(List.of(response.stopReason()
                        .name(),
                        String.valueOf(stub.received()
                                .size())))
                        .containsExactly("COMPLETE", "2");
            }
        }

        @Test
        @DisplayName("x-should-retry: false인 5xx는 다시 보내지 않는다")
        void generate_shouldRetryFalse_doesNotRetry() {
            try (ProviderStub stub = new ProviderStub()) {
                // Given
                stub.reply(500, "{}", Map.of("x-should-retry", "false"));
                stub.reply(200, OK_RESPONSE);
                AnthropicAiProvider provider = createProvider(stub, 2);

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
