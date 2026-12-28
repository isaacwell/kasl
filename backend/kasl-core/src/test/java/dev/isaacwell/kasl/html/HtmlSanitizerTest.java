package dev.isaacwell.kasl.html;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import dev.isaacwell.kasl.html.internal.ColorContrast;
import dev.isaacwell.kasl.test.HtmlAllowlist;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 본문 HTML 정화. 결과가 허용 목록을 지키는지는 정화기와 따로 쓴 검사({@link HtmlAllowlist})로 본다.
 */
class HtmlSanitizerTest {

    private static final String FILE_ID = "3f2b8c1e-aaaa-4bbb-8ccc-0123456789ab";

    private static final Pattern EVENT_ATTRIBUTE = Pattern.compile("<[^>]*\\son[a-z]+\\s*=", Pattern.CASE_INSENSITIVE);

    private static HtmlSanitizer createSanitizer() {
        return new HtmlSanitizer(new VideoProviders(List.of(), List.of("https://www.youtube-nocookie.com")),
                ColorContrast.DEFAULT_LIGHT_BACKGROUND);
    }

    /** 말소리·자막·통합 해설·제목을 모두 고른 동영상의 여는 태그. 닫는 태그는 쓰는 쪽이 붙인다. */
    private static final String SPEECH_VIDEO = "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-title=\"봄 행사\" "
            + "data-sound=\"speech\" data-captions=\"true\" data-description=\"in-audio\">";

    /** 제목이 있는 동영상. {@code attributes}는 소리부터의 속성이다(저장본의 순서대로). */
    private static String video(String attributes, String transcript) {
        return "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-title=\"봄 행사\" " + attributes.strip() + ">"
                + transcript + "</div>";
    }

    private static String clean(String html) {
        return createSanitizer().sanitize(html)
                .html();
    }

    static Stream<String> xssVectors() {
        return Stream.of("<script>alert(1)</script><p>글</p>", "<p onclick=\"alert(1)\">글</p>",
                "<img src=x onerror=alert(1)>", "<img src=\"javascript:alert(1)\">",
                "<a href=\"javascript:alert(1)\">글</a>", "<a href=\"JaVaScRiPt:alert(1)\">글</a>",
                "<a href=\"  javascript:alert(1)\">글</a>", "<a href=\"jav&#x09;ascript:alert(1)\">글</a>",
                "<a href=\"java\nscript:alert(1)\">글</a>", "<a href=\"data:text/html,<script>alert(1)</script>\">글</a>",
                "<a href=\"vbscript:msgbox(1)\">글</a>", "<a href=\"//evil.example/x\">글</a>",
                "<a href=\"/\\evil.example\">글</a>", "<a href=\"https://ok.example\" onmouseover=\"alert(1)\">글</a>",
                "<iframe src=\"https://evil.example\"></iframe>",
                "<iframe srcdoc=\"<script>alert(1)</script>\"></iframe>",
                "<svg onload=alert(1)><circle/></svg>", "<svg><script>alert(1)</script></svg>",
                "<math><mtext><table><mglyph><style><!--</style><img title=\"--><img src=1 onerror=alert(1)>\">",
                "<object data=\"https://evil.example/x.swf\"></object>", "<embed src=\"https://evil.example/x\">",
                "<form action=\"https://evil.example\"><input name=q><button>보내기</button></form>",
                "<meta http-equiv=\"refresh\" content=\"0;url=https://evil.example\">",
                "<base href=\"https://evil.example/\">", "<link rel=stylesheet href=\"https://evil.example/x.css\">",
                "<style>p{background:url(https://evil.example/x)}</style><p>글</p>",
                "<p style=\"background:url(javascript:alert(1))\">글</p>",
                "<span style=\"position:fixed;inset:0\" data-kasl-color=\"#b00020\">글</span>",
                "<span data-kasl-color=\"red;background:url(x)\">글</span>",
                "<span data-kasl-color=\"#b00020\" onclick=\"alert(1)\">글</span>",
                "<p id=\"root\" class=\"admin\">글</p>", "<div data-kasl-video=\"youtube\" data-video-id=\"x&quot; "
                        + "onload=&quot;alert(1)\" data-captions=\"true\">대본</div>",
                "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\"><script>alert(1)</script>"
                        + "<img src=x onerror=alert(1)></div>",
                "<img data-kasl-file=\"../../etc/passwd\">",
                "<img data-kasl-file=\"a b\" src=\"https://evil.example/x\">",
                "<table><caption><span data-kasl-table-title=\"\"><script>alert(1)</script>제목</span></caption>"
                        + "<tr><th onclick=\"alert(1)\" colspan=\"2&quot; onmouseover=&quot;alert(1)\">칸</th></tr></table>",
                "<noscript><p title=\"</noscript><img src=x onerror=alert(1)>\"></noscript>",
                "<textarea><script>alert(1)</script></textarea>", "<p>글<!--><img src=x onerror=alert(1)>--></p>",
                "<a href=\"https://ok.example\" target=\"_blank\">새 창</a><a href=\"#x\" target=\"_top\" rel=\"opener\">글</a>",
                "<ol start=\"1&quot; onfocus=&quot;alert(1)\"><li>글</li></ol>",
                "<p lang=\"ko&quot; onfocus=&quot;alert(1)\">글</p>", "<xmp><script>alert(1)</script></xmp>",
                "<details open ontoggle=alert(1)><summary>글</summary></details>",
                "<video src=x onerror=alert(1)></video><audio src=x onerror=alert(1)></audio>",
                "<marquee onstart=alert(1)>글</marquee>",
                "<p>" + "<b>".repeat(500) + "깊은 글" + "</b>".repeat(500) + "</p>");
    }

