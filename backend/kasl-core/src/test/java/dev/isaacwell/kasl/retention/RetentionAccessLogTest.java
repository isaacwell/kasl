package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 방문자 접속 로그 보전: 요청 파일을 정한 사이트에서 최고관리자가 보류 화면으로 기간·IP를 등록하면 앱이 살아 있는 보전을 요청 파일에 쓰고, 해제하면 목록에서 뺀다. 로그를 읽거나 내려받는 길은 앱에
 * 없다(서버 작업 {@code kasl-log-preserve}가 맡는다).
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.retention.access-log-request-file="
        + RetentionAccessLogTest.REQUEST_FILE)
class RetentionAccessLogTest {

    /** 모듈의 build 폴더 안의 테스트용 요청 파일. */
    static final String REQUEST_FILE = "build/tmp/retention-access-log-test/access-log.json";

    private static final String BASE = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private RestoredHoldGrace grace;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() throws IOException {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        Files.deleteIfExists(Path.of(REQUEST_FILE));
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static String createBody(String ip) {
        return "{\"targetType\":\"access-log\",\"basis\":\"STATUTORY\",\"reason\":\"게시판 명예훼손 사건의 보전요청\","
                + "\"reference\":\"보전-2026-0199\",\"expiresOn\":\"2026-03-01\",\"scope\":\"사건 시각의 접속 기록\","
                + "\"accessHandling\":\"수사관에게 먼저 연락\",\"noticePlan\":\"수사 종결 뒤\",\"releaseContactRequested\":true,"
                + "\"disclosure\":\"HIDE_WHILE_HELD\",\"choiceReason\":\"비밀유지 요청이 있음\","
                + "\"logFrom\":\"2025-12-01T00:00:00Z\",\"logTo\":\"2025-12-02T00:00:00Z\",\"logIp\":\"" + ip + "\"}";
    }

    private static String requestFile() {
        try {
            return Files.readString(Path.of(REQUEST_FILE));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("접속 로그 보전을 등록하면 기간과 서버 로그와 같은 표기의 IP가 요청 파일에 적힌다")
        void register_accessLog_writesRequestFile() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createBody("2001:DB8:0:0:0:0:0:5"));

            // Then
            long id = admin.json(response)
                    .get("id")
                    .asLong();
            assertThat(response.getStatus() + " " + requestFile()).contains("201", "\"id\":" + id,
                    "\"from\":\"2025-12-01T00:00:00Z\"", "\"to\":\"2025-12-02T00:00:00Z\"", "\"ip\":\"2001:db8::5\"");
        }

        @Test
        @DisplayName("요청 파일을 정한 사이트는 보류할 수 있는 종류에 접속 로그 보전이 있다")
        void register_types_includeAccessLog() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String types = admin.json(admin.get(BASE + "/types"))
                    .toString();

            // Then
            assertThat(types).contains("access-log");
        }

        @Test
        @DisplayName("접속 로그 보전은 기간이 없거나 끝이 시작보다 앞이면 등록하지 않는다")
        void register_accessLogWithoutRange_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody("203.0.113.5").replace("\"logTo\":\"2025-12-02T00:00:00Z\"",
                    "\"logTo\":\"2025-11-30T00:00:00Z\"");

            // When
            int status = admin.postJson(BASE, body)
                    .getStatus();

            // Then
            assertThat(status + " " + holds.activeAccessLogHolds()
                    .size()).isEqualTo("400 0");
        }
    }

    @Nested
    @DisplayName("release 테스트")
    class ReleaseTest {

        @Test
        @DisplayName("해제하면 요청 파일의 살아 있는 보전에서 빠지고 끝난 보전에 적힌다(서버 작업이 사본을 지운다)")
        void release_accessLog_removesFromRequestFile() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(BASE, createBody("203.0.113.5")))
                    .get("id")
                    .asLong();

            // When
            int status = admin.postJson(BASE + "/" + id + "/release", "{\"reason\":\"자료 제출을 마침\",\"version\":0}")
                    .getStatus();

            // Then
            assertThat(status + " " + requestFile()).contains("200", "\"preservations\":[]", "\"ended\":[" + id
                    + "]");
        }

        @Test
        @DisplayName("만료된 보전은 끝난 보전에 적고, 복원으로 DB에서 사라진 보전은 어디에도 적지 않는다(서버 작업이 사본을 지우지 않는다)")
        void write_expiredAndVanished_onlyExpiredIsEnded() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long expired = admin.json(admin.postJson(BASE, createBody("203.0.113.5")))
                    .get("id")
                    .asLong();
            long vanished = admin.json(admin.postJson(BASE, createBody("203.0.113.6")))
                    .get("id")
                    .asLong();
            clock.advance(Duration.ofDays(400));
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("DELETE FROM kasl.retention_hold WHERE id = :id")
                    .param("id", vanished)
                    .update();

            // When
            holds.writeAccessLogRequests();

            // Then
            assertThat(requestFile()).contains("\"preservations\":[]", "\"ended\":[" + expired + "]");
        }

        @Test
        @DisplayName("백업에서 복원한 뒤 며칠은 만료된 보전을 끝난 것으로 적지 않는다(백업 뒤에 연장한 사본을 서버 작업이 지우지 않는다). 해제한 보전은 적는다")
        void write_expiredAfterRestore_endsOnlyReleasedUntilGraceEnds() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long expired = admin.json(admin.postJson(BASE, createBody("203.0.113.5")))
                    .get("id")
                    .asLong();
            long released = admin.json(admin.postJson(BASE, createBody("203.0.113.6")))
                    .get("id")
                    .asLong();
            admin.postJson(BASE + "/" + released + "/release", "{\"reason\":\"자료 제출을 마침\",\"version\":0}");
            clock.advance(Duration.ofDays(400));
            grace.startAfterRestore();
            grace.pausesPurge();

            // When
            holds.writeAccessLogRequests();
            String whilePaused = requestFile();
            clock.advance(Duration.ofDays(RestoredHoldGrace.DAYS + 1));
            holds.writeAccessLogRequests();
            String afterwards = requestFile();

            // Then
            assertThat(whilePaused).contains("\"preservations\":[]", "\"ended\":[" + released + "]");
            assertThat(afterwards).contains(String.valueOf(expired), String.valueOf(released));
        }
    }
}
