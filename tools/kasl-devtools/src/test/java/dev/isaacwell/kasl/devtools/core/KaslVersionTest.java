package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 도구의 KASL 버전: 빌드가 적은 파일에서 읽는다. */
class KaslVersionTest {

    @Nested
    @DisplayName("current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("빌드가 적은 버전(gradle.properties의 version)을 읽는다")
        void current_built_returnsProjectVersion() {
            // When
            String version = KaslVersion.current();

            // Then
            assertThat(version).isNotEqualTo(KaslVersion.UNKNOWN)
                    .matches("[0-9]+\\.[0-9]+\\.[0-9]+.*");
        }
    }
}
