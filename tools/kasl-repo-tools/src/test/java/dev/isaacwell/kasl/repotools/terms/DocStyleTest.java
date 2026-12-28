package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.repotools.TrackedFiles;

/**
 * 공개 문서가 합니다체인지 본다: 평서체(한다체) 문장 끝과 평서체 의문형으로 끝나는 제목("…하나", "…인가")을 잡는다.
 *
 * <p>
 * 대상은 git이 추적하는 {@code *.md}와 {@code *.md.tmpl} 가운데 공개 트리에 들어가는 것이다({@code scripts/public/exclude.txt}의 경로는 뺀다). 코드
 * 구역({@code ```}, {@code ~~~}), 글 안의 코드({@code `…`}), HTML 주석, 따옴표 안의 글("…", “…”)은 보지 않는다. 코드 주석·테스트 이름·인용은 평서체로 쓰기
 * 때문이다. 문장 끝은 {@link OutputWordingTest}와 같은 규칙으로 잡는다(합니다체, 조사 "보다·마다", 홀로 쓴 부사 "다"는 넘긴다). 글 안의 코드 바로 뒤에 붙은 서술격
 * "다"({@code `x`다.})도 잡는다.
 *
 * <p>
 * 평서체가 아닌데 같은 모양인 것(연결형 "…하다 막히거나", 낱말 "가나다")은 허용 목록({@link #ALLOWED})에 파일과 글자 그대로를 이유와 함께 둔다. 쓰이지 않는 허용 항목도 실패로 본다.
 */
class DocStyleTest {

    /** 평서체 의문형 제목: 마지막 낱말이 "나"나 받침 ㄴ 뒤의 "가"(는가·인가·한가)로 끝난다. 물음표는 있어도 된다. */
    static final Pattern QUESTION_HEADING = Pattern.compile("([가-힣]+)(나|가)\\??$");

    /** 본문의 평서체 의문문: "…는가", "…인가", "…은가" 뒤에 물음표·마침표나 줄 끝이 온다. */
    static final Pattern QUESTION_SENTENCE = Pattern.compile("[가-힣]*(?:는|인|은)가(?=$|[?.])");

    private static final Pattern HEADING = Pattern.compile("^\\s{0,3}#{1,6}\\s+(.*?)\\s*#*\\s*$");
    private static final Pattern FENCE = Pattern.compile("^\\s*(```+|~~~+)");
    private static final Pattern INLINE_CODE = Pattern.compile("`[^`]*`");
    private static final Pattern QUOTED = Pattern.compile("\"[^\"]*\"|“[^”]*”");

    /** 받침 ㄴ의 번호(유니코드 조합 순서). */
    private static final int JONG_NIEUN = 4;

    /**
     * 허용 항목.
     *
     * @param path
     *            저장소 루트에 대한 파일 경로
     * @param text
     *            허용하는 글자 그대로(줄에 이 글자가 있고 찾은 말이 그 안에 있으면 허용한다)
     * @param reason
     *            이유
     */
    record Allowed(String path, String text, String reason) {
    }

    static final List<Allowed> ALLOWED = List.of(
            new Allowed("docs/dev-setup/README.md", "진행하다 막히거나",
                    "연결형 \"-다(가)\"다. 문장이 이어진다"),
            new Allowed("docs/site-guide/release-deploy.md", "옮기다 깨진",
                    "연결형 \"-다(가)\"다. 문장이 이어진다"),
            new Allowed("frontend/packages/kasl/docs/adding-components.md", "열렸다 닫히는",
                    "연결형 \"-다(가)\"다. 문장이 이어진다"),
            new Allowed("frontend/packages/kasl/docs/editor-manual-check.md", "번호 모양(가나다, ①)",
                    "번호 모양의 이름 \"가나다\"다"),
            new Allowed("frontend/packages/kasl/docs/editor-manual-check.md", "번호 모양이 가나다, ①",
                    "번호 모양의 이름 \"가나다\"다"));

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 공개 트리에서 빼는 경로({@code scripts/public/exclude.txt}). 폴더는 {@code /}로 끝난다. */
    static List<String> excluded(Path root) throws IOException {
        List<String> paths = new ArrayList<>();
        for (String line : Files.readAllLines(root.resolve("scripts/public/exclude.txt"), StandardCharsets.UTF_8)) {
            String path = line.strip();
            if (!path.isEmpty() && !path.startsWith("#")) {
                paths.add(path);
            }
        }
        return paths;
    }

    /** 검사할 문서(저장소 루트에 대한 경로). */
    static List<String> targets(Path root) throws IOException, InterruptedException {
        List<String> excluded = excluded(root);
        List<String> found = new ArrayList<>();
        for (String path : TrackedFiles.list(root, "*.md", "*.md.tmpl")) {
            boolean skip = excluded.stream()
                    .anyMatch(e -> e.endsWith("/") ? path.startsWith(e) : path.equals(e));
            if (!skip && Files.isRegularFile(root.resolve(path))) {
                found.add(path);
            }
        }
        return found;
    }

