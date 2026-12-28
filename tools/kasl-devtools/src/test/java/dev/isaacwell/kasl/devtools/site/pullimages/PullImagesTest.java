package dev.isaacwell.kasl.devtools.site.pullimages;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** {@code pull images}의 구현. podman 대신 가짜 저장소를 쓴다. */
class PullImagesTest {

    /** 가짜 podman: 있는 이미지와 받지 못하는 이미지를 정하고, 받은 이미지를 적는다. */
    private static final class FakeStore implements PullImages.Store {

        private final Set<String> present;
        private final Map<String, String> failing;
        private final List<String> pulled = new ArrayList<>();

        FakeStore(Set<String> present, Map<String, String> failing) {
            this.present = present;
            this.failing = failing;
        }

        @Override
        public boolean exists(String image) {
            return present.contains(image);
        }

        @Override
        public @Nullable String pull(String image) {
            pulled.add(image);
            return failing.get(image);
        }
    }

    private static List<PullImages.Group> createGroups() {
        return List.of(new PullImages.Group("browsers", () -> List.of("b@sha256:1"), List.of()),
                new PullImages.Group("services", () -> List.of("db@sha256:2", "img@sha256:3"), List.of("알림 줄")));
    }

    private static String run(List<String> args, FakeStore store, int expected) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int code = PullImages.run(new PrintStream(out, true, StandardCharsets.UTF_8), args, createGroups(),
                PullImages.usage("./kasl", List.of("browsers", "services")), store);
        assertThat(code).isEqualTo(expected);
        return out.toString(StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("묶음을 주지 않으면 모든 묶음을 받고, 이미 있는 이미지는 받지 않는다")
        void run_noGroup_pullsAllMissing() {
            // Given
            FakeStore store = new FakeStore(Set.of("db@sha256:2"), Map.of());

            // When
            String out = run(List.of(), store, Exit.OK);

            // Then
            assertThat(store.pulled).containsExactly("b@sha256:1", "img@sha256:3");
            assertThat(out).contains("== browsers", "== services", "b@sha256:1: 받았습니다", "db@sha256:2: 이미 있습니다",
                    "img@sha256:3: 받았습니다", "알림 줄", "이미지 3개가 준비되었습니다");
        }

        @Test
        @DisplayName("묶음을 주면 그 묶음만 받는다")
        void run_oneGroup_pullsOnlyThatGroup() {
            // Given
            FakeStore store = new FakeStore(Set.of(), Map.of());

            // When
            String out = run(List.of("browsers"), store, Exit.OK);

            // Then
            assertThat(store.pulled).containsExactly("b@sha256:1");
            assertThat(out).doesNotContain("== services");
        }

        @Test
        @DisplayName("하나를 받지 못해도 나머지를 끝까지 받고 까닭을 찍은 뒤 1로 끝난다")
        void run_pullFails_continuesAndFails() {
            // Given
            FakeStore store = new FakeStore(Set.of(), Map.of("db@sha256:2", "manifest unknown"));

            // When
            String out = run(List.of(), store, Exit.FAIL);

            // Then
            assertThat(store.pulled).containsExactly("b@sha256:1", "db@sha256:2", "img@sha256:3");
            assertThat(out).contains("db@sha256:2: 받지 못했습니다 (manifest unknown)", "이미지 3개 가운데 1개를 받지 못했습니다");
        }

        @Test
        @DisplayName("모르는 묶음이나 인자 둘 이상은 묶음 이름을 담은 사용법 오류(2)다")
        void run_unknownGroup_usageError() {
            for (List<String> args : List.of(List.of("bogus"), List.of("browsers", "services"))) {
                // When / Then
                assertThatThrownBy(() -> run(args, new FakeStore(Set.of(), Map.of()), Exit.OK))
                        .isInstanceOf(DevToolException.class)
                        .hasMessageContaining("./kasl pull images [browsers | services]")
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }
    }

    @Nested
    @DisplayName("묶음 테스트")
    class GroupTest {

        @Test
        @DisplayName("사이트의 browsers·services 묶음은 쓰는 명령이 찾는 이름 그대로의 고정 이미지다")
        void groups_site_pinnedImages(@TempDir Path root) {
            // Given
            Context context = new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(),
                    new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                    new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8), new Cleanups());

            // When
            List<String> browsers = PullImagesCommand.browsers()
                    .images()
                    .get();
            List<String> services = PullImagesCommand.services(context)
                    .images()
                    .get();

            // Then
            assertThat(browsers).containsExactly(BrowserContainer.image());
            assertThat(services).hasSize(3)
                    .allSatisfy(image -> assertThat(image).matches("[a-z0-9./-]+@sha256:[0-9a-f]{64}"));
            assertThat(services.getFirst()).startsWith("docker.io/library/postgres@");
            assertThat(new PullImagesCommand().workspaces()).containsExactly(Workspace.Kind.SITE);
        }
    }
}
