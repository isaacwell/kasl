package dev.isaacwell.kasl.inbound;

/**
 * 외부 서버의 요청이 정말 그 서버에서 온 것인지 확인하는 구현. 빈으로 등록하고 {@link InboundCall#verifier}에 지정한다.
 *
 * <pre>
 * &#64;Component
 * class PartnerVerifier implements InboundVerifier {
 *
 *     public InboundScheme scheme() {
 *         return InboundScheme.signed();
 *     }
 *
 *     public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
 *         String timestamp = request.header("X-Timestamp");
 *         boolean matches = HmacSignature.sha256(secrets)
 *                 .signed(timestamp)
 *                 .signed(".")
 *                 .signed(request.body())
 *                 .matchesHex(request.header("X-Signature"));
 *         return matches
 *                 ? InboundCheck.accepted(request.header("X-Event-Id"), InboundCheck.epochSeconds(timestamp))
 *                 : InboundCheck.rejected();
 *     }
 * }
 * </pre>
 *
 * <p>
 * 서명은 JSON을 해석하기 전의 본문({@link InboundRequest#body})으로 확인한다. 해석한 뒤 다시 만든 글은 공백과 순서가 달라 서명이 맞지 않는다. 자체 서명 방식이나 업체의 SDK는 이
 * 안에서 사용한다.
 */
public interface InboundVerifier {

    /**
     * 확인하는 방식의 선언. 앱이 시작할 때 한 번 읽는다. 선언과 다른 결과를 {@link #verify}가 돌려주면 처리하지 않는다.
     */
    InboundScheme scheme();

    /**
     * 요청을 확인한다. 트랜잭션이 시작되기 전에 실행되므로 업체의 조회 API를 호출해도 DB 연결을 잡고 있지 않는다. 예외가 발생하면 확인하지 못한 것으로 보고 처리하지 않는다.
     *
     * @param request
     *            받은 요청. 확인하기 전이므로 사실로 취급하지 않는다
     * @param secrets
     *            이 호출자의 비밀 값
     */
    InboundCheck verify(InboundRequest request, InboundSecrets secrets);
}
