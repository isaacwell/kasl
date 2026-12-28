package org.example.demo.launch;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.example.demo.DemoApplication;
import org.example.demo.member.DemoMemberFeature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 막 만든 사이트(첫 최고관리자 한 명, 기록 없음, 공개 준비 중)의 대시보드에 뜨는 점검 알림을 고정해 둔다. 데모는 모든 선택 모듈을 쓰므로 어느 모듈의 새 알림이든 시작 첫날부터 뜨면 여기서 드러난다.
 *
 * <p>
 * 첫날에 보여도 되는 것은 그날 할 수 있고 할 때가 된 일뿐이다. 한 달이나 한 해가 지나야 할 수 있는 점검은 사이트를 시작한 때를 기준으로 세고, 사이트 공개 준비 목록이 맡은 일은 알림으로 또 보이지
 * 않는다({@code LaunchStep}의 {@code alertKinds}).
 */
class DemoNewSiteAlertsTest {

    /** 테스트에만 뜬다: 테스트 환경은 국내 IP 목록의 자리만 정하고 파일을 만들지 않는다. 실제 서버는 서버 설정({@code server-setup})이 앱을 시작하기 전에 목록을 받는다. */
    private static final String NO_KR_IP_LIST_IN_TEST = "kr-ip-list-delayed unavailable";

    private static final String ALERTS = "/api/admin/dashboard/review-alerts";

    private static void startSite(MutableClock clock, String date) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.set(Instant.parse(date + "T01:00:00Z"));
    }

    /** 최고관리자의 대시보드에 뜨는 알림: 종류와 사유. */
    private static List<String> shown(AdminTestClient admins) {
        AdminBrowser browser = admins.loginAsSuperAdmin();
        return browser.json(browser.get(ALERTS))
                .valueStream()
                .map(alert -> alert.get("kind")
                        .asString() + " "
                        + alert.get("reason")
                                .asString())
                .toList();
    }

    @Nested
    @DisplayName("설정 파일 그대로의 데모 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class)
    class DefaultTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private MutableClock clock;

        @Autowired
        private ReviewAlerts alerts;

        @Autowired
        private LaunchChecklist checklist;

        @BeforeEach
        void resetSharedTestState() {
            clock.reset();
        }

        @ParameterizedTest(name = "{0}에 시작한 사이트")
        @DisplayName("첫날에는 할 일을 알리지 않고, 12월과 1월에 시작하면 공휴일 확인만 뜬다")
        @CsvSource({"2026-06-15, ''", "2026-12-25, holidays-check-due next-year",
                "2027-01-10, holidays-check-due next-year"})
        void reviewAlerts_firstDay_areFixed(String date, String expected) {
            // Given
            startSite(clock, date);

            // When
            List<String> shown = shown(admins);

            // Then
            assertThat(shown).containsExactlyInAnyOrderElementsOf(Stream.of(NO_KR_IP_LIST_IN_TEST, expected)
                    .filter(alert -> !alert.isEmpty())
                    .toList());
        }

        @Test
        @DisplayName("공개 준비 목록이 맡아 알림에서 빠지는 것은 처리방침, 이용약관, 내부 관리계획, 저작권 수령인, 개인정보취급자 교육이다")
        void reviewAlerts_firstDay_launchChecklistCoversTheRest() {
            // Given
            startSite(clock, "2026-06-15");
            admins.createSuperAdmin();
            Set<String> covered = checklist.coveredAlertKinds();

            // When
            List<String> hidden = alerts.current()
                    .stream()
                    .map(ReviewAlert::type)
                    .map(type -> type.code())
                    .filter(covered::contains)
                    .toList();

            // Then
            assertThat(hidden).containsExactlyInAnyOrder("privacy-policy-missing", "terms-missing",
                    "internal-plan-missing", "copyright-agent-unset", "privacy-training-due");
        }
    }

    @Nested
    @DisplayName("서버 작업 결과 폴더가 있는 데모 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class, properties = {DemoMemberFeature.TEST_IDENTITY + "=true",
            "kasl.status.dir=${java.io.tmpdir}"})
    class ServerTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private MutableClock clock;

        @Test
        @DisplayName("서버 작업과 운영자 정기 작업의 결과가 아직 없어도 첫날에는 알리지 않는다")
        void reviewAlerts_firstDayWithStatusFolder_hasNoServerAlerts() {
            // Given
            startSite(clock, "2026-06-15");

            // When
            List<String> shown = shown(admins);

            // Then
            assertThat(shown).containsExactly(NO_KR_IP_LIST_IN_TEST);
        }
    }
}
