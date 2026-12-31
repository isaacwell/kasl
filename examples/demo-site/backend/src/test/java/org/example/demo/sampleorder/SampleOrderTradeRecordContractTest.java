package org.example.demo.sampleorder;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslContractCoverage;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TradeRecordContractTest;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 주문 견본이 거래 기록의 계약을 지키는지 본다. 회원은 실제 API로 가입하고 탈퇴한다. 데모를 판매하는 사이트로 실행하는 설정이 맞는지도 함께 확인된다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active="
        + SampleOrderFeature.SELLING)
class SampleOrderTradeRecordContractTest extends TradeRecordContractTest {

    private static final String PASSWORD = "Maple-Harbor-Lantern-27";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    @Qualifier("sampleOrderTradeRecords")
    private TradeRecordSource sampleOrderTradeRecords;

    @Autowired
    private ApplicationContext context;

    /** 회원 번호 → 로그인한 브라우저. */
    private final Map<Long, AdminBrowser> members = new HashMap<>();

    private int created;

    @BeforeEach
    void enforceRequiredDocuments() {
        // 처리방침을 시행하기 전에는 가입을 받지 않는다. 상위 클래스가 DB를 비운 뒤에 돈다
        admins.enforceRequiredDocuments();
        members.clear();
    }

    @Override
    protected String sourceKey() {
        return SampleOrderFeature.TYPE;
    }

    @Override
    protected long createMember() {
        created++;
        String local = "demo-order-" + created + "-0199";
        LogLeakMarkers.register(local, PASSWORD);
        String email = local + "@example.org";
        AdminBrowser browser = admins.newBrowser();
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + email + "\"}");
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + mails.codeOf(mails.lastTo(email))
                + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD + "\",\"nickname\":\"구매자 " + created
                + "\",\"ageOver14\":true,\"termsVersion\":1}");
        browser.postJson("/api/member/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        long id = superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", email)
                .query(Long.class)
                .single();
        members.put(id, browser);
        return id;
    }

    @Override
    protected long createTrade(long memberId, String buyerName) {
        return superuser().sql("""
                INSERT INTO site.sample_order (member_id, order_number, product, amount, buyer_name, ordered_at)
                VALUES (:member, 'SAMPLE-' || :member, '달력', 12000, :name, :now) RETURNING id
                """)
                .param("member", memberId)
                .param("name", buyerName)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
    }

    @Override
    protected long createGuestTrade(String buyerName) {
        return superuser().sql("""
                INSERT INTO site.sample_order (order_number, product, amount, buyer_name, ordered_at)
                VALUES ('SAMPLE-GUEST', '달력', 12000, :name, :now) RETURNING id
                """)
                .param("name", buyerName)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
    }

    @Override
    protected void completeTrade(long id) {
        superuser().sql("UPDATE site.sample_order SET completed_at = :now WHERE id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
    }

    @Override
    protected void withdraw(long memberId) {
        AdminBrowser member = members.get(memberId);
        if (member == null) {
            throw new IllegalStateException("이 테스트가 만들지 않은 회원입니다: " + memberId);
        }
        int status = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":\"" + PASSWORD
                + "\",\"contentChoice\":\"DELETE\"}")
                .getStatus();
        assertThat(status).as("탈퇴 응답")
                .isEqualTo(204);
    }

    @Test
    @DisplayName("가입하지 않은 사람의 주문은 구매자가 청약철회를 할 수 있는 석 달 동안 분리하지 않고, 지나면 분리한다")
    void separateCompleted_guestOrder_waitsThreeMonths() {
        // Given
        completeTrade(createGuestTrade("비회원구매자"));

        // When
        clock.advance(Duration.ofDays(60));
        List<SeparatedTradeRecord> early = sampleOrderTradeRecords.separateCompleted();
        clock.advance(Duration.ofDays(33));
        List<SeparatedTradeRecord> late = sampleOrderTradeRecords.separateCompleted();

        // Then
        assertThat(List.of(early.size(), late.size())).containsExactly(0, 1);
    }

    @Test
    @DisplayName("판매하는 사이트로 실행하면 두 거래 기록에 알맞은 계약 테스트가 있다: 표시·광고 기록은 구매자 정보가 없는 기록의 테스트로 충분하다")
    void findProblems_sellingDemo_hasNoMissingTradeContract() {
        // When
        List<String> problems = KaslContractCoverage.findProblems(context);

        // Then
        assertThat(problems).noneMatch(problem -> problem.startsWith("거래 기록"));
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
