package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.core.InvalidInputException;
import jakarta.validation.Validator;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * 확인이 끝난 외부 서버의 이벤트. {@link InboundCall} 처리 메소드의 유일한 인자다.
 *
 * <p>
 * 본문은 서명을 확인한 방식이면 받은 그대로이고, 업체의 조회 API로 확인한 방식({@link InboundScheme#lookup})이면 받은 본문이 아니라 조회로 확인한 내용이다.
 */
public final class InboundMessage {

    private final String caller;

    private final String eventId;

    private final Instant receivedAt;

    private final InboundPayload payload;

    private InboundMessage(String caller, String eventId, Instant receivedAt, InboundPayload payload) {
        this.caller = caller;
        this.eventId = eventId;
        this.receivedAt = receivedAt;
        this.payload = payload;
    }

    /**
     * 메시지를 만든다. 코어와 처리 메소드의 단위 테스트가 사용한다.
     *
     * @param caller
     *            호출자의 이름
     * @param eventId
     *            이벤트 번호
     * @param receivedAt
     *            받은 시각
     * @param body
     *            본문
     * @param json
     *            JSON을 읽는 도구
     * @param validator
     *            {@link #json}이 값의 제약을 검사하는 도구. 없으면 검사하지 않는다
     */
    public static InboundMessage of(String caller, String eventId, Instant receivedAt, byte[] body, JsonMapper json,
            @Nullable Validator validator) {
        return new InboundMessage(caller, eventId, receivedAt, new InboundPayload(body, json, validator));
    }

    /** 호출자의 이름({@link InboundCall#caller}). */
    public String caller() {
        return caller;
    }

    /** 이벤트 번호. */
    public String eventId() {
        return eventId;
    }

    /** 받은 시각. */
    public Instant receivedAt() {
        return receivedAt;
    }

    /** 본문. */
    public byte[] body() {
        return payload.bytes();
    }

    /** 본문을 UTF-8 글로 읽은 값. */
    public String bodyText() {
        return payload.text();
    }

    /**
     * 본문의 JSON을 읽고 Bean Validation 제약을 검사한다. 모르는 항목은 무시한다.
     *
     * @throws InvalidInputException
     *             형식이 다르거나 제약에 맞지 않을 때. 400으로 답한다. 받은 값은 예외와 응답에 들어가지 않는다
     */
    public <T> T json(Class<T> type) {
        return payload.json(type);
    }

    /**
     * 폼 형식({@code application/x-www-form-urlencoded}) 본문의 값. 없거나 같은 이름이 둘 이상이면 {@code null}이다.
     */
    public @Nullable String formValue(String name) {
        return payload.formValue(name);
    }

    /** 본문은 적지 않는다. */
    @Override
    public String toString() {
        return "InboundMessage[caller=" + caller + ", eventId=" + eventId + "]";
    }
}
