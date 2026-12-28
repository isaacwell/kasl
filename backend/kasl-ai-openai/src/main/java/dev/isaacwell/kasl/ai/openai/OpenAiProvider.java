package dev.isaacwell.kasl.ai.openai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonValue;
import com.openai.core.LogLevel;
import com.openai.core.ObjectMappers;
import com.openai.core.RequestOptions;
import com.openai.core.Timeout;
import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;
import com.openai.errors.RateLimitException;
import com.openai.models.FunctionDefinition;
import com.openai.models.FunctionParameters;
import com.openai.models.ReasoningEffort;
import com.openai.models.ResponseFormatJsonSchema;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionAssistantMessageParam;
import com.openai.models.chat.completions.ChatCompletionContentPart;
import com.openai.models.chat.completions.ChatCompletionContentPartImage;
import com.openai.models.chat.completions.ChatCompletionContentPartText;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionFunctionTool;
import com.openai.models.chat.completions.ChatCompletionMessage;
import com.openai.models.chat.completions.ChatCompletionMessageFunctionToolCall;
import com.openai.models.chat.completions.ChatCompletionMessageToolCall;
import com.openai.models.chat.completions.ChatCompletionToolMessageParam;
import com.openai.models.completions.CompletionUsage;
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

/**
 * OpenAI(ChatGPT) 공급자: 공식 Java SDK({@code com.openai:openai-java})로 Chat Completions API를 부른다.
 *
 * <ul>
 * <li><b>요청</b>: {@code store: false}로 공급자가 응답을 나중에 조회할 수 있게 저장하는 것을 끈다. 공급자의 오남용 감시 기록은 이 값과 관계없이 남는다(기본 최대 30일, 계약과
 * 법에 따라 다르다). 구조화 출력은 {@code response_format}의 {@code json_schema}(strict)다. 추론 강도는 설정이 있을 때만 {@code reasoning_effort}로
 * 보낸다.
 * <li><b>키</b>: 쓰임(관리자·회원·방문자)마다 클라이언트를 따로 만든다.
 * <li><b>재시도</b>: SDK의 재시도를 끄고 {@link AiProviderRetries}로 다시 보낸다(시간 초과는 다시 보내지 않는다). 리다이렉트를 따르지 않고
 * ({@code followRedirects(false)}), SDK의 기록과 원격 측정 머리를 끈다. SDK의 예외 메시지(오류 응답의 본문이 들어 있을 수 있다)는 옮기지 않는다.
 * <li><b>사용 한도</b>: 402와 오류 코드 {@code insufficient_quota}의 429는 {@link Kind#QUOTA}다.
 * </ul>
 * 요청과 응답의 모양은 SDK의 형식이고 실제 API로는 확인하지 못했다.
 */
final class OpenAiProvider implements AiProvider {

    /** 설정에 적는 이름. */
    public static final String KEY = "openai";

    /** 공식 API 주소(경로 없이). SDK에는 {@code /v1}을 붙여 준다. */
    public static final URI DEFAULT_BASE_URL = URI.create("https://api.openai.com");

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private static final String INSUFFICIENT_QUOTA = "insufficient_quota";

    private final Map<AiKeyScope, OpenAIClient> clients;

    private final int maxRetries;

