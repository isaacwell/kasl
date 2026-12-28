package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GradlePropertiesTest {

    @Nested
    @DisplayName("set 테스트")
    class SetTest {

        @Test
        @DisplayName("set은 그 키의 줄만 바꾸고, 없으면 kaslVersion 줄 뒤에 더한다")
        void set_existingOrMissing_keepsOtherLines(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("gradle.properties");
            Files.writeString(file, "# 버전\nkaslVersion=0.2.0\n\ngroup=x\n");

            // When
            GradleProperties.set(file, GradleProperties.KASL_UPGRADED_VERSION, "0.1.0");
            GradleProperties.set(file, GradleProperties.KASL_UPGRADED_VERSION, "0.2.0");

            // Then
            assertThat(Files.readString(file))
                    .isEqualTo("# 버전\nkaslVersion=0.2.0\nkaslUpgradedVersion=0.2.0\n\ngroup=x\n");
            assertThat(GradleProperties.get(file, GradleProperties.KASL_UPGRADED_VERSION)).isEqualTo("0.2.0");
            assertThat(GradleProperties.get(file, "nothing")).isNull();
        }
    }
}
