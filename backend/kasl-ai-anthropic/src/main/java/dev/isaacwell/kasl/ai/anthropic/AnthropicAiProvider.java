package dev.isaacwell.kasl.ai.anthropic;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.LogLevel;
import com.anthropic.core.ObjectMappers;
import com.anthropic.core.RequestOptions;
import com.anthropic.core.Timeout;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.PaymentRequiredException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.ToolUseBlockParam;
import com.anthropic.models.messages.Usage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import dev.isaacwell.kasl.ai.AiImage;
import dev.isaacwell.kasl.ai.AiKeyScope;
import dev.isaacwell.kasl.ai.AiMessage;
import dev.isaacwell.kasl.ai.AiProvider;
import dev.isaacwell.kasl.ai.AiProviderException.Kind;
import dev.isaacwell.kasl.ai.AiProviderException;
import dev.isaacwell.kasl.ai.AiProviderRequest;
import dev.isaacwell.kasl.ai.AiProviderResponse;
import dev.isaacwell.kasl.ai.AiProviderRetries;
import dev.isaacwell.kasl.ai.AiProviderSettings;
import dev.isaacwell.kasl.ai.AiStopReason;
import dev.isaacwell.kasl.ai.AiToolCall;
import dev.isaacwell.kasl.ai.AiToolResult;
import dev.isaacwell.kasl.ai.AiToolSpec;
import java.io.InterruptedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Anthropic(Claude) 공급자: 공식 Java SDK({@code com.anthropic:anthropic-java})로 Messages API를 부른다.
 *
 * <ul>
 * <li><b>요청</b>: 모델은 설정에서 온다(코드에 고정하지 않는다). 샘플링 값({@code temperature} 등)과 {@code thinking}은 보내지 않는다(요즘 모델은 거부하거나 스스로
 * 정한다). 추론 강도는 설정이 있을 때만 {@code output_config.effort}로, 구조화 출력은 {@code output_config.format}(JSON 스키마)으로 보낸다. 웹 검색 같은
 * 서버 도구와 서버 측 대체 모델(fallbacks)은 넣지 않는다.
 * <li><b>키</b>: 쓰임(관리자·회원·방문자)마다 클라이언트를 따로 만든다. 요청의 {@link AiProviderRequest#keyScope()} 키를 쓴다. SDK 3.x는 API 키를
 * {@code Authorization: Bearer} 머리로 보낸다(SDK의 기본 동작. 실제 API로는 확인하지 못했다).
 * <li><b>재시도</b>: SDK의 재시도를 끄고({@code maxRetries(0)}: SDK는 시간 초과도 다시 보낸다) {@link AiProviderRetries}로 다시 보낸다. 시간 제한은 시도
 * 하나의 전체(OkHttp의 호출 시간 제한)에 걸고, 리다이렉트를 따르지 않으며({@code RequestOptions.followRedirects(false)}), SDK의 기록을
 * 끈다({@code LogLevel.OFF}, 환경 변수 {@code ANTHROPIC_LOG}도 무시). SDK의 예외는 그대로 내보내지 않는다(메시지에 오류 응답의 본문이 들어 있을 수 있다): 상태 코드와
 * 오류 종류만 본다.
 * <li><b>사용 한도</b>: 402(결제 문제)와 지출 한도의 429({@code retry-after} 없음, 오류 코드 {@code enforced_spend_limit_reached})는
 * {@link Kind#QUOTA}다.
 * </ul>
 */
final class AnthropicAiProvider implements AiProvider {

    /** 설정에 적는 이름. */
    public static final String KEY = "anthropic";

    /** 공식 API 주소(SDK의 기본값). */
    public static final URI DEFAULT_BASE_URL = URI.create("https://api.anthropic.com");

    /** 연결의 시간 제한. 시도 전체의 시간 제한은 요청마다 준다. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private static final String SPEND_LIMIT = "enforced_spend_limit_reached";

    private final Map<AiKeyScope, AnthropicClient> clients;

    private final int maxRetries;

    /** 만든다. 쓰임마다 클라이언트를 하나씩 둔다. */
    public AnthropicAiProvider(AiProviderSettings settings) {
        URI base = settings.baseUrl() == null ? DEFAULT_BASE_URL : settings.baseUrl();
        Map<AiKeyScope, AnthropicClient> built = new EnumMap<>(AiKeyScope.class);
        for (AiKeyScope scope : AiKeyScope.values()) {
            settings.keys()
                    .find(scope)
                    .ifPresent(key -> built.put(scope, AnthropicOkHttpClient.builder()
                            .apiKey(key)
                            .baseUrl(trimSlash(base.toString()))
                            .maxRetries(0)
                            .logLevel(LogLevel.OFF)
                            .openTelemetry(false)
                            .build()));
        }
        this.clients = built;
        this.maxRetries = settings.maxRetries();
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public AiProviderResponse generate(AiProviderRequest request) {
        AnthropicClient client = clients.get(request.keyScope());
        if (client == null) {
            throw new IllegalStateException("이 용도(keyScope)의 API 키가 없습니다: " + request.keyScope()
                    .suffix());
        }
        MessageCreateParams params = toParams(request);
        RequestOptions options = RequestOptions.builder()
                .timeout(Timeout.builder()
                        .connect(CONNECT_TIMEOUT)
                        .read(request.timeout())
                        .write(request.timeout())
                        .request(request.timeout())
                        .build())
                .followRedirects(false)
                .build();
        Message message = AiProviderRetries.run(maxRetries, () -> call(client, params, options));
        return fromMessage(message);
    }

    private static Message call(AnthropicClient client, MessageCreateParams params, RequestOptions options) {
        try {
            return client.messages()
                    .create(params, options);
        } catch (AnthropicException e) {
            throw translate(e);
        }
    }

    /** SDK의 예외를 게이트웨이의 실패로 바꾼다. SDK 예외의 메시지(오류 응답의 본문이 들어 있을 수 있다)는 옮기지 않는다. */
    static AiProviderException translate(AnthropicException e) {
        if (!(e instanceof AnthropicServiceException) && timedOut(e)) {
            // 시간 초과(본문을 읽다가 끊긴 경우도): 공급자가 이미 처리했을 수 있어 다시 보내지 않는다.
            return new AiProviderException(Kind.TIMEOUT, "공급자가 시간 제한 안에 응답하지 않았습니다");
        }
        if (e instanceof PaymentRequiredException) {
            return new AiProviderException(Kind.QUOTA, "공급자가 결제 문제로 거절했습니다(402)");
        }
        if (e instanceof RateLimitException limit) {
            Optional<Duration> retryAfter = retryAfter(limit);
            boolean spendLimit = limit.errorCode()
                    .map(SPEND_LIMIT::equals)
                    .orElse(false);
            if (spendLimit || retryAfter.isEmpty()) {
                return new AiProviderException(Kind.QUOTA, "공급자가 사용 한도로 거절했습니다(429)");
            }
            return new AiProviderException(Kind.UNAVAILABLE, "공급자가 요청이 많다고 답했습니다(429)", !declined(limit),
                    retryAfter.get());
        }
        if (e instanceof AnthropicServiceException service) {
            int status = service.statusCode();
            String message = "공급자가 상태 코드 " + status + "로 답했습니다";
            if (status == 408 || status == 409 || status >= 500) {
                return new AiProviderException(Kind.UNAVAILABLE, message, !declined(service), retryAfter(service)
                        .orElse(null));
            }
            return new AiProviderException(Kind.REJECTED, message);
        }
        if (e instanceof AnthropicIoException) {
            if (AiProviderRetries.neverSent(e)) {
                return new AiProviderException(Kind.UNAVAILABLE, "공급자에 연결하지 못했습니다", true, null);
            }
            // 보낸 뒤에 끊겼다: 공급자가 이미 처리해 과금했을 수 있어 다시 보내지 않는다
            return new AiProviderException(Kind.UNAVAILABLE, "공급자의 답을 받기 전에 연결이 끊겼습니다");
        }
        if (e instanceof AnthropicInvalidDataException) {
            return new AiProviderException(Kind.MALFORMED, "응답의 형식이 예상과 다릅니다");
        }
        return new AiProviderException(Kind.UNAVAILABLE, "공급자를 호출하지 못했습니다: " + e.getClass()
                .getSimpleName());
    }

    private static boolean timedOut(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedIOException) {
                return true;
            }
        }
        return false;
    }

    private static boolean declined(AnthropicServiceException e) {
        return e.headers()
                .values("x-should-retry")
                .stream()
                .anyMatch("false"::equalsIgnoreCase);
    }

    private static Optional<Duration> retryAfter(AnthropicServiceException e) {
        for (String value : e.headers()
                .values("retry-after")) {
            try {
                long seconds = Long.parseLong(value.strip());
                if (seconds >= 0) {
                    return Optional.of(Duration.ofSeconds(seconds));
                }
            } catch (NumberFormatException ignored) {
                // 날짜 모양은 쓰지 않는다.
            }
        }
        return Optional.empty();
    }

    /** 내부 형식을 SDK의 요청으로 바꾼다. */
    static MessageCreateParams toParams(AiProviderRequest request) {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(request.model())
                .maxTokens(request.maxOutputTokens());
        if (request.system() != null) {
            params.system(request.system());
        }
        for (AiMessage message : request.messages()) {
            List<ContentBlockParam> content = new ArrayList<>();
            // 도구 결과는 한 메시지에 모두, 다른 내용보다 앞에 둔다.
            for (AiToolResult result : message.toolResults()) {
                ToolResultBlockParam.Builder block = ToolResultBlockParam.builder()
                        .toolUseId(result.callId())
                        .content(result.content());
                if (result.error()) {
                    block.isError(true);
                }
                content.add(ContentBlockParam.ofToolResult(block.build()));
            }
            // 이미지를 글보다 앞에 둔다.
            for (AiImage image : message.images()) {
                content.add(ContentBlockParam.ofImage(Base64ImageSource.builder()
                        .data(Base64.getEncoder()
                                .encodeToString(image.data()))
                        .mediaType(Base64ImageSource.MediaType.of(image.mediaType()))
                        .build()));
            }
            // 빈 글 블록은 거부되므로 글이 없으면 넣지 않는다(도구 결과만 있는 메시지, 도구만 부른 모델 메시지).
            if (!message.text()
                    .isEmpty()) {
                content.add(ContentBlockParam.ofText(message.text()));
            }
            for (AiToolCall call : message.toolCalls()) {
                ToolUseBlockParam.Input.Builder input = ToolUseBlockParam.Input.builder();
                fields(call.arguments()
                        .isBlank() ? "{}" : call.arguments()).forEach(input::putAdditionalProperty);
                content.add(ContentBlockParam.ofToolUse(ToolUseBlockParam.builder()
                        .id(call.id())
                        .name(call.name())
                        .input(input.build())
                        .build()));
            }
            params.addMessage(message.role() == AiMessage.Role.USER
                    ? MessageParam.ofUserOfContentBlockParams(content)
                    : MessageParam.ofAssistantOfContentBlockParams(content));
        }
        for (AiToolSpec spec : request.tools()) {
            params.addTool(Tool.builder()
                    .name(spec.name())
                    .description(spec.description())
                    .inputSchema(inputSchema(spec.inputSchema()))
                    .build());
        }
        String effort = request.effort();
        String schema = request.outputSchema();
        if (effort != null || schema != null) {
            OutputConfig.Builder config = OutputConfig.builder();
            if (effort != null) {
                config.effort(OutputConfig.Effort.of(effort));
            }
            if (schema != null) {
                JsonOutputFormat.Schema.Builder format = JsonOutputFormat.Schema.builder();
                fields(schema).forEach(format::putAdditionalProperty);
                config.format(JsonOutputFormat.builder()
                        .schema(format.build())
                        .build());
            }
            params.outputConfig(config.build());
        }
        return params.build();
    }

    private static Tool.InputSchema inputSchema(String json) {
        Tool.InputSchema.Builder schema = Tool.InputSchema.builder();
        for (Map.Entry<String, JsonValue> field : fields(json).entrySet()) {
            switch (field.getKey()) {
                case "type" -> {
                    // 늘 object다(SDK의 기본값).
                }
                case "properties" -> {
                    Tool.InputSchema.Properties.Builder properties = Tool.InputSchema.Properties.builder();
                    fields(field.getValue()).forEach(properties::putAdditionalProperty);
                    schema.properties(properties.build());
                }
                case "required" -> {
                    List<String> required = new ArrayList<>();
                    JsonNode names = ObjectMappers.jsonMapper()
                            .valueToTree(field.getValue());
                    for (JsonNode name : names) {
                        required.add(name.asText());
                    }
                    schema.required(required);
                }
                default -> schema.putAdditionalProperty(field.getKey(), field.getValue());
            }
        }
        return schema.build();
    }

    /** JSON 객체 글자의 항목들. */
    private static Map<String, JsonValue> fields(String json) {
        try {
            return fields(ObjectMappers.jsonMapper()
                    .readTree(json));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("JSON 객체가 아닙니다", e);
        }
    }

    private static Map<String, JsonValue> fields(JsonValue value) {
        return fields(ObjectMappers.jsonMapper()
                .valueToTree(value));
    }

    private static Map<String, JsonValue> fields(JsonNode node) {
        if (!node.isObject()) {
            throw new IllegalArgumentException("JSON 객체가 아닙니다");
        }
        Map<String, JsonValue> fields = new LinkedHashMap<>();
        node.properties()
                .forEach(entry -> fields.put(entry.getKey(), JsonValue.fromJsonNode(entry.getValue())));
        return fields;
    }

    /** SDK의 응답을 내부 형식으로 바꾼다. 쓴 토큰 수를 읽을 수 없으면 읽지 못한 응답이다. */
    static AiProviderResponse fromMessage(Message message) {
        try {
            StringBuilder text = new StringBuilder();
            List<AiToolCall> calls = new ArrayList<>();
            for (ContentBlock block : message.content()) {
                block.text()
                        .ifPresent(part -> text.append(part.text()));
                block.toolUse()
                        .ifPresent(use -> calls.add(toolCall(use)));
            }
            Usage usage = message.usage();
            long inputTokens = usage.inputTokens() + usage.cacheCreationInputTokens()
                    .orElse(0L)
                    + usage.cacheReadInputTokens()
                            .orElse(0L);
            AiStopReason reason = stopReason(message.stopReason()
                    .orElse(null));
            // 도구를 부르겠다는 응답이 아니면 호출은 무시한다(잘렸거나 거절된 응답의 호출을 실행하지 않는다).
            return new AiProviderResponse(text.toString(), reason, inputTokens, usage.outputTokens(),
                    reason == AiStopReason.TOOL_USE ? calls : List.of());
        } catch (AnthropicInvalidDataException e) {
            throw new AiProviderException(Kind.MALFORMED, "응답의 형식이 예상과 다릅니다");
        }
    }

    private static AiToolCall toolCall(ToolUseBlock use) {
        String arguments;
        try {
            JsonNode input = ObjectMappers.jsonMapper()
                    .valueToTree(use._input());
            arguments = input.isObject()
                    ? ObjectMappers.jsonMapper()
                            .writeValueAsString(input)
                    : "{}";
        } catch (JsonProcessingException | IllegalArgumentException e) {
            arguments = "{}";
        }
        return new AiToolCall(use.id(), use.name(), arguments);
    }

    private static AiStopReason stopReason(@Nullable StopReason value) {
        if (value == null) {
            return AiStopReason.OTHER;
        }
        if (value.equals(StopReason.END_TURN) || value.equals(StopReason.STOP_SEQUENCE)) {
            return AiStopReason.COMPLETE;
        }
        if (value.equals(StopReason.TOOL_USE)) {
            return AiStopReason.TOOL_USE;
        }
        if (value.equals(StopReason.MAX_TOKENS)) {
            return AiStopReason.MAX_TOKENS;
        }
        if (value.equals(StopReason.REFUSAL)) {
            return AiStopReason.REFUSAL;
        }
        return AiStopReason.OTHER;
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
