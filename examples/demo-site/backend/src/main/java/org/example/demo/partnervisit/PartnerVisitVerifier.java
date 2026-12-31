package org.example.demo.partnervisit;

import dev.isaacwell.kasl.inbound.HmacSignature;
import dev.isaacwell.kasl.inbound.InboundCheck;
import dev.isaacwell.kasl.inbound.InboundRequest;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundSecrets;
import dev.isaacwell.kasl.inbound.InboundVerifier;
import org.springframework.stereotype.Component;

/**
 * 제휴사의 서명을 확인한다. 서명은 "시각.번호.본문"의 HMAC-SHA256이고 16진수로 온다.
 *
 * <p>
 * 이벤트의 번호도 서명 대상에 넣는다. 서명하지 않은 번호를 사용하면 같은 요청을 번호만 변경해 다시 보낼 수 있다.
 */
@Component
class PartnerVisitVerifier implements InboundVerifier {

    @Override
    public InboundScheme scheme() {
        return InboundScheme.signed();
    }

    @Override
    public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
        String time = request.header("X-Partner-Time");
        String eventId = request.header("X-Partner-Event");
        boolean valid = HmacSignature.sha256(secrets)
                .signed(time)
                .signed(".")
                .signed(eventId)
                .signed(".")
                .signed(request.body())
                .matchesHex(request.header("X-Partner-Signature"));
        return valid ? InboundCheck.accepted(eventId, InboundCheck.epochSeconds(time)) : InboundCheck.rejected();
    }
}
