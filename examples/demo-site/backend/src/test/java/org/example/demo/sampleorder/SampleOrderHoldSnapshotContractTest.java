package org.example.demo.sampleorder;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import java.util.OptionalLong;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 주문 견본의 보류 시점 사본이 계약을 지키는지 확인한다. 구매자는 실제 API로 가입한 회원이다. 견본에는 주문을 수정하거나 삭제하는 화면이 없어 그 검사는 대상이 아니다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active="
        + SampleOrderFeature.SELLING)
class SampleOrderHoldSnapshotContractTest extends HoldSnapshotContractTest {

    private static final String PASSWORD = "Another-Good-Password-2";

    private static final String EMAIL = "demo-hold-order-0199@example.org";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void enforceRequiredDocuments() {
        // 처리방침을 시행하기 전에는 가입을 받지 않는다. 상위 클래스가 DB를 비운 뒤에 실행된다
        admins.enforceRequiredDocuments();
    }

    @Override
    protected String targetType() {
        return SampleOrderFeature.TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        return superuser().sql("""
                INSERT INTO site.sample_order (member_id, order_number, product, amount, buyer_name, ordered_at)
                VALUES (:member, 'SAMPLE-HOLD', :product, 12000, '홍길동', :now) RETURNING id
                """)
                .param("member", signUp())
                .param("product", marker)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
    }

    @Override
    protected OptionalLong authorOf(long id) {
        return OptionalLong.of(superuser().sql("SELECT member_id FROM site.sample_order WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single());
    }

    private long signUp() {
        LogLeakMarkers.register(EMAIL.substring(0, EMAIL.indexOf('@')), PASSWORD);
        AdminBrowser browser = admins.newBrowser();
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + EMAIL + "\"}");
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + mails.codeOf(mails.lastTo(EMAIL))
                + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD
                + "\",\"nickname\":\"구매자\",\"ageOver14\":true,\"termsVersion\":1}");
        return superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", EMAIL)
                .query(Long.class)
                .single();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
