package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HostTest {

    @Nested
    @DisplayName("Release.parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("os-release의 ID·ID_LIKE·PRETTY_NAME을 따옴표를 떼고 읽는다")
        void parse_osRelease_fields() {
            // Given
            String text = "NAME=\"Ubuntu\"\nID=ubuntu\nID_LIKE=debian\nPRETTY_NAME=\"Ubuntu 26.04 LTS\"\n# 주석\n";

            // When
            Host.Release release = Host.Release.parse(text);

            // Then
            assertThat(release.id()).isEqualTo("ubuntu");
            assertThat(release.idLike()).containsExactly("debian");
            assertThat(release.prettyName()).isEqualTo("Ubuntu 26.04 LTS");
            assertThat(release.debianFamily()).isTrue();
            assertThat(release.fedoraFamily()).isFalse();
        }

        @Test
        @DisplayName("Fedora는 Fedora 계열이다")
        void parse_fedora_fedoraFamily() {
            // When
            Host.Release release = Host.Release.parse("ID=fedora\nVERSION_ID=45\n");

            // Then
            assertThat(release.fedoraFamily()).isTrue();
            assertThat(release.prettyName()).isEqualTo("fedora");
        }
    }

    @Nested
    @DisplayName("Release.read 테스트")
    class ReadTest {

        @Test
        @DisplayName("파일이 없으면 모르는 배포판이다")
        void read_missingFile_unknown(@TempDir Path dir) {
            // When
            Host.Release release = Host.Release.read(dir.resolve("os-release"));

            // Then
            assertThat(release).isEqualTo(Host.Release.UNKNOWN);
        }
    }
}