    /** 만든다. 쓰임마다 클라이언트를 하나씩 둔다. */
    public OpenAiProvider(AiProviderSettings settings) {
        URI base = settings.baseUrl() == null ? DEFAULT_BASE_URL : settings.baseUrl();
        String root = base.toString()
                .endsWith("/") ? base.toString() : base + "/";
        Map<AiKeyScope, OpenAIClient> built = new EnumMap<>(AiKeyScope.class);
        for (AiKeyScope scope : AiKeyScope.values()) {
            settings.keys()
                    .find(scope)
                    .ifPresent(key -> built.put(scope, OpenAIOkHttpClient.builder()
                            .apiKey(key)
                            .baseUrl(root + "v1")
                            .maxRetries(0)
                            .followRedirects(false)
                            .logLevel(LogLevel.OFF)
                            .disableTelemetry(true)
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
        OpenAIClient client = clients.get(request.keyScope());
        if (client == null) {
            throw new IllegalStateException("이 용도(keyScope)의 API 키가 없습니다: " + request.keyScope()
                    .suffix());
        }
        ChatCompletionCreateParams params = toParams(request);
        RequestOptions options = RequestOptions.builder()
                .timeout(Timeout.builder()
                        .connect(CONNECT_TIMEOUT)
                        .read(request.timeout())
                        .write(request.timeout())
                        .request(request.timeout())
                        .build())
                .build();
        ChatCompletion completion = AiProviderRetries.run(maxRetries, () -> call(client, params, options));
        return fromCompletion(completion);
    }

    private static ChatCompletion call(OpenAIClient client, ChatCompletionCreateParams params,
            RequestOptions options) {
        try {
            return client.chat()
                    .completions()
                    .create(params, options);
        } catch (OpenAIException e) {
            throw translate(e);
        }
    }

    /** SDK의 예외를 게이트웨이의 실패로 바꾼다. 메시지는 옮기지 않는다. */
    static AiProviderException translate(OpenAIException e) {
        if (!(e instanceof OpenAIServiceException)) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof InterruptedIOException) {
                    // 시간 초과(본문을 읽다가 끊긴 경우도): 다시 보내지 않는다.
                    return new AiProviderException(Kind.TIMEOUT, "공급자가 시간 제한 안에 응답하지 않았습니다");
                }
            }
        }
        if (e instanceof RateLimitException limit) {
            boolean quota = limit.code()
                    .map(INSUFFICIENT_QUOTA::equals)
                    .orElse(false)
                    || limit.type()
                            .map(INSUFFICIENT_QUOTA::equals)
                            .orElse(false);
            if (quota) {
                return new AiProviderException(Kind.QUOTA, "공급자가 사용 한도로 거절했습니다(429)");
            }
            Optional<Duration> retryAfter = retryAfter(limit);
            return new AiProviderException(Kind.UNAVAILABLE, "공급자가 요청이 많다고 답했습니다(429)", retryAfter.isPresent()
                    && !declined(limit), retryAfter.orElse(null));
        }
        if (e instanceof OpenAIServiceException service) {
            int status = service.statusCode();
            String message = "공급자가 상태 코드 " + status + "로 답했습니다";
            if (status == 402) {
                return new AiProviderException(Kind.QUOTA, "공급자가 결제 문제로 거절했습니다(402)");
            }
            if (status == 408 || status == 409 || status >= 500) {
                return new AiProviderException(Kind.UNAVAILABLE, message, !declined(service), retryAfter(service)
                        .orElse(null));
            }
            return new AiProviderException(Kind.REJECTED, message);
        }
        if (e instanceof OpenAIIoException) {
            if (AiProviderRetries.neverSent(e)) {
                return new AiProviderException(Kind.UNAVAILABLE, "공급자에 연결하지 못했습니다", true, null);
            }
            // 보낸 뒤에 끊겼다: 공급자가 이미 처리해 과금했을 수 있어 다시 보내지 않는다
            return new AiProviderException(Kind.UNAVAILABLE, "공급자의 답을 받기 전에 연결이 끊겼습니다");
        }
        if (e instanceof OpenAIInvalidDataException) {
            return new AiProviderException(Kind.MALFORMED, "응답의 형식이 예상과 다릅니다");
        }
        return new AiProviderException(Kind.UNAVAILABLE, "공급자를 호출하지 못했습니다: " + e.getClass()
                .getSimpleName());
    }

    private static boolean declined(OpenAIServiceException e) {
        return e.headers()
                .values("x-should-retry")
                .stream()
                .anyMatch("false"::equalsIgnoreCase);
    }

