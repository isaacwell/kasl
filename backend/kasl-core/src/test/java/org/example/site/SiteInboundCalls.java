package org.example.site;

import dev.isaacwell.kasl.core.TestNote;
import dev.isaacwell.kasl.core.TestNoteRepository;
import dev.isaacwell.kasl.inbound.HmacSignature;
import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundCheck;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.inbound.InboundRequest;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundSecrets;
import dev.isaacwell.kasl.inbound.InboundVerifier;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사이트가 둔, 외부 서버가 호출하는 주소.
 */
@Import({SiteInboundCalls.Visits.class, SiteInboundCalls.PartnerVerifier.class, SiteInboundCalls.Deliveries.class,
        SiteInboundCalls.DeliveryVerifier.class, SiteInboundCalls.Notices.class, SiteInboundCalls.NoticeVerifier.class,
        SiteInboundCalls.Bypass.class})
public class SiteInboundCalls {

    /** 서명을 확인하는 주소. 1분에 20번, 본문 1KB. */
    public static final String VISITS = "/api/inbound/partner/visits";

    /** 업체의 조회 API로 확인하는 주소. 1분에 50번. */
    public static final String DELIVERIES = "/api/inbound/delivery";

    /** 업체가 발급한 비밀 값을 헤더로 받고 정해진 본문으로 답하는 주소. */
    public static final String NOTICES = "/api/inbound/notice";

    /** 받은 요청을 {@link #VISITS}로 넘기는 주소. */
    public static final String RELAY = "/relay-to-inbound";

    /** {@link #VISITS}의 처리 메소드를 직접 호출하는 주소. */
    public static final String DIRECT = "/call-inbound-directly";

    /** 받은 값. */
    public record Visit(String memo, @Nullable String how) {
    }

    @Component
    public static class PartnerVerifier implements InboundVerifier {

        @Override
        public InboundScheme scheme() {
            return InboundScheme.signed();
        }

        @Override
        public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
            String time = request.header("X-Time");
            boolean valid = HmacSignature.sha256(secrets)
                    .signed(time)
                    .signed(".")
                    .signed(request.header("X-Event"))
                    .signed(".")
                    .signed(request.body())
                    .matchesHex(request.header("X-Signature"));
            return valid
                    ? InboundCheck.accepted(request.header("X-Event"), InboundCheck.epochSeconds(time))
                    : InboundCheck.rejected();
        }
    }

    @RestController
    public static class Visits {

        private final TestNoteRepository notes;

        private final JdbcClient jdbc;

        Visits(TestNoteRepository notes, JdbcClient jdbc) {
            this.notes = notes;
            this.jdbc = jdbc;
        }

        @InboundCall(caller = "partner", verifier = PartnerVerifier.class, limit = 20, maxBodyKb = 1)
        @PostMapping(VISITS)
        void receive(InboundMessage message) {
            Visit visit = message.json(Visit.class);
            notes.saveAndFlush(new TestNote(visit.memo()));
            if ("fail".equals(visit.how())) {
                throw new IllegalStateException("처리하지 못한 값: " + message.bodyText());
            }
            if ("members".equals(visit.how())) {
                jdbc.sql("SELECT count(*) FROM site.test_member_note")
                        .query(Long.class)
                        .single();
            }
        }
    }

    /** 업체의 조회 API를 대신한다. */
    @Component
    public static class DeliveryVerifier implements InboundVerifier {

        private final Map<String, String> known = new ConcurrentHashMap<>();

        private final AtomicInteger lookups = new AtomicInteger();

        private volatile boolean broken;

        private volatile boolean inTransaction;

        private volatile @Nullable CountDownLatch gate;

        @Override
        public InboundScheme scheme() {
            return InboundScheme.lookup("업체가 통지에 서명을 제공하지 않는다");
        }

        @Override
        public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
            String id = request.formValue("id");
            lookups.incrementAndGet();
            inTransaction |= TransactionSynchronizationManager.isActualTransactionActive();
            CountDownLatch waiting = gate;
            if (waiting != null) {
                try {
                    waiting.await();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
            }
            if (broken) {
                throw new IllegalStateException("조회 실패: " + request.bodyText());
            }
            String state = known.get(Objects.requireNonNullElse(id, ""));
            return state == null
                    ? InboundCheck.rejected()
                    : InboundCheck.confirmed(id + ":" + state, "{\"memo\":\"" + state + "\"}");
        }

        public void reset() {
            known.clear();
            lookups.set(0);
            broken = false;
            inTransaction = false;
            gate = null;
        }

        public void register(String id, String state) {
            known.put(id, state);
        }

        public int lookups() {
            return lookups.get();
        }

        public boolean lookedUpInTransaction() {
            return inTransaction;
        }

        public void setBroken(boolean value) {
            broken = value;
        }

        public void holdUntil(CountDownLatch latch) {
            gate = latch;
        }
    }

    @RestController
    public static class Deliveries {

        private final TestNoteRepository notes;

        Deliveries(TestNoteRepository notes) {
            this.notes = notes;
        }

        @InboundCall(caller = "delivery", verifier = DeliveryVerifier.class, limit = 50)
        @PostMapping(DELIVERIES)
        void receive(InboundMessage message) {
            notes.save(new TestNote(message.json(Visit.class)
                    .memo()));
        }
    }

    @Component
    public static class NoticeVerifier implements InboundVerifier {

        @Override
        public InboundScheme scheme() {
            return InboundScheme.signedWithoutTimestamp("업체가 서명 시각을 보내지 않는다")
                    .issuedSecret()
                    .successBody(MediaType.APPLICATION_JSON, "{\"result\":\"OK\"}");
        }

        @Override
        public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
            return secrets.matches(request.header("X-Key"))
                    ? InboundCheck.acceptedWithoutTimestamp(request.contentId())
                    : InboundCheck.rejected();
        }
    }

    @RestController
    public static class Notices {

        private final TestNoteRepository notes;

        Notices(TestNoteRepository notes) {
            this.notes = notes;
        }

        @InboundCall(caller = "notice", verifier = NoticeVerifier.class, limit = 60)
        @PostMapping(NOTICES)
        void receive(InboundMessage message) {
            notes.save(new TestNote("알림"));
        }
    }

    /** 확인을 거치지 않고 처리기에 도달하려는 코드. */
    @Controller
    public static class Bypass {

        private final Visits visits;

        private final JsonMapper json;

        private final Clock clock;

        Bypass(Visits visits, JsonMapper json, Clock clock) {
            this.visits = visits;
            this.json = json;
            this.clock = clock;
        }

        @GetMapping(RELAY)
        String relay() {
            return "forward:" + VISITS;
        }

        @GetMapping(DIRECT)
        String direct() {
            visits.receive(InboundMessage.of("partner", "e-1", clock.instant(), "{\"memo\":\"직접\"}".getBytes(
                    StandardCharsets.UTF_8), json, null));
            return "redirect:/";
        }
    }
}
