package dev.isaacwell.kasl.replay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.TestNote;
import dev.isaacwell.kasl.core.TestNoteRepository;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@KaslIntegrationTest(classes = TestApplication.class)
class ReplayLogTest {

    private static final ReplayTarget TARGET = new ReplayTarget("admin", "7");

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TestNoteRepository noteRepository;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path dir;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private ReplayLog createLog(String instanceId) {
        return new ReplayLog(clock, dir, instanceId, entityManager);
    }

    private TransactionTemplate createTransaction() {
        return new TransactionTemplate(transactionManager);
    }

    private List<Path> listFiles() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.sorted()
                    .toList();
        }
    }

    private List<Map<String, Object>> readAllLines() throws IOException {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (Path file : listFiles()) {
            for (String line : Files.readAllLines(file)) {
                lines.add(Json.readObject(line));
            }
        }
        return lines;
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("트랜잭션이 커밋되면 종류, 대상, 값, 시각, 순번을 담은 JSON 한 줄이 파일에 남는다")
        void record_transactionCommitted_writesJsonLine() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");

            // When
            createTransaction().executeWithoutResult(
                    status -> log.record("ip-rule.block", new ReplayTarget("ip-rule", "3"), Map.of("cidr",
                            "203.0.113.0/24")));

            // Then
            Map<String, Object> line = readAllLines().get(0);
            assertThat(line).containsEntry("v", 1)
                    .containsEntry("at", MutableClock.INITIAL.toString())
                    .containsEntry("writer", log.writerId())
                    .containsEntry("seq", 1)
                    .containsEntry("kind", "ip-rule.block")
                    .containsEntry("target", Map.of("type", "ip-rule", "id", "3"))
                    .containsEntry("payload", Map.of("cidr", "203.0.113.0/24"))
                    .containsKey("tx");
        }

        @Test
        @DisplayName("기록을 부른 직후, 커밋 전에는 아직 파일에 쓰지 않는다")
        void record_beforeCommitPhase_nothingWrittenYet() {
            // Given
            ReplayLog log = createLog("app-blue");

            // When
            Integer filesInsideTransaction = createTransaction().execute(status -> {
                log.record("account.suspend", TARGET, Map.of());
                try {
                    return listFiles().size();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });

            // Then
            assertThat(filesInsideTransaction).isZero();
        }

        @Test
        @DisplayName("DB 커밋이 끝나기 전(커밋 직전 단계)에 이미 줄이 파일에 있다")
        void record_atBeforeCompletion_lineAlreadyOnDisk() {
            // Given
            ReplayLog log = createLog("app-blue");
            List<Integer> linesSeenBeforeCompletion = new ArrayList<>();

            // When
            createTransaction().executeWithoutResult(status -> {
                log.record("account.suspend", TARGET, Map.of());
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                    @Override
                    public void beforeCompletion() {
                        try {
                            linesSeenBeforeCompletion.add(readAllLines().size());
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                });
            });

            // Then
            assertThat(linesSeenBeforeCompletion).containsExactly(1);
        }

        @Test
        @DisplayName("롤백된 트랜잭션은 줄을 남기지 않는다")
        void record_transactionRolledBack_writesNothing() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");

            // When
            createTransaction().executeWithoutResult(status -> {
                log.record("account.suspend", TARGET, Map.of());
                status.setRollbackOnly();
            });

            // Then
            assertThat(listFiles()).isEmpty();
        }

        @Test
        @DisplayName("파일에 쓸 수 없으면 커밋하지 않고 예외로 작업을 실패시킨다")
        void record_directoryNotWritable_throwsAtCommit() throws IOException {
            // Given
            Path notDirectory = Files.createFile(dir.resolve("not-a-directory"));
            ReplayLog log = new ReplayLog(clock, notDirectory, "app-blue", entityManager);

            // When & Then
            assertThatThrownBy(() -> createTransaction().executeWithoutResult(status -> {
                noteRepository.save(new TestNote("지울 글"));
                log.record("account.suspend", TARGET, Map.of());
            })).isInstanceOf(ReplayLogWriteException.class);
        }

        @Test
        @DisplayName("파일에 쓸 수 없으면 같은 트랜잭션의 DB 변경도 되돌려진다")
        void record_directoryNotWritable_rollsBackDatabaseChange() throws IOException {
            // Given
            Path notDirectory = Files.createFile(dir.resolve("not-a-directory"));
            ReplayLog log = new ReplayLog(clock, notDirectory, "app-blue", entityManager);

            // When
            try {
                createTransaction().executeWithoutResult(status -> {
                    noteRepository.save(new TestNote("지울 글"));
                    log.record("account.suspend", TARGET, Map.of());
                });
            } catch (ReplayLogWriteException e) {
                // 기대한 실패
            }

            // Then
            assertThat(noteRepository.count()).isZero();
        }

        @Test
        @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows의 폴더 읽기 전용 속성은 폴더 안의 파일 쓰기를 막지 않아 쓰기 실패를 만들 수 없습니다. "
                + "운영 서버(리눅스)의 동작이라 리눅스에서 확인합니다")
        @DisplayName("쓰기 권한이 없는 폴더여도 작업이 실패하고 DB 변경이 되돌려진다")
        void record_readOnlyDirectory_rollsBackDatabaseChange() {
            // Given
            ReplayLog log = createLog("app-blue");
            assertThat(dir.toFile()
                    .setWritable(false)).isTrue();

            // When
            try {
                createTransaction().executeWithoutResult(status -> {
                    noteRepository.save(new TestNote("지울 글"));
                    log.record("account.suspend", TARGET, Map.of());
                });
            } catch (ReplayLogWriteException e) {
                // 기대한 실패
            } finally {
                dir.toFile()
                        .setWritable(true);
            }

            // Then
            assertThat(noteRepository.count()).isZero();
        }

        @Test
        @DisplayName("트랜잭션 밖에서 부르면 거부한다")
        void record_withoutTransaction_throws() {
            // Given
            ReplayLog log = createLog("app-blue");

            // When & Then
            assertThatThrownBy(() -> log.record("account.suspend", TARGET, Map.of()))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("폴더가 설정되지 않은 개발 환경에서는 기록을 건너뛰고 작업은 그대로 커밋된다")
        void record_noDirectory_skipsAndCommits() {
            // Given
            ReplayLog log = new ReplayLog(clock, null, "app-blue", entityManager);

            // When
            createTransaction().executeWithoutResult(status -> {
                noteRepository.save(new TestNote("지울 글"));
                log.record("account.suspend", TARGET, Map.of());
            });

            // Then
            assertThat(noteRepository.count()).isEqualTo(1);
        }

        @Test
        @DisplayName("앱 인스턴스마다 다른 파일에 쓴다")
        void record_twoInstances_writeSeparateFiles() throws IOException {
            // Given
            ReplayLog blue = createLog("app-blue");
            ReplayLog green = createLog("app-green");

            // When
            createTransaction().executeWithoutResult(status -> blue.record("account.suspend", TARGET, Map.of()));
            createTransaction().executeWithoutResult(status -> green.record("account.suspend", TARGET, Map.of()));

            // Then
            assertThat(listFiles()).extracting(file -> file.getFileName()
                    .toString())
                    .containsExactly("replay-20260101-" + blue.writerId() + ".jsonl",
                            "replay-20260101-" + green.writerId() + ".jsonl");
        }

        @Test
        @DisplayName("날짜가 바뀌면 새 파일에 쓴다")
        void record_nextDay_writesNewFile() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");
            createTransaction().executeWithoutResult(status -> log.record("account.suspend", TARGET, Map.of()));
            clock.advance(Duration.ofDays(1));

            // When
            createTransaction().executeWithoutResult(status -> log.record("account.suspend", TARGET, Map.of()));

            // Then
            assertThat(listFiles()).hasSize(2);
        }

        @Test
        @DisplayName("커밋 직전에 정하는 값은 기록을 등록한 뒤의 변경을 반영하고, 계산하지 못하면 줄을 남기지 않고 되돌린다")
        void record_suppliedPayload_isComputedBeforeCommit() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");
            List<Integer> counter = new ArrayList<>(List.of(1));

            // When
            createTransaction().executeWithoutResult(status -> {
                log.record("sample.mark", TARGET, () -> Map.of("mark", counter.size()));
                counter.add(2);
            });
            assertThatThrownBy(() -> createTransaction().executeWithoutResult(status -> log.record("sample.mark",
                    TARGET, () -> {
                        throw new IllegalStateException("계산 실패");
                    }))).isInstanceOf(IllegalStateException.class);

            // Then
            assertThat(readAllLines()).singleElement()
                    .satisfies(line -> assertThat(line).containsEntry("payload", Map.of("mark", 2)));
        }

        @Test
        @DisplayName("지정한 시각부터의 기록을 다른 인스턴스의 것까지 읽고, 폴더가 없으면 비어 있다")
        void readSince_twoWriters_returnsRecordsInRange() {
            // Given
            ReplayLog blue = createLog("app-blue");
            createTransaction().executeWithoutResult(status -> blue.record("sample.old", TARGET, Map.of()));
            clock.advance(Duration.ofHours(1));
            Instant since = clock.instant();
            createTransaction().executeWithoutResult(status -> blue.record("sample.blue", TARGET, Map.of()));
            clock.advance(Duration.ofMinutes(1));
            ReplayLog green = createLog("app-green");
            createTransaction().executeWithoutResult(status -> green.record("sample.green", TARGET, Map.of()));

            // When
            List<ReplayRecord> found = blue.readSince(since);

            // Then
            assertThat(found).extracting(ReplayRecord::kind)
                    .containsExactly("sample.blue", "sample.green");
            assertThat(new ReplayLog(clock, null, "app", null).readSince(since)).isEmpty();
        }

        @Test
        @DisplayName("한 트랜잭션의 여러 기록은 같은 트랜잭션 표시와 이어지는 순번으로 남는다")
        void record_twoRecordsInOneTransaction_shareTxAndIncrementSeq() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");

            // When
            createTransaction().executeWithoutResult(status -> {
                log.record("account.suspend", TARGET, Map.of());
                log.record("passkey.delete", TARGET, Map.of());
            });

            // Then
            List<Map<String, Object>> lines = readAllLines();
            assertThat(lines).extracting(line -> line.get("seq"))
                    .containsExactly(1, 2);
            assertThat(lines.get(0)
                    .get("tx")).isEqualTo(lines.get(1)
                            .get("tx"));
        }

        @Test
        @DisplayName("쓰기 전에 JPA 변경을 DB로 내보내므로, 그때 실패하는 트랜잭션(동시 수정)은 줄을 남기지 않는다")
        void record_flushFailsBeforeWrite_writesNothing() throws IOException {
            // Given
            ReplayLog log = createLog("app-blue");
            Long noteId = noteRepository.saveAndFlush(new TestNote("제목"))
                    .getId();

            // When
            try {
                createTransaction().executeWithoutResult(status -> {
                    TestNote note = noteRepository.findById(Objects.requireNonNull(noteId))
                            .orElseThrow();
                    JdbcClient.create(KaslPostgres.shared()
                            .database()
                            .superuserDataSource())
                            .sql("UPDATE site.test_note SET version = version + 1")
                            .update();
                    note.changeTitle("숨김");
                    log.record("note.hide", TARGET, Map.of());
                });
            } catch (OptimisticLockingFailureException e) {
                // 기대한 실패: 다른 사람이 먼저 고쳤다
            }

            // Then
            assertThat(listFiles()).isEmpty();
        }
    }
}
