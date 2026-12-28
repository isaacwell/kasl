package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.internal.ServerDirectories;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerDirectoriesTest {

    @TempDir
    private Path temp;

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("운영 환경에서 폴더 설정이 없으면 시작을 거부한다")
        void resolve_productionWithoutSetting_throws() {
            // Given
            KaslEnvironment environment = KaslEnvironment.PRODUCTION;

            // When & Then
            assertThatThrownBy(() -> ServerDirectories.resolve("kasl.replay.dir", null, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.replay.dir");
        }

        @Test
        @DisplayName("운영 환경에서 폴더가 없으면 만들지 않고 시작을 거부한다(마운트가 빠진 것을 감추지 않는다)")
        void resolve_productionWithMissingDirectory_throwsWithoutCreating() {
            // Given
            Path missing = temp.resolve("replay");

            // When & Then
            assertThatThrownBy(() -> ServerDirectories.resolve("kasl.replay.dir", missing, KaslEnvironment.PRODUCTION))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(Files.exists(missing)).isFalse();
        }

        @Test
        @DisplayName("운영 환경에서 폴더가 있으면 그 폴더를 쓴다")
        void resolve_productionWithExistingDirectory_returnsIt() {
            // Given
            Path existing = temp;

            // When
            Path resolved = ServerDirectories.resolve("kasl.replay.dir", existing, KaslEnvironment.PRODUCTION);

            // Then
            assertThat(resolved).isEqualTo(existing);
        }

        @Test
        @DisplayName("개발 환경에서 폴더 설정이 없으면 그 기능을 건너뛰도록 null을 돌려준다")
        void resolve_developmentWithoutSetting_returnsNull() {
            // Given
            KaslEnvironment environment = KaslEnvironment.DEVELOPMENT;

            // When
            Path resolved = ServerDirectories.resolve("kasl.replay.dir", null, environment);

            // Then
            assertThat(resolved).isNull();
        }

        @Test
        @DisplayName("개발 환경에서 폴더가 없으면 만든다")
        void resolve_developmentWithMissingDirectory_createsIt() {
            // Given
            Path missing = temp.resolve("replay");

            // When
            ServerDirectories.resolve("kasl.replay.dir", missing, KaslEnvironment.DEVELOPMENT);

            // Then
            assertThat(Files.isDirectory(missing)).isTrue();
        }
    }
}
