package dev.isaacwell.kasl.replay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.replay.internal.ReplayRuns;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@KaslIntegrationTest(classes = TestApplication.class)
class ReplayRunnerTest {

    private static final Instant EPOCH = Instant.EPOCH;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ConfigurableApplicationContext context;

    @TempDir
    private Path dir;

    private final List<String> applied = new ArrayList<>();

    private final List<String> finished = new ArrayList<>();

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    /** 주어진 인스턴스 이름으로 기록 한 줄을 쓴다. 인스턴스마다 파일이 따로 생긴다. */
    private void write(ReplayLog log, String kind, String targetId) {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> log.record(kind, new ReplayTarget("note", targetId), Map.of()));
    }

    private ReplayLog createLog(String instanceId) {
        return new ReplayLog(clock, dir, instanceId, null);
    }

    private ReplayHandler createHandler(String kind, Function<ReplayRecord, ReplayResult> body) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return kind;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                applied.add(record.kind() + ":" + record.target()
                        .id());
                return body.apply(record);
            }
        };
    }

    private ReplayFinisher createFinisher(String name) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public void finish(ReplayReport report) {
                finished.add(name);
            }
        };
    }

    private ReplayRunner createRunner(ReplayHandler... handlers) {
        return new ReplayRunner(dir, List.of(handlers),
                List.of(createFinisher("recalculate"), createFinisher("purge")), transactionManager);
    }

    /** 운영과 같이 끝낸 시각을 DB에 두는 실행기. */
    private ReplayRunner createTrackingRunner(ReplayHandler... handlers) {
        return new ReplayRunner(dir, List.of(handlers), List.of(), transactionManager, new ReplayRuns(jdbcClient),
                clock);
    }

    private void insertNote() {
        jdbcClient.sql(
                "INSERT INTO site.test_note (created_at, updated_at, version, title) VALUES (now(), now(), 0, 'x')")
                .update();
    }

    private long noteCount() {
        return jdbcClient.sql("SELECT count(*) FROM site.test_note")
                .query(Long.class)
                .single();
    }

    private static ReplayOptions createOptions(Instant since, boolean dryRun, String... excludes) {
        return new ReplayOptions(since, dryRun, Set.of(excludes));
    }

    @Nested
    @DisplayName("앱 가동 표시 테스트")
    class AppStartMarkerTest {

        @Test
        @DisplayName("앱이 일반(웹) 모드로 가동을 시작하면 그 시각을 DB에 적는다")
        void onApplicationEvent_webModeReady_recordsStartTime() {
            // Given
            clock.advance(Duration.ofHours(3));

            // When
            context.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], context,
                    Duration.ZERO));

            // Then
            assertThat(new ReplayRuns(jdbcClient).lastAppStartedAt()).isEqualTo(clock.instant());
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("여러 인스턴스의 파일에 흩어진 기록을 쓴 시각 순서로 적용한다")
        void run_recordsAcrossInstanceFiles_appliesInTimeOrder() {
            // Given
            ReplayLog blue = createLog("app-blue");
            ReplayLog green = createLog("app-green");
            write(green, "note.hide", "1");
            clock.advance(Duration.ofSeconds(1));
            write(blue, "note.hide", "2");
            clock.advance(Duration.ofSeconds(1));
            write(green, "note.hide", "3");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).containsExactly("note.hide:1", "note.hide:2", "note.hide:3");
        }

        @Test
        @DisplayName("같은 시각에 쓴 한 인스턴스의 기록은 순번 순서로 적용한다")
        void run_sameInstantRecords_appliesInSeqOrder() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            write(log, "note.hide", "2");
            write(log, "note.hide", "3");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).containsExactly("note.hide:1", "note.hide:2", "note.hide:3");
        }

        @Test
        @DisplayName("시작 시각보다 앞서 쓴 기록은 적용하지 않는다")
        void run_since_skipsEarlierRecords() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "before-backup");
            clock.advance(Duration.ofHours(1));
            Instant backupTime = clock.instant();
            write(log, "note.hide", "after-backup");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(backupTime, false));

            // Then
            assertThat(applied).containsExactly("note.hide:after-backup");
        }

        @Test
        @DisplayName("미리 보기는 처리기를 부르지 않고 적용할 기록을 적용 예정으로 보고한다")
        void run_dryRun_reportsPlannedWithoutApplying() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, true));

            // Then
            assertThat(applied).isEmpty();
            assertThat(report.outcomes()).extracting(Outcome::status)
                    .containsExactly(ReplayStatus.PLANNED);
        }

        @Test
        @DisplayName("미리 보기에서는 마무리 작업을 부르지 않는다")
        void run_dryRun_doesNotRunFinishers() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, true));

            // Then
            assertThat(finished).isEmpty();
        }

        @Test
        @DisplayName("기록의 표시로 뺀 기록은 적용하지 않고 제외로 보고한다")
        void run_excludeByRecordId_skipsThatRecord() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            write(log, "note.hide", "2");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false, log.writerId() + "#2"));

            // Then
            assertThat(applied).containsExactly("note.hide:1");
            assertThat(report.count(ReplayStatus.EXCLUDED)).isEqualTo(1);
        }

        @Test
        @DisplayName("종류로 빼면 그 종류의 기록은 모두 적용하지 않는다")
        void run_excludeByKind_skipsAllOfThatKind() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "account.suspend", "1");
            write(log, "note.hide", "2");
            write(log, "account.suspend", "3");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()),
                    createHandler("account.suspend", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false, "account.suspend"));

            // Then
            assertThat(applied).containsExactly("note.hide:2");
        }

        @Test
        @DisplayName("처리기가 없는 종류의 기록은 처리기 없음으로 보고하고 확인이 필요한 결과로 본다")
        void run_kindWithoutHandler_reportsNoHandler() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "removed-module.thing", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(report.outcomes()).extracting(outcome -> outcome.record()
                    .kind(), Outcome::status)
                    .containsExactly(tuple("removed-module.thing", ReplayStatus.NO_HANDLER));
            assertThat(report.clean()).isFalse();
        }

        @Test
        @DisplayName("처리기가 실패한 기록은 실패로 보고하고 다음 기록은 계속 적용한다")
        void run_handlerThrows_reportsFailedAndContinues() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "bad");
            write(log, "note.hide", "good");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> {
                if (record.target()
                        .id()
                        .equals("bad")) {
                    throw new IllegalStateException("시험용 실패");
                }
                return ReplayResult.applied();
            }));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(report.outcomes()).extracting(Outcome::status)
                    .containsExactly(ReplayStatus.FAILED, ReplayStatus.APPLIED);
        }

        @Test
        @DisplayName("처리기가 실패하면 그 기록에서 한 DB 변경은 되돌려진다")
        void run_handlerThrowsAfterDatabaseChange_rollsBackThatRecord() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> {
                jdbcClient.sql("""
                        INSERT INTO site.test_note (created_at, updated_at, version, title)
                        VALUES (now(), now(), 0, 'partial')
                        """)
                        .update();
                throw new IllegalStateException("시험용 실패");
            }));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            Long notes = jdbcClient.sql("SELECT count(*) FROM site.test_note")
                    .query(Long.class)
                    .single();
            assertThat(notes).isZero();
        }

        @Test
        @DisplayName("대상이 이미 그 상태여서 처리기가 건너뛴 기록은 건너뜀으로 보고하고 깨끗한 결과로 본다")
        void run_handlerSkips_reportsSkippedAndClean() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.skipped("이미 숨김")));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(report.outcomes()).extracting(Outcome::status, Outcome::note)
                    .containsExactly(tuple(ReplayStatus.SKIPPED, "이미 숨김"));
            assertThat(report.clean()).isTrue();
        }

        @Test
        @DisplayName("건너뛴 처리기의 안쪽 트랜잭션이 되돌리기로 표시했으면 그 기록만 되돌리고 건너뛴 것으로 보고한다")
        void run_skippedAfterInnerRollback_reportsSkippedAndRollsBack() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    insertNote();
                    status.setRollbackOnly();
                });
                return ReplayResult.skipped("없는 글");
            }));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(List.of(report.outcomes()
                    .getFirst()
                    .status(), noteCount(), report.clean(), new ReplayRuns(jdbcClient).lastCompletedAt() != null))
                    .containsExactly(ReplayStatus.SKIPPED, 0L, true, true);
        }

        @Test
        @DisplayName("안쪽 트랜잭션이 되돌리기로 표시했는데 처리기가 적용했다고 답하면 실패로 보고한다")
        void run_appliedAfterInnerRollback_reportsFailed() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> status.setRollbackOnly());
                return ReplayResult.applied();
            }));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(report.outcomes()).extracting(Outcome::status)
                    .containsExactly(ReplayStatus.FAILED);
        }

        @Test
        @DisplayName("건너뛴 처리기가 규칙을 어기고 저장한 것이 있어도 되돌리기로 표시하지 않았으면 닫는 변경을 버리지 않는다")
        void run_skippedAfterWrite_keepsWrite() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> {
                insertNote();
                return ReplayResult.skipped("이미 숨김");
            }));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(noteCount()).isEqualTo(1L);
        }

        @Test
        @DisplayName("같은 기록을 두 번 다시 적용해도 처리기가 안전하면 두 번째는 건너뜀이 된다")
        void run_twice_secondRunSkips() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide",
                    record -> applied.size() > 1 ? ReplayResult.skipped("이미 숨김") : ReplayResult.applied()));
            runner.run(createOptions(EPOCH, false));

            // When
            ReplayReport second = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(second.outcomes()).extracting(Outcome::status)
                    .containsExactly(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("기록을 모두 적용한 뒤 마무리 작업을 등록 순서대로 부른다")
        void run_afterApplying_runsFinishersInOrder() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(finished).containsExactly("recalculate", "purge");
        }

        @Test
        @DisplayName("쓰다가 끊긴 줄은 읽지 못한 줄로 보고하고 나머지 기록은 적용한다")
        void run_truncatedLine_reportsUnreadableAndAppliesRest() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            Path file = dir.resolve("replay-20260101-" + log.writerId() + ".jsonl");
            Files.writeString(file, "{\"v\":1,\"at\":\"2026-01-01T00:00", StandardOpenOption.APPEND);
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(report.unreadableLines()).containsExactly(file.getFileName() + ":2");
            assertThat(applied).containsExactly("note.hide:1");
        }

        @Test
        @DisplayName("규칙에 맞지 않는 파일이 폴더에 있으면 깨끗한 결과가 아니다")
        void run_unrecognizedFile_isNotClean() throws IOException {
            // Given
            Files.writeString(dir.resolve("120000-1-replay.jsonl"), "{}\n");
            ReplayRunner runner = createRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(List.of(report.clean(), report.unreadableEntries()))
                    .containsExactly(false, List.of("120000-1-replay.jsonl"));
        }

        @Test
        @DisplayName("다시 적용을 끝낸 뒤 앱이 돌다가 옛 기록을 또 적용하면, 같은 id를 받은 새 대상을 건드리지 않는다")
        void run_afterCompletedRun_marksEarlierRecordsStale() {
            // Given: 복원 뒤 다시 적용을 끝냈다
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "57");
            clock.advance(Duration.ofMinutes(5));
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));
            runner.run(createOptions(EPOCH, false));
            applied.clear();
            // 앱이 다시 돌면서 57번을 새 글이 받았다
            clock.advance(Duration.ofHours(1));

            // When
            ReplayReport second = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(List.of(applied, second.outcomes()
                    .stream()
                    .map(Outcome::status)
                    .toList()))
                    .containsExactly(List.of(), List.of(ReplayStatus.STALE));
        }

        @Test
        @DisplayName("다시 적용을 끝낸 뒤에 쓴 기록은 다음 실행에서 적용한다")
        void run_recordWrittenAfterCompletedRun_applies() {
            // Given
            ReplayLog log = createLog("app-blue");
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));
            runner.run(createOptions(EPOCH, false));
            clock.advance(Duration.ofHours(1));
            write(log, "note.hide", "58");

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).containsExactly("note.hide:58");
        }

        @Test
        @DisplayName("실패가 남은 실행은 끝낸 시각을 적지 않아 고친 뒤 그대로 다시 적용할 수 있다")
        void run_afterFailedRun_appliesAgain() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            clock.advance(Duration.ofMinutes(5));
            createTrackingRunner(createHandler("note.hide", record -> {
                throw new IllegalStateException("처리 실패");
            })).run(createOptions(EPOCH, false));
            applied.clear();

            // When
            createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()))
                    .run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).containsExactly("note.hide:1");
        }

        @Test
        @DisplayName("앞서 끝낸 기록도 적용하라고 하면 적용한다")
        void run_reapply_appliesStaleRecords() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            clock.advance(Duration.ofMinutes(5));
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));
            runner.run(createOptions(EPOCH, false));
            applied.clear();

            // When
            runner.run(new ReplayOptions(EPOCH, false, Set.of(), true));

            // Then
            assertThat(applied).containsExactly("note.hide:1");
        }

        @Test
        @DisplayName("다시 적용을 끝내지 않고 앱을 띄웠어도, 그 뒤에는 앱 가동 전의 기록을 적용하지 않는다(같은 id를 받은 새 대상을 건드리지 않는다)")
        void run_appStartedWithoutCompletedRun_doesNotApplyEarlierRecords() {
            // Given: 복원 뒤 다시 적용을 건너뛰고 앱을 띄웠다
            ReplayLog log = createLog("app-blue");
            write(log, "member.destroy", "57");
            clock.advance(Duration.ofMinutes(5));
            new ReplayRuns(jdbcClient).markAppStarted(clock.instant());
            // 앱이 돌면서 57번을 새 가입자가 받았다
            clock.advance(Duration.ofHours(1));
            ReplayRunner runner = createTrackingRunner(createHandler("member.destroy",
                    record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).isEmpty();
        }

        @Test
        @DisplayName("앱 가동 전의 기록은 적용하지 않음(앱 가동 전의 기록)으로 보고한다")
        void run_appStartedWithoutCompletedRun_reportsAppStarted() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "member.destroy", "57");
            clock.advance(Duration.ofMinutes(5));
            new ReplayRuns(jdbcClient).markAppStarted(clock.instant());
            ReplayRunner runner = createTrackingRunner(createHandler("member.destroy",
                    record -> ReplayResult.applied()));

            // When
            ReplayReport report = runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(report.outcomes()
                    .stream()
                    .map(Outcome::status)
                    .toList()).containsExactly(ReplayStatus.APP_STARTED);
        }

        @Test
        @DisplayName("다시 적용이 실패한 채로 앱을 띄운 뒤 다시 돌려도 앱 가동 전의 기록은 적용하지 않는다")
        void run_appStartedAfterFailedRun_doesNotApplyEarlierRecords() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "member.destroy", "57");
            clock.advance(Duration.ofMinutes(5));
            createTrackingRunner(createHandler("member.destroy", record -> {
                throw new IllegalStateException("처리 실패");
            })).run(createOptions(EPOCH, false));
            applied.clear();
            new ReplayRuns(jdbcClient).markAppStarted(clock.instant());
            clock.advance(Duration.ofHours(1));

            // When
            createTrackingRunner(createHandler("member.destroy", record -> ReplayResult.applied()))
                    .run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).isEmpty();
        }

        @Test
        @DisplayName("앞서 끝낸 기록도 적용하라는 옵션(--reapply)만으로는 앱 가동 전의 기록을 적용하지 않는다")
        void run_reapplyAfterAppStart_doesNotApplyEarlierRecords() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "member.destroy", "57");
            clock.advance(Duration.ofMinutes(5));
            new ReplayRuns(jdbcClient).markAppStarted(clock.instant());
            ReplayRunner runner = createTrackingRunner(createHandler("member.destroy",
                    record -> ReplayResult.applied()));

            // When
            runner.run(new ReplayOptions(EPOCH, false, Set.of(), true));

            // Then
            assertThat(applied).isEmpty();
        }

        @Test
        @DisplayName("앱 가동 전의 기록도 적용하라고 명시하면 적용한다")
        void run_afterAppStartOption_appliesEarlierRecords() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "57");
            clock.advance(Duration.ofMinutes(5));
            new ReplayRuns(jdbcClient).markAppStarted(clock.instant());
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(new ReplayOptions(EPOCH, false, Set.of(), false, true));

            // Then
            assertThat(applied).containsExactly("note.hide:57");
        }

        @Test
        @DisplayName("앱이 가동을 시작한 뒤에 쓴 기록은 적용한다")
        void run_recordWrittenAfterAppStart_applies() {
            // Given
            ReplayLog log = createLog("app-blue");
            new ReplayRuns(jdbcClient).markAppStarted(clock.instant());
            clock.advance(Duration.ofMinutes(5));
            write(log, "note.hide", "58");
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(applied).containsExactly("note.hide:58");
        }

        @Test
        @DisplayName("그 기간의 기록 파일이 하나도 없는 실행은 다시 적용을 끝낸 것으로 적지 않는다")
        void run_noFilesInRange_doesNotRecordCompletion() {
            // Given
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(new ReplayRuns(jdbcClient).lastCompletedAt()).isNull();
        }

        @Test
        @DisplayName("기록 파일을 읽어 깨끗하게 끝낸 실행은 끝낸 시각을 적는다")
        void run_cleanRunWithFiles_recordsCompletion() {
            // Given
            ReplayLog log = createLog("app-blue");
            write(log, "note.hide", "1");
            ReplayRunner runner = createTrackingRunner(createHandler("note.hide", record -> ReplayResult.applied()));

            // When
            runner.run(createOptions(EPOCH, false));

            // Then
            assertThat(new ReplayRuns(jdbcClient).lastCompletedAt()).isEqualTo(clock.instant());
        }

        @Test
        @DisplayName("기록 폴더가 설정되지 않았으면 실행을 거부한다")
        void run_noDirectory_throws() {
            // Given
            ReplayRunner runner = new ReplayRunner(null, List.of(), List.of(), transactionManager);

            // When & Then
            assertThatThrownBy(() -> runner.run(createOptions(EPOCH, false))).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("같은 종류에 처리기가 둘 등록되면 만들 수 없다")
        void constructor_duplicateHandlerKind_throws() {
            // Given
            ReplayHandler first = createHandler("note.hide", record -> ReplayResult.applied());
            ReplayHandler second = createHandler("note.hide", record -> ReplayResult.applied());

            // When & Then
            assertThatThrownBy(() -> createRunner(first, second)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("지금 적용하는 기록 테스트")
    class CurrentRecordTest {

        @Test
        @DisplayName("처리기는 지금 적용하는 기록을 확인할 수 있고, 적용이 실패해도 끝나면 비어 있다")
        void run_handlers_seeCurrentRecordOnlyWhileApplying() {
            // Given
            ReplayLog log = createLog("a");
            write(log, "note.hide", "1");
            write(log, "note.fail", "2");
            List<String> seen = new ArrayList<>();
            Function<ReplayRecord, ReplayResult> body = record -> {
                seen.add(ReplayContext.current()
                        .orElseThrow()
                        .kind());
                if (record.kind()
                        .equals("note.fail")) {
                    throw new IllegalStateException("적용하지 못했습니다");
                }
                return ReplayResult.applied();
            };

            // When
            createRunner(createHandler("note.hide", body), createHandler("note.fail", body))
                    .run(createOptions(EPOCH, false));

            // Then
            assertThat(seen).containsExactlyInAnyOrder("note.hide", "note.fail");
            assertThat(ReplayContext.current()).isEmpty();
        }
    }
}
