package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.core.internal.KaslVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class KaslVersionTest {

    @Nested
    @DisplayName("current 테스트")
    class CurrentTest {

        @Test
        @DisplayName("jar가 아닌 클래스 폴더에서 실행하면 매니페스트가 없으므로 버전을 돌려주지 않는다")
        void current_runFromClassesDirectory_returnsNull() {
            // Given: 테스트는 클래스 폴더에서 실행된다

            // When
            String version = KaslVersion.current();

            // Then
            assertThat(version).isNull();
        }
    }
}
