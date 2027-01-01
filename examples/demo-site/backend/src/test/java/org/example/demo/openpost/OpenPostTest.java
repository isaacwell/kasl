package org.example.demo.openpost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.demo.openpost.OpenPostFixtures.BASE;
import static org.example.demo.openpost.OpenPostFixtures.createPost;
import static org.example.demo.openpost.OpenPostFixtures.createPostWithImages;
import static org.example.demo.openpost.OpenPostFixtures.handle;
import static org.example.demo.openpost.OpenPostFixtures.report;
import static org.example.demo.openpost.OpenPostFixtures.superuser;

import dev.isaacwell.kasl.moderation.AuthorDisclosure;
import dev.isaacwell.kasl.moderation.MeasureGround;
import dev.isaacwell.kasl.moderation.ReportMeasureContext;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.JsonNode;

/**
 * 회원 이야기 견본: 작성자의 조치 내역과 의견 제출, 확인하지 않은 조치의 표시, 탈퇴 안내, 검색 엔진에 제공하는 정보. 글을 숨기는 경로마다의 차단은
 * {@link OpenPostPublicContentContractTest}가 확인한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {"kasl.member.upload.enabled=true",
        "kasl.seo.indexing=true",
        "kasl.replay.dir=build/tmp/open-post-replay/${random.uuid}"})
class OpenPostTest {

    private static final String PUBLIC = OpenPostPublicController.BASE;

    private static final String SETTINGS = "/api/admin/report-objection-settings";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private OpenPostService service;

    @Autowired
    private OpenPostPublicPages pages;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/open-post-replay"));
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        admins.enforceRequiredDocuments();
    }

    private AdminBrowser createMember(String name) {
        return OpenPostFixtures.createMember(admins, mails, name);
    }

    private static long idOf(JsonNode post) {
        return post.get("id")
                .asLong();
    }

    private static JsonNode mine(AdminBrowser author, long id) {
        return author.json(author.get(BASE + "/mine/" + id));
    }

    private static boolean unread(AdminBrowser author) {
        return author.json(author.get(BASE + "/mine"))
                .at("/items/0/unreadMeasure")
                .asBoolean();
    }

    private String html(String path) {
        return new String(admins.newBrowser()
                .get(path)
                .getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    private void inTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    @Nested
    @DisplayName("공개 조회 테스트")
    class ReadTest {

        @Test
        @DisplayName("로그인하지 않은 방문자에게 대표 이미지와 작성자의 현재 닉네임을 보내고, 로그인한 작성자에게도 같은 응답을 보낸다")
        void get_visitorAndAuthor_receiveSameResponse() {
            // Given
            AdminBrowser author = createMember("reader-same");
            long id = idOf(createPostWithImages(author, "산행 후기", "다녀왔습니다"));
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode byVisitor = visitor.json(visitor.get(PUBLIC + "/" + id));
            JsonNode byAuthor = author.json(author.get(PUBLIC + "/" + id));

            // Then
            assertThat(byVisitor).isEqualTo(byAuthor);
            assertThat(byVisitor.get("authorName")
                    .asString() + " "
                    + byVisitor.at("/cover/alt")
                            .asString())
                    .isEqualTo("회원 reader-same 대표 사진");
        }

        @Test
        @DisplayName("작성자인지는 회원 영역의 주소로만 확인하고, 다른 회원에게는 내 글이 아니다")
        void viewer_authorAndOthers_differ() {
            // Given
            AdminBrowser author = createMember("viewer-author");
            long id = idOf(createPost(author, "산행 후기", "다녀왔습니다"));
            AdminBrowser other = createMember("viewer-other");
            String url = BASE + "/" + id + "/viewer";

            // When
            String result = author.json(author.get(url))
                    .get("mine")
                    .asBoolean() + " "
                    + other.json(other.get(url))
                            .get("mine")
                            .asBoolean()
                    + " " + admins.newBrowser()
                            .get(url)
                            .getStatus();

            // Then
            assertThat(result).isEqualTo("true false 401");
        }

        @Test
        @DisplayName("다른 회원의 글은 내 글의 주소로 읽을 수 없다")
        void getMine_postOfOther_isNotFound() {
            // Given
            long id = idOf(createPost(createMember("mine-author"), "산행 후기", "다녀왔습니다"));

            // When
            int status = createMember("mine-other").get(BASE + "/mine/" + id)
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("첫 HTML과 sitemap 테스트")
    class PublicPagesTest {

        @Test
        @DisplayName("숨긴 글의 화면은 색인하지 않게 하고 공유 이미지를 넣지 않으며 sitemap에서 제외한다")
        void page_blockedPost_isNoindexAndLeavesSitemap() {
            // Given
            long id = idOf(createPostWithImages(createMember("page-author"), "산행 후기", "다녀왔습니다"));
            String before = html(OpenPostFeature.PAGE + "/" + id);
            Matcher image = Pattern.compile("og:image\" content=\"([^\"]+)\"")
                    .matcher(before);
            assertThat(image.find()).isTrue();
            String ogImage = image.group(1);

            // When
            handle(admins, report(admins, id), "TEMPORARY_BLOCK");

            // Then
            String after = html(OpenPostFeature.PAGE + "/" + id);
            assertThat(before).contains("산행 후기", "og:image", "hreflang=\"en\"")
                    .doesNotContain("noindex");
            assertThat(after).contains("noindex", "숨김 처리된 게시물입니다")
                    .doesNotContain("산행 후기", "다녀왔습니다", "대표 사진", ogImage);
            assertThat(pages.sitemapEntries(Locale.KOREAN)).extracting("path")
                    .containsExactly(OpenPostFeature.PAGE);
        }
    }

    @Nested
    @DisplayName("작성자의 조치 확인과 의견 제출 테스트")
    class MeasureTest {

        private void receiveObjections() {
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String version = admin.json(admin.get(SETTINGS))
                    .get("version")
                    .asString();
            assertThat(admin.putJson(SETTINGS,
                    "{\"channel\":\"FORM\",\"removalDays\":30,\"reason\":\"테스트\",\"version\":\"" + version + "\"}")
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("임시조치된 글의 작성자는 내용 대신 조치 내역을 확인하고 의견을 한 번 제출한다")
        void mine_blocked_showsMeasureAndAcceptsObjectionOnce() {
            // Given
            receiveObjections();
            AdminBrowser author = createMember("objector");
            long id = idOf(createPost(author, "산행 후기", "다녀왔습니다"));
            handle(admins, report(admins, id), "TEMPORARY_BLOCK");
            String objection = "{\"targetType\":\"" + OpenPostFeature.TYPE + "\",\"targetId\":" + id
                    + ",\"body\":\"직접 다녀온 후기입니다\"}";

            // When
            JsonNode before = mine(author, id);
            List<Integer> statuses = List.of(author.postJson("/api/member/report-objections", objection)
                    .getStatus(),
                    author.postJson("/api/member/report-objections", objection)
                            .getStatus());

            // Then
            assertThat(before.get("renderedHtml")
                    .isNull() + " "
                    + before.at("/measures/0/state")
                            .asString()
                    + " " + before.at("/measures/0/objection")
                            .asString())
                    .isEqualTo("true TEMPORARY_BLOCK AVAILABLE");
            assertThat(statuses).containsExactly(204, 409);
            assertThat(mine(author, id).at("/measures/0/objection")
                    .asString()).isEqualTo("RECEIVED");
        }

        @Test
        @DisplayName("조치와 해제는 작성자가 확인할 때까지 내 글 목록에 표시한다")
        void confirmMeasures_afterBlockAndRestore_clearsMark() {
            // Given
            AdminBrowser author = createMember("unread-author");
            long id = idOf(createPost(author, "산행 후기", "다녀왔습니다"));
            boolean before = unread(author);
            long reportId = report(admins, id);
            handle(admins, reportId, "TEMPORARY_BLOCK");
            boolean blocked = unread(author);

            // When
            author.postJson(BASE + "/mine/" + id + "/measures/confirm", "{}");
            boolean confirmed = unread(author);
            handle(admins, reportId, "RESTORE");
            boolean restored = unread(author);

            // Then
            assertThat(List.of(before, blocked, confirmed, restored)).containsExactly(false, true, false, true);
        }

        @Test
        @DisplayName("이미 숨긴 글에 조치가 더 적용되어도 새로 표시하지 않는다: 신고가 여러 건이라는 것이 드러나지 않게 한다")
        void block_alreadyBlocked_doesNotMarkAgain() {
            // Given
            AdminBrowser author = createMember("again-author");
            long id = idOf(createPost(author, "산행 후기", "다녀왔습니다"));
            handle(admins, report(admins, id), "TEMPORARY_BLOCK");
            author.postJson(BASE + "/mine/" + id + "/measures/confirm", "{}");

            // When
            inTransaction(() -> service.block(id, ReportMeasureContext.forTest(MeasureGround.REPORT,
                    AuthorDisclosure.DISCLOSED)));

            // Then
            assertThat(unread(author)).isFalse();
        }

        @Test
        @DisplayName("게시자에게 개별 통지를 하지 않기로 한 조치는 확인하지 않은 조치로 표시하지 않는다")
        void block_notNotified_doesNotMark() {
            // Given
            AdminBrowser author = createMember("silent-author");
            long id = idOf(createPost(author, "산행 후기", "다녀왔습니다"));

            // When
            inTransaction(() -> service.block(id, ReportMeasureContext.forTest(MeasureGround.REQUEST,
                    AuthorDisclosure.NOT_NOTIFIED)));

            // Then
            assertThat(unread(author)).isFalse();
        }

        @Test
        @DisplayName("불법촬영물등으로 신고된 글은 작성자의 목록에 제목이 없고, 조치 내역은 숨긴 사실만 알린다")
        void mine_illegalFilming_showsFactOnly() {
            // Given
            AdminBrowser author = createMember("fact-author");
            long id = idOf(createPost(author, "산행 후기", "다녀왔습니다"));
            admins.newBrowser()
                    .postJson("/api/public/reports", "{\"targetType\":\"" + OpenPostFeature.TYPE + "\",\"targetId\":"
                            + id + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // When
            JsonNode item = author.json(author.get(BASE + "/mine"))
                    .at("/items/0");

            // Then
            assertThat(item.get("measure")
                    .asString() + " "
                    + item.get("title")
                            .isNull()
                    + " " + mine(author, id).at("/measures/0/factOnly")
                            .asBoolean())
                    .isEqualTo("BLOCKED true true");
        }
    }

    @Nested
    @DisplayName("노출 검사 테스트")
    class ExposureTest {

        @Test
        @DisplayName("대표 이미지의 대체 텍스트에 있는 주민등록번호도 등록하기 전에 경고한다")
        void create_residentNumberInCoverAlt_isExposureWarning() {
            // Given
            AdminBrowser author = createMember("alt-author");
            String request = "{\"title\":\"산행 후기\",\"body\":" + OpenPostFixtures.bodyOf(author, "다녀왔습니다")
                    + ",\"cover\":{\"fileId\":\"" + OpenPostFixtures.uploadImage(author)
                    + "\",\"altState\":\"DESCRIBED\",\"alt\":\"신청서의 900101-1234560\"}}";

            // When
            int status = author.postJson(BASE, request)
                    .getStatus();

            // Then
            assertThat(status + " " + superuser().sql("SELECT count(*) FROM site.open_post")
                    .query(Long.class)
                    .single()).isEqualTo("422 0");
        }
    }

    @Nested
    @DisplayName("탈퇴 테스트")
    class WithdrawalTest {

        private JsonNode notices(AdminBrowser member) {
            return member.json(member.get("/api/member/me/withdrawal-notices"));
        }

        @Test
        @DisplayName("글이 있는 회원에게만 남긴 글이 계속 공개된다고 안내하고, 선택과 관계없이 남긴다고 하지는 않는다")
        void withdrawalNotices_onlyWithPosts_informs() {
            // Given
            AdminBrowser writer = createMember("leaver");
            createPost(writer, "산행 후기", "다녀왔습니다");
            AdminBrowser reader = createMember("leaver-without-post");

            // When
            JsonNode forWriter = notices(writer);

            // Then
            assertThat(notices(reader)).isEmpty();
            assertThat(forWriter).hasSize(1);
            assertThat(forWriter.get(0)
                    .get("text")
                    .asString()).contains("로그인하지 않은 방문자도 열람할 수 있습니다");
            assertThat(forWriter.get(0)
                    .get("kept")
                    .asBoolean()).isFalse();
        }
    }

    @Nested
    @DisplayName("다시 적용 테스트")
    class ReplayTest {

        @Test
        @DisplayName("백업에서 되돌아온 글을 다시 삭제하고, 두 번째에는 이미 없는 글이다")
        void deleteForReplay_twice_deletesOnce() {
            // Given
            long id = idOf(createPost(createMember("replay-author"), "산행 후기", "다녀왔습니다"));

            // When
            List<Boolean> results = List.of(service.deleteForReplay(id), service.deleteForReplay(id));

            // Then
            assertThat(results).containsExactly(true, false);
        }
    }
}
