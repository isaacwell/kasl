package org.example.demo.seminar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.LocalDate;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 세미나 참가 신청: 접수와 함께 자리를 잡고, 받지 않는 날짜이거나 자리가 모자라면 접수하지 않는지.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class SeminarFormTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        admins.enforceRequiredDocuments();
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    /** 신청하고 결과를 "상태 칸 문구"로 돌려준다. */
    private String apply(LocalDate attendOn, int people) {
        AdminBrowser visitor = admins.newBrowser();
        MockHttpServletResponse response = visitor.postJson("/api/public/forms/seminar/submissions",
                JSON.writeValueAsString(Map.of("values",
                        Map.of("name", "김민지", "email", "visitor@example.org", "attendOn", attendOn.toString(), "people",
                                String.valueOf(people)),
                        "consent",
                        Map.of("fourteenOrOlder", true, "collection", true, "transfer", false, "policyVersion",
                                "1"))));
        JsonNode error = visitor.json(response)
                .path("errors")
                .path(0);
        return (response.getStatus() + " " + error.path("field")
                .asString("") + " "
                + error.path("message")
                        .asString(""))
                .strip();
    }

    private String stored() {
        return jdbcClient.sql("""
                SELECT (SELECT count(*) FROM kasl.form_submission) || ' '
                    || (SELECT coalesce(sum(people), 0) FROM site.seminar_seat s
                        JOIN kasl.form_submission f ON f.id = s.submission_id)
                """)
                .query(String.class)
                .single();
    }

    @Test
    @DisplayName("신청을 받으면 접수 번호로 그 날짜의 자리를 잡는다")
    void apply_openDate_reservesSeats() {
        // Given
        LocalDate tomorrow = today().plusDays(1);

        // When
        String result = apply(tomorrow, 4);

        // Then
        assertThat(result + " / " + stored()).isEqualTo("201 / 1 4");
    }

    @Test
    @DisplayName("오늘과 60일보다 뒤의 날짜는 받지 않고 날짜 항목에 이유를 알린다")
    void apply_closedDate_isRejected() {
        // Given
        String expected = "400 values.attendOn 내일부터 60일 뒤까지의 날짜를 입력해 주세요.";

        // When & Then
        assertThat(apply(today(), 1)).isEqualTo(expected);
        assertThat(apply(today().plusDays(61), 1)).isEqualTo(expected);
        assertThat(stored()).isEqualTo("0 0");
    }

    @Test
    @DisplayName("남은 자리보다 많으면 인원 항목에, 자리가 없으면 날짜 항목에 이유를 알리고 접수를 남기지 않는다")
    void apply_overCapacity_isRejectedWithoutSubmission() {
        // Given
        LocalDate day = today().plusDays(7);
        jdbcClient.sql("INSERT INTO site.seminar_seat (submission_id, attend_on, people) VALUES (0, :day, 27)")
                .param("day", day)
                .update();

        // When
        String notEnough = apply(day, 4);
        apply(day, 3);
        String full = apply(day, 1);

        // Then
        assertThat(notEnough).isEqualTo("400 values.people 이 날짜에는 3명까지 더 신청할 수 있습니다. 인원을 줄이거나 다른 날짜를 입력해 주세요.");
        assertThat(full).isEqualTo("400 values.attendOn 이 날짜는 신청이 마감되었습니다. 다른 날짜를 입력해 주세요.");
        assertThat(stored()).isEqualTo("1 3");
        assertThat(apply(day.plusDays(1), 10)).isEqualTo("201");
    }
}
