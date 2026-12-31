package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.core.ModuleApi;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 외부 서버의 요청을 확인한 결과({@link InboundVerifier#verify}).
 *
 * <p>
 * 이벤트 번호는 업체가 이벤트마다 다르게 정하고 다시 보낼 때는 같게 보내는 값이다. 같은 번호의 이벤트는 한 번만 처리한다. 번호가 없거나 200자를 넘거나 제어 문자가 있으면 거부한다.
 */
public final class InboundCheck {

    private static final int MAX_EVENT_ID_LENGTH = 200;

    private static final InboundCheck REJECTED = new InboundCheck(Kind.REJECTED, null, null, null,
            "검증 구현이 요청을 거부했습니다");

    private static final InboundCheck UNAVAILABLE = new InboundCheck(Kind.UNAVAILABLE, null, null, null,
            "지금은 확인할 수 없습니다");

    private final Kind kind;

    private final @Nullable String eventId;

    private final @Nullable Instant signedAt;

    private final @Nullable String content;

    private final String reason;

    private InboundCheck(Kind kind, @Nullable String eventId, @Nullable Instant signedAt, @Nullable String content,
            String reason) {
        this.kind = kind;
        this.eventId = eventId;
        this.signedAt = signedAt;
        this.content = content;
        this.reason = reason;
    }

    /**
     * 서명이 맞다. 처리 메소드에는 받은 본문이 전달된다.
     *
     * @param eventId
     *            이벤트 번호. 업체가 번호를 제공하지 않으면 {@link InboundRequest#contentId}
     * @param signedAt
     *            서명 대상에 포함된 서명 시각. 없으면 거부한다
     */
    public static InboundCheck accepted(@Nullable String eventId, @Nullable Instant signedAt) {
        if (signedAt == null) {
            return rejected("서명 시각이 없거나 형식이 다릅니다");
        }
        return withEventId(Kind.ACCEPTED, eventId, signedAt, null);
    }

    /**
     * 서명은 맞고 서명 시각이 없다. {@link InboundScheme#signedWithoutTimestamp}를 선언한 구현만 사용한다.
     *
     * @param eventId
     *            이벤트 번호
     */
    public static InboundCheck acceptedWithoutTimestamp(@Nullable String eventId) {
        return withEventId(Kind.ACCEPTED_WITHOUT_TIMESTAMP, eventId, null, null);
    }

    /**
     * 업체의 조회 API로 사실을 확인했다. {@link InboundScheme#lookup}을 선언한 구현만 사용한다. 처리 메소드에는 받은 본문이 아니라 {@code content}가 전달된다.
     *
     * @param eventId
     *            이벤트 번호. 받은 본문이 아니라 조회한 값으로 정한다. 한 번호의 상태가 여러 번 변경되면 상태를 포함한다(예: {@code 1024:APPROVED})
     * @param content
     *            조회로 확인한 내용(JSON). 처리에 사용할 값만 넣는다: 조회 시각처럼 조회할 때마다 달라지는 값이 있으면 같은 이벤트를 다시 받을 때 내용이 다른 것으로 보고 거부한다(409)
     */
    public static InboundCheck confirmed(@Nullable String eventId, String content) {
        return withEventId(Kind.CONFIRMED, eventId, null, content);
    }

    /**
     * 그 서버가 보낸 것이 아니거나 확인되지 않는다. 401로 답하고 이유는 응답에 적지 않는다.
     */
    public static InboundCheck rejected() {
        return REJECTED;
    }

    /**
     * 업체의 조회 API가 응답하지 않는 등 지금은 확인할 수 없다. 503으로 답해 업체가 다시 보내게 한다.
     */
    public static InboundCheck unavailable() {
        return UNAVAILABLE;
    }

    /**
     * 초 단위 유닉스 시각으로 적은 서명 시각을 읽는다. 없거나 형식이 다르면 {@code null}이고, 그대로 {@link #accepted}에 넘기면 거부된다.
     */
    public static @Nullable Instant epochSeconds(@Nullable String text) {
        if (text == null) {
            return null;
        }
        try {
            return Instant.ofEpochSecond(Long.parseLong(text));
        } catch (NumberFormatException | DateTimeException e) {
            return null;
        }
    }

    private static InboundCheck withEventId(Kind kind, @Nullable String eventId, @Nullable Instant signedAt,
            @Nullable String content) {
        if (eventId == null || eventId.isBlank()) {
            return rejected("이벤트 번호가 없습니다");
        }
        if (eventId.length() > MAX_EVENT_ID_LENGTH || eventId.chars()
                .anyMatch(Character::isISOControl)) {
            return rejected("이벤트 번호가 " + MAX_EVENT_ID_LENGTH + "자를 넘거나 제어 문자가 있습니다");
        }
        return new InboundCheck(kind, eventId, signedAt, content, "");
    }

    private static InboundCheck rejected(String reason) {
        return new InboundCheck(Kind.REJECTED, null, null, null, reason);
    }

    /** 결과의 종류. */
    @ModuleApi
    public Kind kind() {
        return kind;
    }

    /** 이벤트 번호. 확인하지 못했으면 {@code null}. */
    @ModuleApi
    public @Nullable String eventId() {
        return eventId;
    }

    /** 서명 시각. 없으면 {@code null}. */
    @ModuleApi
    public @Nullable Instant signedAt() {
        return signedAt;
    }

    /** 조회로 확인한 내용. 없으면 {@code null}. */
    @ModuleApi
    public byte @Nullable [] content() {
        return content == null ? null : content.getBytes(StandardCharsets.UTF_8);
    }

    /** 거부한 이유. 받은 값은 들어 있지 않다. */
    @ModuleApi
    public String reason() {
        return reason;
    }

    /** 받은 값은 적지 않는다. */
    @Override
    public String toString() {
        return "InboundCheck[" + kind + "]";
    }

    /** 결과의 종류. */
    @ModuleApi
    public enum Kind {

        /** 서명과 서명 시각을 확인했다. */
        ACCEPTED,

        /** 서명만 확인했다. */
        ACCEPTED_WITHOUT_TIMESTAMP,

        /** 업체의 조회 API로 확인했다. */
        CONFIRMED,

        /** 거부했다. */
        REJECTED,

        /** 지금은 확인할 수 없다. */
        UNAVAILABLE
    }
}