    /** 검사할 한 줄의 글자. 글 안의 코드는 {@code C}로, 따옴표 안의 글은 빈 따옴표로 바꾼다. */
    record Text(int line, String text, boolean heading) {
    }

    /** 문서에서 볼 줄. 코드 구역과 HTML 주석은 뺀다. */
    static List<Text> texts(String markdown) {
        List<Text> texts = new ArrayList<>();
        String[] lines = markdown.split("\n", -1);
        @Nullable
        String fence = null;
        boolean inComment = false;
        for (int k = 0; k < lines.length; k++) {
            String line = lines[k];
            Matcher open = FENCE.matcher(line);
            if (fence != null) {
                if (open.find() && open.group(1)
                        .startsWith(fence)) {
                    fence = null;
                }
                continue;
            }
            if (!inComment && open.find()) {
                fence = open.group(1)
                        .substring(0, 3);
                continue;
            }
            StringBuilder kept = new StringBuilder();
            int i = 0;
            while (i < line.length()) {
                if (inComment) {
                    int end = line.indexOf("-->", i);
                    if (end < 0) {
                        i = line.length();
                    } else {
                        inComment = false;
                        i = end + 3;
                    }
                } else {
                    int start = line.indexOf("<!--", i);
                    if (start < 0) {
                        kept.append(line, i, line.length());
                        i = line.length();
                    } else {
                        kept.append(line, i, start);
                        inComment = true;
                        i = start + 4;
                    }
                }
            }
            String text = QUOTED.matcher(INLINE_CODE.matcher(kept.toString())
                    .replaceAll("C"))
                    .replaceAll("\"\"");
            Matcher heading = HEADING.matcher(text);
            if (heading.matches()) {
                texts.add(new Text(k + 1, heading.group(1), true));
            } else {
                texts.add(new Text(k + 1, text, false));
            }
        }
        return texts;
    }

    /** 제목이 평서체 의문형으로 끝나는가. 수사 "하나"는 의문형이 아니다. */
    static boolean isQuestionHeading(String heading) {
        Matcher m = QUESTION_HEADING.matcher(heading.strip());
        if (!m.find()) {
            return false;
        }
        String word = m.group(1) + m.group(2);
        if (m.group(2)
                .equals("나")) {
            return !word.equals("하나");
        }
        char before = m.group(1)
                .charAt(m.group(1)
                        .length() - 1);
        return (before - '가') % 28 == JONG_NIEUN;
    }

    /** 한 줄에서 찾은 평서체 문장 끝과 의문형. */
    static List<String> findings(Text text) {
        List<String> found = new ArrayList<>();
        for (String word : OutputWordingTest.findings(text.text())) {
            if (!word.startsWith("은어 ")) {
                found.add(word);
            }
        }
        Matcher question = QUESTION_SENTENCE.matcher(text.text());
        while (question.find()) {
            found.add(question.group());
        }
        if (text.heading() && isQuestionHeading(text.text())) {
            found.add("의문형 제목");
        }
        return found;
    }

    private static @Nullable Allowed allowedFor(String path, String raw, String finding) {
        for (Allowed allowed : ALLOWED) {
            if (allowed.path()
                    .equals(path)
                    && raw.contains(allowed.text())
                    && allowed.text()
                            .contains(finding)) {
                return allowed;
            }
        }
        return null;
    }

