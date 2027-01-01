package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 신고 모듈의 다시 적용 처리기를 실제 실행기({@link ReplayRunner})로 확인한다. 처리기를 직접 부르면 실행기가 여는 바깥 트랜잭션이 없어, 안쪽에서 되돌리기로 표시한 트랜잭션이 커밋에서 실패하는
 * 것을 발견할 수 없다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ReportReplayRunnerTest {

    private static final String MISSING = "999999999";

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path dir;

    private final List<Fixture> fixtures = new ArrayList<>();

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        posts.reset();
        clock.reset();
    }

    private void write(String kind, String type, Object id, Map<String, Object> payload) {
        ReplayLog log = new ReplayLog(clock, dir, "app-test", null);
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> log.record(kind, new ReplayTarget(type, String.valueOf(id)), payload));
        log.destroy();
        clock.advance(Duration.ofMillis(1));
    }

    private ReplayReport run() {
        return new ReplayRunner(dir, handlers, List.of(), transactionManager)
                .run(new ReplayOptions(Instant.EPOCH, false, Set.of()));
    }

    private Set<String> registeredKinds() {
        Set<String> kinds = new TreeSet<>();
        for (ReplayHandler handler : handlers) {
            if (handler.kind()
                    .startsWith("report.")) {
                kinds.add(handler.kind());
            }
        }
        return kinds;
    }

    /** 대상 말고는 읽을 수 있는 값이 모두 든 기록의 값. 처리기가 값에서 먼저 그만두지 않고 대상을 찾는 데까지 가게 한다. */
    private static Map<String, Object> fullPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reason", "ILLEGAL_FILMING");
        payload.put("until", "2027-01-01T00:00:00Z");
        return payload;
    }

    private void fixture(String kind, String type, long id, Map<String, Object> payload) {
        fixtures.add(new Fixture(kind, type, id, payload));
    }

    private void createFixtures() {
        fixture("report.block", GuestPosts.TYPE, posts.create(), fullPayload());
        fixture("report.remove", GuestPosts.TYPE, posts.create(), fullPayload());
        fixture("report.remove", GuestPosts.TYPE, posts.create(), Map.of("reason", "SPAM"));
    }

    @Test
    @DisplayName("이 모듈의 모든 처리기는 대상이 복원된 DB에 없으면 실패가 아니라 건너뛴 것으로 보고한다")
    void run_missingTarget_everyHandlerSkips() {
        // Given
        for (String kind : registeredKinds()) {
            for (String type : List.of(GuestPosts.TYPE, "없는-종류")) {
                write(kind, type, MISSING, fullPayload());
                write(kind, type, MISSING, Map.of());
            }
        }

        // When
        ReplayReport report = run();

        // Then
        assertThat(kindsNot(report, ReplayStatus.SKIPPED)).isEmpty();
    }

    @Test
    @DisplayName("이 모듈의 모든 처리기는 같은 기록을 두 번째 실행해도 실패하지 않는다")
    void run_secondTime_noHandlerFails() {
        // Given
        createFixtures();
        for (Fixture fixture : fixtures) {
            write(fixture.kind(), fixture.type(), fixture.id(), fixture.payload());
        }

        // When
        ReplayReport first = run();
        ReplayReport second = run();

        // Then: 테스트용 글은 막은 글도 다시 막았다고 답한다
        assertThat(List.of(kindsNot(first, ReplayStatus.APPLIED), kindsNot(second, ReplayStatus.SKIPPED))).isEqualTo(
                List.of(List.of(), List.of("report.block APPLIED")));
    }

    @Test
    @DisplayName("두 번째 실행의 확인은 이 모듈의 처리기를 빠짐없이 다룬다")
    void fixtures_coverEveryRegisteredKind() {
        // When
        createFixtures();

        // Then
        assertThat(new TreeSet<>(fixtures.stream()
                .map(Fixture::kind)
                .toList())).isEqualTo(registeredKinds());
    }

    private static List<String> kindsNot(ReplayReport report, ReplayStatus expected) {
        List<String> kinds = new ArrayList<>();
        for (Outcome outcome : report.outcomes()) {
            if (outcome.status() != expected) {
                kinds.add(outcome.record()
                        .kind() + " " + outcome.status());
            }
        }
        return kinds;
    }

    private record Fixture(String kind, String type, long id, Map<String, Object> payload) {
    }
}