    private static Optional<Duration> retryAfter(OpenAIServiceException e) {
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
    static ChatCompletionCreateParams toParams(AiProviderRequest request) {
        ChatCompletionCreateParams.Builder params = ChatCompletionCreateParams.builder()
                .model(request.model())
                .store(false)
                .maxCompletionTokens(request.maxOutputTokens());
        String effort = request.effort();
        if (effort != null) {
            params.reasoningEffort(ReasoningEffort.of(effort));
        }
        if (request.system() != null) {
            params.addSystemMessage(request.system());
        }
        for (AiMessage message : request.messages()) {
            if (!message.toolResults()
                    .isEmpty()) {
                // 이 공급자는 도구 결과마다 메시지 하나다. 모은 결과를 순서대로 잇는다.
                for (AiToolResult result : message.toolResults()) {
                    params.addMessage(ChatCompletionToolMessageParam.builder()
                            .toolCallId(result.callId())
                            .content(result.content())
                            .build());
                }
                continue;
            }
            if (message.role() == AiMessage.Role.ASSISTANT) {
                ChatCompletionAssistantMessageParam.Builder assistant = ChatCompletionAssistantMessageParam.builder();
                if (!message.text()
                        .isEmpty() || message.toolCalls()
                                .isEmpty()) {
                    assistant.content(message.text());
                }
                for (AiToolCall call : message.toolCalls()) {
                    assistant.addToolCall(ChatCompletionMessageFunctionToolCall.builder()
                            .id(call.id())
                            .function(ChatCompletionMessageFunctionToolCall.Function.builder()
                                    .name(call.name())
                                    .arguments(call.arguments()
                                            .isBlank() ? "{}" : call.arguments())
                                    .build())
                            .build());
                }
                params.addMessage(assistant.build());
                continue;
            }
            List<ChatCompletionContentPart> parts = new ArrayList<>();
            parts.add(ChatCompletionContentPart.ofText(ChatCompletionContentPartText.builder()
                    .text(message.text())
                    .build()));
            for (AiImage image : message.images()) {
                parts.add(ChatCompletionContentPart.ofImageUrl(ChatCompletionContentPartImage.builder()
                        .imageUrl(ChatCompletionContentPartImage.ImageUrl.builder()
                                .url("data:" + image.mediaType() + ";base64," + Base64.getEncoder()
                                        .encodeToString(image.data()))
                                .build())
                        .build()));
            }
            params.addUserMessageOfArrayOfContentParts(parts);
        }
        for (AiToolSpec spec : request.tools()) {
            FunctionParameters.Builder parameters = FunctionParameters.builder();
            fields(spec.inputSchema()).forEach(parameters::putAdditionalProperty);
            params.addTool(ChatCompletionFunctionTool.builder()
                    .function(FunctionDefinition.builder()
                            .name(spec.name())
                            .description(spec.description())
                            .parameters(parameters.build())
                            .build())
                    .build());
        }
        String schema = request.outputSchema();
        if (schema != null) {
            ResponseFormatJsonSchema.JsonSchema.Schema.Builder format = ResponseFormatJsonSchema.JsonSchema.Schema
                    .builder();
            fields(schema).forEach(format::putAdditionalProperty);
            params.responseFormat(ResponseFormatJsonSchema.builder()
                    .jsonSchema(ResponseFormatJsonSchema.JsonSchema.builder()
                            .name("output")
                            .strict(true)
                            .schema(format.build())
                            .build())
                    .build());
        }
        return params.build();
    }

    private static Map<String, JsonValue> fields(String json) {
        JsonNode node;
        try {
            node = ObjectMappers.jsonMapper()
                    .readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("JSON 객체가 아닙니다", e);
        }
        if (!node.isObject()) {
            throw new IllegalArgumentException("JSON 객체가 아닙니다");
        }
        Map<String, JsonValue> fields = new LinkedHashMap<>();
        node.properties()
                .forEach(entry -> fields.put(entry.getKey(), JsonValue.fromJsonNode(entry.getValue())));
        return fields;
    }

    /** SDK의 응답을 내부 형식으로 바꾼다. 쓴 토큰 수가 없으면 읽지 못한 응답이다. */
    static AiProviderResponse fromCompletion(ChatCompletion completion) {
        try {
            if (completion.choices()
                    .isEmpty()) {
                throw new AiProviderException(Kind.MALFORMED, "응답에 답변 본문이 없습니다");
            }
            CompletionUsage usage = completion.usage()
                    .orElseThrow(() -> new AiProviderException(Kind.MALFORMED, "응답에 토큰 수가 없습니다"));
            ChatCompletion.Choice choice = completion.choices()
                    .getFirst();
            ChatCompletionMessage message = choice.message();
            String finish = choice.finishReason()
                    .asString();
            AiStopReason reason;
            if (message.refusal()
                    .isPresent() || "content_filter".equals(finish)) {
                reason = AiStopReason.REFUSAL;
            } else if ("stop".equals(finish)) {
                reason = AiStopReason.COMPLETE;
            } else if ("tool_calls".equals(finish)) {
                reason = AiStopReason.TOOL_USE;
            } else if ("length".equals(finish)) {
                reason = AiStopReason.MAX_TOKENS;
            } else {
                reason = AiStopReason.OTHER;
            }
            List<AiToolCall> calls = new ArrayList<>();
            if (reason == AiStopReason.TOOL_USE) {
                for (ChatCompletionMessageToolCall call : message.toolCalls()
                        .orElse(List.of())) {
                    call.function()
                            .ifPresent(function -> calls.add(new AiToolCall(function.id(), function.function()
                                    .name(),
                                    function.function()
                                            .arguments())));
                }
            }
            return new AiProviderResponse(message.content()
                    .orElse(""), reason, usage.promptTokens(), usage.completionTokens(), calls);
        } catch (OpenAIInvalidDataException e) {
            throw new AiProviderException(Kind.MALFORMED, "응답의 형식이 예상과 다릅니다");
        }
    }
}
