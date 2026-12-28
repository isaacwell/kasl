package dev.isaacwell.kasl.status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.status.internal.HostJobStatus;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HostJobStatusReaderTest {

    private static final String BACKUP_OK = """
            {
              "schema": 1,
              "job": "backup",
              "started_at": "2026-11-27T03:00:00+09:00",
              "finished_at": "2026-11-27T03:04:10+09:00",
              "result": "ok",
              "message": "백업 완료",
              "next_expected_by": "2026-11-28T05:00:00+09:00",
              "details": { "size_bytes": 1048576 }
            }
            """;

    @TempDir
    private Path dir;

    private void writeFile(String name, String content) throws IOException {
        Files.writeString(dir.resolve(name), content);
    }

    @Nested
    @DisplayName("read 테스트")
    class ReadTest {

        @Test
        @DisplayName("형식에 맞는 결과 파일을 읽어 결과와 시각을 돌려준다")
        void read_validFile_returnsStatus() throws IOException {
            // Given
            writeFile("backup.json", BACKUP_OK);

            // When
            Optional<HostJobStatus> status = new HostJobStatusReader(dir).read("backup");

            // Then
            assertThat(status).get()
                    .extracting(HostJobStatus::state, HostJobStatus::startedAt, HostJobStatus::message,
                            HostJobStatus::nextExpectedBy)
                    .containsExactly(HostJobState.OK, Instant.parse("2026-11-26T18:00:00Z"), "백업 완료",
                            Instant.parse("2026-11-27T20:00:00Z"));
        }

        @Test
        @DisplayName("작업별 상세를 그대로 돌려준다")
        void read_validFile_returnsDetails() throws IOException {
            // Given
            writeFile("backup.json", BACKUP_OK);

            // When
            Optional<HostJobStatus> status = new HostJobStatusReader(dir).read("backup");

            // Then
            assertThat(status).map(HostJobStatus::details)
                    .contains(Map.of("size_bytes", 1048576));
        }

        @Test
        @DisplayName("실행 중인 작업은 끝난 시각 없이 running으로 읽는다")
        void read_runningFile_returnsRunning() throws IOException {
            // Given
            writeFile("malware-scan.json", """
                    {"schema": 1, "job": "malware-scan", "started_at": "2026-11-27T01:00:00+09:00", "result": "running"}
                    """);

            // When
            Optional<HostJobStatus> status = new HostJobStatusReader(dir).read("malware-scan");

            // Then
            assertThat(status).map(HostJobStatus::state)
                    .contains(HostJobState.RUNNING);
        }

        @Test
        @DisplayName("파일이 없으면 빈 값이다")
        void read_missingFile_returnsEmpty() {
            // Given
            HostJobStatusReader reader = new HostJobStatusReader(dir);

            // When
            Optional<HostJobStatus> status = reader.read("backup");

            // Then
            assertThat(status).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"{ not json", "[]",
                "{\"schema\": 2, \"job\": \"backup\", \"started_at\": \"2026-11-27T03:00:00+09:00\", \"result\": \"running\"}",
                "{\"schema\": 1, \"job\": \"backup\", \"started_at\": \"2026-11-27T03:00:00+09:00\", \"result\": \"done\"}",
                "{\"schema\": 1, \"job\": \"backup\", \"started_at\": \"어제\", \"result\": \"running\"}",
                "{\"schema\": 1, \"job\": \"backup\", \"result\": \"running\"}",
                "{\"schema\": 1, \"job\": \"backup\", \"started_at\": \"2026-11-27T03:00:00+09:00\", \"result\": \"ok\"}",
                "{\"schema\": 1, \"job\": \"backup\", \"started_at\": \"2026-11-27T03:00:00+09:00\", \"result\": \"running\","
                        + " \"password\": \"x\"}",
                "{\"schema\": 1, \"job\": \"disk\", \"started_at\": \"2026-11-27T03:00:00+09:00\", \"result\": \"running\"}"})
        @DisplayName("JSON이 아니거나 형식 정의에 맞지 않는 파일은 예외 없이 '읽을 수 없음'으로 알린다")
        void read_invalidFile_returnsUnreadable(String content) throws IOException {
            // Given
            writeFile("backup.json", content);

            // When
            Optional<HostJobStatus> status = new HostJobStatusReader(dir).read("backup");

            // Then
            assertThat(status).map(HostJobStatus::state)
                    .contains(HostJobState.UNREADABLE);
        }

        @Test
        @DisplayName("읽을 수 없는 파일의 설명에는 파일 안의 값을 넣지 않는다")
        void read_invalidFile_doesNotEchoContent() throws IOException {
            // Given
            writeFile("backup.json", "{\"schema\": 1, \"job\": \"backup\", \"started_at\": \"010-1234-5678\","
                    + " \"result\": \"running\"}");

            // When
            Optional<HostJobStatus> status = new HostJobStatusReader(dir).read("backup");

            // Then
            assertThat(status).map(HostJobStatus::message)
                    .get()
                    .asString()
                    .doesNotContain("010-1234-5678");
        }

        @Test
        @DisplayName("작업 이름으로 폴더 밖의 파일을 가리킬 수 없다")
        void read_pathTraversalName_throws() {
            // Given
            HostJobStatusReader reader = new HostJobStatusReader(dir);

            // When & Then
            assertThatThrownBy(() -> reader.read("../secrets")).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("폴더 설정이 없으면(개발 환경) 읽을 것이 없다")
        void read_noDirectory_returnsEmpty() {
            // Given
            HostJobStatusReader reader = new HostJobStatusReader(null);

            // When
            Optional<HostJobStatus> status = reader.read("backup");

            // Then
            assertThat(status).isEmpty();
        }
    }

    @Nested
    @DisplayName("readAll 테스트")
    class ReadAllTest {

        @Test
        @DisplayName("깨진 파일이 섞여 있어도 나머지 작업의 결과를 함께 돌려준다")
        void readAll_mixedFiles_returnsAllWithUnreadableMarked() throws IOException {
            // Given
            writeFile("backup.json", BACKUP_OK);
            writeFile("disk.json", "{ broken");
            writeFile("backup.json.tmp", "쓰는 중");

            // When
            List<HostJobStatus> statuses = new HostJobStatusReader(dir).readAll();

            // Then
            assertThat(statuses).extracting(HostJobStatus::job, HostJobStatus::state)
                    .containsExactly(tuple("backup", HostJobState.OK), tuple("disk", HostJobState.UNREADABLE));
        }
    }

    @Nested
    @DisplayName("isOverdue 테스트")
    class IsOverdueTest {

        @Test
        @DisplayName("다음 결과가 나와야 하는 시각이 지나면 지연이다")
        void isOverdue_afterNextExpectedBy_isTrue() throws IOException {
            // Given
            writeFile("backup.json", BACKUP_OK);
            HostJobStatus status = new HostJobStatusReader(dir).read("backup")
                    .orElseThrow();

            // When
            boolean overdue = status.isOverdue(Instant.parse("2026-11-27T20:00:01Z"));

            // Then
            assertThat(overdue).isTrue();
        }

        @Test
        @DisplayName("그 시각이 지나기 전에는 지연이 아니다")
        void isOverdue_beforeNextExpectedBy_isFalse() throws IOException {
            // Given
            writeFile("backup.json", BACKUP_OK);
            HostJobStatus status = new HostJobStatusReader(dir).read("backup")
                    .orElseThrow();

            // When
            boolean overdue = status.isOverdue(Instant.parse("2026-11-27T19:59:59Z"));

            // Then
            assertThat(overdue).isFalse();
        }

        @Test
        @DisplayName("성공한 작업도 지연되면 알릴 일이 된다")
        void needsAttention_okButOverdue_isTrue() throws IOException {
            // Given
            writeFile("backup.json", BACKUP_OK);
            HostJobStatus status = new HostJobStatusReader(dir).read("backup")
                    .orElseThrow();

            // When
            boolean attention = status.needsAttention(Instant.parse("2026-11-29T00:00:00Z"));

            // Then
            assertThat(attention).isTrue();
        }

        @Test
        @DisplayName("읽을 수 없는 파일은 그 자체로 알릴 일이다")
        void needsAttention_unreadable_isTrue() {
            // Given
            HostJobStatus status = HostJobStatus.unreadable("backup", "JSON이 아닙니다");

            // When
            boolean attention = status.needsAttention(Instant.parse("2026-11-27T00:00:00Z"));

            // Then
            assertThat(attention).isTrue();
        }
    }
}
