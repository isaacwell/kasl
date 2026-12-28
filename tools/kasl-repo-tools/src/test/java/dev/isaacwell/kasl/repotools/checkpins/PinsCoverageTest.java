package dev.isaacwell.kasl.repotools.checkpins;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.repotools.TrackedFiles;

/**
 * 고정 버전 점검의 목록({@code scripts/pins.txt})이 실제로 버전을 고정한 자리와 어긋나지 않는지 본다. 목록의 모든 줄이 지금 파일에서 풀려야 하고(남는 줄 없음), 고정한 자리가 모두
 * 목록에 있어야 한다(빠진 자리 없음).
 *
 * <p>
 * 목록에 있어야 하는 자리: 이미지·도구 목록의 {@code IMAGE_}·{@code PYPI_}·{@code BIN_} 키, 잠금 파일 밖의 다이제스트 이미지, {@code .nvmrc}, Gradle
 * wrapper, 새 사이트 템플릿 Forgejo 워크플로의 Action. 템플릿 GitHub 워크플로의 Action은 목록에 두지 않고, Dependabot이 올리는 저장소 CI와 같은 커밋인지 본다. 받아들인
 * 목록은 형식이 맞고 이름이 대상 목록에 있어야 한다.
 */
class PinsCoverageTest {

    /** 고정 값을 키로 적는 목록. */
    private static final List<String> ENV_FILES = List.of("infra/server/deploy/images.env",
            "tools/kasl-devtools/src/main/resources/kasl/check-images.env",
            "tools/kasl-devtools/src/main/resources/kasl/dev-images.env",
            "tools/kasl-devtools/src/main/resources/dev/isaacwell/kasl/devtools/release/trivy.env");

    /** 버전이 아닌 키(고정 값과 함께 옮기는 날짜, 운영 설정). */
    private static final Set<String> NOT_PINS = Set.of("PYPI_EXCLUDE_NEWER");

    private static final Pattern KEY = Pattern.compile("(?m)^((?:IMAGE|PYPI|BIN)_[A-Z0-9_]+)=");

    private static final Pattern USES = Pattern.compile("uses:\\s*([\\w.-]+/[\\w.-]+)@([0-9a-f]{40})");

    /** 다이제스트를 찾지 않는 파일: 잠금·검증 파일(Dependabot·update dependency-locks가 다룬다), 문서. */
    private static boolean skipped(String file) {
        return file.endsWith(".lockfile") || file.endsWith("verification-metadata.xml") || file.endsWith(
                "package-lock.json") || file.endsWith(".md") || file.startsWith("internal-docs/")
                || file.endsWith(
                        ".png")
                || file.endsWith(".jpg") || file.endsWith(".pdf") || file.endsWith(".woff2") || file
                        .endsWith(".jar")
                || file.endsWith(".zip") || file.endsWith(".gz") || ENV_FILES
                        .contains(file)
                || file.equals(PinList.FILE);
    }

    private static Path root() {
        return DependabotConfigTest.repoRoot();
    }

    private static List<PinList.Row> rows() {
        return PinList.read(root().resolve(PinList.FILE));
    }

    private static Set<String> places(String file) {
        Set<String> places = new TreeSet<>();
        for (PinList.Row row : rows()) {
            if (row.file()
                    .equals(file)) {
                places.add(row.place());
            }
        }
        return places;
    }

    @Nested
    @DisplayName("목록 테스트")
    class RowsTest {

        @Test
        @DisplayName("목록의 모든 줄이 지금 파일에서 풀린다(파일·자리·값의 모양·tags=)")
        void rows_allResolve() {
            // When / Then
            assertThat(rows()).isNotEmpty();
            for (PinList.Row row : rows()) {
                PinList.Pin pin = PinList.resolve(root(), row);
                assertThat(pin.version()).as(row.name())
                        .isNotBlank();
            }
        }

        @Test
        @DisplayName("받아들인 목록이 읽히고(모양, 만료일 상한) 이름이 모두 대상 목록에 있다")
        void accepted_parsesAndNamesListed() {
            // Given
            Set<String> names = new TreeSet<>();
            for (PinList.Row row : rows()) {
                names.add(row.name());
            }

            // When
            List<AcceptedList.Entry> entries = AcceptedList.read(root().resolve(AcceptedList.FILE),
                    LocalDate.now(ZoneId.systemDefault()));

            // Then
            for (AcceptedList.Entry entry : entries) {
                assertThat(names).as(entry.name() + " " + entry.id())
                        .contains(entry.name());
            }
        }
    }

    @Nested
    @DisplayName("빠진 자리 테스트")
    class MissingTest {

