package org.example.demo.helpfulvote;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * "도움이 됐나요" 투표: 로그인하지 않은 방문자의 답을 페이지마다 센다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class HelpfulVoteTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    /** 저장된 행: 페이지, 도움이 됐다는 답의 수, 되지 않았다는 답의 수. */
    private List<String> rows() {
        return jdbcClient.sql("SELECT concat_ws(' ', page, helpful, not_helpful) FROM site.helpful_vote")
                .query((row, number) -> row.getString(1))
                .list();
    }

    private MockHttpServletResponse vote(String body) {
        return admins.newBrowser()
                .postJson(HelpfulVoteController.PATH, body);
    }

    @Test
    @DisplayName("여러 방문자의 답을 페이지마다 한 행에 센다")
    void vote_severalVisitors_countsInOneRow() throws Exception {
        // Given
        vote("{\"page\":\"ABOUT\",\"helpful\":true}");
        vote("{\"page\":\"ABOUT\",\"helpful\":false}");

        // When
        MockHttpServletResponse response = vote("{\"page\":\"ABOUT\",\"helpful\":true}");

        // Then
        assertThat(response.getContentAsString()).isEqualTo("{\"helpful\":2}");
        assertThat(rows()).containsExactly("ABOUT 2 1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"page\":\"/about\",\"helpful\":true}", "{\"page\":\"ABOUT\"}", "{\"helpful\":true}",
            "{}"})
    @DisplayName("정한 페이지가 아니거나 답이 없으면 저장하지 않는다")
    void vote_unknownPageOrNoAnswer_isRefused(String body) {
        // Given & When
        MockHttpServletResponse response = vote(body);

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(rows()).isEmpty();
    }
}
