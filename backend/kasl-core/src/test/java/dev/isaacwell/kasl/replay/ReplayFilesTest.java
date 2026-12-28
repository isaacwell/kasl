package dev.isaacwell.kasl.replay;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.replay.internal.ReplayFiles;
import dev.isaacwell.kasl.replay.internal.ReplayFiles.Batch;
import dev.isaacwell.kasl.serverscript.ServerScripts;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 기록 파일의 이름 규칙과 읽기. DB가 필요 없는 부분만 본다.
 */
class ReplayFilesTest {

    private static final Instant EPOCH = Instant.EPOCH;

    @TempDir
    private Path dir;

    private final MutableClock clock = new MutableClock();

    /** DB 없이 커밋 직전 동기화만 돌리는 트랜잭션 관리자. */
    private static AbstractPlatformTransactionManager createTransactionManager() {
        return new AbstractPlatformTransactionManager() {

            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
            }

            @Override
            protected void doCommit(DefaultTransactionStatus status) {
            }

            @Override
            protected void doRollback(DefaultTransactionStatus status) {
            }
        };
    }

    /** 앱이 쓰는 것과 같은 코드로 기록 한 줄을 쓴다. */
    private void write(ReplayLog log, String kind, String targetId) {
        new TransactionTemplate(createTransactionManager())
                .executeWithoutResult(status -> log.record(kind, new ReplayTarget("note", targetId), Map.of()));
    }

    private ReplayLog createLog(Path directory, String instanceId) {
        return new ReplayLog(clock, directory, instanceId, null);
    }

    private static String createLine(String writer, long seq, String targetId) {
        return "{\"v\":1,\"at\":\"2026-01-01T00:00:00Z\",\"writer\":\"" + writer + "\",\"seq\":" + seq
                + ",\"kind\":\"note.hide\",\"target\":{\"type\":\"note\",\"id\":\"" + targetId + "\"},\"tx\":\""
                + writer
                + "-1\",\"payload\":{}}\n";
    }

    /**
     * 실제 올리기 스크립트를 가짜 rclone(로컬 폴더로 복사)으로 돌린다. 객체 이름은 스크립트가 만든 그대로다. 서버 스크립트라 리눅스 호스트가 아니면 건너뛴다({@link ServerScripts}).
     *
     * @return 감사 버킷의 {@code replay/<사이트>} 자리에 해당하는 폴더
     */
    private Path upload(Path replayDir, Path work) throws IOException, InterruptedException {
        ProcessBuilder builder = ServerScripts.sh("infra/server/container/audit-upload.sh");
        Path bin = Files.createDirectories(work.resolve("bin"));
        Path remote = Files.createDirectories(work.resolve("remote"));
        Path fake = bin.resolve("rclone");
        if (!Files.exists(fake)) {
            Files.writeString(fake,
                    """
                            #!/bin/sh
                            # 가짜 rclone: copyto <파일> r2:<버킷>/<경로> 만 로컬 폴더로 옮긴다. 이미 있는 객체는 덮어쓰지 않는다(--immutable)
                            while [ $# -gt 0 ]; do
                                case "$1" in
                                    copyto) mode=copyto ;;
                                    copy | check) mode=other ;;
                                    --retries | --low-level-retries | --stats | --log-level | --include | --exclude | --min-age | --match) shift ;;
                                    --*) ;;
                                    *) if [ -z "${src:-}" ]; then src="$1"; else dst="$1"; fi ;;
                                esac
                                shift
                            done
                            [ "$mode" = copyto ] || exit 0
                            target="$FAKE_REMOTE/${dst#r2:}"
                            [ ! -e "$target" ] || exit 1
                            mkdir -p "$(dirname "$target")"
                            cp "$src" "$target"
                            """);
            Files.setPosixFilePermissions(fake, PosixFilePermissions.fromString("rwx------"));
        }
        Path data = Files.createDirectories(work.resolve("data"));
        Path link = data.resolve("replay");
        if (!Files.exists(link)) {
            Files.createSymbolicLink(link, replayDir);
        }
        Path secrets = Files.createDirectories(work.resolve("secrets"));
        Files.writeString(secrets.resolve("r2-access-key-id"), "test-key-id\n");
        Files.writeString(secrets.resolve("r2-secret-access-key"), "test-key\n");
        Map<String, String> env = builder.environment();
        env.put("PATH", bin + ":" + env.get("PATH"));
        env.put("FAKE_REMOTE", remote.toString());
        env.put("KASL_SITE", "demo");
        env.put("KASL_R2_BUCKET", "audit");
        env.put("KASL_R2_ENDPOINT", "https://r2.invalid");
        env.put("KASL_UPLOAD_DATA_DIR", data.toString());
        env.put("KASL_UPLOAD_STATE_DIR", Files.createDirectories(work.resolve("state"))
                .toString());
        env.put("KASL_UPLOAD_SECRETS_DIR", secrets.toString());
        env.put("KASL_UPLOAD_TMP_DIR", Files.createDirectories(work.resolve("tmp"))
                .toString());
        builder.redirectErrorStream(true);
        builder.redirectOutput(work.resolve("upload.log")
                .toFile());
        Process process = builder.start();
        assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
        assertThat(process.exitValue()).as(Files.readString(work.resolve("upload.log")))
                .isZero();
        return remote.resolve("audit/replay/demo");
    }

    private static void copyTree(Path from, Path to) throws IOException {
        // repo-walk-allowed: 이 테스트의 임시 폴더
        try (Stream<Path> paths = Files.walk(from)) {
            for (Path path : paths.toList()) {
                Path target = to.resolve(from.relativize(path)
                        .toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(path, target);
                }
            }
        }
    }

    @Nested
    @DisplayName("read 테스트")
    class ReadTest {

        @Test
        @DisplayName("올리기 스크립트가 올린 모양 그대로 내려받은 폴더에서 서버가 쓴 기록을 모두 순서대로 읽는다")
        void read_downloadedAsUploaded_readsAllRecords(@TempDir Path server, @TempDir Path work)
                throws IOException, InterruptedException {
            // Given: 서버의 앱이 기록을 쓰고, 올리기가 두 번 돌았다(두 번째는 늘어난 줄만 새 객체로)
            ReplayLog log = createLog(server, "app-blue");
            write(log, "note.hide", "1");
            clock.advance(Duration.ofSeconds(1));
            write(log, "note.hide", "2");
            upload(server, work);
            clock.advance(Duration.ofSeconds(1));
            write(log, "note.hide", "3");
            Path remote = upload(server, work);
            log.destroy();
            // 서버를 잃었다. 감사 버킷의 replay/를 그대로 새 서버의 기록 폴더에 내려받는다
            copyTree(remote, dir);

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(batch.records()).extracting(record -> record.target()
                    .id())
                    .containsExactly("1", "2", "3");
        }

        @Test
        @DisplayName("올린 모양 그대로 내려받은 폴더에는 읽지 못한 것이 없다")
        void read_downloadedAsUploaded_reportsNothingUnreadable(@TempDir Path server, @TempDir Path work)
                throws IOException, InterruptedException {
            // Given
            ReplayLog log = createLog(server, "app-blue");
            write(log, "note.hide", "1");
            Path remote = upload(server, work);
            log.destroy();
            copyTree(remote, dir);

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(List.of(batch.unreadable(), batch.tornLines(), List.of(batch.filesInRange())))
                    .containsExactly(List.of(), List.of(), List.of(1));
        }

        @Test
        @DisplayName("서버에 남은 파일과 내려받은 조각에 같은 기록이 있으면 한 번만 읽는다")
        void read_localFileAndDownloadedSlices_readsEachRecordOnce(@TempDir Path work)
                throws IOException, InterruptedException {
            // Given
            ReplayLog log = createLog(dir, "app-blue");
            write(log, "note.hide", "1");
            write(log, "note.hide", "2");
            Path remote = upload(dir, work);
            log.destroy();
            copyTree(remote, dir);

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(batch.records()).extracting(ReplayRecord::seq)
                    .containsExactly(1L, 2L);
        }

        @Test
        @DisplayName("이름이 규칙에 맞지 않는 jsonl 파일은 조용히 넘기지 않고 읽지 못한 것으로 알린다")
        void read_unrecognizedFileName_reportsUnreadable() throws IOException {
            // Given
            Files.writeString(dir.resolve("downloaded-replay.jsonl"), createLine("app-blue-x", 1, "1"));

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(batch.unreadable()).containsExactly("downloaded-replay.jsonl");
        }

        @Test
        @DisplayName("날짜 폴더가 아닌 하위 폴더는 읽지 못한 것으로 알린다")
        void read_unrecognizedSubfolder_reportsUnreadable() throws IOException {
            // Given
            Path nested = Files.createDirectories(dir.resolve("replay"));
            Files.writeString(nested.resolve("replay-20260101-app-blue-x.jsonl"), createLine("app-blue-x", 1, "1"));

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(batch.unreadable()).containsExactly("replay/");
        }

        @Test
        @DisplayName("날짜 폴더 안의 조각 이름이 아닌 파일은 읽지 못한 것으로 알린다")
        void read_unrecognizedFileInDateFolder_reportsUnreadable() throws IOException {
            // Given
            Path folder = Files.createDirectories(dir.resolve("2026-01-01"));
            Files.writeString(folder.resolve("notes.jsonl"), createLine("app-blue-x", 1, "1"));

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(batch.unreadable()).containsExactly("2026-01-01/notes.jsonl");
        }

        @Test
        @DisplayName("시작 시각의 날짜부터의 기록 파일이 하나도 없으면 범위 안 파일 수가 0이다")
        void read_noFilesSinceDate_reportsZeroFilesInRange() throws IOException {
            // Given
            Files.writeString(dir.resolve(ReplayFiles.fileName(LocalDate.of(2026, 1, 1), "app-blue-x")),
                    createLine("app-blue-x", 1, "1"));

            // When
            Batch batch = ReplayFiles.read(dir, Instant.parse("2026-03-01T00:00:00Z"));

            // Then
            assertThat(batch.filesInRange()).isZero();
        }

        @Test
        @DisplayName("잘린 다바이트 문자로 끝나는 파일은 그 줄만 끊긴 줄로 알리고 앞의 기록은 읽는다")
        void read_fileEndingInTruncatedMultibyteCharacter_readsEarlierLines() throws IOException {
            // Given
            Path file = dir.resolve(ReplayFiles.fileName(LocalDate.of(2026, 1, 1), "app-blue-x"));
            Files.writeString(file, createLine("app-blue-x", 1, "1"));
            byte[] korean = "{\"v\":1,\"kind\":\"한".getBytes(StandardCharsets.UTF_8);
            Files.write(file, Arrays.copyOf(korean, korean.length - 1), StandardOpenOption.APPEND);

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(List.of(batch.records()
                    .size(), batch.tornLines(), batch.unreadable()))
                    .containsExactly(1, List.of(file.getFileName() + ":2"), List.of());
        }

        @Test
        @DisplayName("파일 가운데의 깨진 줄은 읽지 못한 것으로 알리고 뒤의 기록은 계속 읽는다")
        void read_brokenLineInMiddle_reportsUnreadableAndReadsRest() throws IOException {
            // Given
            Path file = dir.resolve(ReplayFiles.fileName(LocalDate.of(2026, 1, 1), "app-blue-x"));
            Files.writeString(file, createLine("app-blue-x", 1, "1"));
            Files.write(file, new byte[]{'{', (byte) 0xED, (byte) 0x95, '\n'}, StandardOpenOption.APPEND);
            Files.writeString(file, createLine("app-blue-x", 3, "3"), StandardOpenOption.APPEND);

            // When
            Batch batch = ReplayFiles.read(dir, EPOCH);

            // Then
            assertThat(List.of(batch.records()
                    .size(), batch.unreadable()))
                    .containsExactly(2, List.of(file.getFileName() + ":2"));
        }
    }

    @Nested
    @DisplayName("deleteOlderThan 테스트")
    class DeleteOlderThanTest {

        @Test
        @DisplayName("복원 때 내려받아 둔 날짜 폴더도 보관 기간이 지나면 지운다")
        void deleteOlderThan_oldDownloadedFolder_deletesIt() throws IOException {
            // Given
            Path old = Files.createDirectories(dir.resolve("2025-01-01"));
            Files.writeString(old.resolve("010203-000001-replay-20250101-app-blue-x.jsonl"), "");
            Path recent = Files.createDirectories(dir.resolve("2026-01-01"));
            Files.writeString(recent.resolve("010203-000001-replay-20260101-app-blue-x.jsonl"), "");

            // When
            ReplayFiles.deleteOlderThan(dir, LocalDate.of(2025, 12, 1));

            // Then
            try (Stream<Path> entries = Files.list(dir)) {
                assertThat(entries.map(path -> path.getFileName()
                        .toString())).containsExactly("2026-01-01");
            }
        }
    }
}
