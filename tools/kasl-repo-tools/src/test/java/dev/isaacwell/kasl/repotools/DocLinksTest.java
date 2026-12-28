package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.newsite.ManagedDocs;
import dev.isaacwell.kasl.newsite.SiteTemplate;
import dev.isaacwell.kasl.repotools.newsite.RepoSiteTemplate;

/**
 * 저장소의 마크다운 문서에 적은 상대 링크가 있는 파일을 가리키고, {@code #앵커}가 그 문서의 제목에서 나온 앵커인지 본다. 제목을 바꾸거나 파일을 옮긴 뒤 링크가 끊긴 채 남는 것을 막는다. 제목에
 * 명령이 들어 있으면 명령 이름을 바꿀 때 앵커도 바뀐다.
 *
 * <p>
 * 앵커는 GitHub·Forgejo의 규칙으로 만든다: 소문자로 바꾸고, 글자·숫자·밑줄·붙임표·공백 밖의 문자를 지우고, 공백을 붙임표로 바꾼다. 같은 앵커가 또 나오면 {@code -1},
 * {@code -2}를 붙인다.
 *
 * <p>
 * 코드 구역({@code ```}), 글 안의 코드({@code `…`}), 바깥 주소({@code https:} 등)는 보지 않는다. 대상에 {@code /}나 {@code .}이 없는 것도 보지
 * 않는다({@code [분·시간·일](W109)}처럼 링크가 아니라 괄호를 쓴 글).
 */
class DocLinksTest {

    private static final Pattern FENCE = Pattern.compile("^\\s*```");

    private static final Pattern INLINE_CODE = Pattern.compile("`[^`]*`");

