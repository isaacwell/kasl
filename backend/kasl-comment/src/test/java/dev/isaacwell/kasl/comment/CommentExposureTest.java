package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.exposure.internal.ExposureReviewAlertType;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 댓글과 개인정보 노출 예방: 개인정보 경고의 주민등록번호 판단은 노출 검사기의 형식 검증을 쓰고, 밤마다의 노출 점검이 공개·승인 대기 댓글을 보고 [숨김]이 댓글을 숨긴다. 번호는 형식만 맞춰 지어낸 것이다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentExposureTest {

    /** 지어낸 주민등록번호(하이픈 표기). */
    private static final String RESIDENT = "900101-1234560";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Exposures exposures;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private List<ReviewAlertProvider> alertProviders;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
        LogLeakMarkers.register(RESIDENT);
    }

    /** 지금 뜨는 점검 알림 전부. */
    private Stream<ReviewAlert> reviewAlerts() {
        return alertProviders.stream()
                .flatMap(provider -> provider.reviewAlerts()
                        .stream());
    }

    private MockHttpServletResponse writeGuest(String text, boolean confirmed, String ip) {
        long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
        AdminBrowser browser = admins.newBrowser()
                .remoteAddress(ip);
        String body = guestBody(postId, null, "손님", text, formToken(browser, postId));
        return browser.postJson(PUBLIC, confirmed ? body.replace("}", ",\"personalDataConfirmed\":true}") : body);
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("날짜가 맞는 주민등록번호 형식은 422로 경고한다")
        void createGuest_residentNumber_warns() {
            // Given, When
            MockHttpServletResponse response = writeGuest("제 번호는 " + RESIDENT + " 입니다", false, "203.0.113.41");

            // Then
            assertThat(response.getStatus()).isEqualTo(422);
        }

        @Test
        @DisplayName("한 숫자를 되풀이한 견본 값은 주민등록번호로 경고하지 않는다")
        void createGuest_sampleNumber_isNotWarned() {
            // Given, When
            MockHttpServletResponse response = writeGuest("예시는 111111-1111111 처럼 적어요", false, "203.0.113.42");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        @Test
        @DisplayName("그대로 보낸 승인 대기 댓글을 노출 점검 목록에 올린다")
        void scan_pendingCommentWithNumber_isListed() {
            // Given
            writeGuest("제 번호는 " + RESIDENT + " 입니다", true, "203.0.113.43");

            // When
            exposures.scan();

            // Then
            AdminBrowser admin = admins.loginWith("exposure:VIEW");
            JsonNode items = admin.json(admin.get("/api/admin/exposure/findings"))
                    .get("items");
            assertThat(List.of(items.size(), items.get(0)
                    .get("targetType")
                    .asString(),
                    items.get(0)
                            .get("hideable")
                            .asBoolean()))
                    .containsExactly(1, "comment", true);
        }

        @Test
        @DisplayName("[숨김]은 댓글을 숨긴다")
        void hide_comment_hidesIt() {
            // Given
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.44");
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            String body = guestBody(postId, null, "손님", "제 번호는 " + RESIDENT + " 입니다", formToken(guest, postId));
            long commentId = idOf(guest, guest.postJson(PUBLIC, body.replace("}", ",\"personalDataConfirmed\":true}")));
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = admin.json(admin.get("/api/admin/exposure/findings"))
                    .get("items")
                    .get(0);

            // When
            admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}");

            // Then
            assertThat(column(commentId, "status")).isEqualTo("HIDDEN");
        }
    }

    /** 그대로 보낸(승인 대기) 댓글을 점검해 [숨김]까지 누르고 댓글 id와 가린 행을 돌려준다. */
    private Hidden createHiddenPendingComment(String ip) {
        AdminBrowser guest = admins.newBrowser()
                .remoteAddress(ip);
        long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
        String body = guestBody(postId, null, "손님", "제 번호는 " + RESIDENT + " 입니다", formToken(guest, postId));
        long commentId = idOf(guest, guest.postJson(PUBLIC, body.replace("}", ",\"personalDataConfirmed\":true}")));
        exposures.scan();
        AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
        JsonNode row = admin.json(admin.get("/api/admin/exposure/findings"))
                .get("items")
                .get(0);
        JsonNode hidden = admin.json(admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                .asLong() + "/hide", "{\"version\":"
                        + row.get("version")
                                .asLong()
                        + "}"));
        return new Hidden(admin, commentId, hidden.get("id")
                .asLong(),
                hidden.get("version")
                        .asLong());
    }

    private record Hidden(AdminBrowser admin, long commentId, long findingId, long version) {
    }

    private static MockHttpServletResponse unhide(Hidden hidden) {
        return hidden.admin()
                .postJson("/api/admin/exposure/findings/" + hidden.findingId() + "/unhide",
                        "{\"version\":" + hidden.version() + "}");
    }

    @Nested
    @DisplayName("unhide 테스트")
    class UnhideTest {

        @Test
        @DisplayName("승인 대기였던 댓글을 가렸다 되돌리면 승인 없이 공개되지 않고 승인 대기로 돌아간다")
        void unhide_pendingComment_returnsToPending() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.45");

            // When
            MockHttpServletResponse response = unhide(hidden);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(column(hidden.commentId(),
                    "status")))).containsExactly("200", "PENDING");
        }

        @Test
        @DisplayName("가린 뒤 댓글이 다른 처리로 바뀌었으면 되돌리지 않고 409로 알린다")
        void unhide_changedAfterHide_conflicts() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.46");
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET version = version + 1 WHERE id = :id")
                    .param("id", hidden.commentId())
                    .update();

            // When
            MockHttpServletResponse response = unhide(hidden);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(column(hidden.commentId(),
                    "status")))).containsExactly("409", "HIDDEN");
        }
    }

    @Nested
    @DisplayName("가린 댓글을 작성자가 고치기 테스트")
    class AuthorEditTest {

        private JsonNode finding(Hidden hidden) {
            return hidden.admin()
                    .json(hidden.admin()
                            .get("/api/admin/exposure/findings"))
                    .get("items")
                    .get(0);
        }

        @Test
        @DisplayName("비회원은 비밀번호로 가린 자기 댓글의 본문과 가릴 때 찾은 것을 본다. 비밀번호가 틀리면 보지 못한다")
        void ownGuest_hiddenComment_showsBodyAndReasonWithPassword() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.47");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.47");

            // When
            MockHttpServletResponse wrong = guest.postJson(PUBLIC + "/" + hidden.commentId() + "/own",
                    "{\"password\":\"틀린-비밀번호-0000\"}");
            JsonNode own = guest.json(guest.postJson(PUBLIC + "/" + hidden.commentId() + "/own", "{\"password\":"
                    + CommentFixtures.json(CommentFixtures.PASSWORD) + "}"));

            // Then
            assertThat(List.of(String.valueOf(wrong.getStatus()), own.get("body")
                    .asString(),
                    own.get("state")
                            .asString(),
                    own.get("exposureHidden")
                            .get("found")
                            .get(0)
                            .get("kind")
                            .asString()))
                    .containsExactly("403", "제 번호는 " + RESIDENT + " 입니다", "HIDDEN",
                            "RESIDENT_NUMBER");
        }

        @Test
        @DisplayName("가리지 않은 댓글은 비밀번호가 맞아도 열지 않는다(409)")
        void ownGuest_notExposureHidden_isConflict() {
            // Given
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.49");
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            long commentId = idOf(guest, guest.postJson(PUBLIC, guestBody(postId, null, "손님", "보통 댓글입니다",
                    formToken(guest, postId))));

            // When
            MockHttpServletResponse response = guest.postJson(PUBLIC + "/" + commentId + "/own", "{\"password\":"
                    + CommentFixtures.json(CommentFixtures.PASSWORD) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("비회원이 가린 댓글을 고치면 가린 채로 두고 \"작성자가 수정함\"으로 올리며, 관리자가 숨김을 해제하면 가리기 전 상태(승인 대기)로 돌아가고 점검 목록에서 빠진다")
        void editGuest_hiddenComment_marksAuthorEditedAndUnhidesToPending() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.48");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.48");

            // When
            MockHttpServletResponse edited = guest.postJson(PUBLIC + "/" + hidden.commentId() + "/edit",
                    "{\"password\":" + CommentFixtures.json(CommentFixtures.PASSWORD)
                            + ",\"body\":\"번호를 지웠습니다\",\"version\":" + column(hidden.commentId(), "body_version")
                            + "}");
            JsonNode row = finding(hidden);
            String statusWhileEdited = column(hidden.commentId(), "status");
            MockHttpServletResponse unhidden = hidden.admin()
                    .postJson("/api/admin/exposure/findings/" + row.get("id")
                            .asLong() + "/unhide", "{\"version\":"
                                    + row.get("version")
                                            .asLong()
                                    + "}");

            // Then
            assertThat(List.of(String.valueOf(edited.getStatus()), guest.json(edited)
                    .get("status")
                    .asString(), statusWhileEdited,
                    row.get("status")
                            .asString(),
                    String.valueOf(row.get("recheck")
                            .size()),
                    String.valueOf(unhidden.getStatus()), String.valueOf(column(hidden.commentId(), "status")),
                    String.valueOf(column(hidden.commentId(), "body")),
                    String.valueOf(hidden.admin()
                            .json(hidden.admin()
                                    .get("/api/admin/exposure/findings"))
                            .get("totalItems")
                            .asInt())))
                    .containsExactly("200", "HIDDEN", "HIDDEN",
                            "AUTHOR_EDITED", "0", "200", "PENDING", "번호를 지웠습니다", "0");
        }

        @Test
        @DisplayName("회원은 내 댓글 목록에서 가린 자기 댓글을 이유와 함께 보고 고칠 수 있다. 다른 사람에게는 자리 문구만 보인다")
        void editMember_hiddenComment_visibleToAuthorAndEditable() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            String email = CommentFixtures.email("exposure-author");
            AdminBrowser member = CommentFixtures.activeMember(admins, mails, email, "가린회원");
            long commentId = idOf(member, CommentFixtures.postComment(member, "{\"type\":\"" + CommentFixtures.TYPE
                    + "\",\"id\":" + postId + ",\"body\":\"제 번호는 " + RESIDENT
                    + " 입니다\",\"personalDataConfirmed\":true}"));
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = admin.json(admin.get("/api/admin/exposure/findings"))
                    .get("items")
                    .get(0);
            admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}");
            JsonNode own = member.json(member.get(CommentFixtures.MEMBER + "/mine"))
                    .get("items")
                    .get(0);
            JsonNode others = CommentFixtures.list(admins.newBrowser(), postId)
                    .get("items")
                    .get(0);

            // When
            MockHttpServletResponse edited = member.putJson(CommentFixtures.MEMBER + "/" + commentId,
                    "{\"body\":\"번호를 지웠습니다\",\"version\":" + column(commentId, "body_version") + "}");

            // Then
            assertThat(List.of(own.get("body")
                    .asString(),
                    own.get("exposureHidden")
                            .get("found")
                            .get(0)
                            .get("kind")
                            .asString(),
                    String.valueOf(others.get("body")
                            .isNull()),
                    String.valueOf(others.get("exposureHidden")
                            .isNull()),
                    String.valueOf(edited.getStatus()), member.json(edited)
                            .get("status")
                            .asString()))
                    .containsExactly("제 번호는 " + RESIDENT + " 입니다", "RESIDENT_NUMBER",
                            "true", "true", "200", "HIDDEN");
        }
    }

    @Nested
    @DisplayName("가린 행 정리 테스트")
    class HiddenRowTest {

        private static int findings() {
            return CommentFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.exposure_finding WHERE target_type = 'comment'")
                    .query(Integer.class)
                    .single();
        }

        private int overdueAlerts() {
            return reviewAlerts()
                    .filter(alert -> alert.type() == ExposureReviewAlertType.HIDE_OVERDUE)
                    .mapToInt(ReviewAlert::count)
                    .sum();
        }

        private int authorEditedAlerts() {
            return reviewAlerts()
                    .filter(alert -> alert.type() == ExposureReviewAlertType.AUTHOR_EDITED)
                    .mapToInt(ReviewAlert::count)
                    .sum();
        }

        @Test
        @DisplayName("가린 댓글은 숨긴 동안 31일이 지나도 행이 남아 작성자가 비밀번호로 열 수 있다")
        void scan_hiddenLong_keepsRowForAuthor() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.50");
            clock.advance(Duration.ofDays(31));
            exposures.scan();
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.50");

            // When
            MockHttpServletResponse own = guest.postJson(PUBLIC + "/" + hidden.commentId() + "/own",
                    "{\"password\":" + CommentFixtures.json(CommentFixtures.PASSWORD) + "}");

            // Then
            assertThat(List.of(findings(), own.getStatus())).containsExactly(1, 200);
        }

        @Test
        @DisplayName("작성자가 고친 가린 댓글을 작성자가 지우면 그 자리에서 행이 지워지고 알림 건수가 0이 된다")
        void deleteGuest_authorEditedComment_deletesRowAndAlert() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.51");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.51");
            guest.postJson(PUBLIC + "/" + hidden.commentId() + "/edit", "{\"password\":" + CommentFixtures.json(
                    CommentFixtures.PASSWORD) + ",\"body\":\"번호를 지웠습니다\",\"version\":"
                    + column(hidden.commentId(), "body_version") + "}");
            int alertsBefore = authorEditedAlerts();

            // When
            MockHttpServletResponse deleted = guest.postJson(PUBLIC + "/" + hidden.commentId() + "/delete",
                    "{\"password\":" + CommentFixtures.json(CommentFixtures.PASSWORD) + "}");

            // Then
            assertThat(List.of(alertsBefore, deleted.getStatus() / 100, findings(), authorEditedAlerts()))
                    .containsExactly(1, 2, 0, 0);
        }

        @Test
        @DisplayName("처리 기한이 지난 숨긴 댓글을 댓글 관리에서 지우면 그 자리에서 기한 지남 알림 건수가 준다")
        void deleteAdmin_overdueComment_dropsOverdueAlert() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.54");
            clock.advance(Duration.ofDays(30));
            int alertsBefore = overdueAlerts();
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE",
                    "board:VIEW");

            // When
            MockHttpServletResponse deleted = moderator.postJson(CommentFixtures.ADMIN + "/" + hidden.commentId()
                    + "/actions", "{\"action\":\"DELETE\",\"reason\":\"PERSONAL_DATA\"}");

            // Then
            assertThat(List.of(alertsBefore, deleted.getStatus() / 100, findings(), overdueAlerts()))
                    .containsExactly(1, 2, 0, 0);
        }

        @Test
        @DisplayName("글을 영구 삭제하면 밤 점검을 기다리지 않고 그 글 댓글의 점검 행이 지워지고 기한 지남 알림 건수가 준다")
        void purgePost_overdueComment_deletesRowAtOnce() {
            // Given
            createHiddenPendingComment("203.0.113.59");
            clock.advance(Duration.ofDays(30));
            int alertsBefore = overdueAlerts();
            long postId = CommentFixtures.superuser()
                    .sql("UPDATE kasl.board_post SET deleted_at = now() RETURNING id")
                    .query(Long.class)
                    .single();

            // When
            trash.purge(CommentFixtures.TYPE, postId);

            // Then
            assertThat(List.of(alertsBefore, findings(), overdueAlerts()))
                    .containsExactly(1, 0, 0);
        }

        @Test
        @DisplayName("지운 댓글의 가린 행은 밤마다의 점검이 지운다")
        void scan_deletedComment_deletesRow() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.52");
            CommentFixtures.superuser()
                    .sql("""
                            UPDATE kasl.comment
                               SET status = 'DELETED', body = NULL, nickname = NULL, password_hash = NULL,
                                   guest_email = NULL, ip_hash = NULL
                             WHERE id = :id
                            """)
                    .param("id", hidden.commentId())
                    .update();
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(findings()).isZero();
        }

        @Test
        @DisplayName("처리 기한이 지난 숨긴 댓글을 댓글 관리에서 숨김 해제하면 그 자리에서 행이 처리 전으로 돌아가고 기한 지남 알림이 사라진다")
        void unhideAdmin_overdueComment_reopensRowAtOnce() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.55");
            clock.advance(Duration.ofDays(30));
            int alertsBefore = overdueAlerts();
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");

            // When
            MockHttpServletResponse unhidden = moderator.postJson(CommentFixtures.ADMIN + "/" + hidden.commentId()
                    + "/actions", "{\"action\":\"UNHIDE\"}");

            // Then
            assertThat(List.of(String.valueOf(alertsBefore), String.valueOf(unhidden.getStatus()), String.valueOf(
                    overdueAlerts()), findingStatus())).containsExactly("1", "200", "0", "OPEN, 처리자 없음");
        }

        @Test
        @DisplayName("작성자가 개인정보를 지운 숨긴 댓글을 댓글 관리에서 숨김 해제하면 그 자리에서 행과 확인 대기 알림이 사라진다")
        void unhideAdmin_authorEditedComment_deletesRowAtOnce() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.56");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.56");
            guest.postJson(PUBLIC + "/" + hidden.commentId() + "/edit", "{\"password\":" + CommentFixtures.json(
                    CommentFixtures.PASSWORD) + ",\"body\":\"번호를 지웠습니다\",\"version\":"
                    + column(hidden.commentId(), "body_version") + "}");
            int alertsBefore = authorEditedAlerts();
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");

            // When
            MockHttpServletResponse unhidden = moderator.postJson(CommentFixtures.ADMIN + "/" + hidden.commentId()
                    + "/actions", "{\"action\":\"UNHIDE\"}");

            // Then
            assertThat(List.of(alertsBefore, unhidden.getStatus(), findings(), authorEditedAlerts()))
                    .containsExactly(1, 200, 0, 0);
        }

        private static String findingStatus() {
            return CommentFixtures.superuser()
                    .sql("""
                            SELECT status || ', ' || COALESCE(handled_by_name, '처리자 없음')
                              FROM kasl.exposure_finding WHERE target_type = 'comment'
                            """)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("가린 댓글을 댓글 관리에서 다시 보이게 하면 행을 처리 전으로 돌리고 처리 기록을 비운다")
        void scan_commentUnhiddenElsewhere_reopens() {
            // Given
            Hidden hidden = createHiddenPendingComment("203.0.113.53");
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");
            moderator.postJson(CommentFixtures.ADMIN + "/" + hidden.commentId() + "/actions",
                    "{\"action\":\"UNHIDE\"}");
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(CommentFixtures.superuser()
                    .sql("""
                            SELECT status || ', ' || COALESCE(handled_by_name, '처리자 없음')
                              FROM kasl.exposure_finding WHERE target_type = 'comment'
                            """)
                    .query(String.class)
                    .single()).isEqualTo("OPEN, 처리자 없음");
        }
    }
}
