package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.mock.testapp.MockTestApplication;
import dev.isaacwell.kasl.test.InboundCallContractTest;
import dev.isaacwell.kasl.test.InboundTestRequest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 모의 결제의 통지를 받는 주소가 외부 요청의 계약을 지킨다. 처리한 수는 일치하는 결제가 없는 통지의 감사 로그로 확인한다. */
@KaslIntegrationTest(classes = MockTestApplication.class, properties = {
        "kasl.inbound.callers.commercemock.secret=test-secret-for-commerce-mock-current-value",
        "kasl.inbound.callers.commercemock.previous-secret=test-secret-for-commerce-mock-previous-value"})
class MockNoticeInboundTest extends InboundCallContractTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Override
    protected String caller() {
        return "commercemock";
    }

    @Override
    protected InboundTestRequest createRequest(String secret, Instant signedAt) {
        String body = "{\"attemptRef\":\"" + UUID.randomUUID() + "\"}";
        String time = String.valueOf(signedAt.getEpochSecond());
        String event = UUID.randomUUID()
                .toString();
        return new InboundTestRequest(MediaType.APPLICATION_JSON_VALUE,
                Map.of("X-Mock-Time", time, "X-Mock-Event", event,
                        "X-Mock-Signature", hmac(secret, time + "." + event + "." + body)),
                body);
    }

    private static String hmac(String secret, String content) {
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
        return jdbcClient.sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", "commerce.payment.unmatched-notice")
                .query(Long.class)
                .single();
    }
}
