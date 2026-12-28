package org.example.demo.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 실제 사이트가 받는 사실로 만든 이용약관 초안. 코어의 테스트는 사실을 손으로 넣으므로, 모듈이 사실을 내지 않거나 이름이 달라 문장이 빠지는 것은 회원·댓글 모듈을 모두 켠 데모에서 드러난다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {DemoMemberFeature.TEST_IDENTITY + "=true",
        "kasl.member.upload.enabled=true"})
class DemoTermsDraftTest {

    private static final String QUESTIONS = "/api/admin/policy-questions";

    private static final String CONTACTS = "/api/admin/policy-contacts";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static void assertOk(MockHttpServletResponse response) {
        assertThat(response.getStatus()).as("응답 상태")
                .isBetween(200, 299);
    }

    @Nested
    @DisplayName("이용약관 초안 테스트")
    class CreateDraftTest {

        @Test
        @DisplayName("본인인증과 업로드를 켠 데모에서 모듈이 내는 사실만으로 가입 방식, 보호자 동의, 댓글, 이미지, 백업, 장기 미이용의 문장과 비회원이 쓴 댓글의 조가 모두 들어간다")
        void createDraft_realFacts_fillsEveryClause() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            assertOk(browser.putJson("/api/admin/settings/kasl.site.name",
                    "{\"value\":\"데모 홈페이지\",\"locale\":\"ko\"}"));
            // 문의를 받는 곳은 처리방침 연락처에서 온다
            String contactsVersion = browser.json(browser.get(CONTACTS))
                    .get("version")
                    .asString();
            assertOk(browser.putJson(CONTACTS,
                    "{\"officerName\":\"윤정호\",\"officerPhone\":\"02-0000-0000\",\"version\":\"" + contactsVersion
                            + "\"}"));
            long version = browser.json(browser.get(QUESTIONS + "?kind=TERMS"))
                    .get("version")
                    .asLong();
            assertOk(browser.putJson(QUESTIONS, "{\"kind\":\"TERMS\",\"version\":" + version
                    + ",\"answers\":{\"terms-automated-signup\":{\"fields\":{\"choice\":\"disallow\"}}}}"));

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/policy-documents",
                    "{\"kind\":\"TERMS\",\"source\":\"ANSWERS\"}");

            // Then
            assertOk(response);
            JsonNode draft = browser.json(response);
            assertThat(draft.path("bodyHtml")
                    .asString()).doesNotContain("[작성 필요")
                    .contains("윤정호", "02-0000-0000", "주식회사 데모상사(이하 \"운영자\")가 데모 홈페이지(이하 \"사이트\")에서",
                            "이메일로 받은 인증 코드를 확인한 뒤, 가입 정보를 입력하고 이 약관에 동의하여 가입을 마친 때에 성립합니다",
                            "법정대리인이 가입하는 자리에서 본인인증으로", "댓글 작성, 이미지 업로드", "백업에 최대 60일 동안", "그 글에 새 댓글을 작성할 수 없게 하고",
                            "정지한 날부터 30일 동안", "1년 동안 로그인하지 않은 계정을 삭제합니다. 삭제하기 30일 전에 이메일로 알리며",
                            "제18조(비회원이 쓴 댓글)");
        }
    }
}
