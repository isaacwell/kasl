package org.example.demo.launch;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.example.demo.DemoApplication;
import org.example.demo.member.DemoMemberFeature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 데모 사이트의 사이트 공개 준비 목록: 데모의 설정(회원·댓글·AI 모듈, 법적 성격)에서 서버가 세는 단계의 전체 순서를 고정해 둔다. 단계가 늘거나 순서가 바뀌면 여기서 드러나 실제 서버
 * E2E({@code launch-checklist.spec.ts})의 따라가기와 화면 문구를 함께 본다. 실제 서버 E2E는 테스트용 본인인증 업체 연동(만 14세 미만 가입을 받아 아동용 안내 단계가
 * 생긴다)과 서버 폴더(첫 백업 단계가 생긴다)를 주므로 그 구성도 따로 본다.
 */
class DemoLaunchChecklistTest {

    private static final String CHECKLIST = "/api/admin/dashboard/launch-checklist";

    /** 단계의 "순번 코드"를 순서대로 잇고 끝에 분모를 붙인다. */
    private static String steps(AdminTestClient admins) {
        AdminBrowser browser = admins.loginAsSuperAdmin();
        MockHttpServletResponse response = browser.get(CHECKLIST);
        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = browser.json(response);
        List<String> codes = body.get("steps")
                .valueStream()
                .map(step -> step.get("order")
                        .asInt() + " "
                        + step.get("code")
                                .asString())
                .toList();
        return String.join(", ", codes) + " / " + body.get("total")
                .asInt();
    }

    private static void resetDatabase(MutableClock clock) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    @Nested
    @DisplayName("설정 파일 그대로의 데모 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class)
    class DefaultTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private MutableClock clock;

        @BeforeEach
        void resetSharedTestState() {
            resetDatabase(clock);
        }

        @Test
        @DisplayName("빈 DB에서 단계를 정한 순서로 센다: 본인인증 업체 연동이 없어 아동용 안내가, 서버 폴더가 없어 첫 백업이 빠진다")
        void launchChecklist_defaultSettings_returnsDemoStepOrder() {
            // When
            String steps = steps(admins);

            // Then
            assertThat(steps).isEqualTo("100 mail-check, 200 site-name, 400 policy-contacts, "
                    + "500 privacy-policy-draft, 600 privacy-policy-effect, "
                    + "620 terms-draft, 640 terms-effect, 800 copyright-agent, 850 privacy-training, 900 internal-plan / 10");
        }
    }

    @Nested
    @DisplayName("실제 서버 E2E와 같은 구성의 데모 테스트")
    @KaslIntegrationTest(classes = DemoApplication.class, properties = {DemoMemberFeature.TEST_IDENTITY + "=true",
            "kasl.status.dir=${java.io.tmpdir}"})
    class E2eLikeTest {

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private MutableClock clock;

        @BeforeEach
        void resetSharedTestState() {
            resetDatabase(clock);
        }

        @Test
        @DisplayName("만 14세 미만 가입을 받아 아동용 안내가, 서버 폴더가 있어 첫 백업이 더해진 열두 단계를 이 순서로 센다")
        void launchChecklist_e2eSettings_returnsFullDemoStepOrder() {
            // When
            String steps = steps(admins);

            // Then
            assertThat(steps).isEqualTo("100 mail-check, 200 site-name, 400 policy-contacts, "
                    + "500 privacy-policy-draft, 600 privacy-policy-effect, "
                    + "620 terms-draft, 640 terms-effect, 700 child-privacy, 800 copyright-agent, "
                    + "850 privacy-training, 900 internal-plan, 1000 first-backup / 12");
        }
    }
}