        @Test
        @DisplayName("이미지·도구 목록의 IMAGE_·PYPI_·BIN_ 키가 모두 목록에 있다")
        void envKeys_allListed() throws IOException {
            // When
            List<String> missing = new ArrayList<>();
            for (String file : ENV_FILES) {
                String text = Files.readString(root().resolve(file), StandardCharsets.UTF_8);
                EnvFile.parse(root().resolve(file), text);
                Matcher key = KEY.matcher(text);
                Set<String> listed = places(file);
                while (key.find()) {
                    if (!NOT_PINS.contains(key.group(1)) && !listed.contains("env:" + key.group(1))) {
                        missing.add(file + " " + key.group(1));
                    }
                }
            }

            // Then
            assertThat(missing).as("scripts/pins.txt에 더하세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("잠금 파일·문서 밖에서 다이제스트로 고정한 이미지가 있는 파일은 모두 목록에 있다")
        void digestImages_allListed() throws IOException, InterruptedException {
            // Given
            Set<String> listedFiles = new TreeSet<>();
            for (PinList.Row row : rows()) {
                listedFiles.add(row.file());
            }

            // When
            List<String> missing = new ArrayList<>();
            for (String file : TrackedFiles.list(root())) {
                Path path = root().resolve(file);
                if (skipped(file) || !Files.isRegularFile(path)) {
                    continue;
                }
                String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                if (PinList.IMAGE_REFERENCE.matcher(text)
                        .find() && !listedFiles.contains(file)) {
                    missing.add(file);
                }
            }

            // Then
            assertThat(missing).as("scripts/pins.txt에 더하세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("Node(.nvmrc)와 Gradle wrapper가 목록에 있고, CI의 uv는 검사 도구 목록의 고정 값을 쓴다")
        void nodeWrapperAndUv_listed() throws IOException {
            // When
            String ci = Files.readString(root().resolve(".github/workflows/ci.yml"), StandardCharsets.UTF_8);

            // Then
            assertThat(places("frontend/.nvmrc")).containsExactly("file");
            assertThat(places("gradle/wrapper/gradle-wrapper.properties")).containsExactly("wrapper");
            assertThat(ci).contains("BIN_UV_LINUX_AMD64")
                    .doesNotContain("setup-uv");
            assertThat(places("tools/kasl-devtools/src/main/resources/kasl/check-images.env")).contains(
                    "env:BIN_UV_LINUX_AMD64");
        }

        @Test
        @DisplayName("새 사이트 템플릿 GitHub 워크플로의 Action은 목록에 두지 않고 저장소 워크플로와 같은 커밋이다(Dependabot이 저장소 쪽을 올린다)")
        void templateGithubActions_followRepo() throws IOException, InterruptedException {
            // Given
            Set<String> repo = new TreeSet<>();
            for (String file : TrackedFiles.list(root(), ".github/workflows/*")) {
                Matcher uses = USES.matcher(Files.readString(root().resolve(file), StandardCharsets.UTF_8));
                while (uses.find()) {
                    repo.add(uses.group(1) + "@" + uses.group(2));
                }
            }

            // When
            List<String> files = new ArrayList<>();
            List<String> notFollowing = new ArrayList<>();
            for (String file : TrackedFiles.list(root(), "tools/kasl-new-site/src/main/site-template/.github/*")) {
                if (!file.endsWith(".yml") && !file.endsWith(".yaml")) {
                    continue;
                }
                files.add(file);
                Matcher uses = USES.matcher(Files.readString(root().resolve(file), StandardCharsets.UTF_8));
                while (uses.find()) {
                    if (!repo.contains(uses.group(1) + "@" + uses.group(2))) {
                        notFollowing.add(file + " " + uses.group(1) + "@" + uses.group(2));
                    }
                }
            }

            // Then
            assertThat(files).contains("tools/kasl-new-site/src/main/site-template/.github/workflows/ci.yml");
            for (String file : files) {
                assertThat(places(file)).as(file + "는 scripts/pins.txt에 두지 않습니다")
                        .isEmpty();
            }
            assertThat(notFollowing).as("저장소 .github/workflows와 같은 커밋으로 맞추세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("새 사이트 템플릿 Forgejo 워크플로의 Action은 모두 목록에 있다(Dependabot은 .forgejo를 보지 않는다)")
        void templateActions_listed() throws IOException, InterruptedException {
            // When
            List<String> missing = new ArrayList<>();
            for (String file : TrackedFiles.list(root(), "tools/kasl-new-site/src/main/site-template/.forgejo/*")) {
                if (!file.endsWith(".yml") && !file.endsWith(".yaml")) {
                    continue;
                }
                Matcher uses = USES.matcher(Files.readString(root().resolve(file), StandardCharsets.UTF_8));
                while (uses.find()) {
                    if (!places(file).contains("uses:" + uses.group(1))) {
                        missing.add(file + " " + uses.group(1));
                    }
                }
            }

            // Then
            assertThat(missing).as("scripts/pins.txt에 더하세요")
                    .isEmpty();
        }
    }
}