    private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)");

    private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+(.*?)\\s*#*\\s*$");

    private static final Pattern HTML_ANCHOR = Pattern.compile("<a (?:name|id)=\"([^\"]+)\"");

    private static final Pattern SCHEME = Pattern.compile("^[a-z][a-z0-9+.-]*:");

    /** 제목의 앵커(GitHub·Forgejo 규칙). */
    static String slug(String heading) {
        return heading.strip()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}_\\- ]", "")
                .replace(' ', '-');
    }

    /** 문서의 앵커 전부(제목과 {@code <a name|id>}). 코드 구역 안의 제목은 넣지 않는다. */
    static Set<String> anchors(String markdown) {
        Set<String> found = new LinkedHashSet<>();
        Map<String, Integer> counts = new HashMap<>();
        boolean fenced = false;
        for (String line : markdown.split("\n", -1)) {
            if (FENCE.matcher(line)
                    .find()) {
                fenced = !fenced;
                continue;
            }
            if (fenced) {
                continue;
            }
            Matcher heading = HEADING.matcher(line);
            if (heading.matches()) {
                String base = slug(heading.group(1));
                int seen = counts.getOrDefault(base, 0);
                counts.put(base, seen + 1);
                found.add(seen == 0 ? base : base + "-" + seen);
            }
        }
        Matcher html = HTML_ANCHOR.matcher(markdown);
        while (html.find()) {
            found.add(html.group(1));
        }
        return found;
    }

    /** 한 문서의 끊긴 링크를 {@code 경로:줄: 이유 대상}으로 돌려준다. {@code file}은 {@code root}에 대한 경로다. */
    static List<String> brokenLinks(Path root, String file, String text) throws IOException {
        List<String> found = new ArrayList<>();
        Path source = root.resolve(file);
        String[] lines = text.split("\n", -1);
        boolean fenced = false;
        for (int index = 0; index < lines.length; index++) {
            if (FENCE.matcher(lines[index])
                    .find()) {
                fenced = !fenced;
                continue;
            }
            if (fenced) {
                continue;
            }
            Matcher link = LINK.matcher(INLINE_CODE.matcher(lines[index])
                    .replaceAll(""));
            while (link.find()) {
                String target = link.group(1);
                if (SCHEME.matcher(target)
                        .find() || !(target.startsWith("#") || target.contains("/") || target.contains("."))) {
                    continue;
                }
                int hash = target.indexOf('#');
                String pathPart = hash < 0 ? target : target.substring(0, hash);
                String fragment = hash < 0 ? "" : URLDecoder.decode(target.substring(hash + 1), StandardCharsets.UTF_8);
                Path resolved = pathPart.isEmpty()
                        ? source
                        : source.resolveSibling(URLDecoder.decode(pathPart, StandardCharsets.UTF_8))
                                .normalize();
                String where = file + ":" + (index + 1) + ": ";
                if (!Files.exists(resolved)) {
                    found.add(where + "없는 경로 " + target);
                    continue;
                }
                if (!fragment.isEmpty() && Files.isRegularFile(resolved) && resolved.toString()
                        .endsWith(".md")
                        && !anchors(Files.readString(resolved, StandardCharsets.UTF_8)).contains(fragment)) {
                    found.add(where + "없는 앵커 " + target);
                }
            }
        }
        return found;
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @Nested
    @DisplayName("slug 테스트")
    class SlugTest {

        @Test
        @DisplayName("제목의 코드 표시·쌍점·점·빗금을 지우고 공백을 붙임표로 바꾼 소문자 앵커를 만든다")
        void slug_headingWithCodeAndPunctuation_returnsGithubAnchor() {
            // Given
            String heading = "프론트: `./kasl-repo build frontend`";

            // When
            String anchor = slug(heading);

            // Then
            assertThat(anchor).isEqualTo("프론트-kasl-repo-build-frontend");
        }

        @Test
        @DisplayName("괄호와 영문 대문자가 든 제목은 괄호를 지우고 소문자로 바꾼다")
        void slug_headingWithParentheses_dropsParentheses() {
            // Given
            String heading = "대기열: 예산에 맞춰 함께 (CPU)";

            // When
            String anchor = slug(heading);

            // Then
            assertThat(anchor).isEqualTo("대기열-예산에-맞춰-함께-cpu");
        }
    }

    @Nested
    @DisplayName("anchors 테스트")
    class AnchorsTest {

        @Test
        @DisplayName("같은 제목은 두 번째부터 -1을 붙이고 코드 구역 안의 제목은 넣지 않는다")
        void anchors_duplicateAndFencedHeadings_numbersDuplicatesAndSkipsFenced() {
            // Given
            String markdown = """
                    # 제목
                    ## 옵션
                    ```
                    # 코드 안
                    ```
                    ## 옵션
                    <a name="따로"></a>""";

            // When
            Set<String> found = anchors(markdown);

            // Then
            assertThat(found).containsExactly("제목", "옵션", "옵션-1", "따로");
        }
    }

    @Nested
    @DisplayName("brokenLinks 테스트")
    class BrokenLinksTest {

        @Test
        @DisplayName("없는 파일과 없는 앵커를 찾고, 맞는 링크·바깥 주소·코드 안·링크가 아닌 괄호는 넘어간다")
        void brokenLinks_mixedLinks_findsOnlyMissingTargets(@TempDir Path root) throws IOException {
            // Given
            Files.createDirectories(root.resolve("docs"));
            Files.writeString(root.resolve("docs/b.md"), "# 빌드: `./kasl-repo build`\n", StandardCharsets.UTF_8);
            String text = """
                    # 여기
                    [맞음](b.md#빌드-kasl-repo-build) [같은 문서](#여기) [폴더](../docs/)
                    [옛 앵커](b.md#빌드-kasl-build) [없는 파일](c.md) [없는 앵커](#저기)
                    [바깥](https://example.org/x.md) `[코드](d.md)` [분·시간](W109)
                    ```
                    [구역 안](e.md)
                    ```""";
            Files.writeString(root.resolve("docs/a.md"), text, StandardCharsets.UTF_8);

            // When
            List<String> found = brokenLinks(root, "docs/a.md", text);

            // Then
            assertThat(found).containsExactly("docs/a.md:3: 없는 앵커 b.md#빌드-kasl-build", "docs/a.md:3: 없는 경로 c.md",
                    "docs/a.md:3: 없는 앵커 #저기");
        }
    }

    @Nested
    @DisplayName("repository 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("추적하는 마크다운 문서의 상대 링크와 앵커가 모두 있는 곳을 가리킨다")
        void repository_trackedMarkdown_hasNoBrokenLinks() throws IOException, InterruptedException {
            // Given
            Path root = repoRoot();
            List<String> files = TrackedFiles.list(root, "*.md");

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    found.addAll(brokenLinks(root, file, Files.readString(path, StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).isNotEmpty();
            assertThat(found).as("링크를 고치거나 바뀐 제목의 앵커로 바꾸세요")
                    .isEmpty();
        }
        @Test
        @DisplayName("사이트에 넣는 KASL 문서의 사본(.claude/kasl/docs/)도 상대 링크와 앵커가 모두 사본 안의 있는 곳을 가리킨다")
        void repository_managedDocsCopy_hasNoBrokenLinks(@TempDir Path site) throws IOException {
            // Given: 템플릿 원본의 사본을 사이트처럼 폴더에 쓴다(그 밖의 템플릿 파일은 쓰지 않는다: 사본 밖은 없는 것으로 본다)
            SiteTemplate template = RepoSiteTemplate.load(repoRoot());
            List<String> files = new ArrayList<>();
            for (String path : template.paths()) {
                byte[] content = template.read(path);
                if (ManagedDocs.isCopy(path) && content != null) {
                    Path target = site.resolve(path);
                    Files.createDirectories(target.getParent());
                    Files.write(target, content);
                    files.add(path);
                }
            }

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                if (file.endsWith(".md")) {
                    found.addAll(brokenLinks(site, file, Files.readString(site.resolve(file), StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).contains(".claude/kasl/docs/recipes/README.md");
            assertThat(found).as("사본 안의 링크가 끊겼습니다: 원본의 링크를 고치거나 ManagedDocs의 바꾸기 규칙을 확인하세요")
                    .isEmpty();
        }
    }
}
