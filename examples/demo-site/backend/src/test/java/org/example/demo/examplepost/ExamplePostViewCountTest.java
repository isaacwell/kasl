package org.example.demo.examplepost;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.viewcount.ViewCounts;
import java.util.UUID;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 견본 게시물의 조회수(코어 선택 기능): 공개 상세가 조회를 세고 응답에 싣는지. 세는 규칙 자체(봇, 하루 한 번, 1분마다 반영)는 코어가 검사한다.
 *
 * <p>
 * 코어는 "같은 방문자"를 메모리에 기억한다(하루 동안, 테스트 사이에도 남는다). 그래서 테스트마다 새 방문자(겹치지 않는 주소: 방문자의 단위는 IPv4 주소·IPv6 /64다)로 보내고, 값은 그 직전의
 * 값과 비교한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ExamplePostViewCountTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ViewCounts viewCounts;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanUp() {
        // 메모리에 모아 둔 조회를 먼저 DB로 내려 보내고 비운다(앞 테스트의 것이 이 테스트의 글에 더해지지 않게).
        viewCounts.flush();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private long createPublished() {
        AdminBrowser editor = admins.loginWith("example-post:VIEW", "example-post:CREATE", "example-post:UPDATE");
        JsonNode post = editor.json(editor.postJson(ExamplePostAdminController.BASE,
                "{\"title\":\"조회수를 세는 글\",\"body\":{\"html\":\"<p>본문</p>\",\"images\":[]},"
                        + "\"startsOn\":\"2026-04-08\",\"venue\":\"대강당\"}"));
        long id = post.get("id")
                .asLong();
        MockHttpServletResponse published = editor.postJson(ExamplePostAdminController.BASE + "/" + id + "/status",
                "{\"status\":\"PUBLISHED\",\"publishAt\":null,\"version\":" + post.get("version")
                        .asLong() + "}");
        assertThat(published.getStatus()).as("공개 응답")
                .isEqualTo(200);
        return id;
    }

    private static final String BROWSER = "Mozilla/5.0 (demo-test)";

    /** 그 방문자(주소)로 그 주소를 연다. */
    private static JsonNode visit(AdminBrowser visitor, String path, String visitorIp) {
        return visitor.json(open(visitor, path, visitorIp));
    }

    private static MockHttpServletResponse open(AdminBrowser visitor, String path, String visitorIp) {
        return visitor.remoteAddress(visitorIp)
                .perform(MockMvcRequestBuilders.get(path)
                        .header(HttpHeaders.USER_AGENT, BROWSER));
    }

    /** 다른 테스트와 겹치지 않는 방문자: 문서용 IPv6 대역에서 /64가 서로 다른 주소. */
    private static String createVisitorIp() {
        String hex = UUID.randomUUID()
                .toString()
                .replace("-", "");
        return "2001:db8:" + hex.substring(0, 4) + ":" + hex.substring(4, 8) + "::1";
    }

    @Nested
    @DisplayName("getPublished 테스트")
    class GetPublishedTest {

        @Test
        @DisplayName("공개 상세를 연 방문자가 조회수에 한 번 더해진다")
        void getPublished_newVisitor_countsOneView() {
            // Given
            long id = createPublished();
            AdminBrowser visitor = admins.newBrowser();
            String path = ExamplePostPublicController.BASE + "/" + id;

            // When
            JsonNode detail = visit(visitor, path, createVisitorIp());

            // Then
            assertThat(detail.get("views")
                    .asLong()).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 방문자가 다시 열어도 조회수는 그대로다")
        void getPublished_sameVisitorAgain_doesNotCountTwice() {
            // Given
            long id = createPublished();
            AdminBrowser visitor = admins.newBrowser();
            String path = ExamplePostPublicController.BASE + "/" + id;
            String visitorIp = createVisitorIp();
            visit(visitor, path, visitorIp);

            // When
            JsonNode detail = visit(visitor, path, visitorIp);

            // Then
            assertThat(detail.get("views")
                    .asLong()).isEqualTo(1);
        }

        @Test
        @DisplayName("첫 HTML로 연 방문도 같은 조회로 센다(공개 API와 같은 서비스 메소드)")
        void getPublished_viaFirstHtml_countsView() {
            // Given
            long id = createPublished();
            AdminBrowser visitor = admins.newBrowser();
            String visitorIp = createVisitorIp();
            open(visitor, ExamplePostPublicPages.LIST_PATH + "/" + id, visitorIp);

            // When
            long views = viewCounts.get(Owner.of(ExamplePostFeature.TYPE, id));

            // Then
            assertThat(views).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("영구 삭제 테스트")
    class PurgeTest {

        @Test
        @DisplayName("글을 휴지통에서 영구 삭제하면 그 글의 조회수도 지워진다")
        void purge_trashedPost_deletesViewCount() {
            // Given
            long id = createPublished();
            visit(admins.newBrowser(), ExamplePostPublicController.BASE + "/" + id, createVisitorIp());
            viewCounts.flush();
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();
            superAdmin.delete(ExamplePostAdminController.BASE + "/" + id);

            // When
            superAdmin.delete("/api/admin/trash/" + ExamplePostFeature.TYPE + "/" + id);

            // Then
            assertThat(jdbcClient.sql("SELECT count(*) FROM kasl.view_count")
                    .query(Long.class)
                    .single()).isZero();
        }
    }
}
