package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 공개 콘텐츠의 약속: 첫 HTML과 sitemap에 내용이 없고, 회원 영역의 응답은 캐시되지 않고(코어가 no-store를 붙인다), 로그인하지 않으면 401이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberOnlyPagesTest {

    private static final String NOTE_BODY = "회원만-보는-글-0199";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private long createNote() {
        AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("pages"), "글쓴이");
        assertThat(member.get("/api/member/me")
                .getStatus()).isEqualTo(200);
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, :body) RETURNING id")
                .param("memberId", MemberFixtures.memberId(MemberFixtures.email("pages")))
                .param("body", NOTE_BODY)
                .query(Long.class)
                .single();
    }

    private static String text(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("회원 공개 화면의 첫 HTML은 로그인하지 않아도 200이고 글의 내용이 들어 있지 않다")
        void page_memberOnlyDetail_hasNoContent() throws Exception {
            // Given
            long id = createNote();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get(MemberTestApplication.NOTES_PAGE + "/" + id);

            // Then
            assertThat(text(response)).doesNotContain(NOTE_BODY, "kasl-data", "data-kasl-ssr");
        }

        @Test
        @DisplayName("가입을 받는 사이트의 첫 HTML에는 회원 가입 링크를 빼라는 메타가 없다")
        void page_signupOpen_omitsNoSignupMeta() throws Exception {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(MemberTestApplication.NOTES_PAGE + "/1");

            // Then
            assertThat(text(response)).contains("kasl-site-name")
                    .doesNotContain("kasl-no-signup");
        }

        @Test
        @DisplayName("회원 공개 화면의 첫 HTML은 색인하지 않는다(noindex)")
        void page_memberOnlyList_isNoindex() throws Exception {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(MemberTestApplication.NOTES_PAGE);

            // Then
            assertThat(text(response)).contains("noindex");
        }

        @Test
        @DisplayName("없는 글의 주소도 같은 HTML 템플릿으로 답한다(주소로 글이 있는지 알아낼 수 없다)")
        void page_missingNote_answersSameShell() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(MemberTestApplication.NOTES_PAGE + "/999999");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("sitemapEntries 테스트")
    class SitemapEntriesTest {

        @Test
        @DisplayName("회원 공개 화면의 주소는 sitemap에 없다")
        void sitemapEntries_memberOnlyPages_areOmitted() throws Exception {
            // Given
            createNote();

            // When
            String xml = text(admins.newBrowser()
                    .get("/sitemap.xml"));

            // Then
            assertThat(xml).doesNotContain(MemberTestApplication.NOTES_PAGE);
        }
    }

    @Nested
    @DisplayName("회원 영역의 응답 테스트")
    class MemberAreaResponseTest {

        @Test
        @DisplayName("로그인하지 않고 회원 영역을 부르면 401이고 종류는 unauthenticated다(화면이 로그인 화면으로 보낸다)")
        void memberApi_withoutLogin_isUnauthenticated() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/api/member/uploads/usage");

            // Then
            assertThat(visitor.json(response)
                    .get("code")
                    .asString()).isEqualTo("unauthenticated");
        }

        @Test
        @DisplayName("로그인하지 않은 401 응답도 캐시되지 않는다(no-store)")
        void memberApi_withoutLogin_isNotCached() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get("/api/member/uploads/usage");

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        }

        @Test
        @DisplayName("로그인한 회원이 받는 회원 영역의 응답은 캐시되지 않는다(no-store)")
        void memberApi_withLogin_isNotCached() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("cache"), "회원");

            // When
            MockHttpServletResponse response = member.get("/api/member/uploads/usage");

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        }
    }
}