    static Stream<Arguments> pasteFixtures() {
        return Stream.of(Arguments.of("excel-range.html", List.of("강좌명", "디지털 기초", "47")),
                Arguments.of("excel-cell.html", List.of("화")),
                Arguments.of("gdocs.html", List.of("데모시 도서관 이용 안내", "어린이 책", "14일, 한 번 연장")),
                Arguments.of("hwp-basic.html", List.of("여름 강좌 안내", "스마트폰 사진 정리", "연락처는 꼭 적습니다", "10:00~12:00")),
                Arguments.of("web-page.html", List.of("시립 수영장 다시 엽니다", "4,000원", "031-000-0000")),
                Arguments.of("word-desktop.html", List.of("청년 예술가 지원 사업 공고", "300만 원", "전자우편으로 제출합니다")),
                Arguments.of("word-online.html", List.of("자원봉사자 모집", "어린이석 안내", "첫 활동 전에 교육을 받습니다")),
                Arguments.of("word-online-chrome.html", List.of("자원봉사자 모집", "어린이석 안내", "면담은 30분 안팎입니다")));
    }

    private static Path editorFixtureDirectory() {
        return Path.of(System.getProperty("kasl.editor-fixtures"));
    }

    private static List<String> editorFixtureNames() throws IOException {
        try (Stream<Path> files = Files.list(editorFixtureDirectory())) {
            return files.map(file -> file.getFileName()
                    .toString())
                    .filter(name -> name.endsWith(".html"))
                    .sorted()
                    .toList();
        }
    }

    /** 에디터의 저장본 견본 전부(프론트의 {@code test/fixtures/editor-output}). */
    static Stream<String> editorFixtures() throws IOException {
        return editorFixtureNames().stream();
    }

    private static String readEditorFixture(String name) throws IOException {
        return Files.readString(editorFixtureDirectory().resolve(name), StandardCharsets.UTF_8);
    }

    private static String readFixture(String name) throws IOException {
        Path directory = Path.of(System.getProperty("kasl.paste-fixtures"));
        return Files.readString(directory.resolve(name), StandardCharsets.UTF_8);
    }

    private static String textOf(String html) {
        return Jsoup.parseBodyFragment(html)
                .text()
                .replaceAll("\\s+", "");
    }

    @Nested
    @DisplayName("sanitize 테스트")
    class SanitizeTest {

        @Test
        @DisplayName("결과에 정화 규칙 버전을 싣는다")
        void sanitize_anyHtml_carriesRuleVersion() {
            // Given
            HtmlSanitizer sanitizer = createSanitizer();

            // When
            SanitizedHtml result = sanitizer.sanitize("<p>글</p>");

            // Then
            assertThat(result.version()).isEqualTo(HtmlSanitizer.VERSION);
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#xssVectors")
        @DisplayName("공격 문자열을 넣어도 결과는 허용 목록의 태그와 속성만 갖는다")
        void sanitize_xssVector_keepsOnlyAllowlistedMarkup(String vector) {
            // Given
            HtmlSanitizer sanitizer = createSanitizer();

            // When
            String html = sanitizer.sanitize(vector)
                    .html();

            // Then
            assertThat(HtmlAllowlist.violations(html)).filteredOn(violation -> !violation.startsWith("table without"))
                    .isEmpty();
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#xssVectors")
        @DisplayName("공격 문자열을 넣어도 결과에 스크립트, 이벤트 속성, style, 스크립트 주소가 남지 않는다")
        void sanitize_xssVector_leavesNoExecutableMarkup(String vector) {
            // Given
            HtmlSanitizer sanitizer = createSanitizer();

            // When
            String html = sanitizer.sanitize(vector)
                    .html()
                    .toLowerCase(Locale.ROOT);

            // Then
            assertThat(html).doesNotContain("<script", "<iframe", "<svg", "<style", "<object", "<embed", "<form",
                    "<meta", "<base", "<link", " style=", " id=", " class=", " src=", "href=\"javascript",
                    "href=\"data:", "href=\"vbscript", "href=\"//", "href=\"/\\")
                    .doesNotContainPattern(EVENT_ATTRIBUTE);
        }

        @Test
        @DisplayName("style, id, class 속성은 지우고 글자는 남긴다")
        void sanitize_presentationAttributes_areRemoved() {
            // Given
            String html = "<p style=\"color:red\" id=\"a\" class=\"b\">글</p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>글</p>");
        }

        @Test
        @DisplayName("모르는 태그는 벗기고 안의 글자를 문단으로 남긴다")
        void sanitize_unknownTags_keepText() {
            // Given
            String html = "<section><article><font face=\"x\">가</font><u>나</u></article></section>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>가나</p>");
        }

        @Test
        @DisplayName("숨긴 요소와 워드의 지운 글자는 버린다")
        void sanitize_hiddenAndDeletedText_isDropped() {
            // Given
            String html = "<p>보임<span style=\"display:none\">숨김</span><del>지움</del><span hidden>감춤</span></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>보임</p>");
        }

