package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ManagedDocsTest {

    @Nested
    @DisplayName("rewrite 테스트")
    class RewriteTest {

        @Test
        @DisplayName("사본 안의 링크는 두고, 사본 밖의 링크는 글 뒤에 KASL 저장소 경로를 적고, 데모 경로는 견본을 꺼내는 자리로 바꾼다")
        void rewrite_mixedLinks() {
            // Given
            Set<String> paths = Set.of(".claude/kasl/docs/recipes/post.md", ".claude/kasl/docs/recipes/README.md",
                    ".claude/kasl/docs/site-guide/upgrade.md");
            String text = """
                    [게시물형](post.md#스키마) [안내](../site-guide/upgrade.md) [레시피](../recipes/) [같은 문서](#위)
                    [운영 환경 조건](../environment/README.md#db-역할)과 [README](../../README.md), [W3C](https://w3.org/x.md)
                    견본: `examples/demo-site/frontend/src/features/example-post/` `[코드](../design/a.md)`
                    ```
                    [구역 안](../design/b.md)
                    ```""";

            // When
            String rewritten = ManagedDocs.rewrite(".claude/kasl/docs/recipes/README.md", text, paths);

            // Then
            assertThat(rewritten).isEqualTo(
                    """
                            [게시물형](post.md#스키마) [안내](../site-guide/upgrade.md) [레시피](../recipes/) [같은 문서](#위)
                            운영 환경 조건(KASL 저장소 `docs/environment/README.md`)과 README(KASL 저장소 `README.md`), [W3C](https://w3.org/x.md)
                            견본: `build/kasl-samples/frontend/src/features/example-post/` `[코드](../design/a.md)`
                            ```
                            [구역 안](../design/b.md)
                            ```""");
        }

        @Test
        @DisplayName("사본 밖의 링크가 공개하지 않는 내부 문서를 가리키면 사본을 만들지 않고 실패한다(코드 안의 글은 보지 않는다)")
        void rewrite_internalDocsLink_throws() {
            // Given
            Set<String> paths = Set.of(".claude/kasl/docs/recipes/README.md");
            String link = "[결정](../../internal-docs/design/decisions.md#o80)";
            String code = "`[결정](../../internal-docs/design/decisions.md)`";

            // When, Then
            assertThatThrownBy(() -> ManagedDocs.rewrite(".claude/kasl/docs/recipes/README.md", link, paths))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("docs/recipes/README.md")
                    .hasMessageContaining("내부 문서");
            assertThat(ManagedDocs.rewrite(".claude/kasl/docs/recipes/README.md", code, paths)).isEqualTo(code);
        }

        @Test
        @DisplayName("KASL 저장소가 든 줄과 그런 제목 아래의 절은 데모 경로를 바꾸지 않고, 같거나 높은 단계의 다음 제목부터 다시 바꾼다")
        void rewrite_repoOnlyLinesAndSections() {
            // Given
            String text = """
                    | 묶음 | KASL 저장소: `examples/demo-site/frontend/e2e/` |
                    견본: `examples/demo-site/a`
                    ## KASL 저장소에서
                    `examples/demo-site/b`
                    ### 아래 단계
                    `examples/demo-site/c`
                    ## 다음 절
                    `examples/demo-site/d`""";

            // When
            String rewritten = ManagedDocs.rewrite(".claude/kasl/docs/recipes/checks.md", text, Set.of());

            // Then
            assertThat(rewritten).isEqualTo("""
                    | 묶음 | KASL 저장소: `examples/demo-site/frontend/e2e/` |
                    견본: `build/kasl-samples/a`
                    ## KASL 저장소에서
                    `examples/demo-site/b`
                    ### 아래 단계
                    `examples/demo-site/c`
                    ## 다음 절
                    `build/kasl-samples/d`""");
        }

        @Test
        @DisplayName("상대 경로를 사본의 폴더에서 풀어 정리한다")
        void resolve_relative() {
            assertThat(ManagedDocs.resolve("docs/recipes/a.md", "../environment/README.md")).isEqualTo(
                    "docs/environment/README.md");
            assertThat(ManagedDocs.resolve("docs/recipes/a.md", "../../README.md")).isEqualTo("README.md");
            assertThat(ManagedDocs.resolve("docs/recipes/a.md", "./b.md")).isEqualTo("docs/recipes/b.md");
            assertThat(ManagedDocs.resolve("docs/recipes/a.md", "../site-guide/")).isEqualTo("docs/site-guide/");
        }
    }

    @Nested
    @DisplayName("bundled 테스트")
    class BundledTest {

        @Test
        @DisplayName("jar의 템플릿 원본에 KASL 저장소의 레시피와 사이트 안내가 모두 사본 자리로 들고, 사본은 KASL이 관리하는 파일이다")
        void bundled_containsEveryDoc() throws IOException {
            // Given
            Path docs = Path.of("../../docs")
                    .toAbsolutePath()
                    .normalize();
            List<String> expected = new ArrayList<>();
            for (String section : ManagedDocs.SECTIONS) {
                // repo-walk-allowed: 문서 폴더라 빌드·테스트가 그 안에 파일을 만들지 않는다(이 모듈은 kasl-repo-tools의 RepoTree를 쓰지 못한다)
                try (Stream<Path> walk = Files.walk(docs.resolve(section))) {
                    walk.filter(Files::isRegularFile)
                            .forEach(file -> expected.add(ManagedDocs.PREFIX + docs.relativize(file)
                                    .toString()
                                    .replace('\\', '/')));
                }
            }

            // When
            List<String> bundled = new ArrayList<>();
            for (String path : SiteTemplate.bundled()
                    .paths()) {
                if (ManagedDocs.isCopy(path)) {
                    bundled.add(path);
                }
            }

            // Then
            assertThat(expected).contains(".claude/kasl/docs/recipes/README.md",
                    ".claude/kasl/docs/site-guide/upgrade.md");
            assertThat(bundled).containsExactlyInAnyOrderElementsOf(expected)
                    .allMatch(path -> ManagedFiles.isManaged(path, SiteCi.NONE));
            String recipes = new String(SiteTemplate.bundled()
                    .read(".claude/kasl/docs/recipes/README.md"), StandardCharsets.UTF_8);
            assertThat(recipes).doesNotContain("examples/demo-site/")
                    .contains("build/kasl-samples/");
        }

        @Test
        @DisplayName("원본에서 KASL 저장소 전용인 줄(그 말이 든 줄과 그런 제목 아래의 절)은 사본에서도 데모 경로를 두고, 그 밖의 줄은 견본을 꺼내는 자리로 바꾼다")
        void bundled_repoOnlyLinesKeepDemoPath() throws IOException {
            // Given
            SiteTemplate template = SiteTemplate.bundled();
            Path docs = Path.of("../../docs")
                    .toAbsolutePath()
                    .normalize();
            List<String> wrong = new ArrayList<>();
            int repoOnlyDemoLines = 0;

            // When
            for (String path : template.paths()) {
                if (!ManagedDocs.isCopy(path) || !path.endsWith(".md")) {
                    continue;
                }
                String[] original = Files.readString(docs.resolve(ManagedDocs.repoPath(path)
                        .substring("docs/".length())), StandardCharsets.UTF_8)
                        .split("\n", -1);
                String[] copy = new String(template.read(path), StandardCharsets.UTF_8).split("\n", -1);
                boolean[] repoOnly = ManagedDocs.repoOnlyLines(original);
                // 사본은 맨 앞에 KASL이 관리하는 파일 표시 한 줄이 더해진다
                int offset = copy.length - original.length;
                for (int index = 0; index < original.length; index++) {
                    if (!original[index].contains(ManagedDocs.DEMO_PATH)) {
                        continue;
                    }
                    String copied = copy[index + offset];
                    boolean kept = copied.contains(ManagedDocs.DEMO_PATH) && !copied.contains(ManagedDocs.SAMPLES_PATH);
                    if (repoOnly[index]) {
                        repoOnlyDemoLines++;
                    }
                    if (kept != repoOnly[index]) {
                        wrong.add(path + ":" + (index + 1) + (repoOnly[index] ? " (KASL 저장소 전용인데 바뀜)" : " (안 바뀜)"));
                    }
                }
            }

            // Then
            assertThat(repoOnlyDemoLines).as("checks.md의 KASL 저장소 전용 줄이 검사 대상에 듭니다")
                    .isPositive();
            assertThat(wrong).isEmpty();
        }

        @Test
        @DisplayName("사본으로 옮긴 문서의 상대 링크는 모두 사본 안의 파일을 가리킨다")
        void bundled_linksStayInsideCopy() {
            // Given
            SiteTemplate template = SiteTemplate.bundled();
            List<String> outside = new ArrayList<>();
            Pattern link = Pattern.compile("\\]\\(([^)\\s#]+)(#[^)\\s]*)?\\)");

            // When
            for (String path : template.paths()) {
                if (!ManagedDocs.isCopy(path) || !path.endsWith(".md")) {
                    continue;
                }
                boolean fenced = false;
                for (String line : new String(template.read(path), StandardCharsets.UTF_8).split("\n", -1)) {
                    if (line.strip()
                            .startsWith("```")) {
                        fenced = !fenced;
                        continue;
                    }
                    Matcher found = link.matcher(line.replaceAll("`[^`]*`", ""));
                    while (!fenced && found.find()) {
                        String target = found.group(1);
                        if (target.contains(":")) {
                            continue;
                        }
                        String resolved = ManagedDocs.resolve(path, target);
                        boolean exists = template.read(resolved) != null || pathsStartWith(template, resolved);
                        if (!exists) {
                            outside.add(path + ": " + target);
                        }
                    }
                }
            }

            // Then
            assertThat(outside).isEmpty();
        }

        private static boolean pathsStartWith(SiteTemplate template, String folder) {
            String prefix = folder.endsWith("/") ? folder : folder + "/";
            for (String path : template.paths()) {
                if (path.startsWith(prefix)) {
                    return true;
                }
            }
            return false;
        }
    }
}
