package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.FileSystemException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.opentest4j.TestAbortedException;

class SymbolicLinksTest {

    private static final SymbolicLinks.Creator NO_PRIVILEGE = (link, target) -> {
        throw new FileSystemException(link.toString(), target.toString(), "클라이언트가 필요한 권한을 가지고 있지 않습니다");
    };

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("Windows에서 권한이 없어 만들지 못하면 이유를 적고 건너뛴다")
        void create_windowsWithoutPrivilege_aborts() {
            // When / Then
            assertThatThrownBy(() -> SymbolicLinks.create(Path.of("link"), Path.of("target"), OS.WINDOWS, NO_PRIVILEGE))
                    .isInstanceOf(TestAbortedException.class)
                    .hasMessageContaining("개발자 모드");
        }

        @Test
        @DisplayName("리눅스에서는 만들지 못한 것을 그대로 실패로 던진다")
        void create_linuxFailure_throws() {
            // When / Then
            assertThatThrownBy(() -> SymbolicLinks.create(Path.of("link"), Path.of("target"), OS.LINUX, NO_PRIVILEGE))
                    .isInstanceOf(FileSystemException.class);
        }

        @Test
        @DisplayName("만들 수 있으면 OS와 상관없이 만든 링크를 돌려준다")
        void create_allowed_returnsLink() throws Exception {
            // When
            Path link = SymbolicLinks.create(Path.of("link"), Path.of("target"), OS.WINDOWS, (l, t) -> l);

            // Then
            assertThat(link).isEqualTo(Path.of("link"));
        }
    }
}
