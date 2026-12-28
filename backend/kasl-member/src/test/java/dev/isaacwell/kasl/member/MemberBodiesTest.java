package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.HtmlAllowlist;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 회원이 편집기로 쓴 본문: 저장할 때의 정화와 거부, 남의 이미지, 출력의 rel, 관리자가 읽을 글자, 정화 비용, 편집기가 쓰는 API.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.upload.enabled=true")
class MemberBodiesTest {

    private static final Owner OWNER = Owner.of(MemberTestApplication.MEMBER_BODY, 1L);

    private static final String IMAGES = "/api/member/uploads/images";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberBodies bodies;

    @Autowired
    private HtmlBodies adminBodies;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl.file_link WHERE owner_type = :type")
                .param("type", MemberTestApplication.MEMBER_BODY)
                .update();
        MemberFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static MemberPrincipal principal(String name) {
        return new MemberPrincipal(MemberFixtures.memberId(MemberFixtures.email(name)), "회원", Locale.KOREAN, 0L,
                Instant.EPOCH, Instant.EPOCH, false);
    }

    private static String upload(AdminBrowser browser) {
        MockHttpServletResponse response = browser.perform(multipart(IMAGES).file(new MockMultipartFile("file",
                "행사.jpg", "image/jpeg", TestImages.jpeg(320, 240)))
                .param("slot", "content"));
        return browser.json(response)
                .get("fileId")
                .asString();
    }

    private static String imageTag(String fileId) {
        return "<img data-kasl-file=\"" + fileId + "\">";
    }

    private static ImageDescriptionRequest described(String fileId, String alt) {
        return new ImageDescriptionRequest(fileId, AltState.DESCRIBED, alt, null);
    }

    private SavedBody save(MemberPrincipal member, String html, ImageDescriptionRequest... images) {
        SavedBody saved = new TransactionTemplate(transactionManager).execute(status -> bodies.save(member, OWNER,
                new MemberBodyRequest(html, List.of(images), member.id())));
        assertThat(saved).isNotNull();
        return saved;
    }

