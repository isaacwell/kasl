package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CheckoutIdTest {

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @Test
        @DisplayName("같은 작업 트리는 늘 같은 id다(따로 실행한 up·test·down이 자기 것을 다시 찾는다)")
        void of_samePath_isStable(@TempDir Path root) {
            // Given
            Path same = root.resolve("sub/..");

            // When
            String id = CheckoutId.of(root);

            // Then
            assertThat(CheckoutId.of(root)).isEqualTo(id);
            assertThat(CheckoutId.of(same)).isEqualTo(id);
            assertThat(id).hasSize(CheckoutId.LENGTH)
                    .matches("[0-9a-f]{8}");
        }

        @Test
        @DisplayName("다른 작업 트리는 다른 id다")
        void of_differentPaths_differ(@TempDir Path parent) {
            // Given
            Path first = parent.resolve("kasl");
            Path second = parent.resolve(".claude/worktrees/agent-1");

            // When
            String one = CheckoutId.of(first);
            String other = CheckoutId.of(second);

            // Then
            assertThat(one).isNotEqualTo(other);
        }

        @Test
        @DisplayName("심볼릭 링크로 들어와도 실제 경로의 id다")
        void of_symlink_usesRealPath(@TempDir Path parent) throws IOException {
            // Given
            Path real = Files.createDirectories(parent.resolve("real"));
            Path link = SymbolicLinks.create(parent.resolve("link"), real);

            // When
            String viaLink = CheckoutId.of(link);

            // Then
            assertThat(viaLink).isEqualTo(CheckoutId.of(real));
        }

        @Test
        @DisplayName("id는 경로 글자의 SHA-256 앞 8글자다")
        void hash_knownPath_isSha256Prefix() {
            // When
            String id = CheckoutId.hash("/home/u/kasl");

            // Then
            // printf %s /home/u/kasl | sha256sum
            assertThat(id).isEqualTo("0faeead2");
        }
    }

    @Nested
    @DisplayName("names·lockName 테스트")
    class NamesTest {

        @Test
        @DisplayName("이름 접두어는 <사이트>-<id>, 잠금 이름은 <잠금>-<id>다")
        void names_siteAndRoot_joinWithHyphen(@TempDir Path root) {
            // Given
            String id = CheckoutId.of(root);

            // When
            String names = CheckoutId.names("demoe2e", root);
            String lock = CheckoutId.lockName("e2e-real", root);

            // Then
            assertThat(names).isEqualTo("demoe2e-" + id);
            assertThat(lock).isEqualTo("e2e-real-" + id);
        }

        @Test
        @DisplayName("잠금을 잡지 못하면 명령 이름과 겹친 까닭을 알린다")
        void busyMessage_command_namesCommand() {
            // When
            String message = CheckoutId.busyMessage("test upgrade");

            // Then
            assertThat(message).startsWith("이 작업 트리에서 다른 test upgrade 실행이 이미 진행 중입니다(다른 터미널, check all)");
        }
    }
}
