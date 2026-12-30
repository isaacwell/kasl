package dev.isaacwell.kasl.popupzone;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 첫 화면의 제공자를 두지 않은 사이트(새 사이트)의 첫 HTML: 본문 영역 팝업존의 공지를 화면이 부르는 공개 API와 같은 주소·같은 값의 초기 데이터로 넘기는지.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {"testapp.home-page=false",
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en"})
class DefaultHomePublicPagesTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final Pattern DATA = Pattern
            .compile("<script type=\"application/json\" id=\"kasl-data\">(.*?)</script>", Pattern.DOTALL);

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

    private void createNotice(String title, String placement, String locale) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", title);
        request.put("placement", placement);
        request.put("newWindow", false);
        request.put("locale", locale);
        request.put("startsAt", clock.instant()
                .toString());
        request.put("endsAt", clock.instant()
                .plus(Duration.ofDays(7))
                .toString());
        assertThat(admins.loginWith("popup-zone:VIEW", "popup-zone:CREATE")
                .postJson("/api/admin/popup-zone-items", JSON.writeValueAsString(request))
                .getStatus()).as("공지 등록 응답")
                .isEqualTo(201);
    }

    private String html(String path) throws Exception {
        MockHttpServletResponse response = admins.newBrowser()
                .get(path);
        assertThat(response.getStatus()).as("첫 HTML의 상태 코드")
                .isEqualTo(200);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private JsonNode query(String path) throws Exception {
        Matcher matcher = DATA.matcher(html(path));
        assertThat(matcher.find()).as("초기 데이터 스크립트")
                .isTrue();
        return JSON.readTree(matcher.group(1))
                .get("queries")
                .get(0);
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        @Test
        @DisplayName("첫 화면의 초기 데이터는 본문 영역 팝업존의 공개 API 응답과 같다")
        void page_home_carriesContentNotices() throws Exception {
            // Given
            String api = "/api/public/popup-zone?placement=CONTENT";
            createNotice("봄 행사", "CONTENT", "ko");
            createNotice("머리글 공지", "TOP", "ko");
            AdminBrowser visitor = admins.newBrowser();
            JsonNode expected = visitor.json(visitor.get(api));

            // When
            JsonNode query = query("/");

            // Then
            assertThat(query.get("url")
                    .asString()).isEqualTo(api);
            assertThat(query.get("data")).isEqualTo(expected)
                    .hasSize(1);
        }

        @Test
        @DisplayName("게시 중인 공지가 있는 동안만 html 요소에 표시를 넣는다. 다른 언어의 공지는 세지 않는다")
        void page_home_marksWhileNoticeIsActive() throws Exception {
            // Given
            String flag = "data-kasl-page-flags=\"popup-zone-content\"";
            assertThat(html("/")).doesNotContain("data-kasl-page-flags");
            createNotice("봄 행사", "CONTENT", "ko");

            // When & Then
            assertThat(html("/")).contains(flag);
            assertThat(html("/en")).doesNotContain("data-kasl-page-flags");
            assertThat(html("/about")).doesNotContain("data-kasl-page-flags");
            clock.advance(Duration.ofDays(8));
            assertThat(html("/")).doesNotContain("data-kasl-page-flags");
        }

        @Test
        @DisplayName("영어판 첫 화면은 locale이 붙은 주소로 영어 공지만 넘긴다")
        void page_englishHome_usesLocalizedApiUrl() throws Exception {
            // Given
            createNotice("봄 행사", "CONTENT", "ko");
            createNotice("Spring festival", "CONTENT", "en");

            // When
            JsonNode query = query("/en");

            // Then
            assertThat(query.get("url")
                    .asString()).isEqualTo("/api/public/popup-zone?locale=en&placement=CONTENT");
            assertThat(query.get("data")).extracting(card -> card.get("title")
                    .asString())
                    .containsExactly("Spring festival");
        }
    }
}
