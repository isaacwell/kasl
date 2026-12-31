package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.internal.ReportAutoBlockAlerts;
import dev.isaacwell.kasl.moderation.internal.ReportJobs;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 대상 종류마다 정하는 신고 처리: 받지 않는 사유, 불법촬영물등 신고를 차단하지 않고 알리는 종류, 묶음마다의 상한과 자동 차단의 알림. */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationTargetPolicyTest.Targets.class}, properties = {
                "kasl.ops-alert.recipients=" + MeasureTestSupport.OPS_EMAIL})
class ModerationTargetPolicyTest extends MeasureTestSupport {

    private static final String NOT_BLOCKED = "숨김 처리되지 않은 불법촬영물 등 신고";

    private static final String AUTO_BLOCKED = "불법촬영물 등 신고로 바로 숨김 처리한 게시물";

    @Autowired
    private Customers customers;

    @Autowired
    private Shops shops;

    @Autowired
    private ReportJobs jobs;

    @Autowired
    private ReportAutoBlockAlerts autoBlockAlerts;

    @Override
    MemoryPosts posts() {
        return customers;
    }

    private long opsMails(String subject) {
        return sentTo(OPS_EMAIL).stream()
                .filter(mail -> mail.subject()
                        .contains(subject))
                .count();
    }

    private static long queued() {
        return db().sql("SELECT count(*) FROM kasl.report_auto_block_alert")
                .query(Long.class)
                .single();
    }

    private MockHttpServletResponse reportShop(long shop, String ip) {
        return admins.newBrowser()
                .remoteAddress(ip)
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + shops.type() + "\",\"targetId\":" + shop
                        + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");
    }

    @Nested
    @DisplayName("illegalFilmingIntake 테스트")
    class IllegalFilmingIntakeTest {

        @Test
        @DisplayName("차단하지 않기로 한 종류의 신고는 차단하지 않고, 매시 작업을 기다리지 않고 바로 운영 담당자에게 알린다")
        void report_alertOnReceipt_alertsAtOnceWithoutBlocking() {
            // Given
            long customer = customers.create();

            // When
            long id = report(customer, "ILLEGAL_FILMING");

            // Then
            assertThat(customers.blocked(customer)).isFalse();
            JsonNode view = view(id);
            assertThat(view.get("status")
                    .asString() + " "
                    + view.get("autoBlockSkipped")
                            .asString())
                    .isEqualTo("OPEN TARGET_POLICY");
            assertThat(view.get("alertOnReceiptReason")
                    .asString()).isEqualTo(Customers.WHY);
            assertThat(opsMails(NOT_BLOCKED)).isEqualTo(1);
            assertThat(queued()).isZero();
        }

        @Test
        @DisplayName("처리하지 않은 동안 한 시간마다 다시 알린다")
        void report_alertOnReceipt_repeatsHourly() {
            // Given
            report(customers.create(), "ILLEGAL_FILMING");
            clock.advance(Duration.ofHours(1));

            // When
            jobs.runPurge();
            clock.advance(Duration.ofHours(1));
            jobs.runPurge();

            // Then
            assertThat(opsMails(NOT_BLOCKED)).isEqualTo(3);
        }

