package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestPolicyFacts;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 켠 기능(비회원 댓글, 방문자 AI)을 시행 중인 처리방침이 다루는지의 판정과, 다루지 않을 때 관리자에게 알리는 곳(점검 알림, 사이트 공개 준비의 시행 단계, 문서 목록). 판정은 본문이 아니라 그 버전에
 * 저장된 설정으로 하고 시행 예정인 버전은 세지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyPolicyGapTest {

    /** 관리자가 직접 쓴 본문: 템플릿의 글이 없다. */
    private static final String BODY = "<h2>목적</h2><p>직접 쓴 본문</p>";

    private static final String PROVIDER = "example-ai";

    private static final String RECIPIENT = "Example AI Inc.";

    private static final String COUNTRY = "미국";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private TestPolicyFacts.Mutable facts;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        facts.clear();
    }

    @AfterEach
    void restore() {
        facts.clear();
        PolicyTestSupport.clearContacts(settings);
    }

    private void useVisitorAi() {
        facts.useVisitorAi(PROVIDER, RECIPIENT, COUNTRY);
    }

    private AdminBrowser superAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static JsonNode enforceToday(AdminBrowser browser) {
        return PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, BODY, TODAY);
    }

    /** 두 번째 버전을 7일 뒤로 예약한다. */
    private static JsonNode schedule(AdminBrowser browser) {
        return PolicyTestSupport.createEnforced(browser, PolicyKind.PRIVACY_POLICY, BODY + "<p>고침</p>", TODAY.plusDays(
                7));
    }

    private void takeEffect() {
        clock.advance(Duration.ofDays(7));
        documents.enforceDue();
    }

    /** 비회원 댓글과 방문자 AI를 받는지: 시행 중인 버전이 다루면 그 버전, 아니면 빈 글자. */
    private List<String> accepted() {
        List<PolicyFact> now = facts.facts()
                .stream()
                .filter(fact -> fact.key()
                        .startsWith("ai."))
                .toList();
        return Stream.of(documents.privacyVersionForGuestComments(), documents.privacyVersionForVisitorAi(now))
                .map(version -> Objects.requireNonNullElse(version, ""))
                .toList();
    }

    /** 처리방침의 점검 알림: "이름 사유". */
    private List<String> alerts() {
        return reviewAlerts.current()
                .stream()
                .filter(alert -> alert.type()
                        .code()
                        .startsWith("privacy-policy-"))
                .map(alert -> alert.type()
                        .code() + " " + alert.reason())
                .toList();
    }

    private static JsonNode effectStep(AdminBrowser browser) {
        for (JsonNode step : browser.json(browser.get("/api/admin/dashboard/launch-checklist"))
                .get("steps")) {
            if (step.get("code")
                    .asString()
                    .equals("privacy-policy-effect")) {
                return step;
            }
        }
        throw new AssertionError("처리방침의 시행 단계가 없습니다");
    }

    private static String effectState(AdminBrowser browser) {
        return effectStep(browser).get("state")
                .asString();
    }

    @Nested
    @DisplayName("시행 중인 버전이 다루는지의 판정 테스트")
    class CoverageTest {

        @Test
        @DisplayName("두 기능을 처음부터 켜고 시행했으면 직접 쓴 본문이어도 받고, 알리지 않는다")
        void enabledBeforeEnforcement_isAccepted() {
            // Given
            facts.useGuestComments();
            useVisitorAi();

            // When
            enforceToday(superAdmin());

            // Then
            assertThat(List.of(accepted(), documents.privacyGaps(), alerts())).containsExactly(List.of("1", "1"), Set
                    .of(), List.of());
        }

        @Test
        @DisplayName("시행한 뒤 켜면 받지 않고, 새 버전이 시행 예정인 동안에도 받지 않다가 시행일이 되면 받는다")
        void enabledAfterEnforcement_isAcceptedWhenNewVersionTakesEffect() {
            // Given
            AdminBrowser browser = superAdmin();
            enforceToday(browser);
            facts.useGuestComments();
            useVisitorAi();
            List<String> enabled = accepted();

            // When
            schedule(browser);
            List<String> scheduled = accepted();
            takeEffect();

            // Then
            assertThat(List.of(enabled, scheduled, accepted())).containsExactly(List.of("", ""), List.of("", ""),
                    List.of(
                            "2", "2"));
        }

        @Test
        @DisplayName("초안이나 시행 예정인 첫 버전만 있으면 두 기능을 켜고 만들었어도 받지 않는다")
        void draftOrScheduledOnly_isNotAccepted() {
            // Given
            facts.useGuestComments();
            useVisitorAi();
            AdminBrowser browser = superAdmin();
            JsonNode draft = PolicyTestSupport.updateBody(browser, PolicyTestSupport.createDraft(browser,
                    PolicyKind.PRIVACY_POLICY), BODY);
            List<String> drafted = accepted();

            // When
            int status = PolicyTestSupport.enforce(browser, draft, TODAY.plusDays(7))
                    .getStatus();

            // Then
            assertThat(List.of(drafted, status, accepted())).containsExactly(List.of("", ""), 200, List.of("", ""));
        }

        static Stream<Arguments> destinations() {
            return Stream.of(Arguments.of("업체", "other-ai", RECIPIENT, COUNTRY), Arguments.of("이전받는 자", PROVIDER,
                    "Other AI Inc.", COUNTRY), Arguments.of("국가", PROVIDER, RECIPIENT, "일본"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("destinations")
        @DisplayName("방문자의 질문을 보내는 곳이 달라지면 방문자 AI만 받지 않고, 되돌리면 새 버전 없이 받는다")
        void destinationChanged_blocksVisitorAiOnly(String name, String provider, String recipient, String country) {
            // Given
            facts.useGuestComments();
            useVisitorAi();
            enforceToday(superAdmin());

            // When
            facts.useVisitorAi(provider, recipient, country);
            List<String> changed = accepted();
            Set<PrivacyPolicyGap> gaps = documents.privacyGaps();
            useVisitorAi();

            // Then
            assertThat(List.of(changed, gaps, accepted())).containsExactly(List.of("1", ""), Set.of(
                    PrivacyPolicyGap.VISITOR_AI), List.of("1", "1"));
        }

        @Test
        @DisplayName("보유 기간이나 학습 사용만 달라지면 막지 않고 갱신하라고만 알린다")
        void retentionChanged_isOutdatedOnly() {
            // Given
            useVisitorAi();
            facts.put("ai.transfer.retention", "30일");
            enforceToday(superAdmin());

            // When
            facts.put("ai.transfer.retention", "60일");

            // Then
            assertThat(List.of(accepted().get(1), alerts())).containsExactly("1", List.of(
                    "privacy-policy-outdated facts-changed"));
        }
    }

    @Nested
    @DisplayName("관리자에게 알리는 곳 테스트")
    class NoticeTest {

        @ParameterizedTest
        @CsvSource({"true, false, guest-uncovered, 지금은 비회원 댓글을 받지 않습니다.",
                "false, true, visitor-ai-uncovered, 지금은 방문자 AI가 방문자의 질문을 받지 않습니다.",
                "true, true, guest-and-ai-uncovered, 지금은 비회원 댓글과 방문자 AI의 질문을 받지 않습니다."})
        @DisplayName("다루지 않는 기능에 맞는 알림 하나만 내고, 초안이 있으면 초안에, 시행 예정이면 그 버전에 반영하라고 한다")
        void uncovered_alertsOnceWithTheNextAction(boolean guests, boolean visitorAi, String reason, String sentence) {
            // Given
            AdminBrowser browser = superAdmin();
            enforceToday(browser);
            JsonNode scheduled = schedule(browser);

            // When
            if (guests) {
                facts.useGuestComments();
            }
            if (visitorAi) {
                useVisitorAi();
            }
            List<String> whileScheduled = alerts();
            String scheduledState = effectState(browser);
            long id = scheduled.get("id")
                    .asLong();
            browser.post(BASE + "/" + id + "/cancel-schedule");
            List<String> whileDraft = alerts();
            JsonNode step = effectStep(browser);

            // Then
            assertThat(List.of(whileScheduled, scheduledState, whileDraft, step.get("state")
                    .asString(),
                    step.get("reason")
                            .asString()
                            .contains(sentence),
                    step.get("reason")
                            .asString()
                            .contains("작성 중인 초안에"),
                    step.get("linkId")
                            .asLong() == id))
                    .containsExactly(List.of("privacy-policy-missing " + reason + "-scheduled"), "OPEN", List.of(
                            "privacy-policy-missing " + reason + "-draft"), "OPEN", true, true, true);
        }

        @Test
        @DisplayName("초안이 없으면 새 버전을 만들라고 하고, 다루는 버전을 예약하면 알림이 그치고 공개 준비는 기다림이다가 시행되면 끝난다")
        void uncovered_coveringVersion_finishesTheStep() {
            // Given
            AdminBrowser browser = superAdmin();
            enforceToday(browser);
            String before = effectState(browser);
            facts.useGuestComments();
            useVisitorAi();
            List<String> uncovered = alerts();
            JsonNode step = effectStep(browser);
            boolean asksNewVersion = step.get("reason")
                    .asString()
                    .contains("[새 버전 만들기]");

            // When
            schedule(browser);
            List<Object> scheduled = List.of(alerts(), effectState(browser));
            takeEffect();
            AdminBrowser later = superAdmin();

            // Then
            assertThat(List.of(before, uncovered, step.get("state")
                    .asString(), asksNewVersion, scheduled, alerts(), effectState(later)))
                    .containsExactly("DONE", List.of("privacy-policy-missing guest-and-ai-uncovered"), "OPEN", true,
                            List
                                    .of(List.of(), "WAITING"),
                            List.of(), "DONE");
        }

        @Test
        @DisplayName("시행 예정인 버전이 일부만 다루면 그 버전에 남은 것만 알린다")
        void uncovered_scheduledCoversPart_alertsTheRest() {
            // Given
            AdminBrowser browser = superAdmin();
            enforceToday(browser);
            facts.useGuestComments();
            schedule(browser);

            // When
            useVisitorAi();

            // Then
            assertThat(alerts()).containsExactly("privacy-policy-missing visitor-ai-uncovered-scheduled");
        }

        @Test
        @DisplayName("시행 중인 버전이 없으면 처리방침이 없다고만 알린다")
        void noCurrentVersion_alertsMissingOnly() {
            // When
            facts.useGuestComments();
            useVisitorAi();

            // Then
            assertThat(List.of(documents.privacyGaps(), alerts())).containsExactly(Set.of(), List.of(
                    "privacy-policy-missing no-current"));
        }

        @Test
        @DisplayName("문서 목록은 막힌 기능의 이름을 준다")
        void kinds_uncovered_listsGaps() {
            // Given
            AdminBrowser browser = superAdmin();
            enforceToday(browser);
            facts.useGuestComments();
            useVisitorAi();

            // When
            JsonNode kinds = browser.json(browser.get(BASE + "/kinds"));

            // Then
            assertThat(kinds.get("privacyGaps")
                    .valueStream()
                    .map(JsonNode::asString)
                    .toList()).containsExactly("GUEST_COMMENTS", "VISITOR_AI");
        }
    }
}
