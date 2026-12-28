package org.example.demo.examplepost;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 견본 게시물의 공개 목록과 RSS에 걸리는 횟수 제한. 제한은 코어가 걸므로 사이트 기능에는 코드가 없다. 여기서는 사이트의 주소에도 걸리는지만 본다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ExamplePostRateLimitTest {

    private static final String LIST = ExamplePostPublicPages.LIST_PATH;

    private static final String FEED = LIST + "/rss.xml";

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

    private MockHttpServletResponse visit(String path) {
        return admins.newBrowser()
                .get(path);
    }

    @Nested
    @DisplayName("공개 페이지 테스트")
    class PublicPageTest {

        @Test
        @DisplayName("목록의 검색은 1분에 30번을 넘으면 429다")
        void list_searchOverLimit_isLimited() {
            // Given
            for (int count = 0; count < 30; count++) {
                visit(LIST + "?q=안내");
            }

            // When
            List<Integer> statuses = List.of(visit(LIST + "?q=안내").getStatus(), visit(LIST).getStatus());

            // Then
            assertThat(statuses).containsExactly(429, 200);
        }

        @Test
        @DisplayName("RSS는 1분에 300번을 넘으면 본문 없는 429이고 다시 올 때를 알린다")
        void feed_overLimit_isLimitedWithoutBody() throws Exception {
            // Given
            for (int count = 0; count < 300; count++) {
                assertThat(visit(FEED).getStatus()).as("한도 안의 상태 코드")
                        .isEqualTo(200);
            }

            // When
            MockHttpServletResponse response = visit(FEED);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader("Retry-After")),
                    String.valueOf(response.getHeader("Cache-Control")), response.getContentAsString()))
                    .containsExactly("429", "60", "no-store", "");
        }
    }
}
