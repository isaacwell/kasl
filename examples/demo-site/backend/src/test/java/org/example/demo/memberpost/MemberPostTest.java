package org.example.demo.memberpost;

import static org.example.demo.memberpost.MemberPostFixtures.bodyOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.MemberPurgeInspector;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FileSystemUtils;
import org.junit.jupiter.api.AfterAll;
import java.nio.file.Path;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/**
 * 회원 글 견본: 회원만 읽고 쓰기, 서명된 이미지 주소, 남의 파일 거부, 신고에 따른 조치 사실의 공시, 탈퇴 처리와 회원 파기 검사.
 *
 * <p>
 * 이메일과 비밀번호는 지어낸 값이고 로그 누출 검사에 알린다. 회원 업로드는 데모의 기본 설정에서는 꺼져 있어 이 테스트에서만 켠다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {"kasl.member.upload.enabled=true",
        "kasl.replay.dir=build/tmp/member-post-replay/${random.uuid}"})
class MemberPostTest {

    private static final String BASE = MemberPostController.BASE;

    private static final String PASSWORD = MemberPostFixtures.PASSWORD;

    private static final String SECRET_BODY = "회원끼리만-보는-본문-0199";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberPostService service;

    @Autowired
    private CommentTarget memberPostCommentTarget;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private ContentPurges purges;

    /** 이 클래스의 앱이 쓴 다시 적용 기록 폴더를 지운다(설정의 {@code random.uuid} 아래라 실행마다 쌓인다). */
    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/member-post-replay"));
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        // 처리방침을 시행하기 전에는 가입·문의를 받지 않는다
        admins.enforceRequiredDocuments();
    }

    private static String emailOf(String name) {
        return MemberPostFixtures.emailOf(name);
    }

    /** 코드로 이메일을 확인하고 가입한 뒤 로그인한 브라우저. */
    private AdminBrowser createMember(String name) {
        return MemberPostFixtures.createMember(admins, mails, name);
    }

    private static JsonNode createPost(AdminBrowser member, String title) {
        MockHttpServletResponse response = member.postJson(BASE, "{\"title\":\"" + title + "\",\"body\":"
                + bodyOf(member, SECRET_BODY) + "}");
        assertThat(response.getStatus()).as("글 쓰기의 상태 코드")
                .isEqualTo(201);
        return member.json(response);
    }

    private static String uploadImage(AdminBrowser member) {
        return member.json(member.perform(multipart("/api/member/uploads/images")
                .file(new MockMultipartFile("file", "사진.jpg", "image/jpeg", TestImages.jpeg(320, 240)))
                .param("slot", "content")))
                .get("fileId")
                .asString();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static long memberIdOf(String name) {
        return superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", emailOf(name))
                .query(Long.class)
                .single();
    }

    private static void withdraw(AdminBrowser member, String choice) {
        MockHttpServletResponse response = member.postJson("/api/member/me/withdrawal",
                "{\"currentPassword\":\"" + PASSWORD
                        + "\",\"contentChoice\":\"" + choice + "\"}");
        assertThat(response.getStatus()).as("탈퇴의 상태 코드")
                .isEqualTo(204);
    }

    @Nested
    @DisplayName("쓰기 횟수 제한 테스트")
    class WriteLimitTest {

        private static int write(AdminBrowser member) {
            return member.postJson(BASE, "{\"title\":\"회원 글\",\"body\":" + bodyOf(member, "본문") + "}")
                    .getStatus();
        }

        @Test
        @DisplayName("한 회원은 10분에 20번까지 쓰고 고친다: 그 뒤의 쓰기와 수정은 429, 다른 회원은 된다")
        void write_overMemberLimit_isLimitedPerMember() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "첫 글").get("id")
                    .asLong();
            for (int count = 1; count < 20; count++) {
                assertThat(write(writer)).as("한도 안의 상태 코드")
                        .isEqualTo(201);
            }
            AdminBrowser other = createMember("other");

            // When
            List<Integer> statuses = List.of(write(writer), MemberPostFixtures.editPost(writer, id, "고친 글", "본문")
                    .getStatus(), write(other));

            // Then
            assertThat(statuses).containsExactly(429, 429, 201);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("로그인하지 않으면 회원 글의 목록을 받지 못한다(401)")
        void list_withoutLogin_isUnauthorized() {
            // Given
            createPost(createMember("writer"), "회원 글");
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("다른 회원이 쓴 글이 글쓴이의 닉네임과 함께 보이고 내 글이 아니라고 표시된다")
        void list_asOtherMember_showsPostWithAuthorName() {
            // Given
            createPost(createMember("writer"), "회원 글");
            AdminBrowser reader = createMember("reader");

            // When
            JsonNode item = reader.json(reader.get(BASE))
                    .get("items")
                    .get(0);

            // Then
            assertThat(List.of(item.get("title")
                    .asString(),
                    item.get("authorName")
                            .asString(),
                    item.get("mine")
                            .asString()))
                    .containsExactly("회원 글", "회원 writer", "false");
        }

        @Test
        @DisplayName("회원이 닉네임을 바꾸면 전에 쓴 글에도 바꾼 닉네임이 보인다")
        void list_afterRename_showsCurrentNickname() {
            // Given
            AdminBrowser writer = createMember("old-name");
            long id = createPost(writer, "이름을 바꾸기 전의 글").get("id")
                    .asLong();
            superuser().sql("UPDATE kasl.member SET nickname = '바꾼이름' WHERE nickname = '회원 old-name'")
                    .update();
            AdminBrowser reader = createMember("reader");

            // When
            String listed = reader.json(reader.get(BASE))
                    .at("/items/0/authorName")
                    .asString();
            String shown = reader.json(reader.get(BASE + "/" + id))
                    .get("authorName")
                    .asString();

            // Then
            assertThat(List.of(listed, shown)).containsExactly("바꾼이름", "바꾼이름");
        }

        @Test
        @DisplayName("회원 글의 응답은 캐시되지 않는다(no-store)")
        void list_asMember_isNotCached() {
            // Given
            AdminBrowser member = createMember("reader");

            // When
            MockHttpServletResponse response = member.get(BASE);

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        }
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("자기가 올린 이미지를 붙인 글의 이미지 주소는 서명된 임시 주소다")
        void create_withOwnImage_returnsSignedImageUrl() {
            // Given
            AdminBrowser member = createMember("writer");
            String fileId = uploadImage(member);

            // When
            MockHttpServletResponse response = member.postJson(BASE, "{\"title\":\"사진 글\",\"body\":"
                    + bodyOf(member, "본문", fileId) + "}");

            // Then
            assertThat(member.json(response)
                    .get("renderedHtml")
                    .asString()).contains("alt=\"모임 사진\"", "exp=", "sig=");
        }

        @Test
        @DisplayName("회원 글에 붙인 이미지는 공개 범위가 비공개로 남는다")
        void create_withOwnImage_keepsFilePrivate() {
            // Given
            AdminBrowser member = createMember("writer");
            String fileId = uploadImage(member);

            // When
            member.postJson(BASE, "{\"title\":\"사진 글\",\"body\":" + bodyOf(member, "본문", fileId)
                    + "}");

            // Then
            assertThat(superuser().sql("SELECT visibility FROM kasl.file WHERE public_id = :id")
                    .param("id", fileId)
                    .query(String.class)
                    .single()).isEqualTo("PRIVATE");
        }

        @ParameterizedTest
        @CsvSource(quoteCharacter = '"', value = {"measure = 'BLOCKED', 404", "author_hidden = true, 404",
                "exposure_hidden = true, 200"})
        @DisplayName("글쓴이가 고칠 수 없게 가린 글의 이미지는 편집용 주소를 주지 않고, 고칠 수 있는 노출 가림이면 준다")
        void imageSource_hiddenPost_followsEditability(String change, int expected) {
            // Given
            AdminBrowser member = createMember("writer");
            String fileId = uploadImage(member);
            member.postJson(BASE, "{\"title\":\"사진 글\",\"body\":" + bodyOf(member, "본문", fileId) + "}");
            superuser().sql("UPDATE site.member_post SET " + change)
                    .update();

            // When
            MockHttpServletResponse response = member.get("/api/member/uploads/images/" + fileId + "/source");

            // Then
            assertThat(response.getStatus()).isEqualTo(expected);
        }

        @Test
        @DisplayName("빈 문단뿐인 본문은 받지 않고(400, 필드 body.html) 글도 남기지 않는다")
        void create_emptyBody_isBadRequestAndStoresNothing() {
            // Given
            AdminBrowser member = createMember("writer");

            // When
            MockHttpServletResponse response = member.postJson(BASE,
                    "{\"title\":\"빈 글\",\"body\":" + bodyOf(member, " ")
                            + "}");

            // Then
            assertThat(response.getStatus() + " " + member.json(response)
                    .at("/errors/0/field")
                    .asString() + " "
                    + superuser().sql("SELECT count(*) FROM site.member_post")
                            .query(Long.class)
                            .single())
                    .isEqualTo("400 body.html 0");
        }

        @Test
        @DisplayName("편집기에 넣을 본문은 글쓴이에게만 준다")
        void get_editBody_onlyForAuthor() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "회원 글").get("id")
                    .asLong();
            AdminBrowser reader = createMember("reader");

            // When
            JsonNode own = writer.json(writer.get(BASE + "/" + id));
            JsonNode others = reader.json(reader.get(BASE + "/" + id));

            // Then
            assertThat(own.at("/editBody/html")
                    .asString() + " " + others.get("editBody")).isEqualTo("<p>" + SECRET_BODY + "</p> null");
        }

        @Test
        @DisplayName("다른 회원이 올린 이미지는 글에 붙일 수 없다(400, 필드 body.images)")
        void create_withImageOfOtherMember_isBadRequest() {
            // Given
            String fileId = uploadImage(createMember("owner"));
            AdminBrowser other = createMember("other");

            // When
            MockHttpServletResponse response = other.postJson(BASE, "{\"title\":\"남의 사진\",\"body\":"
                    + bodyOf(other, "본문", fileId) + "}");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), other.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "body.images");
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("남의 글은 지울 수 없다(403)")
        void delete_postOfOtherMember_isForbidden() {
            // Given
            long id = createPost(createMember("writer"), "회원 글").get("id")
                    .asLong();
            AdminBrowser other = createMember("other");

            // When
            MockHttpServletResponse response = other.delete(BASE + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("회원이 지운 글이 복원으로 되살아나면 다시 적용이 다시 지운다")
        void delete_ownPostThenRestored_isDeletedAgainByReplay() {
            // Given
            Instant since = clock.instant();
            AdminBrowser writer = createMember("replay");
            long id = createPost(writer, "지울 글").get("id")
                    .asLong();
            assertThat(writer.delete(BASE + "/" + id)
                    .getStatus()).isEqualTo(204);
            // 복원: 지운 글이 되살아났다
            superuser()
                    .sql("""
                            INSERT INTO site.member_post (id, member_id, title, body, html_sanitizer_version, created_at)
                            OVERRIDING SYSTEM VALUE VALUES (:id, NULL, '지울 글', '<p>되살아난 본문</p>', 1, now())
                            """)
                    .param("id", id)
                    .update();

            // When
            replayRunner.run(new ReplayOptions(since, false, Set.of()));

            // Then
            assertThat(superuser().sql("SELECT count(*) FROM site.member_post WHERE id = :id")
                    .param("id", id)
                    .query(Integer.class)
                    .single()).isZero();
        }
    }

    @Nested
    @DisplayName("회원 글의 댓글 테스트(회원만 보는 콘텐츠의 댓글)")
    class CommentTest {

        private static final String SECRET_COMMENT = "회원끼리만-보는-댓글-0199";

        private static final String PUBLIC_COMMENTS = "/api/public/comments";

        private static final String MEMBER_COMMENTS = "/api/member/comments";

        private static String query(long postId) {
            return "?type=" + MemberPostFeature.TYPE + "&id=" + postId;
        }

        private static long comment(AdminBrowser member, long postId) {
            MockHttpServletResponse response = member.postJson(MEMBER_COMMENTS, "{\"type\":\"" + MemberPostFeature.TYPE
                    + "\",\"id\":" + postId + ",\"parentId\":null,\"body\":\"" + SECRET_COMMENT + "\",\"writerId\":"
                    + MemberPostFixtures.memberIdOf(member) + "}");
            assertThat(response.getStatus()).as("댓글 쓰기의 상태 코드")
                    .isEqualTo(201);
            return member.json(response)
                    .get("id")
                    .asLong();
        }

        private static String outcome(MockHttpServletResponse response) throws Exception {
            return response.getStatus() + " " + response.getContentAsString()
                    .contains(SECRET_COMMENT) + " " + response.getHeader("Cache-Control");
        }

        @Test
        @DisplayName("다른 회원이 회원 글에 댓글을 달면 글쓴이에게 알릴 묶음이 생기고, 글쓴이가 탈퇴하면 알릴 사람이 없다")
        void commentTarget_authorNotice_followsPostAuthor() {
            // Given
            AdminBrowser author = createMember("notice-author");
            long authorId = memberIdOf("notice-author");
            long postId = createPost(author, "알림을 받을 글").get("id")
                    .asLong();
            comment(createMember("notice-reader"), postId);
            String notices = superuser().sql("""
                    SELECT kind || ' ' || (SELECT count(*) FROM kasl.comment_notice_item i WHERE i.notice_id = n.id)
                      FROM kasl.comment_notice n
                    """)
                    .query(String.class)
                    .single();
            Optional<Long> before = memberPostCommentTarget.noticeTo(postId);

            // When
            withdraw(author, "KEEP");

            // Then
            assertThat(notices + " " + before + " " + memberPostCommentTarget.noticeTo(postId))
                    .isEqualTo("POST 1 Optional["
                            + authorId + "] Optional.empty");
        }

        @Test
        @DisplayName("회원 글의 댓글은 다른 회원에게 보이고 응답은 no-store, private이다")
        void comments_asOtherMember_areListedWithoutCaching() throws Exception {
            // Given
            long postId = createPost(createMember("writer"), "댓글 받는 글").get("id")
                    .asLong();
            comment(createMember("commenter"), postId);
            AdminBrowser reader = createMember("reader");

            // When
            MockHttpServletResponse response = reader.get(MEMBER_COMMENTS + query(postId));

            // Then
            assertThat(outcome(response)).isEqualTo("200 true no-store, private");
        }

        @Test
        @DisplayName("비회원은 회원 글의 댓글을 어느 주소로도 못 얻는다: 공개 주소는 없는 글과 같은 404, 회원 영역은 401이고 공개 캐시 헤더가 없다")
        void comments_withoutLogin_getNothing() throws Exception {
            // Given
            long postId = createPost(createMember("writer"), "댓글 받는 글").get("id")
                    .asLong();
            comment(createMember("commenter"), postId);
            AdminBrowser guest = admins.newBrowser();

            // When
            MockHttpServletResponse publicList = guest.get(PUBLIC_COMMENTS + query(postId));
            MockHttpServletResponse formToken = guest.get(PUBLIC_COMMENTS + "/form-token" + query(postId));
            MockHttpServletResponse memberList = guest.get(MEMBER_COMMENTS + query(postId));

            // Then
            assertThat(outcome(publicList) + " | " + outcome(formToken) + " | " + outcome(memberList)).isEqualTo(
                    outcome(guest.get(PUBLIC_COMMENTS + query(postId + 1000))) + " | " + outcome(guest.get(
                            PUBLIC_COMMENTS + "/form-token" + query(postId + 1000))) + " | " + outcome(
                                    guest.get(
                                            MEMBER_COMMENTS + query(postId + 1000))))
                    .isEqualTo("404 false no-store | 404 false no-store | 401 false no-store");
        }

        @Test
        @DisplayName("비회원은 회원 글의 댓글을 신고할 수 없다(없는 댓글과 같은 400). 회원은 신고한다")
        void report_commentAsGuest_isRejectedLikeMissing() {
            // Given
            long postId = createPost(createMember("writer"), "댓글 받는 글").get("id")
                    .asLong();
            long commentId = comment(createMember("commenter"), postId);
            AdminBrowser guest = admins.newBrowser()
                    .remoteAddress("203.0.113.71");
            AdminBrowser reporter = createMember("reporter");
            String body = "{\"targetType\":\"comment\",\"targetId\":%d,\"reason\":\"SPAM\",\"illegalKinds\":null}";

            // When
            int byGuest = guest.postJson("/api/public/reports", body.formatted(commentId))
                    .getStatus();
            int missing = guest.postJson("/api/public/reports", body.formatted(commentId + 1000))
                    .getStatus();
            int byMember = reporter.postJson("/api/public/reports", body.formatted(commentId))
                    .getStatus();

            // Then
            assertThat(byGuest + " " + missing + " " + byMember).isEqualTo("400 400 201");
        }

        @Test
        @DisplayName("회원이 글을 지우면 그 글의 댓글 묶음도 남지 않는다")
        void delete_postWithComments_leavesNoThread() {
            // Given
            AdminBrowser writer = createMember("writer");
            long postId = createPost(writer, "지울 글").get("id")
                    .asLong();
            comment(createMember("commenter"), postId);

            // When
            writer.delete(BASE + "/" + postId);

            // Then
            assertThat(superuser().sql(
                    "SELECT count(*) FROM kasl.comment_thread WHERE owner_type = :type AND owner_id = :id")
                    .param("type", MemberPostFeature.TYPE)
                    .param("id", postId)
                    .query(Integer.class)
                    .single()).isZero();
        }
    }

    @Nested
    @DisplayName("신고 처리 중의 삭제 테스트")
    class DeleteHoldTest {

        private static final String REPORTS = "/api/admin/reports";

        /** 다른 회원이 그 대상을 신고한다. 신고의 id를 돌려준다. */
        private static long report(AdminBrowser reporter, String type, long id) {
            MockHttpServletResponse response = reporter.postJson("/api/public/reports", "{\"targetType\":\"" + type
                    + "\",\"targetId\":" + id + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}");
            assertThat(response.getStatus()).as("신고 접수의 상태 코드")
                    .isEqualTo(201);
            return superuser().sql("SELECT max(id) FROM kasl.report")
                    .query(Long.class)
                    .single();
        }

        /** 관리자 신고 상세의 잠가 둔 본문. 없으면 상태 코드. */
        private static String heldBody(AdminBrowser admin, long reportId) {
            MockHttpServletResponse response = admin.get(REPORTS + "/" + reportId + "/held-content");
            return response.getStatus() == 200
                    ? admin.json(response)
                            .get("body")
                            .asString()
                    : String.valueOf(response.getStatus());
        }

        private static void dismiss(AdminBrowser admin, long reportId) {
            long version = admin.json(admin.get(REPORTS + "/" + reportId))
                    .get("version")
                    .asLong();
            assertThat(admin.postJson(REPORTS + "/" + reportId + "/handle",
                    "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":" + version + "}")
                    .getStatus()).as("신고 처리의 상태 코드")
                    .isEqualTo(200);
        }

        /** DB에 저장된 본문에서 문단 태그만 뺀 글자. */
        private static String bodyInDb(long postId) {
            return superuser().sql("SELECT regexp_replace(body, '</?p>', '', 'g') FROM site.member_post WHERE id = :id")
                    .param("id", postId)
                    .query(String.class)
                    .optional()
                    .orElse("없음");
        }

        @Test
        @DisplayName("처리 중인 신고가 있는 자기 글을 지우면 글쓴이에게는 지운 글과 같고(204, 상세 404, 목록에서 빠짐) 내용은 관리자 신고 상세에 남는다")
        void delete_underReport_looksDeletedAndKeepsContentForReport() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "신고된 글").get("id")
                    .asLong();
            long reportId = report(createMember("reader"), MemberPostFeature.TYPE, id);

            // When
            int deleted = writer.delete(BASE + "/" + id)
                    .getStatus();

            // Then
            assertThat(deleted + " " + writer.get(BASE + "/" + id)
                    .getStatus() + " "
                    + writer.json(writer.get(BASE))
                            .get("items")
                            .size()
                    + " " + heldBody(admins.loginWith("reports:VIEW", "reports:UPDATE"), reportId)).isEqualTo(
                            "204 404 0 " + SECRET_BODY);
        }

        @Test
        @DisplayName("신고를 조치하지 않음으로 끝내면 글쓴이가 지운 글은 되살아나지 않고 그때 지워진다")
        void finishDeletion_reportDismissed_deletesHeldPost() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "신고된 글").get("id")
                    .asLong();
            long reportId = report(createMember("reader"), MemberPostFeature.TYPE, id);
            writer.delete(BASE + "/" + id);
            String before = bodyInDb(id);

            // When
            dismiss(admins.loginWith("reports:VIEW", "reports:UPDATE"), reportId);

            // Then
            assertThat(before + " " + bodyInDb(id)).isEqualTo(SECRET_BODY + " 없음");
        }

        @Test
        @DisplayName("신고된 글의 서식 있는 본문은 관리자에게 HTML이 아니라 글자로 보인다: 링크의 주소도 글자이고 본문의 이미지는 따로 연다")
        void preview_richBody_isPlainTextWithImageLinks() {
            // Given
            AdminBrowser writer = createMember("writer");
            String fileId = uploadImage(writer);
            JsonNode created = writer.json(writer.postJson(BASE, "{\"title\":\"서식 있는 글\",\"body\":" + bodyOf(writer,
                    "<strong>굵게</strong> <a href=\"https://ad.example/\">광고</a>", fileId) + "}"));
            long id = created.get("id")
                    .asLong();
            long reportId = report(createMember("reader"), MemberPostFeature.TYPE, id);
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");

            // When
            JsonNode preview = admin.json(admin.get(REPORTS + "/" + reportId + "/preview"));
            writer.delete(BASE + "/" + id);
            JsonNode held = admin.json(admin.get(REPORTS + "/" + reportId + "/held-content"));

            // Then
            assertThat(created.get("renderedHtml")
                    .asString()).contains("<strong>굵게</strong>", "rel=\"ugc nofollow noopener\"");
            assertThat(List.of(preview, held)).allSatisfy(shown -> assertThat(shown.toString())
                    .contains("굵게", "https://ad.example/", "모임 사진", "sig=")
                    .doesNotContain("<strong", "<a ", "<img", "<p>"));
        }

        @Test
        @DisplayName("게시물 삭제를 고르고 탈퇴해도 처리 중인 신고가 있는 글은 야간 정리가 비우지 않고 신고 처리가 끝나면 비운다")
        void purgeDetached_underReport_keepsUntilReportCloses() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "신고된 글").get("id")
                    .asLong();
            long reportId = report(createMember("reader"), MemberPostFeature.TYPE, id);
            withdraw(writer, "DELETE");

            // When
            service.purgeDetached();
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            String held = heldBody(admin, reportId);
            dismiss(admin, reportId);

            // Then
            assertThat(held + " [" + bodyInDb(id) + "]").isEqualTo(SECRET_BODY + " []");
        }

        /** 글 하나에 댓글을 달고 글쓴이가 그 댓글을 신고한다. 돌려주는 값은 {글 id, 신고 id}다. */
        private long[] postWithReportedComment(AdminBrowser writer) {
            long postId = createPost(writer, "지울 글").get("id")
                    .asLong();
            AdminBrowser commenter = createMember("commenter");
            long commentId = commenter.json(commenter.postJson("/api/member/comments", "{\"type\":\""
                    + MemberPostFeature.TYPE + "\",\"id\":" + postId
                    + ",\"parentId\":null,\"body\":\"신고된-댓글-0199\",\"writerId\":"
                    + MemberPostFixtures.memberIdOf(commenter) + "}"))
                    .get("id")
                    .asLong();
            return new long[]{postId, report(writer, "comment", commentId)};
        }

        @Test
        @DisplayName("처리 중인 신고가 있는 댓글이 달린 글을 글쓴이가 지우면 글쓴이에게는 지운 글이지만 댓글과 원본 글의 내용이 관리자 신고 상세에 남는다")
        void delete_postWithReportedComment_keepsCommentAndPostForReport() {
            // Given
            AdminBrowser writer = createMember("writer");
            long[] ids = postWithReportedComment(writer);

            // When
            int deleted = writer.delete(BASE + "/" + ids[0])
                    .getStatus();

            // Then
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            JsonNode held = admin.json(admin.get(REPORTS + "/" + ids[1] + "/held-content"));
            assertThat(deleted + " " + writer.get(BASE + "/" + ids[0])
                    .getStatus() + " "
                    + held.get("body")
                            .asString()
                    + " " + held.get("context")
                            .get("title")
                            .asString()
                    + " " + held.get("context")
                            .get("body")
                            .asString())
                    .isEqualTo("204 404 신고된-댓글-0199 지울 글 " + SECRET_BODY);
        }

        @Test
        @DisplayName("댓글의 신고 처리가 끝나면 맥락으로 남겨 둔 원본 글도 그때 지워진다")
        void finishPurge_commentReportDismissed_deletesHeldPost() {
            // Given
            AdminBrowser writer = createMember("writer");
            long[] ids = postWithReportedComment(writer);
            writer.delete(BASE + "/" + ids[0]);
            String before = bodyInDb(ids[0]);

            // When
            dismiss(admins.loginWith("reports:VIEW", "reports:UPDATE"), ids[1]);

            // Then
            assertThat(before + " " + bodyInDb(ids[0])).isEqualTo(SECRET_BODY + " 없음");
        }

        @Test
        @DisplayName("글과 그 글의 댓글에 모두 신고가 있으면 글의 신고가 끝나도 댓글의 신고가 끝날 때까지 글을 남겨 둔다")
        void finishDeletion_ownReportClosedButCommentReportPending_keepsPost() {
            // Given
            AdminBrowser writer = createMember("writer");
            long[] ids = postWithReportedComment(writer);
            long ownReport = report(createMember("reader"), MemberPostFeature.TYPE, ids[0]);
            writer.delete(BASE + "/" + ids[0]);
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");

            // When
            dismiss(admin, ownReport);
            String afterOwn = bodyInDb(ids[0]);
            dismiss(admin, ids[1]);

            // Then
            assertThat(afterOwn + " " + bodyInDb(ids[0])).isEqualTo(SECRET_BODY + " 없음");
        }
    }

    @Nested
    @DisplayName("회원 공개 화면의 첫 HTML 테스트")
    class PageTest {

        @Test
        @DisplayName("회원 글 화면의 첫 HTML에는 글의 내용이 없다")
        void page_memberPostDetail_hasNoContent() throws Exception {
            // Given
            long id = createPost(createMember("writer"), "회원 글").get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get(MemberPostFeature.PAGE + "/" + id);

            // Then
            // 첫 HTML의 kasl-data에는 모든 공개 페이지에 싣는 댓글 대상의 공개 범위만 있고 글의 데이터는 없다
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(SECRET_BODY, "회원 글",
                    BASE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "/new", "/1", "/1/edit"})
        @DisplayName("회원 글의 모든 화면(목록, 글 쓰기, 글 하나, 글 수정)은 검색에서 뺀다")
        void page_everyMemberPostScreen_isNoindex(String path) throws Exception {
            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get(MemberPostFeature.PAGE + path);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8))
                    .contains("<meta name=\"robots\" content=\"noindex");
        }

        @Test
        @DisplayName("sitemap에는 회원 글의 주소가 없다")
        void sitemap_memberPosts_areOmitted() throws Exception {
            // Given
            createPost(createMember("writer"), "회원 글");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get("/sitemap.xml");

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(MemberPostFeature.PAGE);
        }
    }

    @Nested
    @DisplayName("신고에 따른 조치의 공시 테스트")
    class MeasureNoticeTest {

        @Test
        @DisplayName("불법촬영물 등으로 신고된 글은 바로 가려지고, 목록에는 자리가 남아 조치한 사실만 보인다")
        void list_afterIllegalFilmingReport_showsMeasureWithoutContent() {
            // Given
            long id = createPost(createMember("writer"), "신고될 글").get("id")
                    .asLong();
            AdminBrowser reader = createMember("reader");
            MockHttpServletResponse reported = reader.postJson("/api/public/reports", "{\"targetType\":\""
                    + MemberPostFeature.TYPE + "\",\"targetId\":" + id
                    + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");
            assertThat(reported.getStatus()).as("신고 접수의 상태 코드")
                    .isEqualTo(201);

            // When
            JsonNode item = reader.json(reader.get(BASE))
                    .get("items")
                    .get(0);

            // Then
            assertThat(List.of(item.get("measure")
                    .asString(),
                    Boolean.toString(item.get("title")
                            .isNull())))
                    .containsExactly("BLOCKED", "true");
        }

        @ParameterizedTest
        @CsvSource({"ABUSE, true", "ILLEGAL_FILMING, false"})
        @DisplayName("신고로 가린 글의 제목은 목록에서 글쓴이에게만 주고, 불법촬영물 등으로 신고된 글은 글쓴이에게도 주지 않는다")
        void list_blockedOwnPost_showsTitleToAuthorUnlessIllegalFilming(String reason, boolean shown) {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "가려질 글").get("id")
                    .asLong();
            AdminBrowser reader = createMember("reader");
            reader.postJson("/api/public/reports", "{\"targetType\":\"" + MemberPostFeature.TYPE
                    + "\",\"targetId\":" + id + ",\"reason\":\"" + reason + "\",\"illegalKinds\":"
                    + (shown ? "null" : "[\"NONCONSENSUAL_FILMING\"]") + "}");
            // 불법촬영물 신고는 접수와 함께 가려진다. 욕설 신고는 관리자가 임시조치한다
            if (shown) {
                admins.loginWith("reports:VIEW", "reports:UPDATE")
                        .postJson("/api/admin/reports/" + superuser().sql("SELECT max(id) FROM kasl.report")
                                .query(Long.class)
                                .single() + "/handle",
                                "{\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"note\":\"시험 처리\",\"version\":0}");
            }

            // When
            JsonNode own = writer.json(writer.get(BASE))
                    .at("/items/0");
            JsonNode others = reader.json(reader.get(BASE))
                    .at("/items/0");

            // Then
            assertThat(own.get("measure")
                    .asString() + " " + own.get("title") + " " + others.get("title")).isEqualTo("BLOCKED "
                            + (shown
                                    ? "\"가려질 글\""
                                    : "null")
                            + " null");
        }

        @Test
        @DisplayName("조치한 글의 상세는 본문을 내보내지 않는다")
        void get_blockedPost_hidesBody() throws Exception {
            // Given
            long id = createPost(createMember("writer"), "신고될 글").get("id")
                    .asLong();
            AdminBrowser reader = createMember("reader");
            reader.postJson("/api/public/reports", "{\"targetType\":\"" + MemberPostFeature.TYPE
                    + "\",\"targetId\":" + id
                    + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // When
            MockHttpServletResponse response = reader.get(BASE + "/" + id);

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(SECRET_BODY);
        }
    }

    @Nested
    @DisplayName("탈퇴 처리 테스트")
    class WithdrawalTest {

        @Test
        @DisplayName("게시물 남기기를 고르고 탈퇴하면 글은 남고 글쓴이만 비워진다")
        void withdraw_keepContent_keepsPostWithoutAuthor() {
            // Given
            AdminBrowser writer = createMember("writer");
            createPost(writer, "남길 글");
            AdminBrowser reader = createMember("reader");

            // When
            withdraw(writer, "KEEP");

            // Then
            JsonNode item = reader.json(reader.get(BASE))
                    .get("items")
                    .get(0);
            assertThat(List.of(item.get("title")
                    .asString(),
                    Boolean.toString(item.get("authorName")
                            .isNull())))
                    .containsExactly("남길 글", "true");
        }

        @Test
        @DisplayName("게시물 삭제를 고르고 탈퇴하면 글이 바로 목록에서 빠진다")
        void withdraw_deleteContent_removesPostFromListAtOnce() {
            // Given
            AdminBrowser writer = createMember("writer");
            createPost(writer, "지울 글");
            AdminBrowser reader = createMember("reader");

            // When
            withdraw(writer, "DELETE");

            // Then
            assertThat(reader.json(reader.get(BASE))
                    .get("totalItems")
                    .asLong()).isZero();
        }

        @Test
        @DisplayName("야간 정리가 삭제를 고른 글의 내용을 지운다")
        void purgeDetached_afterDeleteChoice_erasesContent() {
            // Given
            AdminBrowser writer = createMember("writer");
            createPost(writer, "지울 글");
            withdraw(writer, "DELETE");

            // When
            int purged = service.purgeDetached();

            // Then
            assertThat(List.of(Integer.toString(purged), superuser().sql(
                    "SELECT title || body || purge_pending FROM site.member_post")
                    .query(String.class)
                    .single())).containsExactly("1", "false");
        }

        @Test
        @DisplayName("글을 쓴 회원이 탈퇴하면 어느 테이블에도 그 회원을 가리키는 행이 남지 않는다(회원 파기 검사)")
        void withdraw_memberWithPostAndUpload_leavesNoRowReferencingMember() {
            // Given
            AdminBrowser writer = createMember("writer");
            String fileId = uploadImage(writer);
            writer.postJson(BASE, "{\"title\":\"사진 글\",\"body\":" + bodyOf(writer, "본문", fileId)
                    + "}");
            long memberId = memberIdOf("writer");
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            withdraw(writer, "KEEP");

            // Then
            assertThat(inspector.remainingRows(memberId)).isEmpty();
        }
    }

    @Nested
    @DisplayName("deleteOwn 테스트")
    class DeleteOwnTest {

        private static final String CONTENT = "/api/member/auth/suspended/content";

        /** 회원을 정지하고, 그 회원으로 본인 확인을 마친 브라우저를 돌려준다. */
        private AdminBrowser createSuspended(String name) {
            superuser().sql("""
                    UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = :now, status_changed_at = :now
                     WHERE email = :email
                    """)
                    .param("now", Timestamp.from(clock.instant()))
                    .param("email", emailOf(name))
                    .update();
            AdminBrowser browser = admins.newBrowser();
            browser.postJson("/api/member/auth/login", "{\"email\":\"" + emailOf(name) + "\",\"password\":\""
                    + PASSWORD + "\"}");
            return browser;
        }

        @Test
        @DisplayName("정지된 회원은 자기 글의 제목을 보고 지우며, 붙인 이미지의 연결도 풀린다")
        void deleteOwn_postWithImage_deletesPostAndLinks() {
            // Given
            AdminBrowser writer = createMember("writer");
            writer.postJson(BASE, "{\"title\":\"사진 글\",\"body\":" + bodyOf(writer, "본문", uploadImage(
                    writer)) + "}");
            AdminBrowser browser = createSuspended("writer");
            JsonNode group = browser.json(browser.get(CONTENT))
                    .at("/groups/0");
            String links = "SELECT count(*) FROM kasl.file_link WHERE owner_type = 'member-post'";
            long before = superuser().sql(links)
                    .query(Long.class)
                    .single();

            // When
            int status = browser.delete(CONTENT + "/member-post/" + group.at("/items/0/id")
                    .asLong())
                    .getStatus();

            // Then
            long after = superuser().sql(links)
                    .query(Long.class)
                    .single();
            long posts = superuser().sql("SELECT count(*) FROM site.member_post")
                    .query(Long.class)
                    .single();
            assertThat(group.get("name")
                    .asString() + " "
                    + group.at("/items/0/summary")
                            .asString()
                    + " " + before + " " + status + " " + after + " " + posts).isEqualTo(
                            "동호회 게시글 사진 글 1 204 0 0");
        }

        @Test
        @DisplayName("남의 글은 404이고 지워지지 않으며, 표로는 회원 글을 읽을 수 없다(401)")
        void deleteOwn_postOfOtherMember_isNotFound() {
            // Given
            createMember("writer");
            long others = createPost(createMember("other"), "남의 글").get("id")
                    .asLong();
            AdminBrowser browser = createSuspended("writer");

            // When
            List<Integer> statuses = List.of(browser.delete(CONTENT + "/member-post/" + others)
                    .getStatus(),
                    browser.get(BASE + "/" + others)
                            .getStatus(),
                    browser.delete(BASE + "/" + others)
                            .getStatus());

            // Then
            assertThat(statuses + " " + superuser().sql("SELECT count(*) FROM site.member_post")
                    .query(Long.class)
                    .single()).isEqualTo("[404, 401, 401] 1");
        }

        @Test
        @DisplayName("신고 처리 중인 글을 지우면 내용이 잠겨 남고 목록에서는 사라진다")
        void deleteOwn_underReport_keepsContent() {
            // Given
            long id = createPost(createMember("writer"), "신고된 글").get("id")
                    .asLong();
            admins.newBrowser()
                    .postJson("/api/public/reports", "{\"targetType\":\"member-post\",\"targetId\":" + id
                            + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}");
            AdminBrowser browser = createSuspended("writer");

            // When
            int status = browser.delete(CONTENT + "/member-post/" + id)
                    .getStatus();

            // Then
            String kept = superuser().sql("SELECT title || ' ' || hidden FROM site.member_post")
                    .query(String.class)
                    .single();
            assertThat(status + " " + browser.json(browser.get(CONTENT))
                    .get("groups")
                    .size() + " " + kept).isEqualTo("204 0 신고된 글 true");
        }
    }

    @Nested
    @DisplayName("hideAuthorContent 테스트")
    class HideAuthorContentTest {

        /** 관리자가 회원을 "만 14세 미만 확인됨"으로 표시하거나(under-14) 되돌린다(under-14/revert). */
        private void under14(long memberId, String path) {
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long version = admin.json(admin.get("/api/admin/members/" + memberId))
                    .get("version")
                    .asLong();
            assertThat(admin.postJson("/api/admin/members/" + memberId + path, "{\"version\":" + version
                    + ",\"reason\":\"보호자의 연락으로 확인\"}")
                    .getStatus()).as(path + "의 상태 코드")
                    .isEqualTo(200);
        }

        /** 다른 회원이 보는 목록의 제목들과 상세의 상태 코드. */
        private static String seenBy(AdminBrowser reader, long postId) {
            List<String> titles = reader.json(reader.get(BASE))
                    .get("items")
                    .valueStream()
                    .map(item -> item.get("title")
                            .asString())
                    .toList();
            return titles + "/" + reader.get(BASE + "/" + postId)
                    .getStatus();
        }

        @Test
        @DisplayName("보호자 동의 필요가 된 회원의 글은 다른 회원의 목록·상세에서 빠지고, 표시를 되돌리면 다시 보인다")
        void under14_markedAuthor_hidesUntilReverted() throws Exception {
            // Given
            AdminBrowser writer = createMember("child");
            long postId = createPost(writer, "가릴 글").get("id")
                    .asLong();
            createPost(createMember("other"), "다른 글");
            AdminBrowser reader = createMember("reader");
            long writerId = memberIdOf("child");

            // When
            under14(writerId, "/under-14");
            String hidden = seenBy(reader, postId);
            String sitemap = admins.newBrowser()
                    .get("/sitemap.xml")
                    .getContentAsString(StandardCharsets.UTF_8);
            under14(writerId, "/under-14/revert");

            // Then
            assertThat(List.of(hidden, seenBy(reader, postId))).containsExactly("[다른 글]/404",
                    "[다른 글, 가릴 글]/200");
            assertThat(sitemap).doesNotContain(MemberPostFeature.PAGE);
        }

        @Test
        @DisplayName("신고 대상의 공개 여부는 다른 회원의 상세와 같다: 막은 글, 보호자 동의 대기 글, 개인정보 노출로 가린 글, 지운 글은 볼 수 없다")
        void visibleToOthers_byState_followsReaderScreen() {
            // Given
            AdminBrowser writer = createMember("child");
            long postId = createPost(writer, "상태가 바뀌는 글").get("id")
                    .asLong();
            long writerId = memberIdOf("child");
            List<Boolean> visible = new ArrayList<>();

            // When
            visible.add(service.visibleToOthers(postId));
            service.block(postId);
            visible.add(service.visibleToOthers(postId));
            under14(writerId, "/under-14");
            service.unblock(postId);
            visible.add(service.visibleToOthers(postId));
            under14(writerId, "/under-14/revert");
            setExposureHidden(postId, true);
            visible.add(service.visibleToOthers(postId));
            setExposureHidden(postId, false);
            visible.add(service.visibleToOthers(postId));
            service.remove(postId);
            visible.add(service.visibleToOthers(postId));

            // Then
            assertThat(visible).containsExactly(true, false, false, false, true, false);
        }

        private static void setExposureHidden(long postId, boolean hidden) {
            superuser().sql("UPDATE site.member_post SET exposure_hidden = :hidden WHERE id = :id")
                    .param("hidden", hidden)
                    .param("id", postId)
                    .update();
        }

        @Test
        @DisplayName("보호자 동의 필요인 회원을 파기하면 글은 남기고 작성자만 지운다")
        void forceWithdraw_markedAuthor_keepsPostWithoutAuthor() {
            // Given
            AdminBrowser writer = createMember("child");
            long postId = createPost(writer, "남길 글").get("id")
                    .asLong();
            AdminBrowser reader = createMember("reader");
            long writerId = memberIdOf("child");
            under14(writerId, "/under-14");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:DELETE")
                    .reauthenticate();

            // When
            int status = admin.perform(delete("/api/admin/members/" + writerId).contentType(
                    MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"보호자의 동의 철회\",\"contentChoice\":\"KEEP\",\"memberNotice\":\"안내\","
                            + "\"earlyReason\":\"보호자의 요청\"}"))
                    .getStatus();

            // Then
            JsonNode detail = reader.json(reader.get(BASE + "/" + postId));
            assertThat(List.of(String.valueOf(status), detail.get("title")
                    .asString(),
                    String.valueOf(detail.get("authorName")
                            .isNull())))
                    .containsExactly("204", "남길 글", "true");
        }

        @Test
        @DisplayName("보호자 동의 필요인 회원을 글째 파기하면(기한 파기와 같은 처리) 글이 목록·상세·신고 대상에서 빠지고 바로 정리하면 내용이 지워진다")
        void destroyWithContent_markedAuthor_removesPostEverywhere() {
            // Given
            AdminBrowser writer = createMember("child");
            long postId = createPost(writer, "지울 글").get("id")
                    .asLong();
            createPost(createMember("other"), "다른 글");
            AdminBrowser reader = createMember("reader");
            long writerId = memberIdOf("child");
            under14(writerId, "/under-14");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:DELETE")
                    .reauthenticate();

            // When: 기한 파기는 회원 모듈이 가린 표시를 지우고 DELETE로 작성자를 뗀 뒤 바로 정리한다. 여기서는 강제 탈퇴의 DELETE로 같은 처리를 부른다
            int status = admin.perform(delete("/api/admin/members/" + writerId).contentType(
                    MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"보호자 동의 기한 지남\",\"contentChoice\":\"DELETE\",\"memberNotice\":\"안내\","
                            + "\"earlyReason\":\"보호자 동의 기한 지남\"}"))
                    .getStatus();
            String seen = seenBy(reader, postId);
            boolean reportable = service.exists(postId);
            int purged = service.purgeDetached();

            // Then
            assertThat(List.of(String.valueOf(status), seen, String.valueOf(reportable), String.valueOf(purged),
                    superuser().sql("SELECT title || body || hidden FROM site.member_post WHERE id = :id")
                            .param("id", postId)
                            .query(String.class)
                            .single()))
                    .containsExactly("204", "[다른 글]/404", "false", "1", "true");
        }
    }

    @Nested
    @DisplayName("memberPostRetentionType 테스트")
    class MemberPostRetentionTypeTest {

        @Test
        @DisplayName("보류 등록 화면에서 회원 글을 제목으로 찾으면 그 글이 작성자 이름과 함께 나온다: 사이트가 더한 보류 종류도 종류에 묶인 찾기로 번호 대신 찾아 고른다")
        void memberPostRetentionType_searchByTitle_findsPost() {
            // Given
            AdminBrowser writer = createMember("searched");
            long id = createPost(writer, "보전할 동호회 공지").get("id")
                    .asLong();
            createPost(writer, "관계없는 글");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode found = admin.json(admin.get("/api/admin/retention-holds/targets/" + MemberPostFeature.TYPE
                    + "?q=동호회 공지"));

            // Then
            JsonNode shown = found.at("/items/0");
            assertThat(found.path("totalItems") + " " + shown.get("id")
                    .asLong() + " "
                    + shown.get("label")
                            .asString()
                    + " " + shown.get("author")
                            .asString()
                    + " " + shown.get("status")
                            .asString())
                    .isEqualTo("1 " + id + " 보전할 동호회 공지 회원 searched 공개");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("자기 글을 고치면 제목과 본문이 바뀌고 고친 시각이 목록과 상세에 실린다(화면의 \"수정됨\")")
        void update_ownPost_changesContentAndMarksEdited() {
            // Given
            AdminBrowser writer = createMember("writer");
            JsonNode created = createPost(writer, "처음 제목");
            long id = created.get("id")
                    .asLong();
            clock.advance(Duration.ofMinutes(5));

            // When
            MockHttpServletResponse response = MemberPostFixtures.editPost(writer, id, "  고친 제목 ", "고친 본문");

            // Then
            JsonNode detail = writer.json(response);
            JsonNode item = writer.json(writer.get(BASE))
                    .get("items")
                    .get(0);
            assertThat(List.of(String.valueOf(response.getStatus()), detail.get("title")
                    .asString(),
                    detail.get("renderedHtml")
                            .asString(),
                    String.valueOf(created.get("editedAt")
                            .isNull()),
                    String.valueOf(Instant.parse(detail.get("editedAt")
                            .asString())
                            .equals(clock.instant())),
                    String.valueOf(item.get("editedAt")
                            .isNull()),
                    MemberPostFixtures.contentInDb(id))).containsExactly("200", "고친 제목", "<p>고친 본문</p>", "true",
                            "true", "false", "고친 제목\n고친 본문");
        }

        @Test
        @DisplayName("버전은 글쓴이에게만 주고 다른 회원에게는 주지 않는다")
        void get_version_onlyForAuthor() {
            // Given
            AdminBrowser writer = createMember("writer");
            AdminBrowser reader = createMember("reader");
            long id = createPost(writer, "처음 제목").get("id")
                    .asLong();

            // When
            JsonNode own = writer.json(writer.get(BASE + "/" + id));
            JsonNode others = reader.json(reader.get(BASE + "/" + id));

            // Then
            assertThat(own.get("version") + " " + others.get("version")).isEqualTo("0 null");
        }

        @Test
        @DisplayName("두 탭에서 연 자기 글을 차례로 고치면 나중 저장은 409이고 먼저 저장한 내용이 남는다")
        void update_staleVersion_isConflictAndKeepsFirstSave() {
            // Given
            AdminBrowser writer = createMember("writer");
            JsonNode opened = createPost(writer, "처음 제목");
            long id = opened.get("id")
                    .asLong();
            String version = opened.get("version")
                    .toString();
            int first = writer
                    .putJson(BASE + "/" + id,
                            "{\"title\":\"첫 탭\",\"body\":" + bodyOf(writer, "첫 탭 본문") + ",\"version\":" + version
                                    + "}")
                    .getStatus();

            // When
            MockHttpServletResponse second = writer.putJson(BASE + "/" + id,
                    "{\"title\":\"둘째 탭\",\"body\":" + bodyOf(writer, "둘째 탭 본문") + ",\"version\":" + version + "}");
            MockHttpServletResponse without = writer.putJson(BASE + "/" + id,
                    "{\"title\":\"버전 없음\",\"body\":" + bodyOf(writer, "버전 없는 본문") + "}");

            // Then
            assertThat(first + " " + second.getStatus() + " " + writer.json(second)
                    .get("code")
                    .asString() + " " + without.getStatus() + " " + MemberPostFixtures.contentInDb(id)).isEqualTo(
                            "200 409 conflict 409 첫 탭\n첫 탭 본문");
        }

        @Test
        @DisplayName("이미지만 바꾼 저장도 버전이 올라, 그 전에 연 탭의 저장은 409다")
        void update_imagesOnly_advancesVersion() {
            // Given
            AdminBrowser writer = createMember("writer");
            String image = uploadImage(writer);
            JsonNode opened = createPost(writer, "사진 글");
            long id = opened.get("id")
                    .asLong();
            String same = "{\"title\":\"사진 글\",\"version\":" + opened.get("version") + ",\"body\":";
            int first = writer.putJson(BASE + "/" + id, same + bodyOf(writer, SECRET_BODY, image) + "}")
                    .getStatus();

            // When
            int second = writer.putJson(BASE + "/" + id, same + bodyOf(writer, SECRET_BODY) + "}")
                    .getStatus();

            // Then
            assertThat(first + " " + second + " " + writer.json(writer.get(BASE + "/" + id))
                    .at("/editBody/images")
                    .size()).isEqualTo("200 409 1");
        }

        @Test
        @DisplayName("남의 글은 고칠 수 없다(403)")
        void update_othersPost_isForbidden() {
            // Given
            long id = createPost(createMember("writer"), "남의 글").get("id")
                    .asLong();
            AdminBrowser other = createMember("other");

            // When
            int status = MemberPostFixtures.editPost(other, id, "바꾼 제목", "바꾼 본문")
                    .getStatus();

            // Then
            assertThat(status + " " + MemberPostFixtures.contentInDb(id)).isEqualTo("403 남의 글\n" + SECRET_BODY);
        }

        /** 고치기 실패 응답의 상태, 코드, 문구와 DB의 내용. */
        private String rejected(AdminBrowser writer, MockHttpServletResponse response, long id) {
            JsonNode body = writer.json(response);
            return response.getStatus() + " " + body.get("code")
                    .asString() + " "
                    + body.get("detail")
                            .asString()
                    + " | " + MemberPostFixtures.contentInDb(id);
        }

        @Test
        @DisplayName("고치기 폼을 연 뒤 신고에 따라 임시조치되면 저장은 409이고 임시조치라는 까닭을 알리며 글은 바뀌지 않는다")
        void update_blockedWhileEditing_isConflictWithReason() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "임시조치될 글").get("id")
                    .asLong();
            assertThat(writer.get(BASE + "/" + id)
                    .getStatus()).as("고치기 폼을 열 때 읽은 글")
                    .isEqualTo(200);
            service.block(id);

            // When
            MockHttpServletResponse response = MemberPostFixtures.editPost(writer, id, "바꾼 제목", "바꾼 본문");

            // Then
            assertThat(rejected(writer, response, id)).isEqualTo("409 " + MemberPostLockedException.CODE
                    + " 신고에 따라 임시조치된 글이라 지금은 수정할 수 없습니다. | 임시조치될 글\n" + SECRET_BODY);
        }

        @Test
        @DisplayName("고치기 폼을 연 뒤 신고에 따라 삭제되면 저장은 409이고 삭제라는 까닭을 알린다")
        void update_removedWhileEditing_isConflictWithReason() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "삭제될 글").get("id")
                    .asLong();
            writer.get(BASE + "/" + id);
            service.remove(id);

            // When
            MockHttpServletResponse response = MemberPostFixtures.editPost(writer, id, "바꾼 제목", "바꾼 본문");

            // Then
            assertThat(rejected(writer, response, id)).isEqualTo("409 " + MemberPostLockedException.CODE
                    + " 신고에 따라 삭제된 글이라 수정할 수 없습니다. | \n");
        }

        @Test
        @DisplayName("고치기 폼을 연 뒤 보호자 동의 대기로 가려지면 저장은 409이고 관리자가 가렸다고 하지 않고 보호자 동의를 까닭으로 알린다")
        void update_guardianPendingWhileEditing_isConflictWithReason() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "동의 대기 글").get("id")
                    .asLong();
            writer.get(BASE + "/" + id);
            service.hideAuthorContent(memberIdOf("writer"));

            // When
            MockHttpServletResponse response = MemberPostFixtures.editPost(writer, id, "바꾼 제목", "바꾼 본문");

            // Then
            assertThat(rejected(writer, response, id)).isEqualTo("409 " + MemberPostLockedException.CODE
                    + " 보호자 동의를 기다리는 동안에는 글을 수정할 수 없습니다. | 동의 대기 글\n" + SECRET_BODY);
        }

        /** 화면에 그릴 본문에 든 서명된 이미지의 수. */
        private static int imagesIn(JsonNode detail) {
            return detail.get("renderedHtml")
                    .asString()
                    .split("<img [^>]*sig=", -1).length - 1;
        }

        @Test
        @DisplayName("고치면서 이미지를 바꾸면 새 이미지가 붙고, 뺀 이미지는 연결이 풀려 지워진다")
        void update_replaceImage_linksNewAndDeletesRemoved() {
            // Given
            AdminBrowser writer = createMember("writer");
            String kept = uploadImage(writer);
            String removed = uploadImage(writer);
            String added = uploadImage(writer);
            long id = writer
                    .json(writer.postJson(BASE, "{\"title\":\"사진 글\",\"body\":" + bodyOf(writer, SECRET_BODY, kept,
                            removed) + "}"))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = writer.putJson(BASE + "/" + id, "{\"title\":\"사진 글\",\"body\":"
                    + bodyOf(writer, SECRET_BODY, added, kept) + ",\"version\":0}");

            // Then
            JsonNode detail = writer.json(response);
            long removedRows = superuser().sql("SELECT count(*) FROM kasl.file WHERE public_id = :id")
                    .param("id", removed)
                    .query(Long.class)
                    .single();
            List<String> editIds = new ArrayList<>();
            detail.at("/editBody/images")
                    .forEach(image -> editIds.add(image.get("fileId")
                            .asString()));
            assertThat(response.getStatus() + " " + editIds + " " + imagesIn(detail) + " " + removedRows)
                    .isEqualTo("200 [" + added + ", " + kept + "] 2 0");
        }

        @Test
        @DisplayName("고치면서 다른 회원이 올린 이미지를 붙이면 400이고 글과 이미지는 그대로다")
        void update_imageOfOtherMember_isBadRequest() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "내 글").get("id")
                    .asLong();
            String others = uploadImage(createMember("other"));

            // When
            MockHttpServletResponse response = writer.putJson(BASE + "/" + id, "{\"title\":\"바꾼 제목\",\"body\":"
                    + bodyOf(writer, SECRET_BODY, others) + ",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + writer.json(writer.get(BASE + "/" + id))
                    .at("/editBody/images") + " " + MemberPostFixtures.contentInDb(id)).isEqualTo("400 [] 내 글\n"
                            + SECRET_BODY);
        }
    }

    @Nested
    @DisplayName("보류 중의 본인 삭제 테스트")
    class HoldTest {

        /** 최고관리자가 재인증 뒤 회원 보류를 건다. 보류의 id를 돌려준다. */
        private long createHold(long memberId, String basis) {
            return createHold("member", memberId, basis);
        }

        /** 최고관리자가 재인증 뒤 대상에 보류를 건다. 보류의 id를 돌려준다. */
        private long createHold(String targetType, long targetId, String basis) {
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            MockHttpServletResponse response = admin.postJson("/api/admin/retention-holds",
                    "{\"targetType\":\"" + targetType + "\","
                            + "\"targetId\":" + targetId + ",\"basis\":\"" + basis + "\",\"reason\":\"압수수색 영장에 따른 보전\","
                            + "\"reference\":\"시험-2026-0301\",\"expiresOn\":\"" + KstTime.today(clock)
                                    .plusDays(60)
                            + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
            assertThat(response.getStatus()).as("보류 등록 응답")
                    .isEqualTo(201);
            return admin.json(response)
                    .get("id")
                    .asLong();
        }

        private static long rowCount(long id) {
            return superuser().sql("SELECT count(*) FROM site.member_post WHERE id = :id")
                    .param("id", id)
                    .query(Long.class)
                    .single();
        }

        /** 이 글을 사본으로 뜬 횟수(그 보류에서). 최고관리자의 보류 상세가 보이는 사본 목록에서 센다. */
        private long snapshotsOf(long holdId, long id) {
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long count = 0;
            for (JsonNode snapshot : admin.json(admin.get("/api/admin/retention-holds/" + holdId + "/snapshots"))) {
                if (snapshot.get("targetType")
                        .asString()
                        .equals(MemberPostFeature.TYPE)
                        && snapshot.get("targetId")
                                .asLong() == id) {
                    count++;
                }
            }
            return count;
        }

        /** 이 글의 감사 기록 가운데 보류의 미룸과 파기 기록에 드는 것: 동작과 까닭. */
        private static String holdAudit(long id) {
            return superuser()
                    .sql("""
                            SELECT coalesce(string_agg(action || ' ' || coalesce(detail ->> 'reason', ''), ', ' ORDER BY id), '')
                              FROM kasl_audit.audit_log
                             WHERE target_type = :type AND target_id = :id
                               AND (action LIKE 'retention.hold.%' OR action = 'content.purge')
                            """)
                    .param("type", MemberPostFeature.TYPE)
                    .param("id", String.valueOf(id))
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("영장 근거의 회원 보류가 덮는 글을 지우면 미루지 않고 정말 지우고(행 없음), 보류를 걸 때 뜬 사본이 남는다")
        void delete_courtOrderMemberHold_deletesAndKeepsSnapshot() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "보전할 글").get("id")
                    .asLong();
            long holdId = createHold(memberIdOf("writer"), "COURT_ORDER");

            // When
            int deleted = writer.delete(BASE + "/" + id)
                    .getStatus();

            // Then
            assertThat(deleted + " " + writer.get(BASE + "/" + id)
                    .getStatus() + " " + rowCount(id) + " " + snapshotsOf(holdId, id)).isEqualTo("204 404 0 1");
        }

        @Test
        @DisplayName("보류 중에 본인이 지워도 미룸 기록이 남지 않는다: 본인의 삭제는 보류가 없을 때와 같다")
        void delete_courtOrderMemberHold_leavesNoDeferralRecord() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "보류 중에 지울 글").get("id")
                    .asLong();
            createHold(memberIdOf("writer"), "COURT_ORDER");

            // When
            writer.delete(BASE + "/" + id);

            // Then
            assertThat(rowCount(id) + " [" + holdAudit(id) + "]").isEqualTo("0 []");
        }

        @Test
        @DisplayName("보류와 처리 중인 신고가 함께 걸린 글을 지우면 신고 때문에만 잠가 두고, 신고 처리가 끝나면 지워 content.purge가 남으며 사본은 그대로다")
        void delete_courtOrderHoldAndPendingReport_keptOnlyForReport() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "신고와 보류가 함께 걸린 글").get("id")
                    .asLong();
            long holdId = createHold(memberIdOf("writer"), "COURT_ORDER");
            long reportId = DeleteHoldTest.report(createMember("reader"), MemberPostFeature.TYPE, id);
            writer.delete(BASE + "/" + id);
            String whileReported = rowCount(id) + " [" + holdAudit(id) + "]";

            // When
            DeleteHoldTest.dismiss(admins.loginWith("reports:VIEW", "reports:UPDATE"), reportId);

            // Then
            assertThat(whileReported + " / " + rowCount(id) + " [" + holdAudit(id) + "] " + snapshotsOf(holdId, id))
                    .isEqualTo("1 [] / 0 [content.purge hold-released] 1");
        }

        @Test
        @DisplayName("기타 근거의 회원 보류는 사본을 뜨지 않고 글쓴이의 삭제를 미루지 않는다")
        void delete_otherBasis_deletesNowWithoutSnapshot() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "그냥 지울 글").get("id")
                    .asLong();
            long holdId = createHold(memberIdOf("writer"), "OTHER");

            // When
            writer.delete(BASE + "/" + id);

            // Then
            assertThat(rowCount(id) + " " + snapshotsOf(holdId, id)).isEqualTo("0 0");
        }

        @Test
        @DisplayName("기타 근거의 보류가 걸린 댓글이 달려 있어도 글쓴이가 지운 글은 바로 지워진다")
        void delete_otherBasisCommentHold_deletesPostNow() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "댓글이 붙잡지 않을 글").get("id")
                    .asLong();
            AdminBrowser commenter = createMember("commenter");
            long commentId = commenter.json(commenter.postJson("/api/member/comments", "{\"type\":\""
                    + MemberPostFeature.TYPE + "\",\"id\":" + id
                    + ",\"parentId\":null,\"body\":\"보류된 댓글\",\"writerId\":"
                    + MemberPostFixtures.memberIdOf(commenter) + "}"))
                    .get("id")
                    .asLong();
            createHold("comment", commentId, "OTHER");

            // When
            int deleted = writer.delete(BASE + "/" + id)
                    .getStatus();

            // Then
            assertThat(deleted + " " + rowCount(id) + " " + purges.isHeld(Owner.of(MemberPostFeature.TYPE, id)))
                    .isEqualTo("204 0 false");
        }
    }

    @Nested
    @DisplayName("erase 테스트")
    class EraseTest {

        private static final String PRIVACY = "/api/admin/privacy-requests";

        /** 탈퇴 회원 글의 삭제 요구를 접수한다. 요구의 id를 돌려준다. */
        private static long register(AdminBrowser admin) {
            MockHttpServletResponse response = admin.postJson(PRIVACY, "{\"receivedOn\":\"2026-01-01\","
                    + "\"channel\":\"EMAIL\",\"kinds\":[\"DELETION\"],\"relation\":\"SELF\","
                    + "\"requestDetail\":\"탈퇴 전에 쓴 글 삭제\",\"identityCheck\":\"메일 회신\","
                    + "\"withdrawnContent\":true,\"version\":0}");
            assertThat(response.getStatus()).as("접수")
                    .isEqualTo(201);
            return admin.json(response)
                    .get("id")
                    .asLong();
        }

        @Test
        @DisplayName("탈퇴하며 남긴 회원 글을 주소로 찾아 정보주체 요구로 지우면 목록에서 빠지고 내용이 지워진다")
        void erase_withdrawnPostByAddress_removesContent() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "남겼다가 지울 글").get("id")
                    .asLong();
            withdraw(writer, "KEEP");
            AdminBrowser reader = createMember("reader");
            // 메뉴가 없는 기능의 글이라 최고관리자만 지운다
            AdminBrowser admin = admins.loginAsSuperAdmin();
            long requestId = register(admin);
            JsonNode found = admin.json(admin.perform(MockMvcRequestBuilders.get(PRIVACY + "/withdrawn-content")
                    .param("address", "https://demo.example.org/member-posts/" + id)));

            // When
            JsonNode decided = admin.json(admin.postJson(PRIVACY + "/" + requestId + "/decision",
                    "{\"withdrawnChoice\":\"IDENTIFIABLE\",\"withdrawnReason\":\"본문에 요청자의 실명이 있다\","
                            + "\"contents\":[{\"type\":\"member-post\",\"id\":" + id + "}],\"version\":0}"));

            // Then
            assertThat(List.of(found.get("title")
                    .asString(),
                    decided.get("contents")
                            .path(0)
                            .path("result")
                            .asString(),
                    String.valueOf(reader.json(reader.get(BASE))
                            .get("totalItems")
                            .asLong()),
                    superuser().sql("SELECT title || body FROM site.member_post WHERE id = :id")
                            .param("id", id)
                            .query(String.class)
                            .single()))
                    .containsExactly("남겼다가 지울 글", "ERASED", "0", "");
        }

        @Test
        @DisplayName("회원이 아직 있는 글은 탈퇴 회원 글로 찾지 못한다")
        void find_memberStillPresent_isEmpty() {
            // Given
            AdminBrowser writer = createMember("writer");
            long id = createPost(writer, "아직 회원의 글").get("id")
                    .asLong();

            // When
            boolean found = service.find(id)
                    .isPresent();

            // Then
            assertThat(found).isFalse();
        }
    }
}
