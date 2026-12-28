package dev.isaacwell.kasl.infra.deploy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.luben.zstd.ZstdInputStream;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/** zstd-jni의 네이티브 라이브러리를 푸는 폴더와 앞선 실행이 남긴 것의 정리. */
class ZstdStreamsTest {

    private static final Instant NOW = Instant.parse("2026-12-18T00:00:00Z");

    private static Path file(Path dir, String name, Instant modified) throws IOException {
        Path path = Files.write(dir.resolve(name), new byte[]{1});
        Files.setLastModifiedTime(path, FileTime.from(modified));
        return path;
    }

    @Nested
    @DisplayName("folder 테스트")
    class FolderTest {

        /** 이 OS의 절대 경로로 쓴 사용자 폴더(Windows에서는 드라이브가 붙는다). */
        private static final String HOME = Path.of("/home/u")
                .toAbsolutePath()
                .toString();

        @Test
        @DisplayName("ZstdTempFolder가 없으면 사용자 폴더의 .cache/kasl-dev/native")
        void folder_noProperty_userCache() {
            // When, Then
            assertThat(ZstdStreams.folder(null, HOME)).isEqualTo(Path.of(HOME, ".cache", "kasl-dev", "native"));
            assertThat(ZstdStreams.folder(" ", HOME)).isEqualTo(Path.of(HOME, ".cache", "kasl-dev", "native"));
        }

        @Test
        @DisplayName("ZstdTempFolder가 있으면 그 폴더")
        void folder_property_thatFolder() {
            // When, Then
            assertThat(ZstdStreams.folder("/x/y", HOME)).isEqualTo(Path.of("/x/y"));
            // 사용자 폴더가 없어도 주어진 폴더를 쓴다
            assertThat(ZstdStreams.folder("/x/y", null)).isEqualTo(Path.of("/x/y"));
        }

        @Test
        @DisplayName("ZstdTempFolder가 없고 사용자 폴더가 비었거나 상대 경로면 지금 폴더에 풀지 않고 멈춘다")
        void folder_noHome_fails() {
            // When, Then
            for (String home : new String[]{null, "", " ", "?", ".cache"}) {
                assertThatThrownBy(() -> ZstdStreams.folder(null, home)).isInstanceOfSatisfying(DevToolException.class,
                        e -> assertThat(e.getMessage()).contains("사용자 폴더를 알 수 없습니다")
                                .contains("ZstdTempFolder"));
            }
        }
    }

    @Nested
    @DisplayName("sweep 테스트")
    class SweepTest {

        @Test
        @DisplayName("오래된 libzstd-jni-* 파일만 지우고 갓 푼 것, 다른 이름, 폴더는 둔다")
        void sweep_removesOnlyStaleLibraries(@TempDir Path dir) throws IOException {
            // Given
            Instant cutoff = NOW.minus(ZstdStreams.STALE_AFTER);
            Path stale = file(dir, "libzstd-jni-1.5.7-28123.dll", cutoff.minusSeconds(1));
            Path fresh = file(dir, "libzstd-jni-1.5.7-28456.dll", cutoff.plusSeconds(1));
            Path other = file(dir, "jna123.dll", cutoff.minusSeconds(3600));
            Path folder = Files.createDirectory(dir.resolve("libzstd-jni-dir"));

            // When
            int removed = ZstdStreams.sweep(dir, cutoff, Files::delete);

            // Then
            assertThat(removed).isEqualTo(1);
            assertThat(stale).doesNotExist();
            assertThat(fresh).exists();
            assertThat(other).exists();
            assertThat(folder).exists();
        }

        @Test
        @DisplayName("지우지 못한 것(Windows에서 다른 명령이 불러 쓰는 DLL)은 두고 나머지를 지운다")
        void sweep_lockedFile_keptAndOthersRemoved(@TempDir Path dir) throws IOException {
            // Given
            Instant cutoff = NOW.minus(ZstdStreams.STALE_AFTER);
            Path locked = file(dir, "libzstd-jni-1.5.7-281.dll", cutoff.minusSeconds(60));
            Path stale = file(dir, "libzstd-jni-1.5.7-282.dll", cutoff.minusSeconds(60));
            List<Path> tried = new ArrayList<>();

            // When
            int removed = ZstdStreams.sweep(dir, cutoff, path -> {
                tried.add(path);
                if (path.equals(locked)) {
                    throw new AccessDeniedException(path.toString());
                }
                Files.delete(path);
            });

            // Then
            assertThat(tried).containsExactlyInAnyOrder(locked, stale);
            assertThat(removed).isEqualTo(1);
            assertThat(locked).exists();
            assertThat(stale).doesNotExist();
        }

        @Test
        @DisplayName("폴더가 없으면 아무것도 하지 않는다")
        void sweep_missingFolder_nothing(@TempDir Path dir) {
            // When, Then
            assertThat(ZstdStreams.sweep(dir.resolve("none"), NOW, Files::delete)).isZero();
        }
    }

    @Nested
    @DisplayName("compressing 테스트")
    class CompressingTest {

        @Test
        @DisplayName("압축한 것은 표준 zstd로 풀린다. 리눅스에서는 라이브러리가 ZstdTempFolder 바로 아래에 풀려 불러온 뒤 지워졌는지 본다")
        void compressing_loadsFromFolder() throws IOException {
            // Given
            byte[] payload = TransferHelper.payload(100_000);
            ByteArrayOutputStream sink = new ByteArrayOutputStream();

            // When
            try (OutputStream out = ZstdStreams.compressing(sink, ImageTransfer.LEVEL, 2)) {
                out.write(payload);
            }

            // Then
            try (InputStream in = new ZstdInputStream(new ByteArrayInputStream(sink.toByteArray()))) {
                assertThat(in.readAllBytes()).isEqualTo(payload);
            }
            Path maps = Path.of("/proc/self/maps");
            assumeThat(Files.isReadable(maps)).as("불러온 라이브러리의 경로는 리눅스에서만 확인할 수 있습니다")
                    .isTrue();
            String property = System.getProperty(ZstdStreams.FOLDER_PROPERTY);
            assertThat(property).as("테스트 JVM에는 공통 Gradle 플러그인이 ZstdTempFolder를 줍니다")
                    .isNotBlank();
            String line = Files.readAllLines(maps)
                    .stream()
                    .filter(l -> l.contains("/" + ZstdStreams.LIBRARY_PREFIX))
                    .findFirst()
                    .orElseThrow();
            String loaded = line.substring(line.indexOf('/'));
            assertThat(loaded).as("불러온 라이브러리: " + line)
                    .startsWith(Path.of(property)
                            .toAbsolutePath() + "/" + ZstdStreams.LIBRARY_PREFIX)
                    .endsWith(" (deleted)");
        }
    }
}
