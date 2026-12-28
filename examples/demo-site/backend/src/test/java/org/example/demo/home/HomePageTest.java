package org.example.demo.home;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.example.demo.DemoFirstHtml;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 첫 화면의 첫 HTML: 본문 영역 팝업존의 공지를 화면이 부르는 공개 API와 같은 주소·같은 값의 초기 데이터로 넘기는지.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class HomePageTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String POPUP_ADMIN = "/api/admin/popup-zone-items";

    private static final String POPUP_API = "/api/public/popup-zone?placement=CONTENT";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    /** 지금 게시 중인 공지를 관리자 API로 만든다. */
    private void createPopup(String title, String placement, String locale) {
        assertThat(postPopup(title, placement, locale).getStatus()).as("공지 등록 응답")
                .isEqualTo(201);
    }

    private MockHttpServletResponse postPopup(String title, String placement, String locale) {
        AdminBrowser editor = admins.loginWith("popup-zone:VIEW", "popup-zone:CREATE");
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", title);
        request.put("text", title + " 안내입니다.");
        request.put("placement", placement);
        request.put("newWindow", false);
        request.put("locale", locale);
        request.put("startsAt", clock.instant()
                .minus(Duration.ofDays(1))
                .toString());
        return editor.postJson(POPUP_ADMIN, JSON.writeValueAsString(request));
    }

    private String html(String path) throws Exception {
        MockHttpServletResponse response = admins.newBrowser()
                .get(path);
        assertThat(response.getStatus()).as("첫 HTML의 상태 코드")
                .isEqualTo(200);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("첫 화면의 초기 데이터는 본문 영역 팝업존의 공개 API 응답과 같다")
        void page_home_carriesContentPopupZoneAsInitialData() throws Exception {
            // Given
            createPopup("봄 행사", "CONTENT", "ko");
            AdminBrowser visitor = admins.newBrowser();
            JsonNode api = visitor.json(visitor.get(POPUP_API));

            // When
            JsonNode initial = DemoFirstHtml.initialData(html("/"), POPUP_API);

            // Then
            assertThat(initial).isNotNull()
                    .isEqualTo(api)
                    .hasSize(1);
        }

        @Test
        @DisplayName("화면에 없는 위치의 공지는 등록할 수 없고 첫 화면의 초기 데이터에도 없다")
        void page_home_excludesOtherPlacements() throws Exception {
            // Given
            MockHttpServletResponse rejected = postPopup("머리글 공지", "TOP", "ko");
            assertThat(rejected.getStatus()).as("이 사이트 화면에 없는 위치")
                    .isEqualTo(400);

            // When
            JsonNode initial = DemoFirstHtml.initialData(html("/"), POPUP_API);

            // Then
            assertThat(initial).isNotNull()
                    .isEmpty();
        }

        @Test
        @DisplayName("영어판 첫 화면은 locale이 붙은 주소로 영어 공지만 넘긴다")
        void page_englishHome_usesLocalizedApiUrl() throws Exception {
            // Given
            createPopup("봄 행사", "CONTENT", "ko");
            createPopup("Spring festival", "CONTENT", "en");

            // When
            JsonNode initial = DemoFirstHtml.initialData(html("/en"),
                    "/api/public/popup-zone?locale=en&placement=CONTENT");

            // Then
            assertThat(initial).isNotNull()
                    .extracting(card -> card.get("title")
                            .asString())
                    .containsExactly("Spring festival");
        }
    }

    @Nested
    @DisplayName("sitemapEntries 테스트")
    class SitemapEntriesTest {

        @Test
        @DisplayName("첫 화면의 주소가 sitemap에 들어간다")
        void sitemapEntries_home_isListed() throws Exception {
            // Given
            String path = "/sitemap.xml";

            // When
            String xml = html(path);

            // Then
            assertThat(xml).containsPattern("<loc>[^<]*://[^/<]+/?</loc>");
        }
    }
}
