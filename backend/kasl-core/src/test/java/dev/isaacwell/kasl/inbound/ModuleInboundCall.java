package dev.isaacwell.kasl.inbound;

import org.example.site.SiteInboundCalls;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 선택 모듈이 선언한 주소. 검증 구현은 인터페이스로 지정하고 사이트가 구현한다.
 */
@RestController
class ModuleInboundCall {

    static final String PATH = "/api/inbound/module";

    /** 비밀 값을 설정하지 않아 개발용 비밀 값으로 확인하는 주소. */
    static final String DEVELOPMENT_PATH = "/api/inbound/module-development";

    /** 개발용 비밀 값. */
    static final String DEVELOPMENT_SECRET = "development-only-secret-of-the-module";

    /** 비밀 값을 설정하지 않은 주소. */
    static final String UNSET_PATH = "/api/inbound/module-unset";

    private int received;

    @InboundCall(caller = "module", verifier = ModuleVerifier.class, limit = 60)
    @PostMapping(PATH)
    void receive(InboundMessage message) {
        received++;
    }

    @InboundCall(caller = "moduleunset", verifier = ModuleVerifier.class, limit = 60)
    @PostMapping(UNSET_PATH)
    void receiveUnset(InboundMessage message) {
        received++;
    }

    @InboundCall(caller = "moduledev", verifier = MockVerifier.class, limit = 60)
    @PostMapping(DEVELOPMENT_PATH)
    void receiveDevelopment(InboundMessage message) {
        received++;
    }

    int received() {
        return received;
    }

    /** 설정 없이 동작하는 모의 연동. 본문 뒤에 헤더의 시각을 붙여 서명하고, 서명 헤더에 값이 여럿일 수 있다. */
    static class MockVerifier implements InboundVerifier {

        @Override
        public InboundScheme scheme() {
            return InboundScheme.signed()
                    .developmentSecret(DEVELOPMENT_SECRET);
        }

        @Override
        public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
            String time = request.header("X-Sent-At");
            boolean valid = HmacSignature.sha256(secrets)
                    .signed(request.body())
                    .signed(":")
                    .signed(time)
                    .prefix("v1:")
                    .matchesAnyHex(request.headerValues("X-Signatures", ","));
            return valid
                    ? InboundCheck.accepted(request.contentId(time), InboundCheck.epochSeconds(time))
                    : InboundCheck.rejected();
        }
    }

    /** 업체마다 다른 확인. */
    interface ModuleVerifier extends InboundVerifier {
    }

    /** 사이트의 구현. */
    static class SiteModuleVerifier implements ModuleVerifier {

        private final SiteInboundCalls.PartnerVerifier delegate = new SiteInboundCalls.PartnerVerifier();

        @Override
        public InboundScheme scheme() {
            return delegate.scheme();
        }

        @Override
        public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
            return delegate.verify(request, secrets);
        }
    }
}
