package org.example.demo.estimatesheet;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 견적 요청서 만들기: 로그인하지 않은 방문자가 적은 내용으로 파일을 받는다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class EstimateSheetTest {

    private static final String BODY = """
            {"project":"회사 홈페이지","work":"RENEWAL","details":"모바일에서 보기 편하게"}""";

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

    @Test
    @DisplayName("적은 내용이 든 파일을 돌려주고 응답을 캐시에 남기지 않는다")
    void create_validAnswers_returnsFile() throws Exception {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = visitor.postJson(EstimateSheetController.PATH, BODY);

        // Then
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(ContentDisposition.parse(String.valueOf(response.getHeader("Content-Disposition")))
                .getFilename()).isEqualTo("견적 요청서.txt");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("프로젝트 이름: 회사 홈페이지",
                "필요한 일: 기존 웹사이트 개편", "요청 사항: 모바일에서 보기 편하게");
    }

    @Test
    @DisplayName("영어 화면에서 부르면 영어로 만든다")
    void create_englishScreen_returnsEnglishFile() throws Exception {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = visitor.postJson(EstimateSheetController.PATH + "?locale=en",
                "{\"project\":\"Company site\",\"work\":\"NEW_SITE\",\"details\":null}");

        // Then
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("Work needed: New website",
                "Details: None");
    }

    @Test
    @DisplayName("프로젝트 이름이 없으면 그 칸의 오류로 답하고 받은 값을 되적지 않는다")
    void create_withoutProject_returnsFieldError() throws Exception {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse response = visitor.postJson(EstimateSheetController.PATH,
                "{\"project\":\" \",\"work\":\"RENEWAL\",\"details\":\"되적으면 안 되는 글\"}");

        // Then
        String problem = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(List.of(response.getStatus(), problem.contains("\"field\":\"project\""),
                problem.contains("되적으면 안 되는 글"))).containsExactly(400, true, false);
    }
}
