package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/**
 * 이미지의 관리자 API: 이미지 올리기, 이미지 슬롯 정의, 이미지의 미리보기 주소.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminImageApiTest {

    private static final String IMAGES = "/api/admin/files/images";

    private static final String SLOTS = "/api/admin/image-slots";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StoredFiles files;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        scanner.reset();
        imaging.reset();
    }

    private MockHttpServletResponse upload(AdminBrowser browser, byte[] content, String slot) {
        return browser.perform(multipart(IMAGES).file(new MockMultipartFile("file", "행사 사진.jpg", "image/jpeg", content))
                .param("slot", slot));
    }

    private String uploadedId(AdminBrowser browser) {
        return browser.json(upload(browser, TestImages.jpeg(3000, 2000), "content"))
                .get("fileId")
                .asString();
    }

    private static List<String> names(JsonNode array, String field) {
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            values.add(item.get(field)
                    .asString());
        }
        return values;
    }

    private static JsonNode slot(JsonNode body, String name) {
        for (JsonNode item : body.get("slots")) {
            if (item.get("name")
                    .asString()
                    .equals(name)) {
                return item;
            }
        }
        throw new AssertionError("슬롯이 없습니다: " + name);
    }

    @Nested
    @DisplayName("POST /api/admin/files/images 테스트")
    class UploadImageTest {

        @Test
        @DisplayName("메뉴 권한이 없는 관리자도 로그인만 했으면 이미지를 올릴 수 있다")
        void upload_jpeg_returnsCreated() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, TestImages.jpeg(3000, 2000), "content");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("응답은 프론트 올리기 부품의 모양이다: 파일 id, 이름, 보관본의 가로·세로와 크기")
        void upload_jpeg_returnsUploadedImageShape() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode body = browser.json(upload(browser, TestImages.jpeg(3000, 2000), "content"));

            // Then
            StoredFile stored = files.find(body.get("fileId")
                    .asString())
                    .orElseThrow();
            assertThat(List.of(body.get("name")
                    .asString(),
                    body.get("width")
                            .asInt() + "x"
                            + body.get("height")
                                    .asInt(),
                    String.valueOf(body.get("sizeBytes")
                            .asLong())))
                    .containsExactly("행사 사진.jpg", "1520x1013", String.valueOf(stored.sizeBytes()));
        }

        @Test
        @DisplayName("응답의 미리보기 주소로 방금 올린 비공개 이미지의 작은 사본을 받을 수 있다")
        void upload_jpeg_returnsWorkingPreviewUrl() throws Exception {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            String url = browser.json(upload(browser, TestImages.jpeg(3000, 2000), "content"))
                    .get("previewUrl")
                    .asString();

            // Then
            MockHttpServletResponse media = mockMvc.perform(get(URI.create(url)))
                    .andReturn()
                    .getResponse();
            assertThat(List.of(String.valueOf(media.getStatus()), URI.create(url)
                    .getPath()
                    .endsWith("/480.jpg"))).containsExactly("200", true);
        }

        @Test
        @DisplayName("안내하는 권장 폭보다 좁은 이미지는 최대 표시 폭보다 넓어도 받되 작다고 알린다")
        void upload_smallerThanRecommendedWidth_marksSmall() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode body = browser.json(upload(browser, TestImages.jpeg(1519, 400), "content"));

            // Then
            assertThat(body.get("small")
                    .asBoolean()).isTrue();
        }

        @Test
        @DisplayName("권장 폭 이상인 이미지는 작다고 알리지 않는다")
        void upload_recommendedWidth_isNotSmall() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode body = browser.json(upload(browser, TestImages.jpeg(1520, 400), "content"));

            // Then
            assertThat(body.get("small")
                    .asBoolean()).isFalse();
        }

        @Test
        @DisplayName("올릴 때 적은 기본 설명을 파일에 적는다")
        void upload_withDefaultAlt_storesDefaultAlt() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = browser.perform(multipart(IMAGES)
                    .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", TestImages.jpeg(600, 400)))
                    .param("slot", "content")
                    .param("defaultAlt", "행사장 전경"));

            // Then
            assertThat(files.find(browser.json(response)
                    .get("fileId")
                    .asString())).get()
                    .extracting(StoredFile::defaultAlt)
                    .isEqualTo("행사장 전경");
        }

        @Test
        @DisplayName("없는 슬롯으로 올리면 400 입력 오류다")
        void upload_unknownSlot_returnsValidationError() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, TestImages.jpeg(600, 400), "no-such-slot");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString())).containsExactly("400", "slot");
        }

        @Test
        @DisplayName("화소 한도를 넘는 원본은 413 overLimit으로 답한다")
        void upload_overPixelLimit_returnsOverLimit() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, TestImages.jpegHeaderOnly(9000, 6000, false),
                    "content");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("413", "overLimit");
        }

        @Test
        @DisplayName("세로가 슬롯 상한을 넘는 이미지는 422 tooTall과 상한을 적은 안내로 답한다")
        void upload_tooTall_returnsTooTallWithLimit() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, TestImages.jpegHeaderOnly(1000, 5000, false),
                    "content");

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), body.get("code")
                    .asString(),
                    String.valueOf(body.get("detail")
                            .asString()
                            .contains("4096px"))))
                    .containsExactly("422", "tooTall", "true");
        }

        @Test
        @DisplayName("인터레이스 PNG는 422 interlaced로 답한다")
        void upload_interlacedPng_returnsInterlaced() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            MockHttpServletResponse response = upload(browser, TestImages.interlacedPng(200, 100), "logo");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("422", "interlaced");
        }

        @Test
        @DisplayName("imaging 설정이 없는 서버는 415 unsupported와 이유로 답한다")
        void upload_imagingUnavailable_returnsUnsupportedWithReason() {
            // Given
            AdminBrowser browser = admins.loginWith();
            imaging.unavailable(true);

            // When
            MockHttpServletResponse response = upload(browser, TestImages.jpeg(600, 400), "content");

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), body.get("code")
                    .asString(),
                    String.valueOf(body.get("detail")
                            .asString()
                            .contains("이미지 처리 설정"))))
                    .containsExactly("415", "unsupported", "true");
        }

        @Test
        @DisplayName("imaging이 멈춰 있으면 500 failed로 답한다")
        void upload_imagingDown_returnsFailed() {
            // Given
            AdminBrowser browser = admins.loginWith();
            imaging.failWith(ImageProcessingException.Reason.UNAVAILABLE);

            // When
            MockHttpServletResponse response = upload(browser, TestImages.jpeg(600, 400), "content");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("500", "failed");
        }

        @Test
        @DisplayName("로그인하지 않으면 올릴 수 없다")
        void upload_anonymous_returnsUnauthorized() throws Exception {
            // Given
            MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", TestImages.jpeg(64, 48));

            // When
            MockHttpServletResponse response = mockMvc.perform(multipart(IMAGES).file(file)
                    .param("slot", "content"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isIn(401, 403);
        }
    }

    @Nested
    @DisplayName("GET /api/admin/image-slots 테스트")
    class SlotsTest {

        @Test
        @DisplayName("켜진 슬롯의 이름을 기본 슬롯 순서로 돌려준다")
        void slots_defaults_returnsDefaultSlotNames() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode body = browser.json(browser.get(SLOTS));

            // Then
            assertThat(names(body.get("slots"), "name")).containsExactly("hero", "content", "gallery", "portrait",
                    "logo");
        }

        @Test
        @DisplayName("content 슬롯은 표시 폭 760, 보관 폭 1520, 세로 상한 4096이다")
        void slots_content_hasUploadGuideValues() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode content = slot(browser.json(browser.get(SLOTS)), "content");

            // Then
            assertThat(List.of(content.get("displayWidth")
                    .asInt(),
                    content.get("storeWidth")
                            .asInt(),
                    content.get("maxHeight")
                            .asInt(),
                    content.get("recommendedWidth")
                            .asInt()))
                    .containsExactly(760, 1520, 4096, 1520);
        }

        @Test
        @DisplayName("비율 규칙의 슬롯은 세로 상한이 null이고 비율을 준다")
        void slots_portrait_hasAspectWithoutMaxHeight() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode portrait = slot(browser.json(browser.get(SLOTS)), "portrait");

            // Then
            assertThat(List.of(String.valueOf(portrait.get("maxHeight")
                    .isNull()),
                    portrait.get("aspect")
                            .asString()))
                    .containsExactly("true", "3:4");
        }

        @Test
        @DisplayName("원본 한도를 함께 준다")
        void slots_limits_returnsStandardLimits() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode limits = browser.json(browser.get(SLOTS))
                    .get("limits");

            // Then
            assertThat(List.of(limits.get("maxBytes")
                    .asLong(),
                    limits.get("jpegPixels")
                            .asLong(),
                    limits.get("progressiveJpegPixels")
                            .asLong(),
                    limits.get("pngPixels")
                            .asLong()))
                    .containsExactly(25L * 1024 * 1024, 50_000_000L, 16_000_000L, 16_000_000L);
        }

        @Test
        @DisplayName("imaging 설정이 없는 서버는 이미지를 받지 않는다고 알린다")
        void slots_imagingUnavailable_reportsNotAvailable() {
            // Given
            AdminBrowser browser = admins.loginWith();
            imaging.unavailable(true);

            // When
            JsonNode body = browser.json(browser.get(SLOTS));

            // Then
            assertThat(body.get("available")
                    .asBoolean()).isFalse();
        }
    }

    @Nested
    @DisplayName("GET /api/admin/files/{id}/preview-url 테스트 (이미지)")
    class PreviewUrlTest {

        @Test
        @DisplayName("폭을 주지 않으면 보관본의 주소를 준다")
        void previewUrl_withoutWidth_returnsArchive() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            String url = browser.json(browser.get("/api/admin/files/" + fileId + "/preview-url"))
                    .get("url")
                    .asString();

            // Then
            assertThat(URI.create(url)
                    .getPath()).endsWith("/image.jpg");
        }

        @Test
        @DisplayName("폭을 주면 그 폭 이상인 가장 작은 사본의 주소를 준다")
        void previewUrl_withWidth_returnsSmallestSufficientVariant() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            String url = browser.json(browser.get("/api/admin/files/" + fileId + "/preview-url?width=600"))
                    .get("url")
                    .asString();

            // Then
            assertThat(URI.create(url)
                    .getPath()).endsWith("/960.jpg");
        }

        @Test
        @DisplayName("어느 사본보다 넓은 폭을 주면 보관본의 주소를 준다")
        void previewUrl_widerThanVariants_returnsArchive() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            String url = browser.json(browser.get("/api/admin/files/" + fileId + "/preview-url?width=1500"))
                    .get("url")
                    .asString();

            // Then
            assertThat(URI.create(url)
                    .getPath()).endsWith("/image.jpg");
        }

        @Test
        @DisplayName("에디터가 쓰는 값(파일 이름과 보관본의 가로·세로)을 함께 준다")
        void previewUrl_image_returnsNameAndArchiveSize() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String fileId = uploadedId(browser);

            // When
            JsonNode body = browser.json(browser.get("/api/admin/files/" + fileId + "/preview-url?width=480"));

            // Then
            assertThat(List.of(body.get("name")
                    .asString(),
                    body.get("width")
                            .asInt() + "x"
                            + body.get("height")
                                    .asInt()))
                    .containsExactly("행사 사진.jpg", "1520x1013");
        }
    }
}
