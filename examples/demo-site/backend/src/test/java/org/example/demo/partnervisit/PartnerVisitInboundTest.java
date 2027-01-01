package org.example.demo.partnervisit;

import dev.isaacwell.kasl.test.InboundCallContractTest;
import dev.isaacwell.kasl.test.InboundTestRequest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 제휴사의 방문 접수가 외부 서버가 호출하는 주소의 계약을 지키는지.
 */
@DisplayName("제휴사의 방문 접수")
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.inbound.callers.partner.secret=test-current-secret-for-the-partner",
        "kasl.inbound.callers.partner.previous-secret=test-previous-secret-for-the-partner"})
class PartnerVisitInboundTest extends InboundCallContractTest {

    private static final String EVENT = "visit-0001";

    @Autowired
    private JdbcClient jdbcClient;

    @Override
    protected String caller() {
        return "partner";
    }

    @Override
    protected InboundTestRequest createRequest(String secret, Instant signedAt) {
        String body = "{\"place\":\"MAIN_HALL\",\"visitors\":3}";
        String time = String.valueOf(signedAt.getEpochSecond());
        return InboundTestRequest.json(body, Map.of("X-Partner-Time", time, "X-Partner-Event", EVENT,
                "X-Partner-Signature", sign(secret, time + "." + EVENT + "." + body)));
    }

    /** 제휴사가 서명하는 방법. 사이트의 검증 구현을 사용하지 않고 규격대로 따로 작성했다. */
    private static String sign(String secret, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of()
                    .formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    protected long handledCount() {
        return jdbcClient.sql("SELECT count(*) FROM site.partner_visit")
                .query(Long.class)
                .single();
    }
}