        @Test
        @DisplayName("h1은 h2로, h5·h6은 h4로 맞춘다")
        void sanitize_headingsOutOfRange_areClamped() {
            // Given
            String html = "<h1>가</h1><h5>나</h5><h6>다</h6>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<h2>가</h2><h4>나</h4><h4>다</h4>");
        }

        @Test
        @DisplayName("b와 i는 strong과 em으로 바꾼다")
        void sanitize_boldAndItalic_becomeStrongAndEm() {
            // Given
            String html = "<p><b>굵게</b><i>기울임</i></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p><strong>굵게</strong><em>기울임</em></p>");
        }

        @Test
        @DisplayName("끝의 빈 문단은 뗀다")
        void sanitize_trailingEmptyParagraphs_areTrimmed() {
            // Given
            String html = "<p>글</p><p></p><p></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>글</p>");
        }

        @Test
        @DisplayName("빈 본문과 null은 빈 글이다")
        void sanitize_blankOrNull_isEmpty() {
            // Given
            HtmlSanitizer sanitizer = createSanitizer();

            // When
            List<String> results = List.of(sanitizer.sanitize(null)
                    .html(),
                    sanitizer.sanitize("  \n ")
                            .html());

            // Then
            assertThat(results).containsExactly("", "");
        }

        @Test
        @DisplayName("너무 긴 본문은 정화하지 않고 거부한다")
        void sanitize_tooLong_isRejected() {
            // Given
            HtmlSanitizer sanitizer = createSanitizer();
            String html = "가".repeat(HtmlSanitizer.MAX_LENGTH + 1);

            // When, Then
            assertThatThrownBy(() -> sanitizer.sanitize(html)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("sanitize 테스트: 에디터 저장본 견본")
    class SanitizeEditorFixtureTest {

        @Test
        @DisplayName("견본 폴더에는 정화하면 달라지는 저장본('differs-')이 없다: 에디터는 서버가 그대로 받는 것만 낸다")
        void sanitize_editorFixtures_haveNoDifferingOnes() throws IOException {
            // Given
            List<String> names = editorFixtureNames();

            // When
            List<String> differs = names.stream()
                    .filter(name -> name.startsWith("differs-"))
                    .toList();

            // Then
            assertThat(names).isNotEmpty();
            assertThat(differs).isEmpty();
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#editorFixtures")
        @DisplayName("에디터가 낸 저장본은 정화해도 글자 하나 달라지지 않는다")
        void sanitize_editorFixture_isUnchanged(String name) throws IOException {
            // Given
            String saved = readEditorFixture(name);

            // When
            String result = clean(saved);

            // Then
            assertThat(result).isEqualTo(saved);
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#editorFixtures")
        @DisplayName("에디터가 낸 저장본에는 저장을 막을 문제가 없다")
        void sanitize_editorFixture_hasNoIssues(String name) throws IOException {
            // Given
            String saved = readEditorFixture(name);

            // When
            SanitizedHtml result = createSanitizer().sanitize(saved);

            // Then
            assertThat(result.issues()).isEmpty();
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#editorFixtures")
        @DisplayName("정화한 결과를 다시 정화해도 달라지지 않는다")
        void sanitize_sanitizedEditorFixture_isStable(String name) throws IOException {
            // Given
            String once = clean(readEditorFixture(name));

            // When
            String twice = clean(once);

            // Then
            assertThat(twice).isEqualTo(once);
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#editorFixtures")
        @DisplayName("견본을 정화한 결과는 허용 목록을 지킨다")
        void sanitize_editorFixture_satisfiesAllowlist(String name) throws IOException {
            // Given
            String saved = readEditorFixture(name);

            // When
            String result = clean(saved);

            // Then
            assertThat(HtmlAllowlist.violations(result)).isEmpty();
        }
    }

    @Nested
    @DisplayName("sanitize 테스트: 링크")
    class SanitizeLinkTest {

        @Test
        @DisplayName("허용하지 않는 주소의 링크는 글자만 남긴다")
        void sanitize_forbiddenHref_keepsOnlyText() {
            // Given
            String html = "<p><a href=\"javascript:alert(1)\">여기</a></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>여기</p>");
        }

        @Test
        @DisplayName("http, mailto, tel, 사이트 안 경로, 같은 쪽의 자리는 남긴다")
        void sanitize_allowedHrefs_areKept() {
            // Given
            String html = "<p><a href=\"http://a.example\">1</a><a href=\"mailto:a@b.example\">2</a>"
                    + "<a href=\"tel:02-000-0000\">3</a><a href=\"/notices/1\">4</a><a href=\"#top\">5</a></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo(html);
        }

        @Test
        @DisplayName("새 창 링크에 rel이 없으면 붙인다")
        void sanitize_blankTargetWithoutRel_getsRel() {
            // Given
            String html = "<p><a href=\"https://a.example\" target=\"_blank\">글</a></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result)
                    .isEqualTo(
                            "<p><a href=\"https://a.example\" target=\"_blank\" rel=\"noopener noreferrer\">글</a></p>");
        }

        @Test
        @DisplayName("새 창이 아닌 링크의 target과 rel은 지운다")
        void sanitize_otherTargetAndRel_areRemoved() {
            // Given
            String html = "<p><a href=\"https://a.example\" target=\"_top\" rel=\"opener\">글</a></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p><a href=\"https://a.example\">글</a></p>");
        }
    }

    @Nested
    @DisplayName("sanitize 테스트: 글자 색")
    class SanitizeColorTest {

        @Test
        @DisplayName("색상 값이 아닌 문자열은 지우고 글자는 남긴다")
        void sanitize_nonHexColor_isRemoved() {
            // Given
            String html = "<p><span data-kasl-color=\"red\">글</span></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>글</p>");
        }

        @Test
        @DisplayName("본문 배경과의 대비가 4.5:1에 못 미치는 색은 빼고 문제로 알린다")
        void sanitize_lowContrastColor_isRemovedAndReported() {
            // Given
            String html = "<p><span data-kasl-color=\"#ffee00\">노랑</span></p>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result).extracting(SanitizedHtml::html, value -> value.issues()
                    .get(HtmlIssue.LOW_CONTRAST_COLOR))
                    .containsExactly("<p>노랑</p>", 1);
        }

        @Test
        @DisplayName("제목 2와 3 안에서는 3:1만 넘으면 받는다")
        void sanitize_colorInLargeHeading_usesLargeTextThreshold() {
            // Given: #8a8a8a는 흰 배경에서 약 3.5:1이다
            String html = "<h2><span data-kasl-color=\"#8a8a8a\">제목</span></h2>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.html()).isEqualTo(html);
        }

        @Test
        @DisplayName("같은 색도 문단에서는 4.5:1에 못 미치면 받지 않는다")
        void sanitize_sameColorInParagraph_isRejected() {
            // Given
            String html = "<p><span data-kasl-color=\"#8a8a8a\">글</span></p>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsKey(HtmlIssue.LOW_CONTRAST_COLOR);
        }

        @Test
        @DisplayName("대문자 색상 값은 저장 형식이 아니므로 지운다")
        void sanitize_upperCaseHex_isRemoved() {
            // Given
            String html = "<p><span data-kasl-color=\"#B00020\">글</span></p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>글</p>");
        }
    }

    @Nested
    @DisplayName("sanitize 테스트: 이미지와 동영상")
    class SanitizeMediaTest {

        @Test
        @DisplayName("이미지는 파일 id만 남긴다")
        void sanitize_imageWithExtraAttributes_keepsOnlyFileId() {
            // Given
            String html = "<img data-kasl-file=\"" + FILE_ID
                    + "\" src=\"https://evil.example/x.png\" alt=\"설명\" width=\"10\">";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<img data-kasl-file=\"" + FILE_ID + "\">");
        }

        @Test
        @DisplayName("주소만 있는 이미지는 빼고 수를 센다")
        void sanitize_imageWithoutFileId_isDroppedAndCounted() {
            // Given
            String html = "<p>글</p><img src=\"https://other.example/a.png\">";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result).extracting(SanitizedHtml::html, SanitizedHtml::droppedImages)
                    .containsExactly("<p>글</p>", 1);
        }

        @Test
        @DisplayName("문단 안의 이미지는 문단 뒤로 뺀다(이미지는 블록이다)")
        void sanitize_imageInsideParagraph_isHoisted() {
            // Given
            String html = "<p>앞<img data-kasl-file=\"" + FILE_ID + "\">뒤</p>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<p>앞뒤</p><img data-kasl-file=\"" + FILE_ID + "\">");
        }

        @Test
        @DisplayName("본문에 쓰인 파일 id를 나온 순서대로, 겹치지 않게 알린다")
        void sanitize_images_reportFileIdsInOrder() {
            // Given
            String html = "<img data-kasl-file=\"b\"><img data-kasl-file=\"a\"><img data-kasl-file=\"b\">";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.fileIds()).containsExactly("b", "a");
        }

        @Test
        @DisplayName("허용하지 않는 출처의 동영상은 빼고 대본을 문단으로 남기며 문제로 알린다")
        void sanitize_videoFromUnknownProvider_isReplacedByTranscript() {
            // Given
            String html = "<div data-kasl-video=\"evil\" data-video-id=\"abc\" data-captions=\"false\">대본</div>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result).extracting(SanitizedHtml::html, value -> value.issues()
                    .get(HtmlIssue.VIDEO_NOT_ALLOWED))
                    .containsExactly("<p>대본</p>", 1);
        }

        @Test
        @DisplayName("말소리·자막·화면 해설·제목을 모두 고른 동영상은 문제가 없고 저장본이 그대로다")
        void sanitize_completeVideo_isKeptAsIs() {
            // Given
            String html = SPEECH_VIDEO + "</div>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).isEmpty();
            assertThat(result.html()).isEqualTo(html);
        }

        @Test
        @DisplayName("제목·소리·화면 해설이 없는 동영상은 결과에 그대로 남기고, 제목과 소리가 없는 것을 문제로 알린다")
        void sanitize_legacyVideo_reportsTitleAndSound() {
            // Given
            String html = "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"false\">대본</div>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.html()).isEqualTo(html);
            assertThat(result.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_TITLE, 1),
                    Map.entry(HtmlIssue.VIDEO_WITHOUT_SOUND_CHOICE, 1));
        }

        @Test
        @DisplayName("말소리가 있으면 대본이 있어도 자막 확인이 없으면 문제다 (WCAG 1.2.2)")
        void sanitize_speechWithoutCaptions_reportsIssue() {
            // Given
            String html = video("data-sound=\"speech\" data-captions=\"false\" data-description=\"in-audio\"", "대본");

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_CAPTIONS, 1));
        }

        @Test
        @DisplayName("음악·효과음만 있으면 자막 확인은 받지 않고 대본을 받으며, 화면 해설은 소리에 들어 있음과 별도의 해설판만 고를 수 있다")
        void sanitize_musicOnly_needsTranscriptAndLimitsDescription() {
            // Given
            String ok = video("data-sound=\"music\" data-captions=\"false\" data-description=\"in-audio\"", "화면 설명");
            String noTranscript = video("data-sound=\"music\" data-captions=\"false\" data-description=\"in-audio\"",
                    "");
            String wrongChoice = video(
                    "data-sound=\"music\" data-captions=\"false\" data-description=\"none-needed\"", "화면 설명");

            // When
            SanitizedHtml okResult = createSanitizer().sanitize(ok);
            SanitizedHtml noTranscriptResult = createSanitizer().sanitize(noTranscript);
            SanitizedHtml wrongResult = createSanitizer().sanitize(wrongChoice);

            // Then
            assertThat(okResult.issues()).isEmpty();
            assertThat(noTranscriptResult.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_TRANSCRIPT, 1));
            assertThat(wrongResult.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_DESCRIPTION_CHOICE, 1));
            assertThat(wrongResult.html()).doesNotContain("data-description");
        }

        @Test
        @DisplayName("소리 없는 동영상은 대본(화면 설명)을 받고 화면 해설 값은 쓰지 않는다 (WCAG 1.2.1, KWCAG 5.2.1)")
        void sanitize_silentVideo_needsTranscriptOnly() {
            // Given
            String withChoice = video("data-sound=\"none\" data-captions=\"false\" data-description=\"in-audio\"",
                    "화면 설명");
            String noTranscript = video("data-sound=\"none\" data-captions=\"false\"", "");

            // When
            SanitizedHtml withChoiceResult = createSanitizer().sanitize(withChoice);
            SanitizedHtml noTranscriptResult = createSanitizer().sanitize(noTranscript);

            // Then
            assertThat(withChoiceResult.issues()).isEmpty();
            assertThat(withChoiceResult.html()).doesNotContain("data-description");
            assertThat(noTranscriptResult.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_TRANSCRIPT, 1));
        }

        @Test
        @DisplayName("말소리가 있는 동영상은 화면 해설을 골라야 하고, 한 사람만 말하는 동영상이면 대본을 받는다 (WCAG 1.2.5, G203)")
        void sanitize_speech_needsDescriptionChoice() {
            // Given
            String noChoice = video("data-sound=\"speech\" data-captions=\"true\"", "");
            String talkingHead = video(
                    "data-sound=\"speech\" data-captions=\"true\" data-description=\"talking-head\"", "");
            String notNeeded = video(
                    "data-sound=\"speech\" data-captions=\"true\" data-description=\"none-needed\"", "");

            // When
            SanitizedHtml noChoiceResult = createSanitizer().sanitize(noChoice);
            SanitizedHtml talkingHeadResult = createSanitizer().sanitize(talkingHead);
            SanitizedHtml notNeededResult = createSanitizer().sanitize(notNeeded);

            // Then
            assertThat(noChoiceResult.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_DESCRIPTION_CHOICE, 1));
            assertThat(talkingHeadResult.issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_TRANSCRIPT, 1));
            assertThat(notNeededResult.issues()).isEmpty();
        }

        @Test
        @DisplayName("화면 해설판은 허용한 출처 + id로 받고, 본 동영상과 같거나 자막 확인이 없으면 문제다 (WCAG 기법 G173)")
        void sanitize_describedVersion_isValidated() {
            // Given
            String base = "data-sound=\"speech\" data-captions=\"true\" data-description=\"separate\" ";
            String ok = video(base + "data-described-video=\"youtube\" data-described-id=\"desc01\" "
                    + "data-described-captions=\"true\"", "");
            String missing = video(base, "");
            String unknown = video(base + "data-described-video=\"evil\" data-described-id=\"desc01\" "
                    + "data-described-captions=\"true\"", "");
            String same = video(base + "data-described-video=\"youtube\" data-described-id=\"abc\" "
                    + "data-described-captions=\"true\"", "");
            String noCaptions = video(base + "data-described-video=\"youtube\" data-described-id=\"desc01\" "
                    + "data-described-captions=\"false\"", "");

            // When, Then
            SanitizedHtml okResult = createSanitizer().sanitize(ok);
            assertThat(okResult.issues()).isEmpty();
            assertThat(okResult.html()).isEqualTo(ok);
            assertThat(createSanitizer().sanitize(missing)
                    .issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_DESCRIBED_VERSION_INVALID, 1));
            assertThat(createSanitizer().sanitize(unknown)
                    .issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_DESCRIBED_VERSION_INVALID, 1));
            assertThat(createSanitizer().sanitize(same)
                    .issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_DESCRIBED_VERSION_SAME, 1));
            assertThat(createSanitizer().sanitize(noCaptions)
                    .issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_DESCRIBED_WITHOUT_CAPTIONS, 1));
        }

        @Test
        @DisplayName("화면 해설판이 아닌 선택이면 해설판 값은 쓰지 않는다")
        void sanitize_describedValuesWithoutSeparate_areDropped() {
            // Given
            String html = video("data-sound=\"speech\" data-captions=\"true\" data-description=\"in-audio\" "
                    + "data-described-video=\"youtube\" data-described-id=\"desc01\"", "");

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).isEmpty();
            assertThat(result.html()).doesNotContain("data-described");
        }

        @Test
        @DisplayName("동영상 제목은 한 줄로 맞추고, 비었거나 200자를 넘으면 문제다")
        void sanitize_videoTitle_isCleanedAndRequired() {
            // Given
            String spaced = "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-title=\"  봄 \n 행사  \" "
                    + "data-sound=\"speech\" data-captions=\"true\" data-description=\"in-audio\"></div>";
            String blank = spaced.replace("  봄 \n 행사  ", "   ");
            String tooLong = spaced.replace("  봄 \n 행사  ", "가".repeat(201));

            // When
            SanitizedHtml spacedResult = createSanitizer().sanitize(spaced);

            // Then
            assertThat(spacedResult.issues()).isEmpty();
            assertThat(spacedResult.html()).contains("data-title=\"봄 행사\"");
            assertThat(createSanitizer().sanitize(blank)
                    .issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_WITHOUT_TITLE, 1));
            assertThat(createSanitizer().sanitize(tooLong)
                    .issues()).containsOnly(Map.entry(HtmlIssue.VIDEO_TITLE_TOO_LONG, 1));
        }

        @Test
        @DisplayName("표 칸 안의 동영상은 출처가 허용돼도 문제로 알리고 대본만 남긴다")
        void sanitize_videoInTableCell_reportsIssue() {
            // Given
            String html = "<table><caption>일정</caption><tbody><tr><th>영상</th><td>"
                    + "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\">대본</div>"
                    + "</td></tr></tbody></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsExactly(Map.entry(HtmlIssue.VIDEO_IN_TABLE_CELL, 1));
            assertThat(result.html()).doesNotContain("data-kasl-video")
                    .contains("<td><p>대본</p></td>");
        }

        @Test
        @DisplayName("칸 안의 목록 속 동영상과 허용하지 않는 출처의 동영상도 칸 안이면 같은 문제 하나로 센다")
        void sanitize_videosNestedInTableCell_areCountedAsInCell() {
            // Given
            String html = "<table><caption>일정</caption><tbody><tr><th>영상</th><td><ul><li>"
                    + "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\"></div>"
                    + "</li></ul></td><td>"
                    + "<div data-kasl-video=\"evil\" data-video-id=\"abc\" data-captions=\"true\"></div>"
                    + "</td></tr></tbody></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsExactly(Map.entry(HtmlIssue.VIDEO_IN_TABLE_CELL, 2));
        }

        @Test
        @DisplayName("표 밖의 동영상은 칸 안의 동영상 문제가 아니다")
        void sanitize_videoAfterTable_hasNoIssue() {
            // Given
            String html = "<table><caption>일정</caption><tbody><tr><th>영상</th><td>아래 참고</td></tr></tbody></table>"
                    + SPEECH_VIDEO + "</div>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).isEmpty();
        }

        @Test
        @DisplayName("대본의 줄바꿈은 그대로 두고 줄 끝 글자만 맞추며 앞뒤의 빈 줄은 뗀다")
        void sanitize_multiLineTranscript_keepsLineBreaks() {
            // Given
            String html = "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\">\n첫째 줄\r\n둘째 줄\n\n넷째 줄\n </div>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo(
                    "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\">첫째 줄\n둘째 줄\n\n넷째 줄</div>");
        }

        @Test
        @DisplayName("동영상 안의 태그는 버리고 대본 글자만 남긴다")
        void sanitize_videoWithMarkup_keepsPlainTranscript() {
            // Given
            String html = "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\"><p>대본 <b>굵게</b></p></div>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo(
                    "<div data-kasl-video=\"youtube\" data-video-id=\"abc\" data-captions=\"true\">대본 굵게</div>");
        }
    }

    @Nested
    @DisplayName("sanitize 테스트: 표")
    class SanitizeTableTest {

        @Test
        @DisplayName("thead·tfoot의 행을 tbody 하나로 모으고 표 제목을 전용 span에 담는다")
        void sanitize_tableWithSections_isNormalized() {
            // Given
            String html = "<table><caption>요금</caption><thead><tr><th>구분</th></tr></thead>"
                    + "<tbody><tr><td>어른</td></tr></tbody><tfoot><tr><td>합계</td></tr></tfoot></table>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<table><caption><span data-kasl-table-title=\"\">요금</span></caption><tbody>"
                    + "<tr><th><p>구분</p></th></tr><tr><td><p>어른</p></td></tr><tr><td><p>합계</p></td></tr>"
                    + "</tbody></table>");
        }

        @Test
        @DisplayName("제목이 없는 표는 문제로 알린다")
        void sanitize_tableWithoutTitle_isReported() {
            // Given
            String html = "<table><tr><th>구분</th></tr><tr><td>어른</td></tr></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsOnlyKeys(HtmlIssue.TABLE_WITHOUT_TITLE);
        }

        @Test
        @DisplayName("제목 칸이 없는 표는 문제로 알린다")
        void sanitize_tableWithoutHeaderCell_isReported() {
            // Given
            String html = "<table><caption>요금</caption><tr><td>어른</td></tr></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsOnlyKeys(HtmlIssue.TABLE_WITHOUT_HEADER);
        }

        @Test
        @DisplayName("행 병합 값은 남은 행 수까지로 자른다")
        void sanitize_rowSpanBeyondTable_isCutToRemainingRows() {
            // Given
            String html = "<table><caption>요금</caption><tr><th rowspan=\"999\">구분</th><td>어른</td></tr>"
                    + "<tr><td>어린이</td></tr></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).isEmpty();
            assertThat(result.html()).contains("<th rowspan=\"2\">")
                    .doesNotContain("999");
        }

        @Test
        @DisplayName("칸 없는 행을 버리면 그 행에 걸친 위 칸의 행 병합을 줄여 다음 행이 밀리지 않는다")
        void sanitize_emptyRowUnderRowSpan_reducesRowSpan() {
            // Given: 워드·한글의 표. 둘째 행은 위의 두 칸이 모두 걸쳐 있어 칸이 없다
            String html = "<table><caption>요금</caption><tr><th rowspan=\"2\">구분</th><th rowspan=\"2\">요금</th></tr>"
                    + "<tr></tr><tr><td>어른</td><td>1,000원</td></tr></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.html()).contains("<tr><th><p>구분</p></th><th><p>요금</p></th></tr>")
                    .doesNotContain("rowspan");
        }

        @Test
        @DisplayName("칸 없는 행에 걸치지 않은 칸과, 그 행 뒤까지 걸친 칸의 행 병합은 한 행만큼만 준다")
        void sanitize_emptyRowInsideLongerRowSpan_reducesByOne() {
            // Given
            String html = "<table><caption>요금</caption><tr><th rowspan=\"3\">구분</th><th rowspan=\"2\">요금</th></tr>"
                    + "<tr></tr><tr><td rowspan=\"2\">어른</td></tr><tr><td>끝</td><td>값</td></tr></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.html()).contains("<th rowspan=\"2\"><p>구분</p></th><th><p>요금</p></th>")
                    .contains("<td rowspan=\"2\"><p>어른</p></td>");
        }

        @Test
        @DisplayName("열 상한을 넘는 열 병합은 상한까지로 자르고 너무 큰 표로 알린다")
        void sanitize_columnSpanBeyondLimit_isCutAndReported() {
            // Given
            String html = "<table><caption>요금</caption><tr><th colspan=\"999\">구분</th></tr>"
                    + "<tr><td>어른</td></tr></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).containsOnlyKeys(HtmlIssue.TABLE_TOO_LARGE);
            assertThat(result.html()).contains("<th colspan=\"50\">")
                    .doesNotContain("999");
        }

        @Test
        @DisplayName("상한 안의 병합한 표는 그대로다")
        void sanitize_mergedTableWithinLimits_isUnchanged() {
            // Given
            String html = "<table><caption><span data-kasl-table-title=\"\">요금</span></caption><tbody>"
                    + "<tr><th colspan=\"2\"><p>구분</p></th><th><p>요금</p></th></tr>"
                    + "<tr><th rowspan=\"2\"><p>평일</p></th><td><p>어른</p></td><td><p>1,000원</p></td></tr>"
                    + "<tr><td><p>어린이</p></td><td><p>500원</p></td></tr></tbody></table>";

            // When
            SanitizedHtml result = createSanitizer().sanitize(html);

            // Then
            assertThat(result.issues()).isEmpty();
            assertThat(result.html()).isEqualTo(html);
        }

        @Test
        @DisplayName("행이 200개를 넘는 표와 칸이 2,000개를 넘는 표는 너무 큰 표로 알린다")
        void sanitize_tableOverRowOrCellLimit_isReported() {
            // Given
            String tooManyRows = "<table><caption>긴 표</caption><tr><th>제목</th></tr>" + "<tr><td>칸</td></tr>".repeat(200)
                    + "</table>";
            String tooManyCells = "<table><caption>넓은 표</caption><tr>" + "<th>제목</th>".repeat(50) + "</tr>"
                    + ("<tr>" + "<td>칸</td>".repeat(50) + "</tr>").repeat(40) + "</table>";
            String atLimit = "<table><caption>꽉 찬 표</caption><tr>" + "<th>제목</th>".repeat(50) + "</tr>"
                    + ("<tr>" + "<td>칸</td>".repeat(50) + "</tr>").repeat(39) + "</table>";

            // When
            SanitizedHtml rows = createSanitizer().sanitize(tooManyRows);
            SanitizedHtml cells = createSanitizer().sanitize(tooManyCells);
            SanitizedHtml limit = createSanitizer().sanitize(atLimit);

            // Then
            assertThat(rows.issues()).containsOnlyKeys(HtmlIssue.TABLE_TOO_LARGE);
            assertThat(cells.issues()).containsOnlyKeys(HtmlIssue.TABLE_TOO_LARGE);
            assertThat(limit.issues()).isEmpty();
        }

        @Test
        @DisplayName("칸마다 큰 병합 값을 넣은 본문도 시간 안에 처리하고, 남은 병합 값은 표의 크기 안이다")
        void sanitize_manyCellsWithHugeSpans_finishesInTime() {
            // Given
            String html = "<table><caption>큰 병합</caption><tr><th>제목</th></tr>"
                    + ("<tr>" + "<td rowspan=\"999\" colspan=\"999\">칸</td>".repeat(20) + "</tr>").repeat(150)
                    + "</table>";

            // When
            SanitizedHtml result = assertTimeoutPreemptively(Duration.ofSeconds(10),
                    () -> createSanitizer().sanitize(html));

            // Then
            assertThat(result.issues()).containsOnlyKeys(HtmlIssue.TABLE_TOO_LARGE);
            assertThat(Pattern.compile("(?:row|col)span=\"(\\d+)\"")
                    .matcher(result.html())
                    .results()
                    .mapToInt(match -> Integer.parseInt(match.group(1)))
                    .max()
                    .orElse(1)).isLessThanOrEqualTo(200);
        }

        @Test
        @DisplayName("표 안의 표는 풀어서 바깥 칸의 문단으로 넣는다")
        void sanitize_nestedTable_isFlattened() {
            // Given
            String html = "<table><caption>바깥</caption><tr><th>제목</th></tr>"
                    + "<tr><td><table><tr><td>안쪽 글</td></tr></table></td></tr></table>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<table><caption><span data-kasl-table-title=\"\">바깥</span></caption><tbody>"
                    + "<tr><th><p>제목</p></th></tr><tr><td><p>안쪽 글</p></td></tr></tbody></table>");
        }

        @Test
        @DisplayName("칸 안의 제목과 인용은 문단으로 바꾼다")
        void sanitize_blocksInsideCell_becomeParagraphs() {
            // Given
            String html = "<table><caption>표</caption><tr><th><h2>제목</h2></th><td><blockquote>인용</blockquote><hr></td></tr></table>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).isEqualTo("<table><caption><span data-kasl-table-title=\"\">표</span></caption><tbody>"
                    + "<tr><th><p>제목</p></th><td><p>인용</p></td></tr></tbody></table>");
        }

        @Test
        @DisplayName("병합 값이 1~999가 아니면 그 속성만 지운다")
        void sanitize_invalidSpan_isRemoved() {
            // Given
            String html = "<table><caption>표</caption><tr><th colspan=\"0\" rowspan=\"2\">칸</th><td>값</td></tr>"
                    + "<tr><td>값</td></tr></table>";

            // When
            String result = clean(html);

            // Then
            assertThat(result).contains("<th rowspan=\"2\"><p>칸</p></th>");
        }
    }

    @Nested
    @DisplayName("sanitize 테스트: 붙여넣기 견본")
    class SanitizePasteFixtureTest {

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#pasteFixtures")
        @DisplayName("한글·워드·엑셀·구글 문서·웹 페이지의 클립보드 HTML을 그대로 넣어도 결과는 허용 목록을 지킨다")
        void sanitize_rawClipboardHtml_obeysAllowlist(String fixture, List<String> phrases) throws IOException {
            // Given
            String raw = readFixture(fixture);

            // When
            String html = clean(raw);

            // Then: 표 제목은 정화기가 채울 수 없어 문제로 알리는 항목이다
            assertThat(HtmlAllowlist.violations(html)).filteredOn(violation -> !violation.startsWith("table without"))
                    .isEmpty();
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.html.HtmlSanitizerTest#pasteFixtures")
        @DisplayName("클립보드 HTML의 본문 글자는 정화한 뒤에도 남아 있다")
        void sanitize_rawClipboardHtml_keepsBodyText(String fixture, List<String> phrases) throws IOException {
            // Given
            String raw = readFixture(fixture);

            // When
            String text = textOf(clean(raw));

            // Then
            assertThat(text).contains(phrases.stream()
                    .map(phrase -> phrase.replaceAll("\\s+", ""))
                    .toList());
        }

        @Test
        @DisplayName("웹 페이지에서 숨겨 둔 글자는 가져오지 않는다")
        void sanitize_webPageHiddenText_isDropped() throws IOException {
            // Given
            String raw = readFixture("web-page.html");

            // When
            String text = textOf(clean(raw));

            // Then
            assertThat(text).doesNotContain("숨긴추적글자");
        }
    }

    @Nested
    @DisplayName("fileIds 테스트")
    class FileIdsTest {

        @Test
        @DisplayName("저장본에서 이미지의 파일 id를 나온 순서대로 찾는다")
        void fileIds_sanitizedHtml_returnsIdsInOrder() {
            // Given
            String html = "<p>글</p><img data-kasl-file=\"b\"><ul><li><img data-kasl-file=\"a\"></li></ul>";

            // When
            List<String> ids = HtmlSanitizer.fileIds(html);

            // Then
            assertThat(ids).containsExactly("b", "a");
        }

        @Test
        @DisplayName("글자로 적힌 태그 모양은 이미지로 보지 않는다")
        void fileIds_escapedMarkupInText_isIgnored() {
            // Given
            String html = clean("<p>&lt;img data-kasl-file=\"x\"&gt;</p>");

            // When
            List<String> ids = HtmlSanitizer.fileIds(html);

            // Then
            assertThat(ids).isEmpty();
        }
    }
}
