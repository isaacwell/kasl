package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 에디터 본문의 저장과 출력.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class HtmlBodiesTest {

    private static final long WRITER_ID = 7;

    private static final AdminPrincipal WRITER = new AdminPrincipal(WRITER_ID, "writer", "이영희", 1, "콘텐츠 담당자", false,
            Set.of(), null);

    @Autowired
    private HtmlBodies bodies;

    @Autowired
    private StoredFiles files;

    @Autowired
    private Publishing publishing;

    @Autowired
    private TestArticles articles;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FakeImageProcessor imaging;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        imaging.reset();
        clock.reset();
    }

    private StoredFile uploadImage(long uploadedBy) {
        return testFiles.uploadImage("행사.jpg", TestImages.jpeg(3000, 2000), "content", null, uploadedBy);
    }

    private static String imageTag(StoredFile file) {
        return "<img data-kasl-file=\"" + file.id() + "\">";
    }

    private static BodyRequest body(String html, ImageDescriptionRequest... images) {
        return new BodyRequest(html, List.of(images));
    }

    private static ImageDescriptionRequest described(StoredFile file, String alt) {
        return new ImageDescriptionRequest(file.id(), AltState.DESCRIBED, alt, null);
    }

    /** 글을 만들고 본문을 저장한 뒤 글의 본문 열에도 적는다. */
    private long createWithBody(BodyRequest request) {
        long id = articles.create("본문 있는 글");
        articles.with(id, article -> {
            SavedBody saved = bodies.save(WRITER, TestArticles.owner(id), request);
            article.changeBody(saved.html(), saved.sanitizerVersion());
        });
        return id;
    }

    /** 저장 검사를 거치지 않은 저장본(옛 규칙으로 저장된 글)을 그대로 적는다. */
    private long createWithStoredBody(String html) {
        long id = articles.create("옛 본문 글");
        articles.with(id, article -> article.changeBody(html, 1));
        return id;
    }

    private void publish(long id) {
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
    }

    private String renderPublic(long id) {
        return bodies.render(TestArticles.owner(id), articles.get(id)
                .getBody(), Locale.KOREAN)
                .value();
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("저장본은 정화된 HTML이다(프론트의 정화를 믿지 않는다)")
        void save_htmlWithScript_returnsSanitizedHtml() {
            // Given
            long id = articles.create("글");

            // When
            SavedBody saved = bodies.save(WRITER, TestArticles.owner(id),
                    BodyRequest.of("<p onclick=\"x()\" style=\"color:red\">글</p><script>alert(1)</script>"));

            // Then
            assertThat(saved.html()).isEqualTo("<p>글</p>");
        }

        @Test
        @DisplayName("본문의 이미지를 글의 본문 자리에 연결한다")
        void save_bodyImage_isLinkedToOwner() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = articles.create("글");

            // When
            bodies.save(WRITER, TestArticles.owner(id), body(imageTag(file), described(file, "행사장 전경")));

            // Then
            assertThat(files.links(TestArticles.owner(id), StoredFiles.BODY_ROLE)).singleElement()
                    .extracting(link -> link.file()
                            .id(), FileLink::altState, FileLink::altText)
                    .containsExactly(file.id(), AltState.DESCRIBED, "행사장 전경");
        }

        @Test
        @DisplayName("남이 올린 임시 파일의 id를 본문에 적어 붙일 수 없다")
        void save_fileOfAnotherAdmin_isRejected() {
            // Given
            StoredFile file = uploadImage(WRITER_ID + 1);
            long id = articles.create("글");
            BodyRequest request = body(imageTag(file), described(file, "행사장 전경"));

            // When, Then
            assertThatThrownBy(() -> bodies.save(WRITER, TestArticles.owner(id), request))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("설명 상태를 정하지 않은 이미지가 있으면 저장할 수 없다")
        void save_imageWithoutDescription_isRejected() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = articles.create("글");
            BodyRequest request = BodyRequest.of(imageTag(file));

            // When, Then
            assertThatThrownBy(() -> bodies.save(WRITER, TestArticles.owner(id), request))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("파일 이름이나 \"사진\" 같은 말은 대체 텍스트로 받지 않는다")
        void save_genericAlt_isRejected() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = articles.create("글");
            BodyRequest request = body(imageTag(file), described(file, "사진"));

            // When, Then
            assertThatThrownBy(() -> bodies.save(WRITER, TestArticles.owner(id), request))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("대비가 낮은 글자 색이 든 본문은 저장을 거부한다")
        void save_lowContrastColor_isRejected() {
            // Given
            long id = articles.create("글");
            BodyRequest request = BodyRequest.of("<p><span data-kasl-color=\"#ffee00\">노랑</span></p>");

            // When, Then
            assertThatThrownBy(() -> bodies.save(WRITER, TestArticles.owner(id), request))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("옛 규칙의 동영상(제목·소리 선택 없음)이 든 본문은 다시 저장할 때 거부한다")
        void save_legacyVideo_isRejected() {
            // Given
            long id = articles.create("글");
            BodyRequest request = BodyRequest
                    .of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" data-captions=\"false\"></div>");

            // When, Then
            assertThatThrownBy(() -> bodies.save(WRITER, TestArticles.owner(id), request))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("화면 해설 필요 없음을 고른 동영상이 든 본문을 저장하면 누가 골랐는지 감사 로그에 남는다")
        void save_videoDescriptionNotNeeded_isAudited() {
            // Given
            BodyRequest request = BodyRequest.of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" "
                    + "data-title=\"인사말\" data-sound=\"speech\" data-captions=\"true\" "
                    + "data-description=\"none-needed\"></div>");

            // When
            createWithBody(request);

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.VIDEO_DESCRIPTION_NOT_NEEDED, "videos"))
                    .containsExactly("youtube:abc123");
        }

        @Test
        @DisplayName("다른 화면 해설을 고른 동영상은 그 감사 기록을 남기지 않는다")
        void save_otherVideoDescription_isNotAudited() {
            // Given
            BodyRequest request = BodyRequest.of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" "
                    + "data-title=\"인사말\" data-sound=\"speech\" data-captions=\"true\" "
                    + "data-description=\"in-audio\"></div>");

            // When
            createWithBody(request);

            // Then
            assertThat(FileTestSupport.auditCount(FileAuditAction.VIDEO_DESCRIPTION_NOT_NEEDED)).isZero();
        }

        @Test
        @DisplayName("본문에서 뺀 이미지는 연결이 풀리고, 다른 글이 쓰지 않으면 지워진다")
        void save_imageRemovedFromBody_isUnlinkedAndDeleted() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file), described(file, "행사장 전경")));

            // When
            articles.with(id, article -> bodies.save(WRITER, TestArticles.owner(id), BodyRequest.of("<p>글만</p>")));

            // Then
            assertThat(files.find(file.id())).isEmpty();
        }

        @Test
        @DisplayName("이미지 설명을 바꾸면 감사 로그에 남는다")
        void save_changedDescription_isAudited() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file), described(file, "행사장 전경")));

            // When
            articles.with(id, article -> bodies.save(WRITER, TestArticles.owner(id),
                    body(imageTag(file), described(file, "행사장 무대와 객석"))));

            // Then
            assertThat(FileTestSupport.auditCount(FileAuditAction.DESCRIPTION_CHANGE)).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("forEdit 테스트")
    class ForEditTest {

        @Test
        @DisplayName("저장본과 함께 이미지별 설명 목록을 돌려준다")
        void forEdit_bodyWithImage_returnsDescriptions() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file), described(file, "행사장 전경")));

            // When
            BodyView view = bodies.forEdit(TestArticles.owner(id), articles.get(id)
                    .getBody());

            // Then
            assertThat(view.images())
                    .containsExactly(new ImageDescriptionView(file.id(), AltState.DESCRIBED, "행사장 전경", ""));
        }

        @Test
        @DisplayName("설명과 함께 보낸 기준점을 저장해 다시 돌려준다")
        void forEdit_imageSavedWithFocalPoint_returnsFocalPoint() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            ImageDescriptionRequest image = new ImageDescriptionRequest(file.id(), AltState.DESCRIBED, "행사장 전경", null,
                    new ImageDescriptionRequest.FocalPointRequest(new BigDecimal("0.25"), new BigDecimal("0.8")));
            long id = createWithBody(body(imageTag(file), image));

            // When
            BodyView view = bodies.forEdit(TestArticles.owner(id), articles.get(id)
                    .getBody());

            // Then
            assertThat(view.images()).extracting(ImageDescriptionView::focalPoint)
                    .containsExactly(new PublicImage.FocalPoint(0.25, 0.8));
        }

        @Test
        @DisplayName("기준점 없이 다시 저장해도 앞서 정한 기준점은 그대로다")
        void forEdit_savedAgainWithoutFocalPoint_keepsFocalPoint() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            ImageDescriptionRequest image = new ImageDescriptionRequest(file.id(), AltState.DESCRIBED, "행사장 전경", null,
                    new ImageDescriptionRequest.FocalPointRequest(new BigDecimal("0.25"), new BigDecimal("0.8")));
            long id = createWithBody(body(imageTag(file), image));
            articles.with(id, article -> bodies.save(WRITER, TestArticles.owner(id),
                    body(imageTag(file), described(file, "행사장 전경"))));

            // When
            BodyView view = bodies.forEdit(TestArticles.owner(id), articles.get(id)
                    .getBody());

            // Then
            assertThat(view.images()).extracting(ImageDescriptionView::focalPoint)
                    .containsExactly(new PublicImage.FocalPoint(0.25, 0.8));
        }
    }

    @Nested
    @DisplayName("render 테스트")
    class RenderTest {

        @Test
        @DisplayName("공개 글의 이미지는 media 주소, srcset, 가로세로, 대체 텍스트로 채운다")
        void render_publishedImage_hasUrlSrcsetSizeAndAlt() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file), described(file, "행사장 전경")));
            publish(id);

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("src=\"/uploads/", " 480w, ", " 1520w\"",
                    "sizes=\"(min-width: 760px) 760px, 100vw\"",
                    "width=\"1520\" height=\"1013\"", "alt=\"행사장 전경\"");
        }

        @Test
        @DisplayName("출력본에는 파일 id 속성이 남지 않는다")
        void render_publishedImage_dropsFileIdAttribute() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file), described(file, "행사장 전경")));
            publish(id);

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).doesNotContain("data-kasl-file");
        }

        @Test
        @DisplayName("공개가 아닌 글의 이미지는 공개용 출력에 내지 않는다")
        void render_privateImage_isOmittedFromPublicOutput() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body("<p>글</p>" + imageTag(file), described(file, "행사장 전경")));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).isEqualTo("<p>글</p>");
        }

        @Test
        @DisplayName("장식용 이미지는 빈 대체 텍스트로 낸다")
        void render_decorativeImage_hasEmptyAlt() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(
                    body(imageTag(file), new ImageDescriptionRequest(file.id(), AltState.DECORATIVE, null, null)));
            publish(id);

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("alt=\"\"");
        }

        @Test
        @DisplayName("이미지 내용을 옮긴 글은 이미지 아래의 접는 영역으로 낸다")
        void render_imageWithLongDescription_addsDetails() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file),
                    new ImageDescriptionRequest(file.id(), AltState.DESCRIBED, "행사 포스터", "일시: 11월 27일\n장소: 본관")));
            publish(id);

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("<details data-kasl-long-description=\"\"><summary>이미지 내용 글로 보기</summary>"
                    + "<p>일시: 11월 27일</p><p>장소: 본관</p></details>");
        }

        @Test
        @DisplayName("글자 색은 전용 속성에서 style의 변수로 바뀐다")
        void render_coloredText_getsStyleVariable() {
            // Given
            long id = createWithBody(BodyRequest.of("<p><span data-kasl-color=\"#b00020\">강조</span></p>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html)
                    .isEqualTo(
                            "<p><span data-kasl-color=\"#b00020\" style=\"--kasl-text-light:#b00020\">강조</span></p>");
        }

        @Test
        @DisplayName("새 창 링크에는 \"새 창\" 글자를 붙인다")
        void render_newWindowLink_getsNotice() {
            // Given
            long id = createWithBody(BodyRequest.of("<p><a href=\"https://a.example\" target=\"_blank\">자료</a></p>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains(">자료<span data-kasl-new-window=\"\"> (새 창)</span></a>");
        }

        @Test
        @DisplayName("병합한 칸이 있는 표는 제목 칸에 id, 내용 칸에 headers를 넣는다")
        void render_tableWithMergedCells_getsIdsAndHeaders() {
            // Given
            long id = createWithBody(
                    BodyRequest.of("<table><caption><span data-kasl-table-title=\"\">예산</span></caption>"
                            + "<tbody><tr><th rowspan=\"2\"><p>부서</p></th><th colspan=\"2\"><p>상반기</p></th></tr>"
                            + "<tr><th><p>예산</p></th><th><p>집행</p></th></tr>"
                            + "<tr><th><p>총무과</p></th><td><p>12,000</p></td><td><p>11,500</p></td></tr></tbody></table>"));

            // When
            String html = renderPublic(id);

            // Then
            String prefix = "kasl-test-article-" + id + "-t1-h";
            assertThat(html)
                    .contains("<td headers=\"" + prefix + "2 " + prefix + "4 " + prefix + "5\"><p>11,500</p></td>");
        }

        @Test
        @DisplayName("병합이 없는 표는 제목 칸에 scope만 넣는다")
        void render_simpleTable_getsScope() {
            // Given
            long id = createWithBody(
                    BodyRequest.of("<table><caption><span data-kasl-table-title=\"\">요금</span></caption>"
                            + "<tbody><tr><th><p>구분</p></th><th><p>요금</p></th></tr>"
                            + "<tr><th><p>어른</p></th><td><p>4,000원</p></td></tr></tbody></table>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("<th scope=\"col\"><p>구분</p></th>", "<th scope=\"row\"><p>어른</p></th>")
                    .doesNotContain(" id=", " headers=");
        }

        @Test
        @DisplayName("동영상은 허용한 출처의 iframe(제목은 관리자가 입력한 제목)과 그 아래의 대본으로 낸다")
        void render_video_getsIframeAndTranscript() {
            // Given
            long id = createWithBody(BodyRequest.of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" "
                    + "data-title=\"봄 행사 인사말\" data-sound=\"speech\" data-captions=\"true\" "
                    + "data-description=\"in-audio\">대본</div>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains(
                    "<iframe src=\"https://www.youtube-nocookie.com/embed/abc123\" title=\"봄 행사 인사말\"",
                    "</iframe><div data-kasl-transcript=\"\" id=\"kasl-test-article-" + id
                            + "-v1-transcript\"><p><strong>동영상 대본</strong></p><p>대본</p></div></div>")
                    .doesNotContain("aria-describedby");
        }

        @Test
        @DisplayName("제목이 없는 옛 저장본의 동영상은 출처 이름과 순번으로 구별한다")
        void render_legacyVideosWithoutTitle_getNumberedTitles() {
            // Given
            long id = createWithStoredBody(
                    "<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" data-captions=\"false\">대본</div>"
                            + "<div data-kasl-video=\"youtube\" data-video-id=\"def456\" data-captions=\"true\"></div>");

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("title=\"YouTube 동영상 1\"", "title=\"YouTube 동영상 2\"");
        }

        @Test
        @DisplayName("한 사람만 말하는 동영상은 iframe을 대본에 aria-describedby로 잇는다 (WCAG 기법 G203)")
        void render_talkingHead_describesFrameWithTranscript() {
            // Given
            long id = createWithBody(BodyRequest.of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" "
                    + "data-title=\"원장 인사말\" data-sound=\"speech\" data-captions=\"true\" "
                    + "data-description=\"talking-head\">원장이 사무실에서 인사한다.</div>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("aria-describedby=\"kasl-test-article-" + id + "-v1-transcript\"",
                    "id=\"kasl-test-article-" + id + "-v1-transcript\"");
        }

        @Test
        @DisplayName("화면 해설판은 iframe 바로 뒤, 대본 앞에 제목을 담은 링크로 낸다")
        void render_describedVersion_getsLinkBeforeTranscript() {
            // Given
            long id = createWithBody(BodyRequest.of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" "
                    + "data-title=\"봄 행사\" data-sound=\"speech\" data-captions=\"true\" "
                    + "data-description=\"separate\" data-described-video=\"youtube\" "
                    + "data-described-id=\"desc456\" data-described-captions=\"true\">대본</div>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("</iframe><p data-kasl-described-version=\"\">"
                    + "<a href=\"https://www.youtube-nocookie.com/embed/desc456\">'봄 행사' 화면 해설판 보기</a></p>"
                    + "<div data-kasl-transcript=");
        }

        @Test
        @DisplayName("음악·효과음만 있는 동영상은 소리가 배경 음악뿐이라고 글로 알린다")
        void render_musicOnly_getsNote() {
            // Given
            long id = createWithBody(BodyRequest.of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" "
                    + "data-title=\"풍경\" data-sound=\"music\" data-captions=\"false\" "
                    + "data-description=\"in-audio\">바다와 산의 풍경이 이어진다.</div>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html).contains("</iframe><p data-kasl-video-note=\"\">이 영상의 소리는 배경 음악뿐입니다.</p>"
                    + "<div data-kasl-transcript=");
        }

        @Test
        @DisplayName("여러 줄 대본은 빈 줄로 문단을 나누고 줄바꿈은 줄 나눔으로 낸다")
        void render_multiLineTranscript_getsParagraphsAndLineBreaks() {
            // Given
            long id = createWithBody(BodyRequest
                    .of("<div data-kasl-video=\"youtube\" data-video-id=\"abc123\" data-title=\"봄 행사\" "
                            + "data-sound=\"speech\" data-captions=\"true\" data-description=\"in-audio\">"
                            + "첫째 줄\n둘째 줄\n\n넷째 줄</div>"));

            // When
            String html = renderPublic(id);

            // Then
            assertThat(html)
                    .contains("-v1-transcript\"><p><strong>동영상 대본</strong></p><p>첫째 줄<br>둘째 줄</p><p>넷째 줄</p></div>");
        }
    }

    @Nested
    @DisplayName("renderPreview 테스트")
    class RenderPreviewTest {

        @Test
        @DisplayName("미리보기는 비공개 글의 이미지를 서명된 임시 주소로 낸다")
        void renderPreview_privateImage_usesSignedUrl() {
            // Given
            StoredFile file = uploadImage(WRITER_ID);
            long id = createWithBody(body(imageTag(file), described(file, "행사장 전경")));

            // When
            String html = bodies.renderPreview(TestArticles.owner(id), articles.get(id)
                    .getBody(), Locale.KOREAN)
                    .value();

            // Then
            assertThat(html).contains("?exp=", "&amp;sig=");
        }
    }
}
