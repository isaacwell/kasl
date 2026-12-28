package dev.isaacwell.kasl.comment;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.BoardCommentSummaryController;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 게시판 편집 화면의 "이 게시판의 댓글" 요약 API: 게시판 설정 메뉴의 보기 권한으로 그 게시판에 지금 적용되는 댓글 설정을 읽는다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class BoardCommentSummaryTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @BeforeEach
    void resetSharedTestState() {
        CommentFixtures.cleanUp(mails, admins);
    }

    @Nested
    @DisplayName("summary 테스트")
    class SummaryTest {

        @Test
        @DisplayName("게시판 설정의 보기 권한만 있어도 그 게시판에 지금 적용되는 댓글 설정을 읽는다")
        void summary_withBoardSettingsViewOnly_returnsEffectiveSetting() {
            // Given
            long boardId = CommentFixtures.board("notice");
            CommentFixtures.allow(boardId, "GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = admins.loginWith("board-settings:VIEW");

            // When
            JsonNode summary = browser.json(browser.get(BoardCommentSummaryController.BASE + "/" + boardId));

            // Then
            assertThat(List.of(summary.get("audience")
                    .asString(),
                    summary.get("guestReview")
                            .asString()))
                    .containsExactly("GUESTS", "APPROVAL");
        }

        @Test
        @DisplayName("값을 정하지 않은 게시판은 기본값(아무도 쓸 수 없음)이다")
        void summary_withoutSetting_returnsDefault() {
            // Given
            long boardId = CommentFixtures.board("free");
            AdminBrowser browser = admins.loginWith("board-settings:VIEW");

            // When
            JsonNode summary = browser.json(browser.get(BoardCommentSummaryController.BASE + "/" + boardId));

            // Then
            assertThat(summary.get("audience")
                    .asString()).isEqualTo("OFF");
        }

        @Test
        @DisplayName("게시판 설정의 보기 권한이 없으면 403이다")
        void summary_withoutBoardSettingsView_isForbidden() {
            // Given
            long boardId = CommentFixtures.board("notice");
            AdminBrowser browser = admins.loginWith("comments:VIEW");

            // When
            MockHttpServletResponse response = browser.get(BoardCommentSummaryController.BASE + "/" + boardId);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }
}
