package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.payment.PaymentChecks;
import dev.isaacwell.kasl.commerce.payment.PaymentHint;
import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundMessage;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 모의 결제의 통지를 받는다. 통지의 상태와 금액은 사용하지 않고 결제를 다시 확인하게만 한다. */
@RestController
public class MockNoticeController {

    /** 통지를 받는 주소. */
    public static final String PATH = "/api/inbound/commerce-mock";

    private final PaymentChecks checks;

    /**
     * @param checks
     *            결제의 확인 요청
     */
    public MockNoticeController(PaymentChecks checks) {
        this.checks = checks;
    }

    /**
     * 통지의 내용.
     *
     * @param attemptRef
     *            참조 번호
     */
    public record Notice(String attemptRef) {
    }

    @InboundCall(caller = MockNoticeVerifier.CALLER, verifier = MockNoticeVerifier.class, limit = 300)
    @PostMapping(PATH)
    void receive(InboundMessage message) {
        checks.request(MockPaymentProvider.KEY, PaymentHint.attemptRef(message.json(Notice.class)
                .attemptRef()));
    }
}
