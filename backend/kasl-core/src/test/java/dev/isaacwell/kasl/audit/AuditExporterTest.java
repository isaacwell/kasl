package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.audit.internal.AuditExporter;
import dev.isaacwell.kasl.audit.internal.AuditSeal;
import dev.isaacwell.kasl.audit.internal.AuditSealMismatchException;
import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@KaslIntegrationTest(classes = TestApplication.class)
class AuditExporterTest {

    @Autowired
    private AuditSeals seals;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path exportDir;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AuditExporter createExporter() {
        return new AuditExporter(jdbcClient, seals, clock, "kasltest", exportDir);
    }

    private AuditSeal createSealWithRows(int rows) {
        for (int index = 1; index <= rows; index++) {
            auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                    .target("setting", "k" + index, "한글 이름")
                    .detail("after", index)
                    .build());
        }
        return seals.seal()
                .orElseThrow();
    }

    /** 봉인한 뒤 기록의 내용을 고친다(행 수는 그대로다). app 계정은 할 수 없는 일이라 DB 관리자 연결로 한다. */
    private static void tamper(long id) {
        JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("UPDATE kasl_audit.audit_log SET target_label = '고친 이름' WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 봉인 값 불일치로 끝나는 실행. 불일치 예외는 이 테스트들이 보려는 결과가 아니라 삼킨다. */
    private static void runExpectingMismatch(Runnable action) {
        try {
            action.run();
        } catch (AuditSealMismatchException expected) {
            // 불일치를 알린 뒤 던지는 것이 정상이다
        }
    }

    private static Map<String, Object> readManifest(Path manifest) throws IOException {
        return Json.readObject(Files.readString(manifest));
    }

    private List<String> listFileNames() throws IOException {
        try (Stream<Path> files = Files.list(exportDir)) {
            return files.map(file -> file.getFileName()
                    .toString())
                    .sorted()
                    .toList();
        }
    }

    private static String sha256Hex(Path file) throws IOException {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Nested
    @DisplayName("exportPending 테스트")
    class ExportPendingTest {

        @Test
        @DisplayName("봉인 하나마다 기록 파일과 목록 파일을 쓰고 임시 파일은 남기지 않는다")
        void exportPending_oneSeal_writesDataAndManifestOnly() throws IOException {
            // Given
            AuditSeal seal = createSealWithRows(2);
            String baseName = AuditExporter.baseName(seal);

            // When
            createExporter().exportPending();

            // Then
            assertThat(listFileNames()).containsExactly(baseName + ".jsonl", baseName + ".manifest.json");
        }

        @Test
        @DisplayName("목록 파일의 파일 해시는 기록 파일의 실제 SHA-256과 같다")
        void exportPending_oneSeal_manifestHashMatchesDataFile() throws IOException {
            // Given
            AuditSeal seal = createSealWithRows(3);

            // When
            Path manifest = createExporter().exportPending()
                    .get(0);

            // Then
            Path data = exportDir.resolve(AuditExporter.baseName(seal) + ".jsonl");
            assertThat(readManifest(manifest)).containsEntry("file_sha256", sha256Hex(data));
        }

        @Test
        @DisplayName("목록 파일에 봉인 순번, id 범위, 행 수, 봉인 값, 사이트 코드가 봉인과 같게 적힌다")
        void exportPending_oneSeal_manifestDescribesSeal() throws IOException {
            // Given
            AuditSeal seal = createSealWithRows(3);

            // When
            Path manifest = createExporter().exportPending()
                    .get(0);

            // Then
            assertThat(readManifest(manifest)).containsEntry("schema", 1)
                    .containsEntry("site", "kasltest")
                    .containsEntry("seal_seq", (int) seal.seq())
                    .containsEntry("from_id", 1)
                    .containsEntry("to_id", 3)
                    .containsEntry("row_count", 3)
                    .containsEntry("seal_hash", seal.hash())
                    .containsEntry("seal_format_version", 1)
                    .containsEntry("file", AuditExporter.baseName(seal) + ".jsonl")
                    .containsEntry("exported_at", MutableClock.INITIAL.toString());
        }

        @Test
        @DisplayName("기록 파일은 한 줄에 한 행씩 id 순서의 JSON이다")
        void exportPending_oneSeal_dataFileHasOneJsonLinePerRow() throws IOException {
            // Given
            AuditSeal seal = createSealWithRows(3);

            // When
            createExporter().exportPending();

            // Then
            List<String> lines = Files.readAllLines(exportDir.resolve(AuditExporter.baseName(seal) + ".jsonl"));
            assertThat(lines).extracting(line -> Json.readObject(line)
                    .get("id"),
                    line -> Json.readObject(line)
                            .get("target_label"),
                    line -> Json.readObject(line)
                            .get("detail"))
                    .containsExactly(tuple(1, "한글 이름", Map.of("after", 1)),
                            tuple(2, "한글 이름", Map.of("after", 2)),
                            tuple(3, "한글 이름", Map.of("after", 3)));
        }

        @Test
        @DisplayName("이미 내보낸 봉인은 다시 쓰지 않는다")
        void exportPending_alreadyExported_writesNothing() {
            // Given
            createSealWithRows(2);
            AuditExporter exporter = createExporter();
            exporter.exportPending();

            // When
            List<Path> second = exporter.exportPending();

            // Then
            assertThat(second).isEmpty();
        }

        @Test
        @DisplayName("내보내지 않은 봉인이 여러 개면 순번 순서로 모두 내보낸다")
        void exportPending_twoPendingSeals_exportsBothInOrder() {
            // Given
            AuditSeal first = createSealWithRows(1);
            AuditSeal second = createSealWithRows(1);

            // When
            List<Path> written = createExporter().exportPending();

            // Then
            assertThat(written).extracting(path -> path.getFileName()
                    .toString())
                    .containsExactly(AuditExporter.baseName(first) + ".manifest.json",
                            AuditExporter.baseName(second) + ".manifest.json");
        }

        @Test
        @DisplayName("봉인 뒤 행이 지워져 행 수가 다르면 내보내지 않고 실패한다")
        void exportPending_rowDeletedAfterSeal_throws() {
            // Given
            createSealWithRows(2);
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("DELETE FROM kasl_audit.audit_log WHERE id = 1")
                    .update();

            // When & Then
            assertThatThrownBy(() -> createExporter().exportPending()).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("봉인 뒤 기록의 내용이 고쳐졌으면(행 수는 같다) 그 봉인을 내보내지 않는다")
        void exportPending_rowAlteredAfterSeal_doesNotExport() throws IOException {
            // Given
            createSealWithRows(2);
            tamper(1);

            // When
            Throwable thrown = catchThrowable(() -> createExporter().exportPending());

            // Then
            assertThat(thrown).isInstanceOf(AuditSealMismatchException.class);
            assertThat(listFileNames()).noneMatch(name -> name.endsWith(".jsonl") || name.endsWith(".manifest.json"));
        }

        @Test
        @DisplayName("값이 맞지 않는 봉인이 있어도 다른 봉인은 내보낸다")
        void exportPending_oneSealAltered_exportsOtherSeals() throws IOException {
            // Given
            createSealWithRows(2);
            AuditSeal second = createSealWithRows(1);
            tamper(1);

            // When
            runExpectingMismatch(() -> createExporter().exportPending());

            // Then
            assertThat(listFileNames()).contains(AuditExporter.baseName(second) + ".manifest.json");
        }

        @Test
        @DisplayName("값이 맞지 않는 봉인은 처음 봤을 때만 새로 알릴 것으로 나온다")
        void exportPending_mismatchSeenAgain_isNotNewTwice() {
            // Given
            AuditSeal seal = createSealWithRows(2);
            tamper(1);
            runExpectingMismatch(() -> createExporter().exportPending());

            // When
            Throwable second = catchThrowable(() -> createExporter().exportPending());

            // Then
            assertThat(second).isInstanceOfSatisfying(AuditSealMismatchException.class,
                    mismatch -> assertThat(List.of(mismatch.seqs(), mismatch.newSeqs()))
                            .containsExactly(List.of(seal.seq()), List.of()));
        }

        @Test
        @DisplayName("내보낼 폴더가 설정되지 않은 개발 환경에서는 아무것도 쓰지 않는다")
        void exportPending_noExportDir_returnsEmpty() {
            // Given
            createSealWithRows(1);
            AuditExporter exporter = new AuditExporter(jdbcClient, seals, clock, "kasltest", null);

            // When
            List<Path> written = exporter.exportPending();

            // Then
            assertThat(written).isEmpty();
        }
    }
}
