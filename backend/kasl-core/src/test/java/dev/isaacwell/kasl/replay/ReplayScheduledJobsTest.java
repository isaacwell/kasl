package dev.isaacwell.kasl.replay;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.replay.internal.ReplayFiles;
import dev.isaacwell.kasl.replay.internal.ReplayScheduledJobs;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReplayScheduledJobsTest {

    @TempDir
    private Path dir;

    private Path createFile(String name) throws IOException {
        return Files.createFile(dir.resolve(name));
    }

    private List<String> listFileNames() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(file -> file.getFileName()
                    .toString())
                    .sorted()
                    .toList();
        }
    }

    @Nested
    @DisplayName("cleanUp 테스트")
    class CleanUpTest {

        @Test
        @DisplayName("60일보다 오래된 날짜의 기록 파일만 지운다")
        void cleanUp_filesOlderThanRetention_deletesOnlyThose() throws IOException {
            // Given
            LocalDate today = LocalDate.of(2026, 1, 1);
            createFile(ReplayFiles.fileName(today.minusDays(61), "app-blue-1"));
            createFile(ReplayFiles.fileName(today.minusDays(60), "app-blue-1"));
            createFile(ReplayFiles.fileName(today, "app-blue-1"));
            ReplayScheduledJobs jobs = new ReplayScheduledJobs(dir, 60, new MutableClock());

            // When
            jobs.cleanUp();

            // Then
            assertThat(listFileNames()).containsExactly(ReplayFiles.fileName(today.minusDays(60), "app-blue-1"),
                    ReplayFiles.fileName(today, "app-blue-1"));
        }

        @Test
        @DisplayName("외부 DB의 백업이 90일 남으면 90일 전의 기록까지 남기고 그보다 오래된 것만 지운다")
        void cleanUp_longerKeepDays_keepsRecordsForOldestBackup() throws IOException {
            // Given
            LocalDate today = LocalDate.of(2026, 1, 1);
            createFile(ReplayFiles.fileName(today.minusDays(91), "app-blue-1"));
            createFile(ReplayFiles.fileName(today.minusDays(90), "app-blue-1"));
            createFile(ReplayFiles.fileName(today.minusDays(61), "app-blue-1"));
            ReplayScheduledJobs jobs = new ReplayScheduledJobs(dir, 90, new MutableClock());

            // When
            jobs.cleanUp();

            // Then
            assertThat(listFileNames()).containsExactly(ReplayFiles.fileName(today.minusDays(90), "app-blue-1"),
                    ReplayFiles.fileName(today.minusDays(61), "app-blue-1"));
        }

        @Test
        @DisplayName("기록 파일이 아닌 파일은 오래됐어도 건드리지 않는다")
        void cleanUp_unrelatedFile_keepsIt() throws IOException {
            // Given
            createFile("replay-20200101-notes.txt");
            createFile("uploaded.marker");
            ReplayScheduledJobs jobs = new ReplayScheduledJobs(dir, 60, new MutableClock());

            // When
            jobs.cleanUp();

            // Then
            assertThat(listFileNames()).containsExactly("replay-20200101-notes.txt", "uploaded.marker");
        }

        @Test
        @DisplayName("폴더가 설정되지 않은 개발 환경에서는 아무것도 하지 않는다")
        void cleanUp_noDirectory_doesNothing() throws IOException {
            // Given
            createFile(ReplayFiles.fileName(LocalDate.of(2020, 1, 1), "app-blue-1"));
            ReplayScheduledJobs jobs = new ReplayScheduledJobs(null, 60, new MutableClock());

            // When
            jobs.cleanUp();

            // Then
            assertThat(listFileNames()).hasSize(1);
        }
    }
}
