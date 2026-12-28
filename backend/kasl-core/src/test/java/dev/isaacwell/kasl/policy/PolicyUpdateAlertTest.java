package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.PolicyTestSupport.BASE;
import static dev.isaacwell.kasl.policy.PolicyTestSupport.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.LaunchStepState;
import dev.isaacwell.kasl.review.ReviewAlert;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 시행을 예약한 뒤의 점검 알림과 시행 중인 버전의 화면: 예약한 버전에 달라진 설정이 들어 있으면 할 일이 끝난 것이고, 예약한 뒤에 설정이 또 달라졌으면 그 버전을 고쳐야 한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PolicyUpdateAlertTest {

    /** 테스트가 바꾸는 사실. */
    private static final String FACT = "retention.test-setting";

    private static final String BODY = "<h2>목적</h2><p>본문</p>";

    /** 종류마다 "갱신 필요" 알림의 이름. */
    private static final Map<PolicyKind, String> OUTDATED = Map.of(PolicyKind.PRIVACY_POLICY, "privacy-policy-outdated",
            PolicyKind.CHILD_PRIVACY, "child-privacy-outdated", PolicyKind.INTERNAL_PLAN, "internal-plan-outdated",
            PolicyKind.TERMS, "terms-outdated");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PolicyDocuments documents;

    @Autowired
    private ReviewAlerts reviewAlerts;

    @Autowired
    private LaunchChecklist launchChecklist;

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
        facts.enableUnder14();
        facts.put(FACT, "P1Y");
        // 이용약관을 쓰는 사이트
        facts.useSignupMode("open");
    }

    @AfterEach
    void restore() {
        facts.clear();
        PolicyTestSupport.clearContacts(settings);
    }

    /** 첫 버전을 시행한 뒤에 설정 하나가 달라진 사이트의 최고관리자. */
    private AdminBrowser createOutdated(PolicyKind kind) {
        AdminBrowser browser = admins.loginAsSuperAdmin()
                .reauthenticate();
        PolicyTestSupport.createEnforced(browser, kind, BODY, TODAY);
        change(kind);
        return browser;
    }

    /** 그 문서에 적는 설정 하나를 바꾼다. */
    private void change(PolicyKind kind) {
        if (kind == PolicyKind.TERMS) {
            facts.useSignupMode("approval");
        } else {
            facts.put(FACT, "P2Y");
        }
    }

    /** 앞에서 바꾼 설정을 한 번 더 바꾼다. */
    private void changeAgain(PolicyKind kind) {
        if (kind == PolicyKind.TERMS) {
            facts.useSignupMode("invite");
        } else {
            facts.put(FACT, "P3Y");
        }
    }

    /** 그 뒤에 두 번째 버전을 7일 뒤로 예약했다. */
    private static JsonNode schedule(AdminBrowser browser, PolicyKind kind) {
        JsonNode scheduled = PolicyTestSupport.createEnforced(browser, kind, BODY + "<p>고침</p>", TODAY.plusDays(7));
        assertThat(scheduled.path("status")
                .asString()).isEqualTo("SCHEDULED");
        return scheduled;
    }

    private static void cancel(AdminBrowser browser, JsonNode scheduled) {
        assertThat(browser.post(BASE + "/" + scheduled.path("id")
                .asLong() + "/cancel-schedule")
                .getStatus()).isEqualTo(200);
    }

    private void takeEffect() {
        clock.advance(Duration.ofDays(7));
        documents.enforceDue();
    }

    /** 그 이름의 알림의 사유. 로그인 세션과 관계없이 화면과 같은 판정으로 센다. */
    private List<String> reasons(String type) {
        return reviewAlerts.current()
                .stream()
                .filter(alert -> alert.type()
                        .code()
                        .equals(type))
                .map(ReviewAlert::reason)
                .toList();
    }

    private List<String> outdated(PolicyKind kind) {
        return reasons(Objects.requireNonNull(OUTDATED.get(kind)));
    }

    private static String message(AdminBrowser browser, String type) {
        for (JsonNode alert : browser.json(browser.get("/api/admin/dashboard/review-alerts"))) {
            if (alert.path("kind")
                    .asString()
                    .equals(type)) {
                return alert.path("message")
                        .asString();
            }
        }
        return "";
    }

    private static JsonNode current(AdminBrowser browser, PolicyKind kind) {
        for (JsonNode item : browser.json(browser.get(BASE + "?kind=" + kind))
                .path("items")) {
            if (item.path("status")
                    .asString()
                    .equals("CURRENT")) {
                return browser.json(browser.get(BASE + "/" + item.path("id")
                        .asLong()));
            }
        }
        throw new AssertionError("시행 중인 버전이 없습니다: " + kind);
    }

    @Nested
    @DisplayName("outdated 알림 테스트")
    class OutdatedAlertTest {

        @ParameterizedTest
        @EnumSource(value = PolicyKind.class, names = {"PRIVACY_POLICY", "CHILD_PRIVACY", "INTERNAL_PLAN",
                "TERMS"})
        @DisplayName("달라진 설정이 들어 있는 버전을 예약하면 알림이 그치고, 시행일이 되어도 나오지 않는다")
        void scheduled_upToDate_hasNoAlert(PolicyKind kind) {
            // Given
            AdminBrowser browser = createOutdated(kind);
            List<String> before = outdated(kind);

            // When
            schedule(browser, kind);
            List<String> scheduled = outdated(kind);
            takeEffect();

            // Then
            assertThat(List.of(before, scheduled, outdated(kind)))
                    .containsExactly(List.of("facts-changed"), List.of(), List.of());
        }

        @ParameterizedTest
        @EnumSource(value = PolicyKind.class, names = {"PRIVACY_POLICY", "CHILD_PRIVACY", "INTERNAL_PLAN",
                "TERMS"})
        @DisplayName("예약한 뒤에 설정이 또 달라지면 예약한 버전이 다르다고 알리고, 고쳐서 다시 예약하면 그친다")
        void scheduled_changedAgain_alertsScheduledVersion(PolicyKind kind) {
            // Given
            AdminBrowser browser = createOutdated(kind);
            JsonNode scheduled = schedule(browser, kind);

            // When
            changeAgain(kind);
            List<String> changed = outdated(kind);
            cancel(browser, scheduled);
            JsonNode draft = browser.json(browser.get(BASE + "/" + scheduled.path("id")
                    .asLong()));
            int again = PolicyTestSupport.enforce(browser, draft, TODAY.plusDays(7))
                    .getStatus();

            // Then
            assertThat(List.of(changed, again, outdated(kind)))
                    .containsExactly(List.of("facts-changed-scheduled"), 200, List.of());
        }

        @ParameterizedTest
        @EnumSource(value = PolicyKind.class, names = {"PRIVACY_POLICY", "CHILD_PRIVACY", "INTERNAL_PLAN",
                "TERMS"})
        @DisplayName("예약을 취소하면 다시 알리고, 새 버전을 만들라고 하지 않고 돌아온 초안에 반영하라고 한다")
        void scheduled_cancelled_alertsDraft(PolicyKind kind) {
            // Given
            AdminBrowser browser = createOutdated(kind);

            // When
            cancel(browser, schedule(browser, kind));

            // Then
            assertThat(outdated(kind)).containsExactly("facts-changed-draft");
        }

        @Test
        @DisplayName("만 14세 미만 가입을 그만 받으면 아동용 안내의 새 버전을 만들 수 없으므로 갱신하라고 하지 않는다")
        void childPrivacy_noLongerAvailable_hasNoAlert() {
            // Given
            createOutdated(PolicyKind.CHILD_PRIVACY);
            List<String> before = outdated(PolicyKind.CHILD_PRIVACY);

            // When
            facts.put("member.under-14", "blocked");

            // Then
            assertThat(List.of(before, outdated(PolicyKind.CHILD_PRIVACY))).containsExactly(List.of("facts-changed"),
                    List.of());
        }

        @Test
        @DisplayName("비회원 댓글을 다루지 않는 약관이라고 이미 알리면 같은 약관을 갱신하라고 한 번 더 알리지 않는다")
        void terms_guestsUncovered_alertsOnce() {
            // Given
            createOutdated(PolicyKind.TERMS);

            // When
            facts.useGuestComments();

            // Then
            assertThat(List.of(reasons("terms-missing"), outdated(PolicyKind.TERMS))).containsExactly(
                    List.of("guest-uncovered"), List.of());
        }

        @Test
        @DisplayName("설정을 시행 중인 버전의 값으로 되돌리면 예약한 버전이 달라진 것이라 알린다")
        void scheduled_factReverted_alertsScheduledVersion() {
            // Given
            schedule(createOutdated(PolicyKind.PRIVACY_POLICY), PolicyKind.PRIVACY_POLICY);

            // When
            facts.put(FACT, "P1Y");

            // Then
            assertThat(outdated(PolicyKind.PRIVACY_POLICY)).containsExactly("facts-changed-scheduled");
        }

        @Test
        @DisplayName("알림의 글은 어느 버전이 다른지와 할 일을 말한다")
        void message_namesTheVersionAndTheAction() {
            // Given
            AdminBrowser browser = createOutdated(PolicyKind.PRIVACY_POLICY);
            JsonNode scheduled = schedule(browser, PolicyKind.PRIVACY_POLICY);
            facts.put(FACT, "P3Y");

            // When
            String whileScheduled = message(browser, "privacy-policy-outdated");
            cancel(browser, scheduled);
            String whileDraft = message(browser, "privacy-policy-outdated");

            // Then
            assertThat(List.of(whileScheduled, whileDraft)).containsExactly(
                    "시행 예정인 처리방침(버전 2, 2026. 1. 8. 시행)이 지금의 사이트 설정과 1곳 다릅니다. 그 버전의 화면에서 시행 예약을 취소하고, "
                            + "초안에 달라진 설정을 반영해 다시 시행 예약해 주세요.",
                    "시행 중인 처리방침을 만든 뒤 사이트 설정이 1곳 달라졌습니다. 작성 중인 초안(버전 2)에 달라진 설정을 반영해 시행해 주세요.");
        }
    }

    @Nested
    @DisplayName("missing 알림 테스트")
    class MissingAlertTest {

        @ParameterizedTest
        @CsvSource({"PRIVACY_POLICY, privacy-policy-missing, privacy-policy-effect",
                "CHILD_PRIVACY, child-privacy-missing, child-privacy",
                "INTERNAL_PLAN, internal-plan-missing, internal-plan", "TERMS, terms-missing, terms-effect"})
        @DisplayName("첫 버전을 예약하면 시행 중인 문서가 없다는 알림이 그치고 공개 준비는 기다림이며, 취소하면 다시 알린다")
        void firstVersion_scheduled_isNotMissing(PolicyKind kind, String alert, String step) {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            List<Object> seen = new ArrayList<>(List.of(reasons(alert)
                    .size(), stepState(step)));

            // When
            JsonNode scheduled = schedule(browser, kind);
            seen.addAll(List.of(reasons(alert).size(), stepState(step)));
            cancel(browser, scheduled);
            seen.addAll(List.of(reasons(alert).size(), stepState(step)));

            // Then
            assertThat(seen).containsExactly(1, LaunchStepState.OPEN, 0, LaunchStepState.WAITING, 1,
                    LaunchStepState.OPEN);
        }

        private LaunchStepState stepState(String code) {
            return launchChecklist.current()
                    .stream()
                    .filter(item -> item.step()
                            .code()
                            .equals(code))
                    .findFirst()
                    .orElseThrow()
                    .status()
                    .state();
        }

        @Test
        @DisplayName("비회원 댓글을 켠 뒤 비회원을 다루는 약관을 예약하면 알림이 그치고, 다루지 않는 약관이면 그 버전을 고치라고 한다")
        void guestsUncovered_scheduled_dependsOnCoverage() {
            // Given
            facts.useSignupMode("open");
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            PolicyTestSupport.createEnforced(browser, PolicyKind.TERMS, BODY, TODAY);
            JsonNode membersOnly = schedule(browser, PolicyKind.TERMS);
            facts.useGuestComments();

            // When
            List<String> uncovered = reasons("terms-missing");
            cancel(browser, membersOnly);
            List<String> cancelled = reasons("terms-missing");
            JsonNode draft = browser.json(browser.get(BASE + "/" + membersOnly.path("id")
                    .asLong()));
            int again = PolicyTestSupport.enforce(browser, draft, TODAY.plusDays(7))
                    .getStatus();

            // Then
            assertThat(List.of(uncovered, cancelled, again, reasons("terms-missing"))).containsExactly(
                    List.of("guest-uncovered-scheduled"), List.of("guest-uncovered-draft"), 200, List.of());
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        private static List<String> changed(AdminBrowser browser) {
            List<String> lines = new ArrayList<>();
            for (JsonNode item : browser.json(browser.get(BASE + "?kind=TERMS"))
                    .path("items")) {
                lines.add(item.path("status")
                        .asString() + " "
                        + item.path("changedSettings")
                                .size());
            }
            return lines;
        }

        @Test
        @DisplayName("버전 목록은 고쳐야 하는 버전에만 달라진 설정의 이름을 준다: 시행 예정인 버전이 있으면 그 버전, 없으면 시행 중인 버전")
        void list_changedSettings_belongToTheVersionToFix() {
            // Given
            AdminBrowser browser = createOutdated(PolicyKind.TERMS);
            List<String> enforcedOnly = changed(browser);
            schedule(browser, PolicyKind.TERMS);
            List<String> covered = changed(browser);

            // When
            changeAgain(PolicyKind.TERMS);

            // Then
            assertThat(List.of(enforcedOnly, covered, changed(browser))).containsExactly(List.of("CURRENT 1"),
                    List.of("SCHEDULED 0", "CURRENT 0"), List.of("SCHEDULED 1", "CURRENT 0"));
        }
    }

    @Nested
    @DisplayName("detail 테스트")
    class DetailTest {

        @Test
        @DisplayName("시행 중인 버전의 상세는 예약한 버전의 번호와 시행일, 그 버전에 달라진 설정이 들어 있는지를 함께 준다")
        void detail_current_hasPendingVersion() {
            // Given
            AdminBrowser browser = createOutdated(PolicyKind.PRIVACY_POLICY);
            boolean alone = current(browser, PolicyKind.PRIVACY_POLICY).path("pending")
                    .isNull();
            JsonNode scheduled = schedule(browser, PolicyKind.PRIVACY_POLICY);

            // When
            JsonNode covered = current(browser, PolicyKind.PRIVACY_POLICY).path("pending");
            facts.put(FACT, "P3Y");
            JsonNode stale = current(browser, PolicyKind.PRIVACY_POLICY).path("pending");

            // Then
            assertThat(List.of(alone, covered.path("version")
                    .asInt(),
                    covered.path("status")
                            .asString(),
                    covered.path("effectiveFrom")
                            .asString()
                            .equals(scheduled.path("effectiveFrom")
                                    .asString()),
                    covered.path("changedFacts")
                            .asInt(),
                    stale.path("changedFacts")
                            .asInt()))
                    .containsExactly(true, 2, "SCHEDULED", true, 0, 1);
        }
    }
}
