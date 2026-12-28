package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiExceptions.AiLimitExceededException;
import dev.isaacwell.kasl.ai.internal.AiVisitorController;
import dev.isaacwell.kasl.ai.internal.AiVisitorLimits;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication.ScriptedAiProvider;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.net.InetAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 방문자 AI의 사이트 전체 하루 질문 수: 방문자 한 사람의 한도와 따로, 모든 방문자의 질문을 한국 시간의 하루 단위로 함께 센다. 넘으면 429 {@code SITE_DAY}와 안내, 운영 알림 메일은 그날
 * 한 번, 대시보드의 점검 알림. 공급자는 각본대로 답하는 테스트용 구현이고 메일은 발송 대기에만 들어간다(실제 발송 없음).
 */
@KaslIntegrationTest(classes = AiTestApplication.class, properties = {"kasl.ai.visitor-assistant.enabled=true",
        "kasl.ai.visitor-assistant.name=챗봇", "kasl.ai.visitor-assistant.scope=교회 안내와 예배 일정",
        "kasl.ai.visitor-assistant.ip-per-minute=2", "kasl.ai.visitor-assistant.site-per-day=3",
        "kasl.ops-alert.recipients=ops@example.org"})
class AiVisitorSiteLimitTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ScriptedAiProvider provider;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private AiSettings aiSettings;

    @Autowired
    private AiVisitorLimits limits;

    @BeforeEach
    void resetSharedTestState() {
        AiFixtures.reset(provider, clock, settings);
        // 처리방침을 시행하기 전에는 방문자의 질문을 받지 않는다
        admins.enforceRequiredDocuments();
    }

    /** 방문자 하나(주소와 세션이 저마다 다르다)가 질문 하나를 한다. */
    private MockHttpServletResponse askAs(int visitor) {
        provider.answer("답" + visitor);
        return admins.newBrowser()
                .remoteAddress("203.0.113." + visitor)
                .postJson(AiVisitorController.CHAT, AiFixtures.json(Map.of("sessionId", "session-site-" + (1000
                        + visitor), "message", "질문" + visitor)));
    }

    private JsonNode problemOf(MockHttpServletResponse response) {
        return admins.newBrowser()
                .json(response);
    }

    private static long alertMails() {
        return AiFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = 'ops.ai-visitor-site-limit'")
                .query(Long.class)
                .single();
    }

    private List<String> alertKinds() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        MockHttpServletResponse response = admin.get("/api/admin/dashboard/review-alerts");
        assertThat(response.getStatus()).as("점검 알림 응답")
                .isEqualTo(200);
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : admin.json(response)) {
            kinds.add(alert.get("kind")
                    .asString());
        }
        return kinds;
    }

    @Nested
    @DisplayName("chat 테스트(사이트 전체 하루 한도)")
    class ChatSiteLimitTest {

        @Test
        @DisplayName("모든 방문자의 질문이 사이트 전체 하루 한도를 넘으면 429 SITE_DAY와 오늘은 더 받을 수 없다는 안내를 준다")
        void chat_overSiteDailyLimit_returnsLimitExceededWithNotice() {
            // Given
            List<Integer> statuses = new ArrayList<>();
            for (int visitor = 1; visitor <= 3; visitor++) {
                statuses.add(askAs(visitor).getStatus());
            }

            // When
            MockHttpServletResponse response = askAs(4);

            // Then
            JsonNode problem = problemOf(response);
            assertThat(statuses + " " + response.getStatus() + " " + problem.path("code")
                    .asString("") + " "
                    + problem.path("scope")
                            .asString("")
                    + " " + problem.path("detail")
                            .asString(""))
                    .isEqualTo("[200, 200, 200] 429 ai-limit-exceeded SITE_DAY "
                            + "오늘은 질문을 더 받을 수 없습니다. 내일 다시 이용해 주세요.");
        }

        @Test
        @DisplayName("사이트 전체 한도에 걸린 질문은 공급자를 부르지 않는다")
        void chat_overSiteDailyLimit_doesNotCallProvider() {
            // Given
            for (int visitor = 1; visitor <= 3; visitor++) {
                askAs(visitor);
            }

            // When
            askAs(4);

            // Then
            assertThat(provider.requests()).hasSize(3);
        }

        @Test
        @DisplayName("한국 시간으로 날이 바뀌면 다시 질문을 받는다")
        void chat_nextKoreanDay_acceptsAgain() {
            // Given
            for (int visitor = 1; visitor <= 4; visitor++) {
                askAs(visitor);
            }
            clock.advance(Duration.ofDays(1));

            // When
            MockHttpServletResponse response = askAs(5);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("방문자 한 사람의 한도에 걸린 질문은 사이트 전체 한도를 쓰지 않는다")
        void chat_blockedByVisitorLimit_doesNotSpendSiteLimit() {
            // Given: 한 방문자가 분당 한도(2)를 채우고 두 번 더 물어 막힌다
            for (int count = 0; count < 4; count++) {
                askAs(1);
            }

            // When
            MockHttpServletResponse response = askAs(2);

            // Then: 받아들인 질문이 둘뿐이라 다른 방문자의 질문은 세 번째로 받는다
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("최고관리자가 사이트 설정에서 바꾼 사이트 전체 한도가 곧바로 걸린다")
        void chat_siteLimitFromSettings_appliesImmediately() {
            // Given
            settings.set(aiSettings.visitorSitePerDay(), 1L, SettingChange.because("시험"));
            askAs(1);

            // When
            MockHttpServletResponse response = askAs(2);

            // Then
            assertThat(problemOf(response).path("scope")
                    .asString("")).isEqualTo("SITE_DAY");
        }

        @Test
        @DisplayName("사이트 전체 한도를 넘으면 운영 알림 메일을 그날 한 번만 보낸다")
        void chat_overSiteDailyLimitTwice_sendsOpsAlertOnce() {
            // Given
            for (int visitor = 1; visitor <= 3; visitor++) {
                askAs(visitor);
            }
            long before = alertMails();
            askAs(4);

            // When
            askAs(5);

            // Then
            assertThat(before + " " + alertMails()).isEqualTo("0 1");
        }

        @Test
        @DisplayName("다음 날 다시 한도를 넘으면 운영 알림 메일을 다시 보낸다")
        void chat_overSiteDailyLimitNextDay_sendsOpsAlertAgain() {
            // Given
            for (int visitor = 1; visitor <= 4; visitor++) {
                askAs(visitor);
            }
            clock.advance(Duration.ofDays(1));
            for (int visitor = 5; visitor <= 7; visitor++) {
                askAs(visitor);
            }

            // When
            askAs(8);

            // Then
            assertThat(alertMails()).isEqualTo(2);
        }

        @Test
        @DisplayName("사이트 전체 한도에 닿은 날에는 대시보드의 점검 알림에 뜬다")
        void chat_siteDailyLimitReached_raisesReviewAlert() {
            // Given
            for (int visitor = 1; visitor <= 2; visitor++) {
                askAs(visitor);
            }
            boolean before = alertKinds().contains("ai-visitor-site-limit");

            // When
            askAs(3);

            // Then
            assertThat(before + " " + alertKinds().contains("ai-visitor-site-limit")).isEqualTo("false true");
        }
    }

    @Nested
    @DisplayName("hit 테스트")
    class HitTest {

        @Test
        @DisplayName("동시에 몰린 서로 다른 방문자의 질문도 사이트 전체 한도만큼만 지나간다")
        void hit_concurrentVisitors_passExactlySiteLimit() throws Exception {
            // Given
            int requests = 12;
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(requests);
            List<Future<Boolean>> results = new ArrayList<>();

            // When
            int passed = 0;
            try {
                for (int index = 0; index < requests; index++) {
                    ClientAddress client = new ClientAddress(InetAddress.getByName("198.51.100." + (index + 1)));
                    String session = "session-race-" + (1000 + index);
                    results.add(pool.submit(() -> {
                        start.await();
                        try {
                            limits.hit(client, session);
                            return true;
                        } catch (AiLimitExceededException e) {
                            return false;
                        }
                    }));
                }
                start.countDown();
                for (Future<Boolean> result : results) {
                    if (result.get(60, TimeUnit.SECONDS)) {
                        passed++;
                    }
                }
            } finally {
                pool.shutdownNow();
            }

            // Then
            assertThat(passed).isEqualTo(3);
        }
    }
}
