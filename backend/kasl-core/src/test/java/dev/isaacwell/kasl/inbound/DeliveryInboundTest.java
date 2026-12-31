package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.core.TestNote;
import dev.isaacwell.kasl.core.TestNoteRepository;
import dev.isaacwell.kasl.test.InboundLookupContractTest;
import dev.isaacwell.kasl.test.InboundTestRequest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.Map;
import java.util.stream.Collectors;
import org.example.site.SiteInboundCalls;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * 업체의 조회 API로 확인하는 주소의 계약 테스트가 실제 선언에서 통과하는지.
 */
@DisplayName("조회로 확인하는 배송 통지")
@KaslIntegrationTest(classes = TestApplication.class)
@Import(SiteInboundCalls.class)
class DeliveryInboundTest extends InboundLookupContractTest {

    @Autowired
    private SiteInboundCalls.DeliveryVerifier vendor;

    @Autowired
    private TestNoteRepository notes;

    @BeforeEach
    void register() {
        notes.deleteAll();
        vendor.reset();
        vendor.register("d-1", "배송 완료");
    }

    private static InboundTestRequest form(String body) {
        return new InboundTestRequest("application/x-www-form-urlencoded", Map.of(), body);
    }

    @Override
    protected String caller() {
        return "delivery";
    }

    @Override
    protected InboundTestRequest createRequest() {
        return form("id=d-1&state=done");
    }

    @Override
    protected InboundTestRequest createMisleadingRequest() {
        return form("id=d-1&state=forged");
    }

    @Override
    protected InboundTestRequest createForgedRequest() {
        return form("id=unknown");
    }

    @Override
    protected void setLookupBroken(boolean broken) {
        vendor.setBroken(broken);
    }

    @Override
    protected long lookupCount() {
        return vendor.lookups();
    }

    @Override
    protected long handledCount() {
        return notes.count();
    }

    @Override
    protected String handledContent() {
        return notes.findAll()
                .stream()
                .map(TestNote::getTitle)
                .collect(Collectors.joining(","));
    }
}
