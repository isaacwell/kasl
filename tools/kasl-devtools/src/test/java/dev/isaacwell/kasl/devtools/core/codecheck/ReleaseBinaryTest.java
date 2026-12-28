package dev.isaacwell.kasl.devtools.core.codecheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/** CI가 받는 공식 릴리스의 실행 파일. */
class ReleaseBinaryTest {

    @Nested
    @DisplayName("key 테스트")
    class KeyTest {

        @Test
        @DisplayName("리눅스 x86_64·aarch64면 CPU에 맞는 이름이고 그 밖의 PC는 없다")
        void key_platform_selectsName() {
            // When / Then
            assertThat(ReleaseBinary.key("HADOLINT", true, "amd64")).isEqualTo("BIN_HADOLINT_LINUX_AMD64");
            assertThat(ReleaseBinary.key("HADOLINT", true, "arm64")).isEqualTo("BIN_HADOLINT_LINUX_ARM64");
            assertThat(ReleaseBinary.key("HADOLINT", false, "arm64")).isNull();
            assertThat(ReleaseBinary.key("HADOLINT", true, "riscv64")).isNull();
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("https 주소와 sha256을 나눠 읽는다")
        void parse_pinnedValue_splitsUrlAndDigest() {
            // When
            ReleaseBinary binary = ReleaseBinary.parse("BIN_X",
                    "https://example.org/x.tar.gz@sha256:" + "a".repeat(64));

            // Then
            assertThat(binary.url()).isEqualTo("https://example.org/x.tar.gz");
            assertThat(binary.sha256()).isEqualTo("a".repeat(64));
        }

        @Test
        @DisplayName("http 주소나 sha256이 없는 값은 받지 않는다")
        void parse_unpinnedValue_fails() {
            // When / Then
            assertThatThrownBy(() -> ReleaseBinary.parse("BIN_X", "http://example.org/x@sha256:" + "a".repeat(64)))
                    .isInstanceOf(DevToolException.class);
            assertThatThrownBy(() -> ReleaseBinary.parse("BIN_X", "https://example.org/x")).isInstanceOf(
                    DevToolException.class);
        }
    }

    @Nested
    @DisplayName("unpack 테스트")
    class UnpackTest {

        @Test
        @DisplayName("압축하지 않은 파일은 실행 파일 이름으로 옮긴다")
        void unpack_plainFile_movesAsExecutable(@TempDir Path dir) throws IOException {
            // Given
            Path download = Files.writeString(dir.resolve("hadolint-linux-x86_64"), "bin", StandardCharsets.UTF_8);

            // When
            Path binary = ReleaseBinary.unpack(download, dir.resolve("out"), "hadolint");

            // Then
            assertThat(binary).isEqualTo(dir.resolve("out")
                    .resolve("hadolint"));
            assertThat(Files.readString(binary, StandardCharsets.UTF_8)).isEqualTo("bin");
        }
    }

    @Nested
    @DisplayName("cacheDir 테스트")
    class CacheDirTest {

        @Test
        @DisplayName("XDG_CACHE_HOME이 있으면 그 아래에 둔다")
        void cacheDir_xdgCacheHome_isUsed() {
            // When
            Path cache = ReleaseBinary.cacheDir(Map.of("XDG_CACHE_HOME", "/tmp/c"));

            // Then
            assertThat(cache).isEqualTo(Path.of("/tmp/c", "kasl", "check-tools"));
        }
    }
}
