package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 마크다운 문서가 쓴 대로 보이는지 본다. CommonMark(GitHub, 사이트의 문서 화면)로 읽으면 글자가 사라지거나 기호가 그대로 보이는 세 가지를 잡는다.
 *
 * <ul>
 * <li>백틱 없이 적은 HTML 태그({@code
 *
<h1>}): 태그로 읽혀 글자가 사라진다. 앵커({@code <a id|name>})는 넘긴다
 * <li>대괄호 바로 뒤의 괄호에 코드를 적은 것({@code [전체 메뉴](`/all-menus`)}): 깨진 링크가 된다
 * <li>굵게 표시가 되지 않는 별표({@code **"이름"**으로}): 닫는 별표의 앞이 문장 부호이고 뒤가 글자이거나, 여는 별표의 앞이 글자이고 뒤가 문장 부호이면 강조가 아니다. 문장 부호를 별표 밖에
 * 둔다({@code "**이름**"으로})
 * </ul>
 * 코드 구역({@code ```})과 HTML 주석은 보지 않는다. 별표는 한 줄에서 여닫는 것으로 본다.
 */
class DocMarkdownTest {

    private static final Pattern FENCE = Pattern.compile("^\\s*(```|~~~)");

    private static final Pattern INLINE_CODE = Pattern.compile("(?<!`)(`+)(?!`)(.+?)(?<!`)\\1(?!`)");

    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");

    private static final Pattern HTML_TAG = Pattern.compile("</?[A-Za-z][A-Za-z0-9-]*(?:\\s[^<>]*)?/?>");

    private static final Pattern ANCHOR = Pattern.compile("<a (?:id|name)=\"[^\"]+\">|</a>");

    /** 글 안의 코드를 바꿔 둔 글자. CommonMark에서 코드의 백틱처럼 문장 부호로 센다. */
    private static final char CODE = '`';

    private static final Pattern CODE_LINK = Pattern.compile("\\]\\([^)\\s]*" + CODE);

    /** 수동 PDF 변환기의 견본. 강조를 한국어에 맞게 읽는 변환기의 동작을 보려고 일부러 둔 글이다. */
    private static final String FIXTURES = "frontend/scripts/manual/fixtures/";

    /** 한 문서의 문제를 {@code 경로:줄: 이유}로 돌려준다. */
    static List<String> problems(String file, String markdown) {
        List<String> found = new ArrayList<>();
        // 주석을 지워도 줄 번호가 그대로이게 줄바꿈은 남긴다
        String text = COMMENT.matcher(markdown)
                .replaceAll(comment -> "\n".repeat((int) comment.group()
                        .chars()
                        .filter(c -> c == '\n')
                        .count()));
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
            String line = INLINE_CODE.matcher(lines[index])
                    .replaceAll(String.valueOf(CODE));
            String where = file + ":" + (index + 1) + ": ";
            Matcher tag = HTML_TAG.matcher(line);
            while (tag.find()) {
                if (!ANCHOR.matcher(tag.group())
                        .matches()) {
                    found.add(where + "백틱 없는 HTML 태그 " + tag.group());
                }
            }
            if (CODE_LINK.matcher(line)
                    .find()) {
                found.add(where + "대괄호 바로 뒤의 괄호가 링크로 읽힘");
            }
            for (String emphasis : brokenEmphasis(line)) {
                found.add(where + "굵게 표시되지 않는 별표 " + emphasis);
            }
        }
        return found;
    }

    /** 강조로 읽히지 않는 별표와 그 앞뒤 글자. 여는 것과 닫는 것이 번갈아 나온다고 본다. */
    private static List<String> brokenEmphasis(String line) {
        List<String> found = new ArrayList<>();
        boolean opening = true;
        for (int at = line.indexOf("**"); at >= 0; at = line.indexOf("**", at + 2)) {
            char before = at == 0 ? ' ' : line.charAt(at - 1);
            char after = at + 2 >= line.length() ? ' ' : line.charAt(at + 2);
            char inside = opening ? after : before;
            char outside = opening ? before : after;
            if (punctuation(inside) && !punctuation(outside) && !Character.isWhitespace(outside)) {
                found.add(line.substring(Math.max(0, at - 8), Math.min(line.length(), at + 6)));
            }
            opening = !opening;
        }
        return found;
    }

    /** CommonMark의 문장 부호(유니코드의 P와 S). */
    private static boolean punctuation(char c) {
        return Pattern.matches("[\\p{P}\\p{S}]", String.valueOf(c));
    }

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("백틱 없는 HTML 태그를 찾고, 코드 안·주석·앵커·주소·한글 자리 표시는 넘어간다")
        void problems_htmlTag_findsOnlyBareTags() {
            // Given
            String text = """
                    본문의 <h1>과 "<html lang>이 없으면"
                    `<h1>`과 <!-- <b> --> <a id="x"></a> <https://example.org> <버전>
                    ```
                    <h2>
                    ```""";

            // When, Then
            assertThat(problems("a.md", text)).containsExactly("a.md:1: 백틱 없는 HTML 태그 <h1>",
                    "a.md:1: 백틱 없는 HTML 태그 <html lang>");
        }

        @Test
        @DisplayName("대괄호 바로 뒤의 괄호에 코드가 있으면 찾고, 링크와 떨어진 괄호는 넘어간다")
        void problems_codeInLinkTarget_isFound() {
            // Given
            String text = """
                    관리자 [전체 메뉴](`/all-menus`)가
                    [`명령`](a.md) "전체 메뉴"(`/all-menus`)""";

            // When, Then
            assertThat(problems("a.md", text)).containsExactly("a.md:1: 대괄호 바로 뒤의 괄호가 링크로 읽힘");
        }

        @Test
        @DisplayName("문장 부호와 글자 사이에 끼어 강조가 되지 않는 별표를 찾는다")
        void problems_emphasisNextToPunctuation_isFound() {
            // Given
            String text = """
                    **[저장]**을 누릅니다
                    기준은**"이름"** 입니다
                    "**이름**"으로 **[저장]** 버튼, **굵게**는 **끝.**
                    **앞**과 **`코드`**""";

            // When, Then
            assertThat(problems("a.md", text)).hasSize(2)
                    .allSatisfy(problem -> assertThat(problem).contains("굵게 표시되지 않는 별표"))
                    .satisfiesExactly(first -> assertThat(first).startsWith("a.md:1:"),
                            second -> assertThat(second).startsWith("a.md:2:"));
        }
    }

    @Nested
    @DisplayName("repository 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("추적하는 마크다운 문서에 글자가 사라지거나 기호가 그대로 보이는 곳이 없다")
        void repository_trackedMarkdown_rendersAsWritten() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> files = TrackedFiles.list(root, "*.md", "*.md.tmpl");

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (!file.startsWith(FIXTURES) && Files.isRegularFile(path)) {
                    found.addAll(problems(file, Files.readString(path, StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).isNotEmpty();
            assertThat(found).as("태그는 백틱으로 감싸고, 대괄호와 괄호를 떼고, 문장 부호는 별표 밖에 두세요")
                    .isEmpty();
        }
    }
}
