package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.PageRequestParams;
import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER_PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.linkToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.memberId;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.useLink;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentNotices;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 댓글 알림 메일: 내 댓글의 답글과 내 글의 새 댓글(한 시간 묶음, 하루 상한), 끄기(메일의 링크, 댓글과 글의 화면, 내 정보), 보낼 때 다시 보는 것. 회원의 글은 메모리의 테스트용
 * 글({@code member-note})이다.
 */
@KaslIntegrationTest(classes = {CommentTestApplication.class, CommentNoticeTest.Targets.class})
class CommentNoticeTest {

    private static final String NOTE = "member-note";

    private static final Duration AFTER_BUNDLE = Duration.ofMinutes(61);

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
    private MemberNotes notes;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
        notes.reset();
    }

    private AdminBrowser member(String name) {
        return activeMember(admins, mails, email(name), name);
    }

    private static long write(AdminBrowser member, String type, long postId, @Nullable Long parentId, String body) {
        MockHttpServletResponse response = CommentFixtures.postComment(member,
                "{\"type\":\"" + type + "\",\"id\":" + postId
                        + ",\"parentId\":" + parentId + ",\"body\":" + json(body) + "}");
        assertThat(response.getStatus()).as("회원 작성의 상태 코드")
                .isEqualTo(201);
        return idOf(member, response);
    }

    /** 한 시간 뒤에 보내기 작업을 돌리고, 보낸 메일 수를 돌려준다. */
    private int sendAfterBundle() {
        mails.clear();
        clock.advance(AFTER_BUNDLE);
        int sent = notices.send();
        outbox.deliverPending();
        return sent;
    }

    private static int bundles() {
        return superuser().sql("SELECT count(*) FROM kasl.comment_notice")
                .query(Integer.class)
                .single();
    }

    private AdminBrowser moderator() {
        return admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE", "board:VIEW");
    }

    private static void act(AdminBrowser admin, long id, String action) {
        assertThat(admin.postJson(ADMIN + "/" + id + "/actions", "{\"action\":\"" + action
                + "\",\"reason\":\"SPAM\"}")
                .getStatus()).as(action)
                .isEqualTo(200);
    }

    @Nested
    @DisplayName("답글 알림 테스트")
    class ReplyTest {

        @Test
        @DisplayName("남의 답글은 한 시간 동안 묶어 한 통으로 알리고 글의 제목만 넣는다(내용·이름은 넣지 않는다). 자기 답글은 알리지 않는다")
        void send_bundledReplies_sendsOneMailWithoutContent() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser author = member("author");
            AdminBrowser other = member("replier");
            long root = write(author, TYPE, postId, null, "원 댓글");
            write(other, TYPE, postId, root, "첫 답글 비밀내용");
            write(other, TYPE, postId, root, "둘째 답글");
            write(author, TYPE, postId, root, "내 답글");
            int early = notices.send();

            // When
            int sent = sendAfterBundle();

            // Then
            MailMessage mail = mails.lastTo(email("author"));
            assertThat(early + " " + sent + " " + mails.all()
                    .size()).isEqualTo("0 1 1");
            assertThat(mail.text()).contains("답글 2개", "\"시험 글\"", "#comment-" + root)
                    .doesNotContain("비밀내용", "replier");
        }

        @Test
        @DisplayName("메일의 끄기 링크는 그 댓글만 끈다: 다른 댓글의 답글은 알리고 내 정보의 설정은 켜진 채다")
        void noticeOff_link_stopsOnlyThatComment() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser author = member("off");
            long off = write(author, TYPE, postId, null, "끌 댓글");
            long on = write(author, TYPE, postId, null, "켜 둘 댓글");
            write(member("off-replier"), TYPE, postId, off, "답글 하나");
            sendAfterBundle();
            int status = useLink(admins.newBrowser(), "notice-off", linkToken(mails.lastTo(email("off")),
                    "/comment-notice-off"));
            // 한 시간이 지나 앞의 회원 세션은 끝났다(비활동 60분): 다른 회원이 새로 들어와 답한다
            AdminBrowser later = member("off-later");
            write(later, TYPE, postId, off, "답글 둘");
            write(later, TYPE, postId, on, "답글 셋");

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(status + " " + sent + " " + notices.settingsOf(memberId(email("off")))
                    .notice()).isEqualTo("204 1 true");
            assertThat(mails.lastTo(email("off"))
                    .text()).contains("#comment-" + on);
        }

        @Test
        @DisplayName("받는 사람마다 24시간에 열 통까지이고 글의 댓글 알림과 합쳐 센다. 넘은 묶음은 나중에도 보내지 않는다")
        void send_overDailyLimit_skipsRest() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser author = member("busy");
            long noteId = notes.create(memberId(email("busy")));
            AdminBrowser other = member("busy-replier");
            for (int i = 0; i < 10; i++) {
                long root = write(author, TYPE, postId, null, "댓글 " + i);
                superuser().sql("""
                        WITH added AS (
                          INSERT INTO kasl.comment_notice (kind, thread_id, parent_id, first_at)
                          SELECT 'REPLY', thread_id, id, now() - interval '100 years' FROM kasl.comment WHERE id = :id
                          RETURNING id
                        )
                        INSERT INTO kasl.comment_notice_item (comment_id, notice_id) SELECT :id, id FROM added
                        """)
                        .param("id", root)
                        .update();
            }
            write(other, NOTE, noteId, null, "열한째 묶음");

            // When
            int sent = sendAfterBundle();
            int later = sendAfterBundle();

            // Then
            assertThat(sent + " " + later + " " + superuser().sql(
                    "SELECT kind FROM kasl.comment_notice WHERE skipped")
                    .query(String.class)
                    .single()).isEqualTo("10 0 POST");
        }

        @Test
        @DisplayName("관리자 답글은 알리고, 다시 승인된 답글은 두 번 세지 않는다")
        void send_adminReplyAndReapproval_countsOnce() {
            // Given
            long postId = openPost("MEMBERS", "APPROVAL", "APPROVAL");
            AdminBrowser admin = moderator();
            long root = write(member("asker"), TYPE, postId, null, "질문");
            act(admin, root, "APPROVE");
            AdminBrowser other = member("answerer");
            long reply = write(other, TYPE, postId, root, "답");
            act(admin, reply, "APPROVE");
            other.putJson(MEMBER + "/" + reply,
                    "{\"body\":\"고친 답\",\"version\":" + column(reply, "body_version") + "}");
            act(admin, reply, "APPROVE");
            admin.postJson(ADMIN + "/" + root + "/reply", "{\"body\":\"운영자의 답\"}");

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent).isEqualTo(1);
            assertThat(mails.lastTo(email("asker"))
                    .text()).contains("답글 2개");
        }

        @Test
        @DisplayName("보낼 때 원 댓글이 숨겨졌거나 글의 댓글이 모두 가려졌거나 회원이 정지됐으면 보내지 않는다")
        void send_notShownOrInactive_skips() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            long closedPost = CommentFixtures.post(CommentFixtures.boardOf(postId), "ko", "PUBLISHED");
            AdminBrowser other = member("skip-replier");
            long hidden = write(member("skip-hidden"), TYPE, postId, null, "숨길 댓글");
            long suspended = write(member("skip-suspended"), TYPE, postId, null, "정지될 회원의 댓글");
            long closed = write(member("skip-closed"), TYPE, closedPost, null, "닫힐 글의 댓글");
            write(other, TYPE, postId, hidden, "답");
            write(other, TYPE, postId, suspended, "답");
            write(other, TYPE, closedPost, closed, "답");
            AdminBrowser admin = moderator();
            act(admin, hidden, "HIDE");
            admin.putJson(ADMIN + "/threads/" + TYPE + "/" + closedPost + "/closed",
                    "{\"mode\":\"HIDE_ALL\",\"reason\":\"정리\"}");
            superuser().sql("UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = now() WHERE id = :id")
                    .param("id", memberId(email("skip-suspended")))
                    .update();

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent + " " + superuser().sql("SELECT count(*) FROM kasl.comment_notice WHERE skipped"
                    + " AND recipient_key IS NULL")
                    .query(Integer.class)
                    .single()).isEqualTo("0 3");
        }

        @Test
        @DisplayName("탈퇴한 회원에게는 남은 묶음이 있어도 보내지 않는다")
        void send_withdrawnAuthor_sendsNothing() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser author = member("leaver");
            long root = write(author, TYPE, postId, null, "남길 댓글");
            write(member("leaver-replier"), TYPE, postId, root, "답");
            author.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + json(MEMBER_PASSWORD)
                    + ",\"contentChoice\":\"KEEP\"}");

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent + " " + mails.all()
                    .size()).isEqualTo("0 0");
        }
    }

    @Nested
    @DisplayName("글의 댓글 알림 테스트")
    class PostTest {

        @Test
        @DisplayName("회원의 글에 원 댓글이 달리면 글쓴이에게 한 통으로 알리고, 답글과 글쓴이 자신의 댓글은 세지 않는다")
        void send_commentsOnMemberPost_notifiesAuthor() {
            // Given
            AdminBrowser author = member("writer");
            long noteId = notes.create(memberId(email("writer")));
            AdminBrowser other = member("reader");
            long root = write(other, NOTE, noteId, null, "첫 댓글 비밀내용");
            write(other, NOTE, noteId, null, "둘째 댓글");
            write(author, NOTE, noteId, null, "글쓴이의 댓글");
            write(member("third"), NOTE, noteId, root, "남의 댓글의 답글");

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent + " " + mails.to(email("writer"))
                    .size() + " "
                    + mails.to(email("reader"))
                            .size())
                    .isEqualTo("2 1 1");
            assertThat(mails.lastTo(email("writer"))
                    .text()).contains("댓글 2개", "\"회원의 글 " + noteId + "\"", "/member-notes/" + noteId,
                            "/comment-post-notice-off#")
                    .doesNotContain("비밀내용", "reader");
        }

        @Test
        @DisplayName("글쓴이가 자기 글에 쓴 댓글에 남이 답글을 달면 답글 알림 한 통만 간다")
        void send_replyToAuthorsOwnComment_sendsReplyNoticeOnly() {
            // Given
            AdminBrowser author = member("self");
            long noteId = notes.create(memberId(email("self")));
            long own = write(author, NOTE, noteId, null, "내 글의 내 댓글");
            write(member("self-replier"), NOTE, noteId, own, "답");

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent).isEqualTo(1);
            assertThat(mails.lastTo(email("self"))
                    .text()).contains("#comment-" + own);
        }

        @Test
        @DisplayName("보내기 전에 숨기거나 지운 댓글은 세지 않고, 남은 것이 없으면 보내지 않는다")
        void send_hiddenOrDeletedBeforeSending_countsOnlyShown() {
            // Given
            member("counted");
            long noteId = notes.create(memberId(email("counted")));
            long spamOnly = notes.create(memberId(email("counted")));
            AdminBrowser other = member("counted-reader");
            write(other, NOTE, noteId, null, "남는 댓글");
            long hidden = write(other, NOTE, noteId, null, "숨길 댓글");
            long deleted = write(other, NOTE, noteId, null, "본인이 지울 댓글");
            long spam = write(other, NOTE, spamOnly, null, "광고 댓글");
            AdminBrowser admin = moderator();
            act(admin, hidden, "HIDE");
            act(admin, spam, "DELETE");
            int removed = other.delete(MEMBER + "/" + deleted)
                    .getStatus();

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(removed + " " + sent + " " + mails.to(email("counted"))
                    .size() + " "
                    + superuser().sql("SELECT count(*) FROM kasl.comment_notice WHERE skipped")
                            .query(Integer.class)
                            .single())
                    .isEqualTo("204 1 1 1");
            assertThat(mails.lastTo(email("counted"))
                    .text()).contains("댓글 1개");
        }

        @Test
        @DisplayName("승인 뒤 방식이면 승인할 때 센다")
        void published_approval_countsWhenApproved() {
            // Given
            long noteId = notes.create(memberId(memberEmail("approval-writer")));
            superuser().sql("INSERT INTO kasl.comment_target_setting (owner_type, scope, audience, member_review,"
                    + " guest_review, updated_at) VALUES ('member-note', '*', 'MEMBERS', 'APPROVAL', 'APPROVAL', now())")
                    .update();
            long id = write(member("approval-reader"), NOTE, noteId, null, "기다리는 댓글");
            int before = bundles();

            // When
            act(moderator(), id, "APPROVE");

            // Then
            assertThat(before + " " + bundles()).isEqualTo("0 1");
        }

        @Test
        @DisplayName("글쓴이는 글마다 끄고 켜며, 글쓴이가 아닌 회원이 끄려 하면 없는 글과 같은 404다")
        void postNotice_toggle_onlyByAuthor() {
            // Given
            AdminBrowser author = member("toggler");
            long noteId = notes.create(memberId(email("toggler")));
            AdminBrowser other = member("toggle-other");
            String path = MEMBER + "/post-notice";
            String off = "{\"type\":\"" + NOTE + "\",\"id\":" + noteId + ",\"enabled\":false}";
            String list = MEMBER + "?type=" + NOTE + "&id=" + noteId;

            // When
            int byOther = other.putJson(path, off)
                    .getStatus();
            int missing = author.putJson(path, off.replace("\"id\":" + noteId, "\"id\":987654"))
                    .getStatus();
            String before = author.json(author.get(list))
                    .get("notice")
                    .toString();
            int byAuthor = author.putJson(path, off)
                    .getStatus();
            String after = author.json(author.get(list))
                    .get("notice")
                    .toString();
            write(other, NOTE, noteId, null, "꺼 둔 글의 댓글");

            // Then
            assertThat(byOther + " " + missing + " " + byAuthor + " " + before + " " + after + " " + other.json(other
                    .get(list))
                    .get("notice")).isEqualTo(
                            "404 404 200 {\"all\":true,\"post\":true} {\"all\":true,\"post\":false} {\"all\":true,\"post\":null}");
            assertThat(sendAfterBundle()).isZero();
        }

        @Test
        @DisplayName("메일의 끄기 링크는 그 글만 끄고, 내 정보에서 끄면 글과 댓글의 알림을 모두 보내지 않는다")
        void send_offByLinkOrSetting_stops() {
            // Given
            long first = notes.create(memberId(memberEmail("setting")));
            long second = notes.create(memberId(email("setting")));
            write(member("setting-a"), NOTE, first, null, "댓글");
            sendAfterBundle();
            useLink(admins.newBrowser(), "notice-off", linkToken(mails.lastTo(email("setting")),
                    "/comment-post-notice-off"));
            AdminBrowser later = member("setting-b");
            write(later, NOTE, first, null, "끈 글의 댓글");
            write(later, NOTE, second, null, "다른 글의 댓글");
            int afterLink = sendAfterBundle();
            notices.update(memberId(email("setting")), false);
            write(member("setting-c"), NOTE, second, null, "전체를 끈 뒤의 댓글");

            // When
            int afterSetting = sendAfterBundle();

            // Then
            assertThat(afterLink + " " + afterSetting).isEqualTo("1 0");
        }

        @Test
        @DisplayName("보낼 때 글이 내려갔거나 글쓴이가 탈퇴했으면 보내지 않는다")
        void send_postGoneOrAuthorLeft_sendsNothing() {
            // Given
            long authorId = memberId(memberEmail("gone"));
            long hidden = notes.create(authorId);
            long orphan = notes.create(authorId);
            AdminBrowser other = member("gone-reader");
            write(other, NOTE, hidden, null, "내려갈 글의 댓글");
            write(other, NOTE, orphan, null, "떠날 회원 글의 댓글");
            notes.hide(hidden);
            notes.forgetAuthor(orphan);

            // When
            int sent = sendAfterBundle();

            // Then
            assertThat(sent).isZero();
        }

        @Test
        @DisplayName("관리자가 쓰는 글에는 알림 묶음이 생기지 않는다")
        void published_contentTypePost_makesNoBundle() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");

            // When
            write(member("board-reader"), TYPE, postId, null, "게시판 글의 댓글");

            // Then
            assertThat(bundles()).isZero();
        }

        /** 회원을 만들고 그 이메일을 돌려준다. */
        private String memberEmail(String name) {
            member(name);
            return email(name);
        }
    }

    @Nested
    @DisplayName("commentNotice 테스트")
    class CommentNoticeToggleTest {

        @Test
        @DisplayName("내 원 댓글만 끄고 켠다: 남의 댓글, 내 답글, 지운 댓글은 404다")
        void commentNotice_toggle_onlyOwnRoot() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser author = member("own");
            AdminBrowser other = member("own-other");
            long root = write(author, TYPE, postId, null, "내 댓글");
            long reply = write(author, TYPE, postId, root, "내 답글");
            long deleted = write(author, TYPE, postId, null, "지울 댓글");
            author.delete(MEMBER + "/" + deleted);
            String off = "{\"enabled\":false}";

            // When
            List<Integer> statuses = List.of(other.putJson(MEMBER + "/" + root + "/notice", off)
                    .getStatus(),
                    author.putJson(MEMBER + "/" + reply + "/notice", off)
                            .getStatus(),
                    author.putJson(MEMBER + "/" + deleted + "/notice", "{\"enabled\":true}")
                            .getStatus(),
                    author.putJson(MEMBER + "/" + root + "/notice", off)
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(404, 404, 404, 200);
            assertThat(column(root, "reply_notice")).isEqualTo("false");
        }

        @Test
        @DisplayName("알림 여부는 회원 API의 내 원 댓글에만 있고 공개 API와 남의 댓글에는 없다")
        void list_replyNotice_onlyOnOwnRootInMemberApi() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser author = member("view");
            AdminBrowser other = member("view-other");
            long root = write(author, TYPE, postId, null, "내 댓글");
            write(author, TYPE, postId, root, "내 답글");
            String path = MEMBER + "?type=" + TYPE + "&id=" + postId;

            // When
            JsonNode mine = author.json(author.get(path));
            JsonNode others = other.json(other.get(path));
            JsonNode anonymous = CommentFixtures.list(admins.newBrowser(), postId);

            // Then
            assertThat(mine.at("/items/0/replyNotice") + " " + mine.at("/items/0/replies/0/replyNotice") + " " + others
                    .at("/items/0/replyNotice") + " " + anonymous.at("/items/0/replyNotice") + " "
                    + anonymous.get(
                            "notice"))
                    .isEqualTo("true null null null null");
        }
    }

    /** 회원의 글을 댓글 대상으로 등록한다. */
    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        MemberNotes memberNotes() {
            return new MemberNotes();
        }

        @Bean
        CommentTarget memberNoteComments(MemberNotes notes) {
            return CommentTarget.of(notes, CommentFeature.MENU)
                    .lookup(notes::find)
                    .defaults(CommentAudience.MEMBERS, CommentReview.IMMEDIATE, CommentReview.APPROVAL)
                    .build();
        }
    }

    /** 테스트용 회원의 글(메모리). */
    static final class MemberNotes implements ReportTarget {

        private final Map<Long, Long> authors = new ConcurrentHashMap<>();

        private final Map<Long, Boolean> shown = new ConcurrentHashMap<>();

        private final AtomicLong next = new AtomicLong(1);

        long create(long memberId) {
            long id = next.getAndIncrement();
            authors.put(id, memberId);
            shown.put(id, true);
            return id;
        }

        void hide(long id) {
            shown.put(id, false);
        }

        void forgetAuthor(long id) {
            authors.remove(id);
        }

        void reset() {
            authors.clear();
            shown.clear();
        }

        Optional<CommentableView> find(long id) {
            return exists(id)
                    ? Optional.of(CommentableView.of("ko", "/member-notes/" + id, "회원의 글 " + id))
                    : Optional.empty();
        }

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

        @Override
        public String type() {
            return NOTE;
        }

        @Override
        public ContentVisibility visibility() {
            return ContentVisibility.publicContent();
        }

        @Override
        public ReportEditPolicy editPolicy() {
            return ReportEditPolicy.notEditable("메모리에 둔 테스트용 글은 고치는 경로가 없다");
        }

        @Override
        public boolean exists(long targetId) {
            return Boolean.TRUE.equals(shown.get(targetId));
        }

        @Override
        public @Nullable Long authorMemberId(long targetId) {
            return authors.get(targetId);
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
            shown.remove(targetId);
        }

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
