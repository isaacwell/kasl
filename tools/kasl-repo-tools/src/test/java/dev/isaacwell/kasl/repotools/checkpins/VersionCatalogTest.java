package dev.isaacwell.kasl.repotools.checkpins;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 버전 카탈로그({@code gradle/libs.versions.toml})의 {@code [versions]}가 모두 {@code [libraries]} 항목에서 쓰이는지 본다. Dependabot은
 * 라이브러리 항목이 가리키는 버전만 알아보므로, 코드에서만 읽는 버전(JaCoCo처럼 플러그인이 도구 버전으로 넘기는 것)은 라이브러리 항목이 없으면 갱신 PR이 열리지 않는다. JDK 버전(java)은 의존성이
 * 아니라서 뺀다.
 */
class VersionCatalogTest {

    private static final Pattern SECTION = Pattern.compile("(?m)^\\[([a-z]+)]\\s*$");

    private static final Pattern VERSION_KEY = Pattern.compile("(?m)^([a-z0-9-]+)\\s*=");

    private static final Pattern VERSION_REF = Pattern.compile("version\\.ref\\s*=\\s*\"([a-z0-9-]+)\"");

    private static final Set<String> NOT_DEPENDENCIES = Set.of("java");

    @Nested
    @DisplayName("versions 테스트")
    class VersionsTest {

        @Test
        @DisplayName("[versions]의 키는 Java 말고 모두 [libraries] 항목의 version.ref로 쓰인다")
        void versions_allReferencedByLibraries() throws IOException {
            // Given
            String toml = Files.readString(DependabotConfigTest.repoRoot()
                    .resolve("gradle/libs.versions.toml"), StandardCharsets.UTF_8);

            // When
            String versions = section(toml, "versions");
            String libraries = section(toml, "libraries");
            Set<String> keys = new LinkedHashSet<>();
            Matcher key = VERSION_KEY.matcher(versions);
            while (key.find()) {
                keys.add(key.group(1));
            }
            Set<String> referenced = new LinkedHashSet<>();
            Matcher ref = VERSION_REF.matcher(libraries);
            while (ref.find()) {
                referenced.add(ref.group(1));
            }
            List<String> missing = new ArrayList<>();
            for (String name : keys) {
                if (!NOT_DEPENDENCIES.contains(name) && !referenced.contains(name)) {
                    missing.add(name);
                }
            }

            // Then
            assertThat(keys).contains("jacoco");
            assertThat(missing).as("[libraries]에 항목을 더하세요(Dependabot이 버전을 알아보게)")
                    .isEmpty();
        }
    }

    /** 구역의 글(다음 구역 앞까지). */
    private static String section(String toml, String name) {
        Matcher matcher = SECTION.matcher(toml);
        int start = -1;
        int end = toml.length();
        while (matcher.find()) {
            if (start >= 0) {
                end = matcher.start();
                break;
            }
            if (matcher.group(1)
                    .equals(name)) {
                start = matcher.end();
            }
        }
        assertThat(start).as("[%s] 구역", name)
                .isNotNegative();
        return toml.substring(start, end);
    }
}