        @Test
        @DisplayName("정식 신고서를 받아도 차단하지 않고 한 번 더 알린다")
        void submitFormal_alertOnReceipt_alertsAgainWithoutBlocking() {
            // Given
            long customer = customers.create();
            AdminBrowser visitor = admins.newBrowser()
                    .remoteAddress("203.0.113.200");
            String token = visitor.json(visitor.postJson(ReportLookup.PUBLIC_PATH, "{" + target(customer)
                    + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}"))
                    .get("formalToken")
                    .asString();
            clock.advance(Duration.ofMinutes(1));

            // When
            MockHttpServletResponse formal = visitor.postJson(ReportLookup.PUBLIC_PATH + "/formal", "{\"token\":\""
                    + token + "\",\"name\":\"신고인\",\"phone\":\"010-0000-0000\",\"email\":\"victim@example.com\","
                    + "\"consent\":true}");

            // Then
            assertThat(formal.getStatus()).isEqualTo(201);
            assertThat(customers.blocked(customer)).isFalse();
            assertThat(opsMails(NOT_BLOCKED)).isEqualTo(2);
        }

        @Test
        @DisplayName("관리자가 대신 등록한 요청은 이 종류에서도 차단한다")
        void registerAgency_alertOnReceipt_blocks() {
            // Given
            long customer = customers.create();

            // When
            MockHttpServletResponse response = reportAdmin().postJson(REPORTS + "/agency", "{" + target(customer)
                    + ",\"requestKind\":\"AGENCY\",\"agencyName\":\"시험상담소\",\"channel\":\"EMAIL\","
                    + "\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(customers.blocked(customer)).isTrue();
            assertThat(queued()).isZero();
        }

        @Test
        @DisplayName("이유가 비어 있으면 거부한다")
        void alertOnReceipt_blankReason_isRejected() {
            assertThatThrownBy(() -> IllegalFilmingIntake.alertOnReceipt(" ")).isInstanceOf(
                    IllegalArgumentException.class);
        }

        @Test
        @DisplayName("조치하지 않을 때 확인하는 문구를 종류마다 정하면 화면과 오류에 그 문구를 쓴다")
        void handle_ownConfirmText_isUsedInViewAndError() {
            // Given
            long id = report(customers.create(), "ILLEGAL_FILMING");

            // When
            MockHttpServletResponse response = tryHandle(id, "\"action\":\"DISMISS\"");

            // Then
            assertThat(view(id).get("confirmNotIllegal")
                    .asString()).isEqualTo(Customers.CONFIRM);
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(reportAdmin().json(response)
                    .toString()).contains(Customers.CONFIRM);
        }
    }

    @Nested
    @DisplayName("reasons 테스트")
    class ReasonsTest {

        @Test
        @DisplayName("받지 않는 사유의 신고는 400이고 저장하지 않는다")
        void report_excludedReason_isRejected() {
            // Given
            long customer = customers.create();

            // When
            MockHttpServletResponse response = tryReport(customer, "SPAM");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(admins.newBrowser()
                    .json(response)
                    .toString()).contains("이 신고 사유는 여기에서 받지 않습니다");
            assertThat(db().sql("SELECT count(*) FROM kasl.report")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("신고 화면은 종류마다 받는 사유를 조회한다. 모르는 종류는 400이다")
        void options_byType_listsAcceptedReasons() {
            // Given
            AdminBrowser visitor = admins.newBrowser();
            String url = ReportLookup.PUBLIC_PATH + "/options?targetType=";

            // When
            JsonNode customer = visitor.json(visitor.get(url + customers.type()));
            JsonNode shop = visitor.json(visitor.get(url + shops.type()));

            // Then
            assertThat(customer.get("reasons")
                    .toString()).contains("ILLEGAL_FILMING", "RIGHTS_INFRINGEMENT")
                    .doesNotContain("SPAM");
            assertThat(shop.get("reasons")
                    .size()).isEqualTo(ReportReason.values().length);
            assertThat(visitor.get(url + "unknown")
                    .getStatus()).isEqualTo(400);
        }

        @ParameterizedTest
        @EnumSource(value = ReportReason.class, names = {"ILLEGAL_FILMING", "RIGHTS_INFRINGEMENT"})
        @DisplayName("법이 신고와 삭제요청을 정한 사유는 제외할 수 없다")
        void except_lawfulReason_isRejected(ReportReason reason) {
            assertThatThrownBy(() -> ReportReasons.except("받지 않는다", ReportReason.SPAM, reason)).isInstanceOf(
                    IllegalArgumentException.class)
                    .hasMessageContaining(reason.name());
        }
    }

    @Nested
    @DisplayName("자동 차단의 상한과 알림 테스트")
    class AutoBlockTest {

        @Test
        @DisplayName("한 묶음이 한 시간의 상한에 닿아도 다른 묶음의 신고는 차단한다")
        void report_groupLimitReached_blocksOtherGroupOnly() {
            // Given
            for (int count = 0; count < 3; count++) {
                reportShop(shops.create("customer-1"), "203.0.113." + (100 + count));
            }
            long sameGroup = shops.create("customer-1");
            long otherGroup = shops.create("customer-2");

            // When
            reportShop(sameGroup, "203.0.113.110");
            reportShop(otherGroup, "203.0.113.111");

            // Then
            assertThat(shops.blocked(sameGroup) + " " + shops.blocked(otherGroup)).isEqualTo("false true");
        }

        @Test
        @DisplayName("접수하면서 바로 차단한 신고를 한 통으로 묶어 알리고, 메일에는 건수와 시각만 적는다")
        void sendPending_autoBlocked_sendsOneMailWithCountsOnly() {
            // Given
            long first = shops.create("customer-1");
            reportShop(first, "203.0.113.120");
            clock.advance(Duration.ofMinutes(1));
            reportShop(shops.create("customer-2"), "203.0.113.121");

            // When
            int sent = autoBlockAlerts.sendPending();

            // Then
            assertThat(sent + " " + queued() + " " + opsMails(AUTO_BLOCKED)).isEqualTo("2 0 1");
            assertThat(sentTo(OPS_EMAIL).getFirst()
                    .text()).contains("2")
                    .doesNotContain("customer-1", "203.0.113", shops.type());
        }

        @Test
        @DisplayName("바로 차단하지 않는 사유의 신고는 알리지 않는다")
        void sendPending_otherReason_sendsNothing() {
            // Given
            report(customers.create(), "ABUSE");

            // When
            int sent = autoBlockAlerts.sendPending();

            // Then
            assertThat(sent).isZero();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        Customers policyCustomers() {
            return new Customers();
        }

        @Bean
        Shops policyShops() {
            return new Shops();
        }

        @Bean
        MessageBasenames policyMessages() {
            return () -> List.of("messages/target-policy-test");
        }
    }

    /** 차단하면 고객의 사이트 전체가 중단되는 종류. */
    static class Customers extends MemoryPosts {

        static final String WHY = "차단하면 고객의 사이트 전체가 표시되지 않습니다.";

        static final String CONFIRM = "고객의 사이트를 직접 확인했고 불법촬영물이 없다고 판단했습니다.";

        @Override
        public String type() {
            return "policy-customer";
        }

        @Override
        public ReportReasons reasons() {
            return ReportReasons.except("광고는 문의로 받는다", ReportReason.SPAM);
        }

        @Override
        public IllegalFilmingIntake illegalFilmingIntake() {
            return IllegalFilmingIntake.alertOnReceipt(WHY);
        }
    }

    /** 고객마다 상한을 따로 세는 종류. */
    static class Shops extends MemoryPosts {

        private final Map<Long, String> groups = new ConcurrentHashMap<>();

        @Override
        public String type() {
            return "policy-shop";
        }

        long create(String group) {
            long id = create();
            groups.put(id, group);
            return id;
        }

        @Override
        public String autoBlockGroup(long targetId) {
            return groups.getOrDefault(targetId, "none");
        }
    }
}
