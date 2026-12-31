package dev.isaacwell.kasl.test;

import java.util.Map;

/**
 * 외부 서버가 보내는 요청 하나. {@link InboundCallContractTest}와 {@link InboundLookupContractTest}의 하위 클래스가 만든다.
 *
 * @param contentType
 *            본문의 형식(예: {@code application/json})
 * @param headers
 *            서명과 이벤트 번호 같은 헤더
 * @param body
 *            본문. UTF-8로 보낸다
 */
public record InboundTestRequest(String contentType, Map<String, String> headers, String body) {

    /**
     * 맵을 복사해 둔다.
     */
    public InboundTestRequest {
        headers = Map.copyOf(headers);
    }

    /**
     * JSON 본문의 요청을 만든다.
     */
    public static InboundTestRequest json(String body, Map<String, String> headers) {
        return new InboundTestRequest("application/json", headers, body);
    }
}
