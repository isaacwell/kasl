package dev.isaacwell.kasl.repotools.infraboundary;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.newsite.SiteGenerator;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 프레임워크와 권장 인프라의 경계. 프레임워크 모듈(백엔드 모듈과 Gradle 플러그인, kasl-devtools, kasl-new-site)의 빌드 파일·코드·리소스와 산출물(kasl-devtools와
 * kasl-new-site의 jar, 템플릿 zip 파일)에 권장 인프라의 이름(모듈 {@code kasl-infra-tools}·{@code kasl-infra-server}, 패키지
 * {@code dev.isaacwell.kasl.infra}, 서버 폴더 {@code /opt/kasl})이 들어가지 않는지 본다.
 *
 * <p>
 * 허용 목록({@link #ALLOWED})에는 까닭을 함께 적는다. 남는 것은 권장 인프라를 고르는 스위치(플러그인, BOM)뿐이다. 쓰이지 않는 허용 항목도 실패로 본다.
 */
class InfraBoundaryTest {

    /** 프레임워크에 있으면 안 되는 말. */
    static final List<String> TERMS = List.of("kasl-infra-tools", "kasl-infra-server", "dev.isaacwell.kasl.infra",
            "dev/isaacwell/kasl/infra", "/opt/kasl");

    /** 프레임워크 모듈의 폴더(저장소 루트에 대해). */
    static final List<String> FRAMEWORK_MODULES = List.of("backend/gradle-plugin", "backend/kasl-bom",
            "backend/kasl-core", "backend/kasl-board", "backend/kasl-member", "backend/kasl-ai",
            "backend/kasl-ai-anthropic", "backend/kasl-ai-openai", "backend/kasl-test", "tools/kasl-devtools",
            "tools/kasl-new-site");

    /** 모듈 폴더의 빌드 파일. */
    static final List<String> BUILD_FILES = List.of("build.gradle.kts", "settings.gradle.kts", "gradle.properties");

    /**
     * 허용 항목.
     *
     * @param place
     *            파일 경로나 그 앞부분(폴더는 {@code /}로 끝난다). 산출물은 {@code jar:<산출물>!<항목>}
     * @param term
     *            허용하는 말
     * @param permanent
     *            늘 남는가(false면 없앨 항목이다)
     * @param reason
     *            까닭
     */
    record Allowed(String place, String term, boolean permanent, String reason) {

        boolean matches(String path, String found) {
            return term.equals(found) && (place.endsWith("/") ? path.startsWith(place) : path.equals(place));
        }
    }

    static final List<Allowed> ALLOWED = List.of(
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.gradle.kts", "kasl-infra-tools", true,
                    "사이트 플러그인의 kaslInfra 스위치: recommended일 때만 kasl-infra-tools를 받는다. 권장 인프라를 고르는 단 한 곳이다"),
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.gradle.kts", "kasl-infra-server",
                    true,
                    "같은 스위치: recommended일 때만 같은 버전의 서버 도구 번들(kasl-infra-server)을 받는다"),
            new Allowed("backend/kasl-bom/build.gradle.kts", "kasl-infra-tools", true,
                    "BOM은 같은 버전의 모든 KASL 산출물을 고정한다. 권장 인프라의 도구도 같은 버전으로 낸다"));

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 글에 든 말들. */
    private static Set<String> termsIn(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        Set<String> found = new LinkedHashSet<>();
        for (String term : TERMS) {
            if (text.contains(term)) {
                found.add(term);
            }
        }
        return found;
    }

    /** 허용되지 않은 것을 {@code violations}에, 쓴 허용 항목을 {@code used}에 더한다. */
    private static void check(String path, byte[] bytes, List<String> violations, Set<Allowed> used) {
        for (String term : termsIn(bytes)) {
            Allowed allowed = ALLOWED.stream()
                    .filter(entry -> entry.matches(path, term))
                    .findFirst()
                    .orElse(null);
            if (allowed == null) {
                violations.add(path + ": " + term);
            } else {
                used.add(allowed);
            }
        }
    }

    private static List<Path> sourceFiles(Path module) throws IOException {
        List<Path> files = new ArrayList<>();
        for (String name : BUILD_FILES) {
            if (Files.isRegularFile(module.resolve(name))) {
                files.add(module.resolve(name));
            }
        }
        files.addAll(RepoTree.files(module.resolve("src/main")));
        return files;
    }

    /** 클래스가 든 산출물(jar)의 자리. */
    private static Path artifactOf(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
    }

    /** zip(jar)의 항목을 돌며 본다. 안에 든 zip은 {@code <바깥>!<항목>!…}로 들어가 본다. */
    private static void checkZip(String prefix, InputStream in, List<String> violations, Set<Allowed> used,
            List<String> entries) throws IOException {
        ZipInputStream zip = new ZipInputStream(in);
        for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
            if (entry.isDirectory()) {
                continue;
            }
            String path = prefix + entry.getName();
            entries.add(path);
            byte[] bytes = zip.readAllBytes();
            if (entry.getName()
                    .endsWith(".zip")) {
                checkZip(path + "!", new ByteArrayInputStream(bytes), violations, used, entries);
            } else {
                check(path, bytes, violations, used);
            }
        }
    }

    @Nested
    @DisplayName("sources 테스트")
    class SourcesTest {

        @Test
        @DisplayName("프레임워크 모듈의 빌드 파일·코드·리소스에 권장 인프라의 이름이 없다(허용 목록 밖)")
        void sources_frameworkModules_noInfraNames() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> violations = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            for (String module : FRAMEWORK_MODULES) {
                assertThat(root.resolve(module)).as(module)
                        .isDirectory();
                for (Path file : sourceFiles(root.resolve(module))) {
                    check(root.relativize(file)
                            .toString()
                            .replace('\\', '/'), Files.readAllBytes(file), violations, used);
                }
            }

            // Then
            assertThat(violations).as("프레임워크가 권장 인프라를 가리킵니다. 권장 인프라 쪽(infra/)으로 옮기거나 확장점으로 붙이세요")
                    .isEmpty();
            assertThat(used).as("쓰는 소스의 허용 항목")
                    .containsAll(ALLOWED.stream()
                            .filter(entry -> !entry.place()
                                    .startsWith("jar:"))
                            .toList());
        }
    }

    @Nested
    @DisplayName("artifacts 테스트")
    class ArtifactsTest {

        @Test
        @DisplayName("kasl-devtools jar에 권장 인프라의 클래스·명령 등록·이름이 없다")
        void artifacts_devtoolsJar_noInfra() throws Exception {
            // Given
            Path jar = artifactOf(KaslDevtools.class);
            List<String> violations = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();
            List<String> entries = new ArrayList<>();
            assertThat(jar.getFileName()
                    .toString()).as("테스트 클래스패스의 kasl-devtools가 jar입니다")
                    .endsWith(".jar");

            // When
            try (InputStream in = Files.newInputStream(jar)) {
                checkZip("jar:kasl-devtools!", in, violations, used, entries);
            }

            // Then
            assertThat(entries)
                    .contains("jar:kasl-devtools!META-INF/services/dev.isaacwell.kasl.devtools.core.CommandProvider")
                    .noneMatch(entry -> entry.contains("dev/isaacwell/kasl/infra/"));
            assertThat(violations).isEmpty();
            assertThat(used).isEmpty();
        }

        @Test
        @DisplayName("kasl-new-site jar와 그 템플릿 zip 파일에는 권장 인프라 이름이 없다")
        void artifacts_newSiteJar_onlyAllowed() throws Exception {
            // Given
            Path jar = artifactOf(SiteGenerator.class);
            List<String> violations = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();
            List<String> entries = new ArrayList<>();
            assertThat(jar.getFileName()
                    .toString()).as("테스트 클래스패스의 kasl-new-site가 jar입니다")
                    .endsWith(".jar");

            // When
            try (InputStream in = Files.newInputStream(jar)) {
                checkZip("jar:kasl-new-site!", in, violations, used, entries);
            }

            // Then
            assertThat(entries).anyMatch(entry -> entry.startsWith("jar:kasl-new-site!kasl/new-site/template.zip!"));
            assertThat(violations).isEmpty();
            assertThat(used).containsExactlyElementsOf(ALLOWED.stream()
                    .filter(entry -> entry.place()
                            .startsWith("jar:kasl-new-site!"))
                    .toList());
        }
    }

    @Nested
    @DisplayName("ALLOWED 테스트")
    class AllowedTest {

        @Test
        @DisplayName("허용 항목마다 까닭이 있고, 늘 남는 것은 권장 인프라를 고르는 곳(플러그인, BOM)뿐이다")
        void allowed_entries_haveReasons() {
            // When, Then
            assertThat(ALLOWED).allSatisfy(entry -> assertThat(entry.reason()).isNotBlank());
            assertThat(ALLOWED.stream()
                    .filter(Allowed::permanent)
                    .map(Allowed::place)
                    .distinct()).containsExactly("backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.gradle.kts",
                            "backend/kasl-bom/build.gradle.kts");
        }
    }
}