    /** 한 문서에서 찾은 것. 허용된 것은 {@code used}에 더하고 나머지를 실패로 돌려준다. */
    static List<String> violations(String path, String markdown, Set<Allowed> used) {
        String[] raw = markdown.split("\n", -1);
        List<String> found = new ArrayList<>();
        for (Text text : texts(markdown)) {
            String line = raw[text.line() - 1];
            for (String finding : findings(text)) {
                Allowed allowed = allowedFor(path, line, finding);
                if (allowed != null) {
                    used.add(allowed);
                    continue;
                }
                found.add(path + ":" + text.line() + ": \"" + finding + "\" | " + line.strip());
            }
        }
        return found;
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("공개 문서에 평서체 문장 끝과 의문형 제목이 없다(허용 목록의 것만 남는다)")
        void violations_repository_findsNone() throws IOException, InterruptedException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            List<String> paths = targets(root);
            for (String path : paths) {
                found.addAll(violations(path, Files.readString(root.resolve(path), StandardCharsets.UTF_8), used));
            }

            // Then
            assertThat(paths).contains("README.md", "docs/dev-setup/README.md",
                    "tools/kasl-new-site/src/main/site-template/README.md.tmpl",
                    "backend/kasl-ai/src/main/resources/ai/admin-guide.md")
                    .noneMatch(p -> p.startsWith("internal-docs/"));
            assertThat(found).as("평서체·의문형(파일:줄: 찾은 말 | 줄). 합니다체로, 제목은 명사형으로 쓰세요. 평서체가 아니면 ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(ALLOWED).as("쓰이지 않는 허용 항목")
                    .allMatch(used::contains);
        }

        @Test
        @DisplayName("본문의 평서체 문장 끝과 의문문, 의문형 제목을 잡는다")
        void violations_plainStyle_findsEndingsAndQuestions() {
            // Given
            String markdown = """
                    # 어느 명령을 쓰나
                    ## 무엇이 필요한가?
                    빌드를 돌린다. 결과는 표에 있다
                    값은 `ec2`다.
                    | 단계 | 확인한다 |
                    이 값은 맞는가?
                    """;

            // When
            List<String> found = violations("a.md", markdown, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("a.md:1: \"의문형 제목\" | # 어느 명령을 쓰나",
                    "a.md:2: \"의문형 제목\" | ## 무엇이 필요한가?",
                    "a.md:3: \"돌린다\" | 빌드를 돌린다. 결과는 표에 있다",
                    "a.md:3: \"있다\" | 빌드를 돌린다. 결과는 표에 있다",
                    "a.md:4: \"다\" | 값은 `ec2`다.",
                    "a.md:5: \"확인한다\" | | 단계 | 확인한다 |",
                    "a.md:6: \"맞는가\" | 이 값은 맞는가?");
        }

        @Test
        @DisplayName("합니다체, 부사 다, 조사, 코드 구역, 글 안의 코드, 따옴표, HTML 주석, 명사형 제목은 넘긴다")
        void violations_allowedShapes_findsNone() {
            // Given
            String markdown = """
                    ## 백엔드: 기능 하나 = 패키지 하나
                    ## 다. 표
                    ## 대상
                    둘 다 확인했습니다. 다 봤으면 멈춥니다. 7일보다 길게, push마다 봅니다.
                    테스트 이름 "구조를 본다"와 “고친다”는 그대로 둡니다. `./kasl build`로 만든다는 `x`
                    <!-- 테스트가 비교한다 -->
                    <!-- 여러 줄 주석은
                    끝까지 넘긴다 -->
                    ```bash
                    # 서버를 멈춘다
                    ```
                    ~~~
                    echo 끝났다
                    ~~~
                    """;

            // When
            List<String> found = violations("a.md", markdown, new LinkedHashSet<>());

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("허용 목록은 그 파일의 그 글자에서만 쓰인다")
        void violations_allowList_appliesOnlyToListedFile() {
            // Given
            String markdown = "확인하지 않은 길로 진행하다 막히거나 되는 것을 확인했다면 적습니다.\n";
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            List<String> listed = violations("docs/dev-setup/README.md", markdown, used);
            List<String> other = violations("docs/other.md", markdown, new LinkedHashSet<>());

            // Then
            assertThat(listed).isEmpty();
            assertThat(used).extracting(Allowed::text)
                    .containsExactly("진행하다 막히거나");
            assertThat(other).containsExactly(
                    "docs/other.md:1: \"진행하다\" | 확인하지 않은 길로 진행하다 막히거나 되는 것을 확인했다면 적습니다.");
        }
    }

    @Nested
    @DisplayName("isQuestionHeading 테스트")
    class IsQuestionHeadingTest {

        @Test
        @DisplayName("…나와 받침 ㄴ 뒤의 …가로 끝나는 제목은 의문형이고 하나와 다른 …가는 아니다")
        void isQuestionHeading_endings_separatesQuestionsFromNouns() {
            // When
            List<Boolean> questions = List.of(isQuestionHeading("어느 문서부터 보나"), isQuestionHeading("누구를 위한 것인가"),
                    isQuestionHeading("어떤 권한이 왜 필요한가"), isQuestionHeading("무엇이 언제 올라가나?"));
            List<Boolean> nouns = List.of(isQuestionHeading("기능 하나 = 패키지 하나"), isQuestionHeading("국가"),
                    isQuestionHeading("올라가는 것과 시기"), isQuestionHeading("Testcontainers와 `DOCKER_HOST`"));

            // Then
            assertThat(questions).containsOnly(true);
            assertThat(nouns).containsOnly(false);
        }
    }

    @Nested
    @DisplayName("targets 테스트")
    class TargetsTest {

        @Test
        @DisplayName("검사 대상은 공개 트리에서 빼는 경로를 넣지 않는다")
        void targets_repository_skipsExcludedPaths() throws IOException, InterruptedException {
            // Given
            Path root = repoRoot();
            List<String> excluded = excluded(root);

            // When
            List<String> paths = targets(root);

            // Then
            assertThat(excluded).contains("internal-docs/");
            assertThat(paths).isNotEmpty()
                    .allMatch(p -> excluded.stream()
                            .noneMatch(e -> e.endsWith("/") ? p.startsWith(e) : p.equals(e)));
        }
    }
}
