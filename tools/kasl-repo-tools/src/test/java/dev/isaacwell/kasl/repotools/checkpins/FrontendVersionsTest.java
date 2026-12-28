package dev.isaacwell.kasl.repotools.checkpins;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 프론트 패키지 버전이 한 값으로 맞는지 본다. Dependabot은 {@code frontend/}의 작업 공간만 고치므로, 데모({@code examples/demo-site/frontend})와 새 사이트
 * 템플릿({@code package.json.tmpl})의 같은 패키지는 Dependabot 브랜치에서 사람이 맞춘다. 맞추지 않으면 여기서 실패한다.
 */
class FrontendVersionsTest {

    /** 작업 공간의 package.json(이 버전이 기준이다). */
    private static final List<String> WORKSPACE = List.of("frontend/package.json",
            "frontend/packages/kasl/package.json", "frontend/packages/kasl-config/package.json");

    /** 작업 공간 밖의 사본. */
    private static final List<String> COPIES = List.of("examples/demo-site/frontend/package.json",
            "tools/kasl-new-site/src/main/site-template/frontend/package.json.tmpl");

    private static final List<String> SECTIONS = List.of("dependencies", "devDependencies", "peerDependencies");

    /** 이름 → 버전 → 적힌 곳. KASL 자신의 패키지(@isaacwell/)는 뺀다. */
    private static void collect(String file, Map<String, Map<String, List<String>>> into) throws IOException {
        String text = Files.readString(DependabotConfigTest.repoRoot()
                .resolve(file), StandardCharsets.UTF_8);
        JsonNode json = new ObjectMapper().readTree(text);
        for (String section : SECTIONS) {
            for (Map.Entry<String, JsonNode> entry : json.path(section)
                    .properties()) {
                if (entry.getKey()
                        .startsWith("@isaacwell/")) {
                    continue;
                }
                into.computeIfAbsent(entry.getKey(), name -> new TreeMap<>())
                        .computeIfAbsent(entry.getValue()
                                .asString(""), version -> new ArrayList<>())
                        .add(file + " " + section);
            }
        }
    }

    @Nested
    @DisplayName("버전 테스트")
    class VersionsTest {

        @Test
        @DisplayName("같은 패키지는 작업 공간·데모·새 사이트 템플릿에서 버전이 하나이고, 사본의 패키지는 모두 작업 공간에 있다")
        void packages_sameVersionEverywhere() throws IOException {
            // Given
            Map<String, Map<String, List<String>>> workspace = new TreeMap<>();
            for (String file : WORKSPACE) {
                collect(file, workspace);
            }
            Map<String, Map<String, List<String>>> all = new TreeMap<>();
            for (String file : WORKSPACE) {
                collect(file, all);
            }
            for (String file : COPIES) {
                collect(file, all);
            }

            // When
            List<String> problems = new ArrayList<>();
            for (Map.Entry<String, Map<String, List<String>>> entry : all.entrySet()) {
                if (entry.getValue()
                        .size() > 1) {
                    problems.add(entry.getKey() + " 버전이 여럿입니다: " + entry.getValue());
                }
                if (!workspace.containsKey(entry.getKey())) {
                    problems.add(entry.getKey() + "가 frontend/ 작업 공간에 없습니다: " + entry.getValue());
                }
            }

            // Then
            assertThat(all).containsKeys("react", "@playwright/test", "typescript");
            assertThat(problems).isEmpty();
        }
    }
}
