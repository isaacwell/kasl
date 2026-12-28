package org.example.demo.memberpost;

import static org.example.demo.memberpost.MemberPostFixtures.bodyOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원에게 불리하게 바뀐 이용약관에 아직 동의하지 않은 회원의 회원 글: 자기 글은 보고 지울 수 있고, 다른 회원의 글을 보거나 글을 쓰고 고치지는 못한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class MemberPostTermsUnagreedTest {

    private static final String BASE = MemberPostController.BASE;

    private static final String REQUIRED = "403 terms-agreement-required";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        admins.enforceRequiredDocuments();
    }

    private static long idOf(JsonNode post) {
        return post.get("id")
                .asLong();
    }

    private static String result(AdminBrowser member, MockHttpServletResponse response) {
        return response.getStatus() + " " + member.json(response)
                .path("code")
                .asString();
    }

    @Nested
    @DisplayName("mine 테스트")
    class MineTest {

        @Test
        @DisplayName("동의하기 전에도 자기 글의 목록과 상세가 보이고 다른 회원의 글은 목록에 없다")
        void mine_beforeReagreement_showsOnlyOwnPosts() {
            // Given
            AdminBrowser writer = MemberPostFixtures.createMember(admins, mails, "writer");
            AdminBrowser other = MemberPostFixtures.createMember(admins, mails, "other");
            long own = idOf(MemberPostFixtures.createPost(writer, "내 글", "내 본문"));
            MemberPostFixtures.createPost(other, "남의 글", "남의 본문");
            admins.enforceAdverseTerms();

            // When
            JsonNode mine = writer.json(writer.get(BASE + "/mine"));

            // Then
            String body = writer.json(writer.get(BASE + "/mine/" + own))
                    .get("renderedHtml")
                    .asString();
            assertThat(List.of(mine.get("items")
                    .size(),
                    idOf(mine.at("/items/0")), body))
                    .containsExactly(1, own, "<p>내 본문</p>");
        }

        @Test
        @DisplayName("다른 회원의 글을 내 글의 주소로 부르면 404다")
        void getMine_othersPost_isNotFound() {
            // Given
            AdminBrowser writer = MemberPostFixtures.createMember(admins, mails, "writer");
            AdminBrowser other = MemberPostFixtures.createMember(admins, mails, "other");
            long id = idOf(MemberPostFixtures.createPost(other, "남의 글", "남의 본문"));

            // When
            MockHttpServletResponse response = writer.get(BASE + "/mine/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("이용 제한 테스트")
    class RestrictionTest {

        @Test
        @DisplayName("동의하기 전에는 회원 글의 목록과 상세, 쓰기와 고치기가 403 terms-agreement-required다")
        void memberFeatures_beforeReagreement_areForbidden() {
            // Given
            AdminBrowser writer = MemberPostFixtures.createMember(admins, mails, "writer");
            long id = idOf(MemberPostFixtures.createPost(writer, "내 글", "내 본문"));
            admins.enforceAdverseTerms();

            // When
            List<String> results = List.of(result(writer, writer.get(BASE)), result(writer, writer.get(BASE + "/"
                    + id)),
                    result(writer, writer.postJson(BASE, "{\"title\":\"새 글\",\"body\":" + bodyOf(writer, "본문") + "}")),
                    result(writer, MemberPostFixtures.editPost(writer, id, "고친 글", "본문")));

            // Then
            assertThat(results).containsOnly(REQUIRED);
        }

        @Test
        @DisplayName("동의하기 전에도 자기 글을 지울 수 있다")
        void delete_beforeReagreement_removesOwnPost() {
            // Given
            AdminBrowser writer = MemberPostFixtures.createMember(admins, mails, "writer");
            long id = idOf(MemberPostFixtures.createPost(writer, "내 글", "내 본문"));
            admins.enforceAdverseTerms();

            // When
            MockHttpServletResponse response = writer.perform(delete(BASE + "/" + id));

            // Then
            assertThat(List.of(response.getStatus(), writer.get(BASE + "/mine/" + id)
                    .getStatus())).containsExactly(204, 404);
        }

        @Test
        @DisplayName("바뀐 약관에 동의하면 회원 글을 다시 쓴다")
        void create_afterReagreement_succeeds() {
            // Given
            AdminBrowser writer = MemberPostFixtures.createMember(admins, mails, "writer");
            admins.enforceAdverseTerms();
            writer.postJson("/api/member/me/terms-agreement", "{\"version\":2}");

            // When
            MockHttpServletResponse response = writer.postJson(BASE,
                    "{\"title\":\"새 글\",\"body\":" + bodyOf(writer, "본문") + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }
}
