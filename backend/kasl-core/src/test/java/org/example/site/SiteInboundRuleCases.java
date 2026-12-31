package org.example.site;

import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundCheck;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.inbound.InboundRequest;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundSecrets;
import dev.isaacwell.kasl.inbound.InboundVerifier;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@link InboundCall}의 규칙을 지킨 처리기와 어긴 처리기.
 */
public final class SiteInboundRuleCases {

    private SiteInboundRuleCases() {
    }

    /** 선언만 돌려주는 검증 구현. */
    public static class Verifier implements InboundVerifier {

        private final InboundScheme scheme;

        public Verifier(InboundScheme scheme) {
            this.scheme = scheme;
        }

        @Override
        public InboundScheme scheme() {
            return scheme;
        }

        @Override
        public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
            return InboundCheck.rejected();
        }
    }

    @RestController
    public static class Good {

        @InboundCall(caller = "good", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/good/visits")
        void good(InboundMessage message) {
        }
    }

    @RestController
    public static class Two {

        @InboundCall(caller = "first", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/first")
        void first(InboundMessage message) {
        }

        @InboundCall(caller = "second", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/second")
        void second(InboundMessage message) {
        }
    }

    @RestController
    public static class Bad {

        @InboundCall(caller = "a1", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/public/site/inbound")
        void wrongPlace(InboundMessage message) {
        }

        @PostMapping("/api/inbound/undeclared")
        void undeclared() {
        }

        @GetMapping("/api/inbound/undeclared")
        String undeclaredRead() {
            return "";
        }

        @InboundCall(caller = "a2", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/a2/{id}")
        void pathVariable(InboundMessage message) {
        }

        @InboundCall(caller = "a3", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/a3/**")
        void wildcard(InboundMessage message) {
        }

        @InboundCall(caller = "a4", verifier = Verifier.class, limit = 60)
        @RequestMapping("/api/inbound/a4")
        void anyMethod(InboundMessage message) {
        }

        @InboundCall(caller = "a5", verifier = Verifier.class, limit = 60)
        @PostMapping({"/api/inbound/a5", "/api/inbound/a5-2"})
        void twoPaths(InboundMessage message) {
        }

        @InboundCall(caller = "a6", verifier = Verifier.class, limit = 60)
        @PostMapping(path = "/api/inbound/a6", consumes = "application/json")
        void consumes(InboundMessage message) {
        }

        @InboundCall(caller = "Bad_Name", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/a7")
        void wrongCaller(InboundMessage message) {
        }

        @InboundCall(caller = "same", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/a8")
        void sameCaller(InboundMessage message) {
        }

        @InboundCall(caller = "same", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/a9")
        void sameCallerAgain(InboundMessage message) {
        }

        @InboundCall(caller = "b1", verifier = Verifier.class, limit = 0)
        @PostMapping("/api/inbound/b1")
        void zeroLimit(InboundMessage message) {
        }

        @InboundCall(caller = "b2", verifier = Verifier.class, limit = 6001)
        @PostMapping("/api/inbound/b2")
        void highLimit(InboundMessage message) {
        }

        @InboundCall(caller = "b3", verifier = Verifier.class, limit = 60, windowMinutes = 61)
        @PostMapping("/api/inbound/b3")
        void longWindow(InboundMessage message) {
        }

        @InboundCall(caller = "b4", verifier = Verifier.class, limit = 60, maxBodyKb = 1025)
        @PostMapping("/api/inbound/b4")
        void largeBody(InboundMessage message) {
        }

        @InboundCall(caller = "b5", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/b5")
        void extraArgument(InboundMessage message, HttpServletRequest request) {
        }

        @InboundCall(caller = "b6", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/b6")
        void noArgument() {
        }

        @InboundCall(caller = "b7", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/b7")
        String returnsValue(InboundMessage message) {
            return "";
        }

        @Transactional
        @InboundCall(caller = "b8", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/b8")
        void transactional(InboundMessage message) {
        }

        @InboundCall(caller = "b9", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/b9")
        final void finalMethod(InboundMessage message) {
        }
    }

    @Controller
    public static class NotRest {

        @InboundCall(caller = "c1", verifier = Verifier.class, limit = 60)
        @PostMapping("/api/inbound/c1")
        void view(InboundMessage message) {
        }
    }
}
