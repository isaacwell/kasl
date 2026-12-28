package dev.isaacwell.kasl.repotools.checkpins;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import dev.isaacwell.kasl.repotools.TrackedFiles;

/**
 * KASL 저장소의 Dependabot 설정({@code .github/dependabot.yml}): 네 생태계, 주 1회, 7일 대기, 템플릿 사본과 함께 올려야 하는 것의 제외.
 *
 * <p>
 * 추적하는 Containerfile이 Dependabot의 docker 폴더나 고정 버전 점검의 목록 가운데 하나에 들어 있는지도 본다. 새 Containerfile을 어느 쪽도 점검하지 않는 일을 막는다.
 */
class DependabotConfigTest {

    static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @SuppressWarnings("unchecked")
    static Map<Object, Object> map(@Nullable Object value) {
        assertThat(value).isInstanceOf(Map.class);
        return (Map<Object, Object>) Objects.requireNonNull(value);
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(@Nullable Object value) {
        assertThat(value).isInstanceOf(List.class);
        return (List<Object>) Objects.requireNonNull(value);
    }

    static Map<Object, Object> yaml(String relative) throws IOException {
        return map(new Yaml(new SafeConstructor(new LoaderOptions())).load(Files.readString(repoRoot().resolve(
                relative), StandardCharsets.UTF_8)));
    }

    private static List<Map<Object, Object>> updates() throws IOException {
        List<Map<Object, Object>> updates = new ArrayList<>();
        for (Object update : list(yaml(".github/dependabot.yml").get("updates"))) {
            updates.add(map(update));
        }
        return updates;
    }

    private static Map<Object, Object> ecosystem(String name) throws IOException {
        for (Map<Object, Object> update : updates()) {
            if (name.equals(update.get("package-ecosystem"))) {
                return update;
            }
        }
        throw new AssertionError("dependabot.yml에 " + name + "이 없습니다");
    }

    private static Set<String> ignored(Map<Object, Object> update) {
        Set<String> names = new TreeSet<>();
        Object ignore = update.get("ignore");
        if (ignore != null) {
            for (Object entry : list(ignore)) {
                names.add(String.valueOf(map(entry).get("dependency-name")));
            }
        }
        return names;
    }

    @Nested
    @DisplayName("updates 테스트")
    class UpdatesTest {

        @Test
        @DisplayName("생태계는 gradle(/), npm(/frontend), github-actions(/), docker 넷이다")
        void updates_ecosystems_four() throws IOException {
            // When
            List<Object> ecosystems = new ArrayList<>();
            for (Map<Object, Object> update : updates()) {
                ecosystems.add(update.get("package-ecosystem"));
            }

            // Then
            assertThat(yaml(".github/dependabot.yml").get("version")).isEqualTo(2);
            assertThat(ecosystems).containsExactlyInAnyOrder("gradle", "npm", "github-actions", "docker");
            assertThat(ecosystem("gradle").get("directory")).isEqualTo("/");
            assertThat(ecosystem("npm").get("directory")).isEqualTo("/frontend");
            assertThat(ecosystem("github-actions").get("directory")).isEqualTo("/");
        }

        @Test
        @DisplayName("모든 생태계가 주 1회이고 배포 뒤 7일 이상 기다린다")
        void updates_weeklyWithCooldown() throws IOException {
            // When / Then
            for (Map<Object, Object> update : updates()) {
                Object name = update.get("package-ecosystem");
                assertThat(map(update.get("schedule")).get("interval")).as("%s", name)
                        .isEqualTo("weekly");
                Object days = map(update.get("cooldown")).get("default-days");
                assertThat(days).as("%s", name)
                        .isInstanceOf(Integer.class);
                assertThat((Integer) Objects.requireNonNull(days)).as("%s", name)
                        .isGreaterThanOrEqualTo(7);
            }
        }

        @Test
        @DisplayName("다른 사본과 함께 올릴 것(Gradle wrapper, Playwright)은 Dependabot에서 빼고 주간 점검이 본다")
        void updates_ignoredPinnedTogether() throws IOException {
            // When / Then
            assertThat(ignored(ecosystem("gradle"))).contains("gradle-wrapper");
            assertThat(ignored(ecosystem("npm"))).contains("@playwright/test");
            assertThat(PinList.read(repoRoot().resolve(PinList.FILE))).extracting(PinList.Row::kind)
                    .contains(PinList.Kind.GRADLE);
            assertThat(PinList.read(repoRoot().resolve(PinList.FILE))).extracting(PinList.Row::place)
                    .contains("env:IMAGE_BROWSERS");
        }
    }

    @Nested
    @DisplayName("Containerfile 테스트")
    class ContainerfileTest {

        @Test
        @DisplayName("추적하는 Containerfile·Dockerfile은 Dependabot의 docker 폴더나 고정 버전 점검의 목록 가운데 하나에 들어 있다")
        void containerfiles_coveredByDependabotOrPins() throws IOException, InterruptedException {
            // Given
            Set<String> dependabot = new TreeSet<>();
            for (Object directory : list(ecosystem("docker").get("directories"))) {
                dependabot.add(String.valueOf(directory)
                        .replaceFirst("^/", ""));
            }
            Set<String> pinned = new TreeSet<>();
            for (PinList.Row row : PinList.read(repoRoot().resolve(PinList.FILE))) {
                pinned.add(row.file());
            }

            // When
            List<String> missing = new ArrayList<>();
            for (String file : TrackedFiles.list(repoRoot(), "*Containerfile", "*Dockerfile")) {
                String folder = file.contains("/") ? file.substring(0, file.lastIndexOf('/')) : "";
                if (!dependabot.contains(folder) && !pinned.contains(file)) {
                    missing.add(file);
                }
            }

            // Then
            assertThat(missing).as("Dependabot의 docker directories나 scripts/pins.txt에 더하세요")
                    .isEmpty();
            for (String folder : dependabot) {
                assertThat(repoRoot().resolve(folder)
                        .resolve("Containerfile")).as(folder)
                        .isRegularFile();
            }
        }
    }
}
