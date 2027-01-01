package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;

import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.SETTINGS;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.memberId;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentNotices;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원만 보는 콘텐츠의 댓글. 목록·개수·쓰기·고치기·지우기·신고가 로그인한 회원이고 그 글을 볼 수 있을 때만 되고, 그 밖에는 글이 없는 것과 같은 응답이며, 응답이 공개 캐시에 실리지 않는지 본다. 테스트용
 * 대상은 메모리의 모임 글({@code club-post})이고 글마다 볼 수 있는 회원을 정한다.
 */
@KaslIntegrationTest(classes = {CommentTestApplication.class, CommentMembersOnlyTest.Targets.class})
class CommentMembersOnlyTest {

    private static final String TYPE = "club-post";

    private static final String REPORT = "/api/public/reports";

    /** 어디에도 없는 글의 id. */
    private static final long MISSING = 987_654L;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private CommentNotices notices;

    @Autowired
    private ClubPosts posts;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
        posts.reset();
    }

    private static String query(long postId) {
        return "?type=" + TYPE + "&id=" + postId;
    }

    private static String memberBody(long postId, @Nullable Long parentId, String body) {
        return "{\"type\":\"" + TYPE + "\",\"id\":" + postId + ",\"parentId\":" + parentId + ",\"body\":" + json(body)
                + "}";
    }

    private static long write(AdminBrowser member, long postId, @Nullable Long parentId, String body) {
        MockHttpServletResponse response = CommentFixtures.postComment(member, memberBody(postId, parentId, body));
        assertThat(response.getStatus()).as("회원 작성의 상태 코드")
                .isEqualTo(201);
        return idOf(member, response);
    }

    /** 응답의 상태 코드와 오류 코드(없는 글의 응답과 비교한다). */
    private static String outcome(AdminBrowser browser, MockHttpServletResponse response) {
        String content = contentOf(response);
        if (content.isBlank()) {
            return String.valueOf(response.getStatus());
        }
        JsonNode code = browser.json(response)
                .get("code");
        return response.getStatus() + " " + (code == null ? "" : code.asString());
    }

    private static String contentOf(MockHttpServletResponse response) {
        try {
            return response.getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String cacheControl(MockHttpServletResponse response) {
        return String.valueOf(response.getHeader(HttpHeaders.CACHE_CONTROL));
    }

    private static String reportBody(long commentId) {
        return "{\"targetType\":\"comment\",\"targetId\":" + commentId + ",\"reason\":\"SPAM\",\"illegalKinds\":null}";
    }

    private AdminBrowser member(String name) {
        return activeMember(admins, mails, email(name), name);
    }

    @Nested
    @DisplayName("targets 테스트")
    class TargetsTest {

        @Test
        @DisplayName("공개 API가 회원만 보는 대상의 종류를 알려 준다: 화면은 이 값으로 회원 영역을 고르고 공개 범위를 따로 적지 않는다")
        void targets_guest_listsOnlyMembersOnlyTypes() {
            // Given
            AdminBrowser guest = admins.newBrowser();

            // When
            MockHttpServletResponse response = guest.get(PUBLIC + "/targets");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(contentOf(response)).isEqualTo("{\"membersOnlyTypes\":[\"" + TYPE + "\"]}");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("비회원이 회원 전용 글의 댓글 API를 불러도 아무것도 못 얻는다: 공개 목록·작성 표는 없는 글과 같은 404, 회원 영역은 401이다")
        void list_guestOnMembersOnlyPost_getsNothing() {
            // Given
            long postId = posts.create();
            write(member("reader"), postId, null, "회원끼리만 보는 댓글");
            AdminBrowser guest = admins.newBrowser();

            // When
            MockHttpServletResponse list = guest.get(PUBLIC + query(postId));
            MockHttpServletResponse token = guest.get(PUBLIC + "/form-token" + query(postId));
            MockHttpServletResponse memberList = guest.get(MEMBER + query(postId));
            MockHttpServletResponse pending = guest.get(MEMBER + "/pending" + query(postId));

            // Then
            assertThat(outcome(guest, list) + " | " + outcome(guest, token) + " | " + outcome(guest, memberList) + " | "
                    + outcome(guest, pending)).isEqualTo(outcome(guest, guest.get(PUBLIC + query(MISSING))) + " | "
                            + outcome(guest, guest.get(PUBLIC + "/form-token" + query(MISSING))) + " | " + outcome(
                                    guest, guest.get(MEMBER + query(MISSING)))
                            + " | " + outcome(guest, guest.get(MEMBER + "/pending" + query(MISSING))))
                    .startsWith("404 not-found | 404 not-found | 401 ");
            assertThat(contentOf(list) + contentOf(memberList)).doesNotContain("회원끼리만 보는 댓글", "\"total\"");
        }

        @Test
        @DisplayName("회원 전용 글의 댓글 응답은 공개 캐시 헤더를 달지 않는다: 회원 목록은 no-store와 private이고 공개 경로의 404도 public이 아니다")
        void list_membersOnlyPost_isNeverPubliclyCacheable() {
            // Given
            long postId = posts.create();
            AdminBrowser reader = member("reader");
            write(reader, postId, null, "회원끼리만 보는 댓글");

            // When
            MockHttpServletResponse memberList = reader.get(MEMBER + query(postId));
            MockHttpServletResponse publicAsMember = reader.get(PUBLIC + query(postId));
            MockHttpServletResponse publicAsGuest = admins.newBrowser()
                    .get(PUBLIC + query(postId));

            // Then
            assertThat(memberList.getStatus() + " " + contentOf(memberList).contains("회원끼리만 보는 댓글")).isEqualTo(
                    "200 true");
            assertThat(cacheControl(memberList)).contains("no-store", "private")
                    .doesNotContain("public", "max-age");
            assertThat(publicAsMember.getStatus() + " " + publicAsGuest.getStatus()).isEqualTo("404 404");
            assertThat(cacheControl(publicAsMember) + " " + cacheControl(publicAsGuest)).doesNotContain("public",
                    "max-age");
        }

        @Test
        @DisplayName("그 글을 볼 수 없는 회원에게는 목록·내 승인 대기·쓰기가 없는 글과 같은 404다")
        void list_memberWithoutAccess_isNotFound() {
            // Given
            long postId = posts.create();
            AdminBrowser insider = member("insider");
            AdminBrowser outsider = member("outsider");
            posts.restrictTo(postId, memberId(email("insider")));
            write(insider, postId, null, "모임 사람만 보는 댓글");

            // When
            MockHttpServletResponse list = outsider.get(MEMBER + query(postId));
            MockHttpServletResponse pending = outsider.get(MEMBER + "/pending" + query(postId));
            MockHttpServletResponse created = CommentFixtures.postComment(outsider, memberBody(postId, null, "끼어든 댓글"));

            // Then
            assertThat(outcome(outsider, list) + " | " + outcome(outsider, pending) + " | " + outcome(outsider,
                    created)).isEqualTo(outcome(outsider, outsider.get(MEMBER + query(MISSING))) + " | " + outcome(
                            outsider, outsider.get(MEMBER + "/pending" + query(MISSING)))
                            + " | " + outcome(outsider, CommentFixtures.postComment(outsider, memberBody(MISSING, null,
                                    "끼어든 댓글"))))
                    .isEqualTo("404 not-found | 404 not-found | 404 not-found");
            assertThat(contentOf(list)).doesNotContain("모임 사람만 보는 댓글");
            assertThat(insider.json(insider.get(MEMBER + query(postId)))
                    .get("total")
                    .asInt()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("editMember·deleteMember 테스트")
    class ChangeMemberTest {

        @Test
        @DisplayName("글을 볼 권한을 잃은 회원은 자기 댓글을 고칠 수 없지만(404) 지울 수는 있다: 본문이 그 자리에서 비워진다")
        void changeMember_accessLost_cannotEditButDeletes() {
            // Given
            long postId = posts.create();
            AdminBrowser writer = member("writer");
            long id = write(writer, postId, null, "권한이 있을 때 쓴 댓글");
            posts.restrictTo(postId, memberId(email("writer")) + 1000);

            // When
            MockHttpServletResponse edited = writer.putJson(MEMBER + "/" + id, "{\"body\":\"고친 글\",\"version\":0}");
            String afterEdit = column(id, "status") + " " + column(id, "body");
            MockHttpServletResponse deleted = writer.delete(MEMBER + "/" + id);

            // Then
            assertThat(edited.getStatus() + " " + afterEdit + " | " + deleted.getStatus() + " " + column(id, "status")
                    + " " + column(id, "body")).isEqualTo("404 PUBLISHED 권한이 있을 때 쓴 댓글 | 204 DELETED null");
        }

        @Test
        @DisplayName("권한을 잃은 글에서도 남의 댓글은 지울 수 없다(404)")
        void deleteMember_othersCommentAfterAccessLost_isNotFound() {
            // Given
            long postId = posts.create();
            long id = write(member("writer"), postId, null, "남의 댓글");
            AdminBrowser other = member("other");
            posts.restrictTo(postId, memberId(email("writer")));

            // When
            MockHttpServletResponse deleted = other.delete(MEMBER + "/" + id);

            // Then
            assertThat(deleted.getStatus() + " " + column(id, "status")).isEqualTo("404 PUBLISHED");
        }
    }

    @Nested
    @DisplayName("mine 테스트")
    class MineTest {

        @Test
        @DisplayName("내가 작성한 댓글 목록은 내 댓글만 최근 것부터 내고 글의 제목과 경로를 함께 주며, 응답은 no-store와 private이다")
        void mine_ownComments_listsNewestFirstWithTarget() {
            // Given
            long postId = posts.create();
            AdminBrowser writer = member("writer");
            long first = write(writer, postId, null, "먼저 쓴 댓글");
            write(member("other"), postId, null, "남이 쓴 댓글");
            long reply = write(writer, postId, first, "나중에 쓴 답글");

            // When
            MockHttpServletResponse response = writer.get(MEMBER + "/mine");

            // Then
            JsonNode page = writer.json(response);
            JsonNode newest = page.get("items")
                    .get(0);
            assertThat(response.getStatus() + " " + cacheControl(response) + " " + page.get("total")
                    .asInt() + " "
                    + newest.get("id")
                            .asLong()
                    + " " + newest.get("reply")
                            .asBoolean()
                    + " " + newest.get("state")
                            .asString()
                    + " " + newest.get("body")
                            .asString()
                    + " " + newest.get("target")
                            .get("title")
                            .asString()
                    + " " + newest.get("target")
                            .get("path")
                            .asString()
                    + " " + page.get("items")
                            .get(1)
                            .get("id")
                            .asLong()
                    + " " + contentOf(response).contains("남이 쓴 댓글"))
                    .isEqualTo("200 no-store, private 2 " + reply + " true PUBLISHED 나중에 쓴 답글 모임 글 " + postId
                            + " /club-posts/" + postId + "#comment-" + reply + " " + first + " false");
        }

        @Test
        @DisplayName("글을 볼 권한을 잃은 회원의 내 댓글 목록에는 그 글의 제목도 경로도 없고 내 댓글의 본문만 있다")
        void mine_accessLost_hidesTarget() {
            // Given
            long postId = posts.create();
            AdminBrowser writer = member("writer");
            long id = write(writer, postId, null, "권한이 있을 때 쓴 댓글");
            posts.restrictTo(postId, memberId(email("writer")) + 1000);

            // When
            MockHttpServletResponse response = writer.get(MEMBER + "/mine");

            // Then
            JsonNode item = writer.json(response)
                    .get("items")
                    .get(0);
            assertThat(item.get("id")
                    .asLong() + " "
                    + item.get("target")
                            .isNull()
                    + " " + item.get("body")
                            .asString()
                    + " " + contentOf(response).contains("모임 글") + " " + contentOf(response).contains(
                            "club-posts"))
                    .isEqualTo(id + " true 권한이 있을 때 쓴 댓글 false false");
        }

        @Test
        @DisplayName("글이 내려가 지금 보이지 않으면 내 댓글 목록에 그 글의 제목과 경로를 내지 않는다")
        void mine_postNotVisible_hidesTarget() {
            // Given
            long postId = posts.create();
            AdminBrowser writer = member("writer");
            write(writer, postId, null, "글이 있을 때 쓴 댓글");
            posts.reset();

            // When
            MockHttpServletResponse response = writer.get(MEMBER + "/mine");

            // Then
            assertThat(writer.json(response)
                    .get("items")
                    .get(0)
                    .get("target")
                    .isNull() + " " + contentOf(response).contains("모임 글")).isEqualTo("true false");
        }

        @Test
        @DisplayName("지운 댓글은 내 댓글 목록에서 빠지고, 로그인하지 않으면 401이다")
        void mine_deletedOrGuest_isAbsent() {
            // Given
            long postId = posts.create();
            AdminBrowser writer = member("writer");
            long id = write(writer, postId, null, "지울 댓글");
            writer.delete(MEMBER + "/" + id);

            // When
            MockHttpServletResponse response = writer.get(MEMBER + "/mine");
            MockHttpServletResponse guest = admins.newBrowser()
                    .get(MEMBER + "/mine");

            // Then
            assertThat(writer.json(response)
                    .get("total")
                    .asInt() + " " + guest.getStatus()).isEqualTo("0 401");
        }

        @Test
        @DisplayName("신고로 임시조치된 내 댓글은 내 댓글 목록에 임시조치 상태로 나온다")
        void mine_reportBlocked_showsBlockedState() {
            // Given
            long postId = posts.create();
            AdminBrowser writer = member("writer");
            long id = write(writer, postId, null, "임시조치될 댓글");
            superuser().sql("UPDATE kasl.comment SET report_blocked = true WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            MockHttpServletResponse response = writer.get(MEMBER + "/mine");

            // Then
            assertThat(writer.json(response)
                    .get("items")
                    .get(0)
                    .get("state")
                    .asString()).isEqualTo("BLOCKED");
        }
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("회원 전용 글에는 비회원 댓글을 쓸 수 없다: 설정 행이 비회원을 받게 되어 있어도 404이고 회원에게는 회원만으로 좁혀 알린다")
        void createGuest_membersOnlyPost_isNotFoundEvenIfSettingAllowsGuests() {
            // Given
            long postId = posts.create();
            superuser()
                    .sql("""
                            INSERT INTO kasl.comment_target_setting (owner_type, scope, audience, member_review, guest_review, updated_at)
                            VALUES ('club-post', '*', 'BOTH', 'IMMEDIATE', 'IMMEDIATE', now())
                            """)
                    .update();
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.61");
            AdminBrowser reader = member("reader");

            // When
            MockHttpServletResponse created = guest.postJson(PUBLIC, "{\"type\":\"" + TYPE + "\",\"id\":" + postId
                    + ",\"parentId\":null,\"nickname\":\"손님\",\"password\":" + json(PASSWORD)
                    + ",\"body\":\"비회원 댓글\",\"token\":\"x\"}");

            // Then
            assertThat(outcome(guest, created) + " " + reader.json(reader.get(MEMBER + query(postId)))
                    .get("policy")
                    .get("audience")
                    .asString()).isEqualTo("404 not-found MEMBERS");
        }

        @Test
        @DisplayName("회원 전용 글에 남아 있는 비회원 댓글(공개 범위를 바꾸기 전의 것)은 비밀번호로 고치거나 지울 수 없다(404)")
        void editGuest_legacyGuestCommentOnMembersOnlyPost_isNotFound() {
            // Given
            long postId = posts.create();
            long id = write(member("reader"), postId, null, "자리를 만든 댓글");
            long legacy = superuser().sql("""
                    INSERT INTO kasl.comment (thread_id, depth, author_kind, nickname, password_hash, body, status,
                                              created_at, status_changed_at)
                    SELECT thread_id, 0, 'GUEST', '옛손님', 'x', '옛 비회원 댓글', 'PUBLISHED', now(), now()
                      FROM kasl.comment WHERE id = :id
                    RETURNING id
                    """)
                    .param("id", id)
                    .query(Long.class)
                    .single();
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.62");

            // When
            MockHttpServletResponse edited = guest.postJson(PUBLIC + "/" + legacy + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"고친 글\",\"version\":0}");
            MockHttpServletResponse deleted = guest.postJson(PUBLIC + "/" + legacy + "/delete", "{\"password\":" + json(
                    PASSWORD) + "}");

            // Then
            assertThat(outcome(guest, edited) + " | " + outcome(guest, deleted) + " | " + column(legacy,
                    "password_failed_count")).isEqualTo("404 not-found | 404 not-found | 0");
        }
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("회원 전용 글의 댓글 신고는 그 글을 볼 수 있는 회원만 된다: 비회원과 볼 수 없는 회원은 없는 댓글과 같은 400이다")
        void report_commentOnMembersOnlyPost_requiresPermittedMember() {
            // Given
            long postId = posts.create();
            AdminBrowser insider = member("insider");
            AdminBrowser reporter = member("reporter");
            AdminBrowser outsider = member("outsider");
            posts.restrictTo(postId, memberId(email("insider")), memberId(email("reporter")));
            long id = write(insider, postId, null, "신고할 댓글");
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.63");

            // When
            MockHttpServletResponse byGuest = guest.postJson(REPORT, reportBody(id));
            MockHttpServletResponse byOutsider = outsider.postJson(REPORT, reportBody(id));
            int reportsBefore = reportCount();
            MockHttpServletResponse byReporter = reporter.postJson(REPORT, reportBody(id));

            // Then
            assertThat(outcome(guest, byGuest) + " | " + outcome(outsider, byOutsider)).isEqualTo(outcome(guest, guest
                    .postJson(REPORT, reportBody(MISSING))) + " | "
                    + outcome(outsider, outsider.postJson(REPORT, reportBody(MISSING))))
                    .startsWith("400 ");
            assertThat(reportsBefore + " " + byReporter.getStatus() + " " + reportCount()).isEqualTo("0 201 1");
        }

        private static int reportCount() {
            return superuser().sql("SELECT count(*) FROM kasl.report")
                    .query(Integer.class)
                    .single();
        }
    }

    @Nested
    @DisplayName("replyNotice 테스트")
    class ReplyNoticeTest {

        @Test
        @DisplayName("글을 볼 권한을 잃은 회원에게는 답글 알림 메일을 보내지 않는다")
        void send_parentAuthorLostAccess_sendsNothing() {
            // Given
            long postId = posts.create();
            String address = email("asker");
            AdminBrowser asker = member("asker");
            AdminBrowser answerer = member("answerer");
            long parent = write(asker, postId, null, "질문");
            write(answerer, postId, parent, "답");
            posts.restrictTo(postId, memberId(email("answerer")));
            mails.clear();
            clock.advance(Duration.ofMinutes(61));

            // When
            int sent = notices.send();
            outbox.deliverPending();

            // Then
            assertThat(sent + " " + mails.to(address)
                    .size()).isEqualTo("0 0");
        }
    }

    @Nested
    @DisplayName("관리자 테스트")
    class AdminTest {

        @Test
        @DisplayName("관리자 화면은 회원 전용 글의 댓글도 본다")
        void adminList_membersOnlyPost_isVisibleToAdmin() {
            // Given
            long postId = posts.create();
            write(member("reader"), postId, null, "관리자가 볼 댓글");
            AdminBrowser admin = admins.loginWith("comments:VIEW");

            // When
            MockHttpServletResponse response = admin.get(ADMIN + "?status=PUBLISHED&type=" + TYPE + "&id=" + postId);

            // Then
            assertThat(response.getStatus() + " " + contentOf(response).contains("관리자가 볼 댓글")).isEqualTo("200 true");
        }

        @Test
        @DisplayName("관리자는 회원 전용 글의 댓글을 개인 요청으로 등록해 바로 막을 수 있다: 비회원 피해자가 누를 신고 버튼이 없다")
        void registerPersonalRequest_commentOnMembersOnlyPost_blocksComment() {
            // Given
            long postId = posts.create();
            long id = write(member("reader"), postId, null, "피해자가 알려 온 댓글");
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson("/api/admin/reports/agency",
                    "{\"requestKind\":\"PERSONAL\",\"targetType\":\"comment\",\"targetId\":" + id
                            + ",\"channel\":\"INQUIRY\",\"illegalKinds\":[\"NONCONSENSUAL_DISTRIBUTION\"]}");

            // Then
            JsonNode created = admin.json(response);
            assertThat(response.getStatus() + " " + created.get("reporter")
                    .asString() + " "
                    + created.get("status")
                            .asString()
                    + " " + column(id, "report_blocked") + " " + created.get("location")
                            .asString()
                            .endsWith("/club-posts/" + postId + "#comment-" + id))
                    .isEqualTo("201 PERSONAL BLOCKED true true");
        }

        @Test
        @DisplayName("승인 대기 댓글을 개인 요청이나 기관 요청의 대상으로 등록하면 400이고, 번호와 함께 상태 때문임을 알린다")
        void registerRequest_pendingComment_explainsState() {
            // Given
            long id = write(member("writer"), posts.create(), null, "승인을 기다리는 댓글");
            jdbcClient.sql("UPDATE kasl.comment SET status = 'PENDING' WHERE id = :id")
                    .param("id", id)
                    .update();
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            String expected = id + "번 게시물은 지금 등록할 수 없는 상태입니다. 승인 대기 중이거나 숨긴 게시물, 이미 삭제한 게시물인지 확인해 주세요.";

            // When
            MockHttpServletResponse personal = admin.postJson("/api/admin/reports/agency",
                    "{\"requestKind\":\"PERSONAL\",\"targetType\":\"comment\",\"targetId\":" + id
                            + ",\"channel\":\"INQUIRY\",\"illegalKinds\":[\"NONCONSENSUAL_DISTRIBUTION\"]}");
            MockHttpServletResponse legal = admin.postJson("/api/admin/legal-requests",
                    "{\"basis\":\"ELECTION\",\"measure\":\"DELETE\",\"requester\":\"시험시선거관리위원회\","
                            + "\"dueOn\":\"" + LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
                                    .plusDays(2)
                            + "\",\"receivedOn\":\"" + LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
                            + "\",\"targets\":[{\"targetType\":\"comment\",\"targetId\":" + id + "}]}");

            // Then
            assertThat(personal.getStatus() + " " + legal.getStatus()).isEqualTo("400 400");
            assertThat(contentOf(personal)).contains("\"targetId\"", expected);
            assertThat(contentOf(legal)).contains("\"targets\"", expected);
        }

        @Test
        @DisplayName("댓글 설정에서 회원 전용 콘텐츠에 비회원 댓글을 받게 하면 400이고, 설정 목록은 회원 전용임을 알린다")
        void updateSetting_guestAudienceOnMembersOnly_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("comment-settings:VIEW", "comment-settings:UPDATE", "comments:VIEW");

            // When
            MockHttpServletResponse both = admin.putJson(SETTINGS, "{\"type\":\"" + TYPE
                    + "\",\"scope\":\"*\",\"audience\":\"BOTH\",\"memberReview\":\"IMMEDIATE\",\"guestReview\":\"APPROVAL\"}");
            MockHttpServletResponse off = admin.putJson(SETTINGS, "{\"type\":\"" + TYPE
                    + "\",\"scope\":\"*\",\"audience\":\"OFF\",\"memberReview\":\"IMMEDIATE\",\"guestReview\":\"APPROVAL\"}");

            // Then
            assertThat(both.getStatus() + " " + contentOf(both).contains("\"audience\"") + " " + off.getStatus() + " "
                    + admin.json(off)
                            .get("membersOnly")
                            .asBoolean())
                    .isEqualTo("400 true 200 true");
        }
    }

    /** 테스트용 댓글 대상을 등록한다. */
    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        ClubPosts clubPosts() {
            return new ClubPosts();
        }

        @Bean
        CommentTarget clubPostComments(ClubPosts posts) {
            return CommentTarget.of(posts, CommentFeature.MENU)
                    .lookup(posts::find)
                    .defaults(CommentAudience.MEMBERS, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                    .build();
        }
    }

    /**
     * 테스트용 회원 전용 글(메모리). 글마다 볼 수 있는 회원을 정한다(정하지 않으면 모든 회원). 콘텐츠 종류가 아닌 방문자의 글이라 공개 범위는 신고 대상에 적는다.
     */
    static final class ClubPosts implements ReportTarget {

        /** 대상 찾기는 이 테스트에서 쓰지 않는다(시작 검사만 채운다). */
        @Override
        public RetentionHoldTargetSearch targetSearch() {
            return new RetentionHoldTargetSearch() {

                @Override
                public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
                    return PageResponse.of(List.of(), page, 0);
                }

                @Override
                public Optional<RetentionHoldCandidate> find(long id) {
                    return Optional.empty();
                }
            };
        }

        private static final Set<Long> EVERY_MEMBER = Set.of();

        private final Map<Long, Set<Long>> readers = new ConcurrentHashMap<>();

        private final AtomicLong next = new AtomicLong(1);

        long create() {
            long id = next.getAndIncrement();
            readers.put(id, EVERY_MEMBER);
            return id;
        }

        void restrictTo(long id, long... memberIds) {
            Set<Long> allowed = ConcurrentHashMap.newKeySet();
            for (long memberId : memberIds) {
                allowed.add(memberId);
            }
            readers.put(id, allowed);
        }

        void reset() {
            readers.clear();
        }

        Optional<CommentableView> find(long id) {
            return readers.containsKey(id)
                    ? Optional.of(CommentableView.of("ko", "/club-posts/" + id, "모임 글 " + id))
                    : Optional.empty();
        }

        boolean canView(long id, long memberId) {
            Set<Long> allowed = readers.get(id);
            return allowed != null && (allowed.isEmpty() || allowed.contains(memberId));
        }

        @Override
        public String type() {
            return TYPE;
        }

        @Override
        public ContentVisibility visibility() {
            // 메모리에 둔 테스트용 글이다. 테이블 이름은 형식만 맞춘다(이 테스트 앱은 테이블 검사를 끈다)
            return ContentVisibility.membersOnly(this::canView, "site.club_post");
        }

        @Override
        public ReportEditPolicy editPolicy() {
            return ReportEditPolicy.notEditable("메모리에 둔 테스트용 글은 고치는 경로가 없다");
        }

        @Override
        public boolean exists(long targetId) {
            return readers.containsKey(targetId);
        }

        @Override
        public @Nullable Long authorMemberId(long targetId) {
            return null;
        }

        @Override
        public void block(long targetId) {
            // 테스트에서 막지 않는다
        }

        @Override
        public void unblock(long targetId) {
            // 테스트에서 막지 않는다
        }

        @Override
        public boolean visibleToOthers(long targetId) {
            return exists(targetId);
        }

        @Override
        public void remove(long targetId) {
            readers.remove(targetId);
        }

        /** 테스트 글은 관리자만 지운다. */
        @Override
        public void finishDeletion(long targetId) {
            ReportTarget.nothingToFinish();
        }

        @Override
        public @Nullable HeldContent heldContent(long targetId) {
            return ReportTarget.nothingHeld();
        }

        @Override
        public List<Long> heldDeletionIds() {
            return ReportTarget.noHeldDeletions();
        }
    }
}
