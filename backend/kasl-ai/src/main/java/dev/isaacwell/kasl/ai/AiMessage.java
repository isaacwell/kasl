package dev.isaacwell.kasl.ai;

import java.util.List;

/**
 * 대화의 메시지 하나. kasl의 작은 내부 형식이고, 공급자 구현이 각 API의 모양으로 바꾼다.
 *
 * <p>
 * 도구 호출은 두 메시지로 오간다: 모델의 메시지({@code ASSISTANT})에 {@code toolCalls}가 있고, 그 호출들의 결과를 <b>사용자 메시지 하나에 모두</b>
 * {@code toolResults}로 돌려준다(병렬 호출도 한 메시지). 호출마다 결과가 하나씩 있어야 한다.
 *
 * @param role
 *            말한 쪽
 * @param text
 *            글
 * @param images
 *            함께 보내는 이미지(사용자 메시지에만)
 * @param toolCalls
 *            모델이 부른 도구(모델 메시지에만)
 * @param toolResults
 *            도구 결과(사용자 메시지에만)
 */
public record AiMessage(Role role, String text, List<AiImage> images, List<AiToolCall> toolCalls,
        List<AiToolResult> toolResults) {

    public AiMessage {
        images = List.copyOf(images);
        toolCalls = List.copyOf(toolCalls);
        toolResults = List.copyOf(toolResults);
        if (role == Role.ASSISTANT && (!images.isEmpty() || !toolResults.isEmpty())) {
            throw new IllegalArgumentException("이미지와 도구 결과는 사용자 메시지에만 넣을 수 있습니다");
        }
        if (role == Role.USER && !toolCalls.isEmpty()) {
            throw new IllegalArgumentException("도구 호출은 모델 메시지에만 넣을 수 있습니다");
        }
    }

    /** 이미지와 도구 없이 글만. */
    public AiMessage(Role role, String text, List<AiImage> images) {
        this(role, text, images, List.of(), List.of());
    }

    /** 글만 있는 사용자 메시지. */
    public static AiMessage user(String text) {
        return new AiMessage(Role.USER, text, List.of());
    }

    /** 이미지가 딸린 사용자 메시지. */
    public static AiMessage user(String text, List<AiImage> images) {
        return new AiMessage(Role.USER, text, images);
    }

    /** 모델이 앞에서 한 답. */
    public static AiMessage assistant(String text) {
        return new AiMessage(Role.ASSISTANT, text, List.of());
    }

    /** 도구를 부른 모델의 메시지(글이 함께 있을 수 있다). */
    public static AiMessage assistant(String text, List<AiToolCall> toolCalls) {
        return new AiMessage(Role.ASSISTANT, text, List.of(), toolCalls, List.of());
    }

    /** 도구 호출들의 결과를 한 메시지로 돌려준다. */
    public static AiMessage toolResults(List<AiToolResult> results) {
        return new AiMessage(Role.USER, "", List.of(), List.of(), results);
    }

    /** 말한 쪽. */
    public enum Role {
        /** 사용자(요청한 쪽). */
        USER,
        /** 모델. */
        ASSISTANT
    }
}
