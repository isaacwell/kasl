package dev.isaacwell.kasl.commerce.mock.internal;

import java.util.UUID;
import dev.isaacwell.kasl.inbound.HmacSignature;
import dev.isaacwell.kasl.inbound.InboundCheck;
import dev.isaacwell.kasl.inbound.InboundRequest;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundSecrets;
import dev.isaacwell.kasl.inbound.InboundVerifier;

/** 모의 결제가 보낸 통지의 서명을 확인한다. 서명은 "시각.번호.본문"의 HMAC-SHA256이고 16진수다. */
public class MockNoticeVerifier implements InboundVerifier {

    /** 호출자의 이름({@code kasl.inbound.callers.commercemock}). */
    public static final String CALLER = "commercemock";

    static final String TIME = "X-Mock-Time";

    static final String EVENT = "X-Mock-Event";

    static final String SIGNATURE = "X-Mock-Signature";

    /** 설정하지 않은 개발 환경에서 사용하는 값. 통지를 보내는 쪽과 받는 쪽이 같은 앱이므로 실행할 때마다 새로 만든다. */
    public static final String DEVELOPMENT_SECRET = "mock-" + UUID.randomUUID() + UUID.randomUUID();

    @Override
    public InboundScheme scheme() {
        return InboundScheme.signed()
                .developmentSecret(DEVELOPMENT_SECRET);
    }

    @Override
    public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
        String time = request.header(TIME);
        String event = request.header(EVENT);
        boolean valid = HmacSignature.sha256(secrets)
                .signed(time)
                .signed(".")
                .signed(event)
                .signed(".")
                .signed(request.body())
                .matchesHex(request.header(SIGNATURE));
        return valid ? InboundCheck.accepted(event, InboundCheck.epochSeconds(time)) : InboundCheck.rejected();
    }
}
