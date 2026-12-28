package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.TrashOperations.PurgeOutcome;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import dev.isaacwell.kasl.publishing.ContentVisibility;

/**
 * 휴지통을 쓰는 글이 신고 대상일 때 ({@code docs/recipes/modules.md} "신고"): 게시판 글({@code board-post})을 신고 대상으로 등록한 사이트에서, 처리 중인 신고가
 * 있는 글은 휴지통의 영구 삭제가 지우지 않고 남겨 두고, 관리자 신고 상세에서 내용이 보이며, 신고 처리가 끝나면 영구 삭제된다. 기능이 할 일은 종류 이름을 콘텐츠 종류와 같게 등록하는 것뿐이다.
 */
@KaslIntegrationTest(classes = {CommentTestApplication.class, TrashedReportTargetTest.BoardPostReports.class})
class TrashedReportTargetTest {

    private static final String REPORT_ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    /** 방문자가 그 글을 신고한다. 신고의 id를 돌려준다. */
    private long report(long postId, String ip) {
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson("/api/public/reports", "{\"targetType\":\"" + TYPE + "\",\"targetId\":" + postId
                        + ",\"reason\":\"RIGHTS_INFRINGEMENT\",\"illegalKinds\":null}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private static void trashPost(long postId) {
        superuser().sql("UPDATE kasl.board_post SET deleted_at = now(), status = 'HIDDEN' WHERE id = :id")
                .param("id", postId)
                .update();
    }

    private static boolean postExists(long postId) {
        return superuser().sql("SELECT count(*) FROM kasl.board_post WHERE id = :id")
                .param("id", postId)
                .query(Integer.class)
                .single() == 1;
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        @Test
        @DisplayName("처리 중인 신고가 있는 글은 휴지통에서 영구 삭제해도 남고 관리자 신고 상세에서 제목과 본문이 보인다")
        void purge_reportedPost_keepsPostAndShowsContent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long reportId = report(postId, "203.0.113.171");
            trashPost(postId);

            // When
            PurgeOutcome outcome = trash.purge(TYPE, postId);

            // Then
            AdminBrowser admin = reportAdmin();
            JsonNode held = admin.json(admin.get(REPORT_ADMIN + "/" + reportId + "/held-content"));
            String cause = admin.json(admin.get(REPORT_ADMIN + "/" + reportId))
                    .get("deletion")
                    .get("cause")
                    .asString();
            assertThat(outcome + " " + postExists(postId) + " " + cause + " " + held.get("title")
                    .asString() + " "
                    + held.get("body")
                            .asString())
                    .isEqualTo("HELD true CONTENT_PURGE 시험 글 본문");
        }

        @Test
        @DisplayName("신고가 없는 글은 바로 영구 삭제한다")
        void purge_unreportedPost_deletesNow() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            trashPost(postId);

            // When
            PurgeOutcome outcome = trash.purge(TYPE, postId);

            // Then
            assertThat(outcome + " " + postExists(postId)).isEqualTo("PURGED false");
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("신고 처리가 끝나면(조치하지 않음이어도) 남겨 둔 글의 영구 삭제를 마무리하고 내용은 더 볼 수 없다")
        void handle_reportClosed_finishesPurge() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long reportId = report(postId, "203.0.113.172");
            trashPost(postId);
            trash.purge(TYPE, postId);
            AdminBrowser admin = reportAdmin();
            long version = admin.json(admin.get(REPORT_ADMIN + "/" + reportId))
                    .get("version")
                    .asLong();

            // When
            int status = admin.postJson(REPORT_ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":" + version + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + postExists(postId) + " " + admin.get(REPORT_ADMIN + "/" + reportId
                    + "/held-content")
                    .getStatus()).isEqualTo("200 false 404");
        }
    }

    /**
     * 테스트용 신고 대상: 게시판 글. 휴지통으로만 지워지는 글이라 잠가 둘 것이 없다고 밝히고(코어가 남겨 두고 마무리한다), 남겨 둔 내용은 코어에서 읽어 옮긴다.
     */
    @Configuration(proxyBeanMethods = false)
    static class BoardPostReports {

        @Bean
        ReportTarget boardPostReportTarget(JdbcClient jdbcClient, ObjectProvider<ContentPurges> purges) {
            return new ReportTarget() {

                @Override
                public String type() {
                    return TYPE;
                }

                @Override
                public ContentVisibility visibility() {
                    return ContentVisibility.publicContent();
                }

                @Override
                public ReportEditPolicy editPolicy() {
                    return ReportEditPolicy.notEditable("테스트용 글은 고치는 경로가 없다");
                }

                @Override
                public boolean exists(long targetId) {
                    return jdbcClient.sql(
                            "SELECT count(*) FROM kasl.board_post WHERE id = :id AND deleted_at IS NULL")
                            .param("id", targetId)
                            .query(Integer.class)
                            .single() == 1;
                }

                @Override
                public @Nullable Long authorMemberId(long targetId) {
                    return null;
                }

                @Override
                public void block(long targetId) {
                    setStatus(targetId, "HIDDEN");
                }

                @Override
                public void unblock(long targetId) {
                    setStatus(targetId, "PUBLISHED");
                }

                @Override
                public boolean visibleToOthers(long targetId) {
                    return jdbcClient.sql("SELECT count(*) FROM kasl.board_post"
                            + " WHERE id = :id AND status = 'PUBLISHED' AND deleted_at IS NULL")
                            .param("id", targetId)
                            .query(Integer.class)
                            .single() == 1;
                }

                @Override
                public void remove(long targetId) {
                    setStatus(targetId, "HIDDEN");
                }

                @Override
                public void finishDeletion(long targetId) {
                    ReportTarget.nothingToFinish();
                }

                @Override
                public List<Long> heldDeletionIds() {
                    return ReportTarget.noHeldDeletions();
                }

                @Override
                public @Nullable HeldContent heldContent(long targetId) {
                    return purges.getObject()
                            .heldContent(Owner.of(TYPE, targetId))
                            .map(held -> new HeldContent(null, held.title(), held.body(), List.of()))
                            .orElse(null);
                }

                private void setStatus(long id, String status) {
                    jdbcClient.sql("UPDATE kasl.board_post SET status = :status WHERE id = :id AND deleted_at IS NULL")
                            .param("status", status)
                            .param("id", id)
                            .update();
                }
            };
        }
    }
}