    private static void assertRejected(Runnable save, String messageKey) {
        assertThatThrownBy(save::run).isInstanceOfSatisfying(InvalidInputException.class, error -> assertThat(error
                .fieldMessages()).singleElement()
                .extracting(field -> field.messageKey())
                .isEqualTo(messageKey));
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("허용하지 않는 태그·속성·주소는 저장본에 남지 않고 정화 규칙 버전이 함께 온다")
        void save_dangerousHtml_isSanitized() {
            // Given
            createMember("writer");

            // When
            SavedBody saved = save(principal("writer"),
                    "<p onclick=\"x()\" style=\"position:fixed\" class=\"a\" id=\"b\">글<script>x()</script></p>"
                            + "<p><a href=\"javascript:x()\">가</a><a href=\"data:text/html,x\">나</a>"
                            + "<a href=\"//evil.example\">다</a></p><form action=\"/x\"><input></form>"
                            + "<img src=\"https://evil.example/track.gif\">");

            // Then
            assertThat(HtmlAllowlist.violations(saved.html())).isEmpty();
            assertThat(saved).isEqualTo(new SavedBody("<p>글</p><p>가나다</p>", HtmlSanitizer.VERSION));
        }

        @Test
        @DisplayName("자기가 올린 이미지는 설명과 함께 본문에 붙고 감사 로그에 파일 이름을 남기지 않는다")
        void save_ownImage_isLinkedWithoutAuditingFileName() {
            // Given
            String fileId = upload(createMember("writer"));

            // When
            SavedBody saved = save(principal("writer"), imageTag(fileId), described(fileId, "행사장에 모인 회원들"));

            // Then
            assertThat(saved.html()).isEqualTo(imageTag(fileId));
            assertThat(bodies.forEdit(OWNER, saved.html())
                    .images()).singleElement()
                    .satisfies(image -> assertThat(image.alt()).isEqualTo("행사장에 모인 회원들"));
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'file.description.change'")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("다른 회원이 올린 이미지와 없는 이미지는 같은 문구로 거부한다")
        void save_imageOfOtherMember_isRejectedLikeUnknown() {
            // Given
            String fileId = upload(createMember("owner"));
            createMember("thief");
            MemberPrincipal thief = principal("thief");
            String unknown = "0123456789abcdefghijkl";

            // When, Then
            assertRejected(() -> save(thief, imageTag(fileId), described(fileId, "설명")),
                    "kasl.files.error.unknown-file");
            assertRejected(() -> save(thief, imageTag(unknown), described(unknown, "설명")),
                    "kasl.files.error.unknown-file");
        }

        @Test
        @DisplayName("대체 텍스트와 장식용 가운데 고르지 않은 이미지와 설명 요청은 거부한다")
        void save_imageWithoutDescription_isRejected() {
            // Given
            String fileId = upload(createMember("writer"));
            MemberPrincipal writer = principal("writer");

            // When, Then
            assertRejected(() -> save(writer, imageTag(fileId)), "kasl.html.error.image-description-required-member");
            assertRejected(() -> save(writer, imageTag(fileId), new ImageDescriptionRequest(fileId,
                    AltState.REQUESTED, null, null)), "kasl.html.error.image-description-required-member");
            assertRejected(() -> save(writer, imageTag(fileId), described(fileId, " ")),
                    "kasl.html.error.alt-required");
        }

        @Test
        @DisplayName("설명답지 않은 대체 텍스트는 막지 않는다(편집기가 안내한다)")
        void save_genericAlt_isAccepted() {
            // Given
            String fileId = upload(createMember("writer"));

            // When
            SavedBody saved = save(principal("writer"), imageTag(fileId), described(fileId, "사진"));

            // Then
            assertThat(saved.isEmpty()).isFalse();
        }

        @Test
        @DisplayName("제목 없는 표, 제목·소리·자막을 정하지 않은 동영상, 대비가 낮은 글자 색은 저장을 막지 않는다")
        void save_accessibilityIssues_areAccepted() {
            // Given
            createMember("writer");

            // When
            SavedBody saved = save(principal("writer"), "<table><tbody><tr><td><p>칸</p></td></tr></tbody></table>"
                    + "<div data-kasl-video=\"youtube\" data-video-id=\"dQw4w9WgXcQ\" data-captions=\"false\"></div>"
                    + "<p><span data-kasl-color=\"#ffffff\">흐린 글자</span></p>");

            // Then
            assertThat(saved.html()).contains("<table>", "data-kasl-video=\"youtube\"", "<p>흐린 글자</p>")
                    .doesNotContain("#ffffff");
        }

        @Test
        @DisplayName("허용하지 않는 출처의 동영상은 거부한다")
        void save_videoOfUnknownProvider_isRejected() {
            // Given
            createMember("writer");

            // When, Then
            assertRejected(() -> save(principal("writer"),
                    "<div data-kasl-video=\"evilvideo\" data-video-id=\"abc\" data-captions=\"true\"></div>"),
                    "kasl.html.error.video-not-allowed");
        }

        @Test
        @DisplayName("길이와 태그·이미지·동영상 수의 한도를 넘으면 거부한다")
        void save_beyondLimits_isRejected() {
            // Given
            String fileId = upload(createMember("writer"));
            MemberPrincipal writer = principal("writer");
            String video = "<div data-kasl-video=\"youtube\" data-video-id=\"dQw4w9WgXcQ\" data-captions=\"false\"></div>";

            // When, Then
            assertRejected(() -> save(writer, "<p>" + "가".repeat(HtmlBodies.MEMBER_MAX_LENGTH) + "</p>"),
                    "kasl.html.error.body-too-long");
            assertRejected(() -> save(writer, "<b>".repeat(HtmlBodies.MEMBER_MAX_TAGS + 1)),
                    "kasl.html.error.body-too-complex");
            assertRejected(() -> save(writer, imageTag(fileId).repeat(HtmlBodies.MEMBER_MAX_IMAGES + 1), described(
                    fileId, "설명")), "kasl.html.error.body-too-many-images");
            assertRejected(() -> save(writer, video.repeat(HtmlBodies.MEMBER_MAX_VIDEOS + 1)),
                    "kasl.html.error.body-too-many-videos");
        }

        @ParameterizedTest
        @ValueSource(strings = {"<p><b>x", "<div>", "<p>x<wbr>", "<b><p>", "<table><tr><td>", "<ul><li>", "<a><p>x"})
        @DisplayName("태그를 한도까지 이어 붙인 본문도 정화가 빨리 끝난다")
        void save_manyTags_finishesQuickly(String unit) {
            // Given
            createMember("writer");
            MemberPrincipal writer = principal("writer");
            int tags = (int) unit.chars()
                    .filter(letter -> letter == '<')
                    .count();
            String html = unit.repeat(Math.min(HtmlBodies.MEMBER_MAX_TAGS / tags, HtmlBodies.MEMBER_MAX_LENGTH / unit
                    .length()));

            // When
            ThreadMXBean threads = ManagementFactory.getThreadMXBean();
            long started = threads.getCurrentThreadCpuTime();
            try {
                save(writer, html);
            } catch (InvalidInputException e) {
                // 너무 큰 표처럼 거부해도 된다: 보는 것은 걸린 시간이다
                assertThat(e.fieldMessages()).isNotEmpty();
            }

            // Then: 실제 소요된 시간이 아니라 이 스레드가 쓴 CPU 시간으로 본다(같은 PC의 다른 작업에 흔들리지 않게)
            assertThat(Duration.ofNanos(threads.getCurrentThreadCpuTime() - started)).isLessThan(Duration.ofSeconds(5));
        }

        /** 표 하나: 40행 50열, 위 6행과 왼쪽 6열이 제목 칸이고 병합한 칸이 하나 있다. 닫는 태그는 쓰지 않는다. */
        private static String wideTable() {
            StringBuilder html = new StringBuilder("<table>");
            for (int row = 0; row < 40; row++) {
                html.append("<tr>");
                for (int column = 0; column < (row == 0 ? 49 : 50); column++) {
                    html.append(row < 6 || column < 6 ? "<th" : "<td")
                            .append(row == 0 && column == 0 ? " colspan=2>" : ">");
                }
            }
            return html.append("</table>")
                    .toString();
        }

        @Test
        @DisplayName("작은 요청으로 큰 표를 여럿 넣은 본문은 거부한다")
        void save_manyWideTables_isRejected() {
            // Given
            createMember("writer");
            String html = wideTable().repeat(9);
            assertThat(html.length()).isLessThan(HtmlBodies.MEMBER_MAX_LENGTH);

            // When, Then: 정화하면 빈 칸마다 문단이 들어가 길이의 한도를 넘는다
            assertRejected(() -> save(principal("writer"), html), "kasl.html.error.body-too-long");
        }

        @Test
        @DisplayName("이미 저장된 큰 표 여럿은 headers를 상한까지만 써서 출력본이 저장본의 세 배를 넘지 않는다")
        void render_manyWideTables_isBounded() {
            // Given: 한도를 두기 전의 저장본을 흉내 낸다
            String html = wideTable().repeat(9);
            int stored = html.length() + 9 * 2_000 * "<p></p></td>".length();

            // When
            String rendered = bodies.render(OWNER, html, Locale.KOREAN)
                    .value();

            // Then
            assertThat(rendered.length()).isLessThan(stored * 3);
        }

        @Test
        @DisplayName("표의 칸을 모두 합쳐 한도까지는 저장하고 넘으면 거부한다")
        void save_tableCells_areLimitedInTotal() {
            // Given
            createMember("writer");
            MemberPrincipal writer = principal("writer");
            String row = "<tr>" + "<td><p>1</p></td>".repeat(20) + "</tr>";
            String largest = "<table><tbody>" + row.repeat(100) + "</tbody></table>";

            // When
            SavedBody saved = save(writer, largest.repeat(2));

            // Then: 받은 저장본은 그대로 다시 저장할 수 있다
            assertThat(save(writer, saved.html())).isEqualTo(saved);
            assertRejected(() -> save(writer, largest.repeat(2) + "<table><tbody>" + row + "</tbody></table>"),
                    "kasl.html.error.body-too-many-cells");
        }

        @Test
        @DisplayName("글을 쓰기 시작한 회원과 지금 로그인한 회원이 다르면 저장하지 않는다")
        void save_writerChanged_isRefused() {
            // Given
            createMember("first");
            createMember("second");
            MemberBodyRequest request = new MemberBodyRequest("<p>글</p>", null, principal("first").id());

            // When, Then
            assertThatThrownBy(() -> bodies.save(principal("second"), OWNER, request)).isInstanceOfSatisfying(
                    MemberWriterChangedException.class, error -> assertThat(error.code()).isEqualTo("writer-changed"));
        }

        @Test
        @DisplayName("save만 불러도 회원마다 10분에 20번까지만 저장한다")
        void save_overLimit_isRateLimitedPerMember() {
            // Given
            createMember("writer");
            createMember("other");
            MemberPrincipal writer = principal("writer");
            for (int count = 0; count < 20; count++) {
                save(writer, "<p>글</p>");
            }

            // When, Then
            assertThatThrownBy(() -> save(writer, "<p>글</p>")).isInstanceOf(RateLimitExceededException.class);
            assertThat(save(principal("other"), "<p>글</p>")
                    .html()).isEqualTo("<p>글</p>");
        }

        @Test
        @DisplayName("관리자 본문의 저장과 출력에 회원 글을 넘기면 실패한다")
        void adminBodies_memberOwner_isRefused() {
            assertThatThrownBy(() -> adminBodies.render(OWNER, "<p>글</p>", Locale.KOREAN)).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("MemberBodies");
        }

        @Test
        @DisplayName("회원 본문으로 등록하지 않은 종류에는 회원의 본문을 저장하지 않는다")
        void save_ownerNotMarked_isRefused() {
            // Given
            createMember("writer");

            // When, Then
            assertThatThrownBy(() -> bodies.save(principal("writer"), Owner.of("popup-zone", 1L), new MemberBodyRequest(
                    "<p>글</p>", null, principal("writer").id()))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("withMemberBody");
        }
    }

    @Nested
    @DisplayName("render 테스트")
    class RenderTest {

        @Test
        @DisplayName("바깥 링크에만 rel=\"ugc nofollow noopener\"를 붙이고 새 창 링크의 noreferrer는 남긴다")
        void render_links_getUgcRelOnExternalOnly() {
            // When
            String html = bodies.render(OWNER, "<p><a href=\"HTTPS://ad.example/\">가</a><a href=\"/club\">나</a>"
                    + "<a href=\"https://b.example/\" target=\"_blank\" rel=\"noopener noreferrer\">다</a></p>",
                    Locale.KOREAN)
                    .value();

            // Then
            assertThat(html).contains("<a href=\"HTTPS://ad.example/\" rel=\"ugc nofollow noopener\">가</a>",
                    "<a href=\"/club\">나</a>", "rel=\"ugc nofollow noopener noreferrer\"");
        }

        @Test
        @DisplayName("비공개 이미지는 서명된 임시 주소와 대체 텍스트로 나간다")
        void render_privateImage_usesSignedUrl() {
            // Given
            String fileId = upload(createMember("writer"));
            SavedBody saved = save(principal("writer"), imageTag(fileId), described(fileId, "행사장"));

            // When
            String html = bodies.render(OWNER, saved.html(), Locale.KOREAN)
                    .value();

            // Then
            assertThat(html).contains("alt=\"행사장\"")
                    .containsPattern("src=\"[^\"]*(sig|signature|token)=");
        }
    }

    @Nested
    @DisplayName("reviewText·exposureText 테스트")
    class TextTest {

        private static final String HTML = "<h2>제목</h2><ol start=\"3\"><li><p>하나</p></li><li><p>둘</p></li></ol>"
                + "<table><caption><span data-kasl-table-title>명단</span></caption><tbody><tr><th><p>이름</p></th>"
                + "<th><p>번호</p></th></tr></tbody></table><p>보기 <a href=\"https://ad.example/\">여기</a></p>"
                + "<div data-kasl-video=\"youtube\" data-video-id=\"dQw4w9WgXcQ\" data-captions=\"true\""
                + " data-title=\"야유회\">대본</div>";

        @Test
        @DisplayName("관리자가 읽을 글에는 구조, 링크 주소, 이미지 설명, 동영상 주소가 글자로 들어간다")
        void reviewText_formattedBody_keepsStructureAsText() {
            // Given
            String fileId = upload(createMember("writer"));
            SavedBody saved = save(principal("writer"), HTML + imageTag(fileId), new ImageDescriptionRequest(fileId,
                    AltState.DESCRIBED, "포스터", "문의 010"));

            // When
            String text = bodies.reviewText(OWNER, saved.html(), Locale.KOREAN);

            // Then
            assertThat(text.lines()
                    .toList()).containsExactly("제목", "3. 하나", "4. 둘", "[표: 명단]", "이름 | 번호",
                            "보기 여기 (https://ad.example/)", "[동영상: 야유회]",
                            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ", "대본", "[이미지: 포스터]", "문의 010");
        }

        @Test
        @DisplayName("노출 검사에 넘길 글에는 쓴 사람의 글자만 있고 이미지 내용과 표도 들어간다")
        void exposureText_formattedBody_hasAuthorTextOnly() {
            // Given
            String fileId = upload(createMember("writer"));
            SavedBody saved = save(principal("writer"), HTML + imageTag(fileId), new ImageDescriptionRequest(fileId,
                    AltState.DESCRIBED, "포스터", "문의 010"));

            // When
            String text = bodies.exposureText(OWNER, saved.html());

            // Then
            assertThat(text.lines()
                    .toList()).containsExactly("제목", "하나", "둘", "명단", "이름 번호", "보기 여기", "야유회", "대본", "포스터",
                            "문의 010");
        }

        @Test
        @DisplayName("노출 검사에 넘길 글에는 전화·이메일 링크의 주소도 들어가고, 글자에 이미 있으면 되풀이하지 않는다")
        void exposureText_contactLinks_hasAddresses() {
            // When
            String text = bodies.exposureText(OWNER, "<p><a href=\"tel:01012345678\">문의</a></p>"
                    + "<p><a href=\"mailto:hong%40example.com\">메일</a></p>"
                    + "<p><a href=\"tel:+821012345678\">+82 10-1234-5678</a></p>"
                    + "<p><a href=\"mailto:kim@example.com\">kim@example.com</a></p>");

            // Then
            assertThat(text.lines()
                    .toList()).containsExactly("문의 01012345678", "메일 hong@example.com", "+82 10-1234-5678",
                            "kim@example.com");
        }
    }

    @Nested
    @DisplayName("편집기 API 테스트")
    class EditorApiTest {

        @Test
        @DisplayName("편집기 설정에는 이미지를 넣을 수 있는지와 동영상 출처가 있다")
        void settings_asMember_listsWhatCanBeInserted() {
            // Given
            AdminBrowser member = createMember("writer");

            // When
            JsonNode settings = member.json(member.get("/api/member/editor"));

            // Then
            assertThat(settings.get("imagesEnabled")
                    .asBoolean()).isTrue();
            assertThat(settings.get("videoProviders")
                    .get(0)
                    .get("id")
                    .asString()).isEqualTo("youtube");
        }

        @Test
        @DisplayName("자기 이미지의 주소는 받고, 남의 이미지와 없는 이미지는 똑같이 404, 로그인하지 않으면 401이다")
        void imageSource_ownOtherAndAnonymous_answersByOwner() {
            // Given
            AdminBrowser owner = createMember("owner");
            String fileId = upload(owner);
            AdminBrowser other = createMember("other");

            // When
            JsonNode source = owner.json(owner.get(IMAGES + "/" + fileId + "/source"));

            // Then
            assertThat(source.get("name")
                    .asString()).isEqualTo("행사.jpg");
            assertThat(List.of(other.get(IMAGES + "/" + fileId + "/source")
                    .getStatus(),
                    other.get(IMAGES + "/0123456789abcdefghijkl/source")
                            .getStatus(),
                    admins.newBrowser()
                            .get(IMAGES + "/" + fileId + "/source")
                            .getStatus()))
                    .containsExactly(404, 404, 401);
        }

        private int linkedImageStatus(long... ownerIds) {
            AdminBrowser member = createMember("writer");
            String fileId = upload(member);
            for (long ownerId : ownerIds) {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> bodies.save(principal(
                        "writer"), Owner.of(MemberTestApplication.MEMBER_BODY, ownerId),
                        new MemberBodyRequest(
                                imageTag(fileId), List.of(described(fileId, "설명")), principal("writer").id())));
            }
            return member.get(IMAGES + "/" + fileId + "/source")
                    .getStatus();
        }

        @Test
        @DisplayName("지금 고칠 수 없는 글에만 쓰인 이미지는 올린 회원에게도 주소를 주지 않는다")
        void imageSource_onlyInLockedPost_isNotFound() {
            assertThat(linkedImageStatus(MemberTestApplication.LOCKED_MEMBER_BODY_ID)).isEqualTo(404);
        }

        @Test
        @DisplayName("고칠 수 있는 글에도 쓰인 이미지는 주소를 준다")
        void imageSource_alsoInEditablePost_isGiven() {
            assertThat(linkedImageStatus(MemberTestApplication.LOCKED_MEMBER_BODY_ID, OWNER.id())).isEqualTo(200);
        }
    }
}
