package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.MalformedInputException;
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
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 개발용·운영용 명령이 사람에게 보이는 출력이 합니다체이고 은어("내렸다", "떴다", "띄운다" 등)를 쓰지 않는지 본다.
 *
 * <p>
 * 대상은 개발용 명령({@code tools/kasl-devtools}, {@code tools/kasl-repo-tools}, {@code tools/kasl-new-site}의
 * {@code src/main/java}), 운영자 명령({@code infra/kasl-infra-tools/src/main/java}), Gradle
 * 플러그인({@code backend/gradle-plugin/src/main}의 Kotlin·kts), 서버 스크립트({@code infra/server}), {@code scripts}에 있는 셸 스크립트다.
 * 자바·Kotlin은 주석을 빼고 문자열 글자와 텍스트 블록만 보고, 셸은 주석을 뺀 줄과 here document의 본문을 본다. 평서체 문장 끝은 한글 낱말이 "다"로 끝나고 뒤에 글자가 이어지지 않는 형태로
 * 잡는다("합니다", 조사 "보다·마다", 부사 "다"는 넘긴다).
 *
 * <p>
 * 법령 원문의 인용과 만든 파일의 내용처럼 화면 출력이 아닌 것은 허용 목록({@link #ALLOWED})에 파일과 글자 그대로를 이유와 함께 둔다. 쓰이지 않는 허용 항목도 실패로 본다. 만든 파일에 쓰는
 * 주석(문자열이 {@code #}, {@code //}로 시작하는 것)은 {@link #isFileComment(String)}가 넘긴다.
 *
 * <p>
 * 예외, 로그, 테스트의 실패 메시지, 프론트 빌드 도구의 문구는 {@link DeveloperMessageToneTest}가 본다.
 */
class OutputWordingTest {

    /** 평서체 문장 끝: "다"로 끝나는 한글 낱말 뒤에 글자가 이어지지 않는다. */
    static final Pattern PLAIN_ENDING = Pattern.compile("([가-힣]*)다(?=$|[\\s.,:;!?)\\]\"'(/·—…\\-]|\\\\n|\\\\t|%n)");

    /** 영문·숫자·괄호 바로 뒤의 서술격 "다"(예: "ec2다", "(MiB)다"). */
    static final Pattern AFTER_LATIN = Pattern
            .compile("(?<=[A-Za-z0-9)}\\]>_])다(?=$|[\\s.,:;!?)\\]\"'(/·—…\\-]|\\\\n|\\\\t|%n)");

    /** 평서체가 아닌 "다"로 끝나는 낱말: 조사 "보다", "마다". 합니다체("ㅂ니다")는 {@link #isPolite(String)}가 가른다. */
    static final List<String> NOT_PLAIN = List.of("보다", "마다");

    /** 한글 음절의 받침 ㅂ의 번호(유니코드 조합 순서). */
    private static final int JONG_BIEUP = 17;

    /** 은어: 내리다·올리다·띄우다·뜨다(서비스를 멈추고 켜는 뜻). 합니다체로 바꾼 형태(띄웁니다, 떠 있습니다)도 잡는다. "내려받다"는 넘긴다. */
    static final Pattern SLANG = Pattern
            .compile("띄[우웠운울워웁]|떴|뜬다|뜹니|뜨[지면는]|떠 있|내[렸린리려립](?!받)|올[렸린리려립]");

    /** 검사할 폴더(저장소 루트에 대한 경로). */
    static final List<String> ROOTS = List.of("tools/kasl-devtools/src/main/java",
            "tools/kasl-repo-tools/src/main/java",
            "tools/kasl-new-site/src/main/java", "infra/kasl-infra-tools/src/main/java",
            "backend/gradle-plugin/src/main",
            "infra/server", "scripts");

    /**
     * 허용 항목.
     *
     * @param path
     *            저장소 루트에 대한 파일 경로
     * @param text
     *            허용하는 글자 그대로(문자열이나 줄에 이 글자가 있고 찾은 말이 그 안에 있으면 허용한다)
     * @param reason
     *            이유
     */
    record Allowed(String path, String text, String reason) {
    }

    static final List<Allowed> ALLOWED = List.of(
            new Allowed(
                    "tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/passwordlist/PasswordListCommand.java",
                    "숫자만·특수문자만인 것은 뺐다",
                    "만든 비밀번호 목록 파일의 머리말이다(화면 출력이 아니다)"),
            new Allowed(
                    "tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/passwordlist/PasswordListCommand.java",
                    "퍼블릭 도메인으로 공개했다",
                    "만든 비밀번호 목록 파일의 라이선스 머리말이다(화면 출력이 아니다)"),
            new Allowed("tools/kasl-new-site/src/main/java/dev/isaacwell/kasl/newsite/LegalQuestionTexts.java",
                    "기관을 말한다.",
                    "법령 원문을 그대로 인용한다(문체를 바꾸면 인용이 틀린다)"),
            new Allowed("tools/kasl-new-site/src/main/java/dev/isaacwell/kasl/newsite/LegalQuestionTexts.java",
                    "제외한다)",
                    "법령 원문을 그대로 인용한다"),
            new Allowed("tools/kasl-new-site/src/main/java/dev/isaacwell/kasl/newsite/LegalQuestionTexts.java",
                    "개인정보 처리방침을 정하여야 한다\"",
                    "법령 원문을 그대로 인용한다"),
            new Allowed("tools/kasl-new-site/src/main/java/dev/isaacwell/kasl/newsite/LegalQuestionTexts.java",
                    "공개하여야 한다\"",
                    "법령 원문을 그대로 인용한다"),
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/SiteTests.kt",
                    "실제 PostgreSQL 위에서 뜨는지 확인한다",
                    "만든 계약 테스트 클래스의 javadoc이다(화면 출력이 아니다)"),
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/SiteTests.kt",
                    "site.json으로 내보낸다(",
                    "만든 계약 테스트 클래스의 javadoc이다"),
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/SiteTests.kt",
                    "403인지 본다",
                    "만든 계약 테스트 클래스의 javadoc이다"),
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/SiteTests.kt",
                    "열람 기록을 남기는지 본다",
                    "만든 계약 테스트 클래스의 javadoc이다"),
            new Allowed("backend/gradle-plugin/src/main/kotlin/dev/isaacwell/kasl/gradle/SiteTests.kt",
                    "이 파일을 만들지 않는다.",
                    "만든 계약 테스트 클래스의 javadoc이다"));

    /** 셸의 here document 시작({@code <<EOF}, {@code <<-'SQL'}). 산술의 {@code <<}와 here string({@code <<<})은 아니다. */
    private static final Pattern HEREDOC = Pattern.compile("(?<![<(])<<-?\\s*['\"]?([A-Za-z_]\\w*)['\"]?");
    /** 셸 줄의 따옴표 안에서 {@code # }로 시작하는 문자열: 만든 설정 파일에 쓰는 주석이다. */
    private static final Pattern FILE_COMMENT_QUOTED = Pattern.compile("\"#[ !][^\"]*\"|'#[ !][^']*'");
    private static final Pattern SHEBANG = Pattern.compile("^#!.*\\b(ba)?sh\\b");

    /** 검사할 한 줄의 글자. */
    record Text(int line, String text) {
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 검사할 파일(저장소 루트에 대한 경로). */
    static List<String> targets(Path root) throws IOException {
        List<String> found = new ArrayList<>();
        for (String dir : ROOTS) {
            for (Path file : RepoTree.files(root.resolve(dir))) {
                if (isCode(file) || isShell(file)) {
                    found.add(root.relativize(file)
                            .toString()
                            .replace('\\', '/'));
                }
            }
        }
        return found;
    }

    private static boolean isCode(Path file) {
        String name = file.getFileName()
                .toString();
        return name.endsWith(".java") || name.endsWith(".kt") || name.endsWith(".kts");
    }

    static boolean isShell(Path file) throws IOException {
        if (file.getFileName()
                .toString()
                .endsWith(".sh")) {
            return true;
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String first = reader.readLine();
            return first != null && SHEBANG.matcher(first)
                    .find();
        } catch (MalformedInputException e) {
            return false;
        }
    }

    /** 자바·Kotlin 소스의 문자열 글자와 텍스트 블록(줄마다). 주석과 문자 글자는 넘긴다. */
    static List<Text> codeTexts(String source) {
        List<Text> texts = new ArrayList<>();
        int n = source.length();
        int line = 1;
        int i = 0;
        while (i < n) {
            char c = source.charAt(i);
            if (c == '\n') {
                line++;
                i++;
            } else if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                i = end < 0 ? n : end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                end = end < 0 ? n : end + 2;
                line += count(source, i, end);
                i = end;
            } else if (source.startsWith("\"\"\"", i)) {
                int end = i + 3;
                while (end < n && !(source.startsWith("\"\"\"", end) && source.charAt(end - 1) != '\\')) {
                    end++;
                }
                String body = source.substring(i + 3, Math.min(end, n));
                String[] parts = body.split("\n", -1);
                for (int k = 0; k < parts.length; k++) {
                    texts.add(new Text(line + k, parts[k]));
                }
                line += parts.length - 1;
                i = end + 3;
            } else if (c == '"' || c == '\'') {
                int end = i + 1;
                while (end < n && source.charAt(end) != c && source.charAt(end) != '\n') {
                    end += source.charAt(end) == '\\' ? 2 : 1;
                }
                if (c == '"') {
                    texts.add(new Text(line, source.substring(i + 1, Math.min(end, n))));
                }
                i = end + 1;
            } else {
                i++;
            }
        }
        return texts;
    }

    private static int count(String source, int from, int to) {
        int lines = 0;
        for (int k = from; k < Math.min(to, source.length()); k++) {
            if (source.charAt(k) == '\n') {
                lines++;
            }
        }
        return lines;
    }

    /** 셸 줄에서 주석을 뺀 앞부분. 따옴표 안의 {@code #}과 {@code $#}·{@code ${#…}}은 주석이 아니다. */
    static String stripShellComment(String line) {
        char quote = 0;
        for (int k = 0; k < line.length(); k++) {
            char c = line.charAt(k);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '#' && (k == 0 || " \t;|&(".indexOf(line.charAt(k - 1)) >= 0)) {
                return line.substring(0, k);
            }
        }
        return line;
    }

    /** 셸 스크립트의 주석을 뺀 줄과 here document의 본문. */
    static List<Text> shellTexts(String source) {
        List<Text> texts = new ArrayList<>();
        String[] lines = source.split("\n", -1);
        String end = null;
        for (int k = 0; k < lines.length; k++) {
            String raw = lines[k];
            if (end != null) {
                if (raw.strip()
                        .equals(end)) {
                    end = null;
                } else {
                    texts.add(new Text(k + 1, raw));
                }
                continue;
            }
            String code = stripShellComment(raw);
            Matcher heredoc = HEREDOC.matcher(code);
            if (!code.contains("<<<") && heredoc.find()) {
                end = heredoc.group(1);
            }
            texts.add(new Text(k + 1, code));
        }
        return texts;
    }

    /** 글자에서 찾은 평서체 문장 끝과 은어. */
    static List<String> findings(String text) {
        List<String> found = new ArrayList<>();
        Matcher plain = PLAIN_ENDING.matcher(text);
        while (plain.find()) {
            String word = plain.group(1) + "다";
            if (word.equals("다") || isPolite(word) || NOT_PLAIN.stream()
                    .anyMatch(word::endsWith)) {
                continue;
            }
            found.add(word);
        }
        Matcher afterLatin = AFTER_LATIN.matcher(text);
        while (afterLatin.find()) {
            found.add(afterLatin.group());
        }
        Matcher slang = SLANG.matcher(text);
        while (slang.find()) {
            found.add("은어 " + slang.group());
        }
        return found;
    }

    /**
     * 만든 파일에 쓰는 주석 줄인가: 문자열이 {@code #}, {@code //}, {@code /*}, {@code *}로 시작한다(앞의 {@code \\n}은 넘긴다). 만든 설정 파일·코드의 주석은
     * 화면 출력이 아니라 그 파일의 문체를 따른다.
     */
    static boolean isFileComment(String text) {
        String head = text.replace("\\n", " ")
                .strip();
        return head.startsWith("#") || head.startsWith("//") || head.startsWith("/*") || head.startsWith("*");
    }

    /** 셸 줄에서 만든 파일에 쓰는 주석 문자열({@code "# …"}, {@code '# …'})을 뺀 글자. */
    static String fileCommentFree(String text) {
        return FILE_COMMENT_QUOTED.matcher(text)
                .replaceAll("\"\"");
    }

    /** 합니다체인가: "니다" 앞 음절의 받침이 ㅂ이다(합니다, 입니다, 습니다). "아니다"는 평서체다. */
    static boolean isPolite(String word) {
        if (!word.endsWith("니다") || word.length() < 3) {
            return false;
        }
        char before = word.charAt(word.length() - 3);
        return before >= '가' && before <= '힣' && (before - '가') % 28 == JONG_BIEUP;
    }

    /** 허용 글자가 짧으면(6자 미만) 문자열 전체가 그 글자여야 하고, 길면 문자열에 들어 있으면 된다. 짧은 글자가 같은 파일의 다른 문장까지 허용하지 않게 한다. */
    private static boolean matches(String text, String allowed) {
        return allowed.length() < 6
                ? text.strip()
                        .equals(allowed)
                : text.contains(allowed);
    }

    private static @Nullable Allowed allowedFor(String path, String text, String finding) {
        String word = finding.startsWith("은어 ") ? finding.substring(3) : finding;
        for (Allowed allowed : ALLOWED) {
            if (allowed.path()
                    .equals(path)
                    && (allowed.text()
                            .equals("*")
                            || (matches(text, allowed.text()) && allowed.text()
                                    .contains(word)))) {
                return allowed;
            }
        }
        return null;
    }

    /** 한 파일에서 찾은 것. 허용된 것은 {@code used}에 더하고 나머지를 실패로 돌려준다. */
    static List<String> violations(String path, String source, Set<Allowed> used) {
        List<Text> texts = path.endsWith(".java") || path.endsWith(".kt") || path.endsWith(".kts")
                ? codeTexts(source)
                : shellTexts(source);
        List<String> found = new ArrayList<>();
        for (Text text : texts) {
            if (isFileComment(text.text())) {
                continue;
            }
            for (String finding : findings(fileCommentFree(text.text()))) {
                Allowed allowed = allowedFor(path, text.text(), finding);
                if (allowed != null) {
                    used.add(allowed);
                    continue;
                }
                found.add(path + ":" + text.line() + ": \"" + finding + "\" | " + text.text()
                        .strip());
            }
        }
        return found;
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("명령 출력에 평서체 문장 끝과 은어가 없다(허용 목록의 것만 남는다)")
        void violations_repository_findsNone() throws IOException {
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
            assertThat(paths).contains(
                    "tools/kasl-devtools/src/main/java/dev/isaacwell/kasl/devtools/KaslDevtools.java",
                    "infra/server/lib/common.sh", "infra/server/tools/kasl-deploy",
                    "backend/gradle-plugin/src/main/kotlin/dev.isaacwell.kasl.gradle.kts");
            assertThat(found).as("평서체·은어(파일:줄: 찾은 말 | 글자). 합니다체로 무엇을 어떻게 했는지 쓰세요. 바꿀 수 없으면 ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(ALLOWED).as("쓰이지 않는 허용 항목")
                    .allMatch(used::contains);
        }

        @Test
        @DisplayName("문자열의 평서체 문장 끝과 은어를 잡고 합니다체·조사·주석은 넘긴다")
        void violations_java_findsPlainEndingsInLiteralsOnly() {
            // Given
            String source = """
                    // 앱을 띄운다
                    /* 주석은 보지 않는다 */
                    out.println("내렸다: " + name);
                    out.println("데모 서버를 중지했습니다.");
                    fail("파일이 없다(" + path + ")");
                    print("7일보다 길게, push마다 다 지웠습니다");
                    """;

            // When
            List<String> found = violations("A.java", source, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("A.java:3: \"내렸다\" | 내렸다:", "A.java:3: \"은어 내렸\" | 내렸다:",
                    "A.java:5: \"없다\" | 파일이 없다(");
        }

        @Test
        @DisplayName("텍스트 블록은 줄마다 본다")
        void violations_textBlock_checksEachLine() {
            // Given
            String source = "class A {\n    String s = \"\"\"\n        처음 줄입니다\n        서버가 떴다\n        \"\"\";\n}\n";

            // When
            List<String> found = violations("A.java", source, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("A.java:4: \"떴다\" | 서버가 떴다", "A.java:4: \"은어 떴\" | 서버가 떴다");
        }

        @Test
        @DisplayName("만든 파일에 쓰는 주석 문자열(#, //로 시작)은 넘기고 같은 줄의 화면 문구는 본다")
        void violations_fileComments_skipsGeneratedComments() {
            // Given
            String java = "out.write(\"\\n# 이 파일은 도구가 만든다\\n\");\nout.write(\"// 고치지 않는다\");\n";
            String shell = "printf '# server-setup이 쓴다\\n' > \"$f\"; echo \"설정을 썼다\"\n";

            // When
            List<String> javaFound = violations("A.java", java, new LinkedHashSet<>());
            List<String> shellFound = violations("infra/server/x", shell, new LinkedHashSet<>());

            // Then
            assertThat(javaFound).isEmpty();
            assertThat(shellFound).containsExactly(
                    "infra/server/x:1: \"썼다\" | printf '# server-setup이 쓴다\\n' > \"$f\"; echo \"설정을 썼다\"");
        }

        @Test
        @DisplayName("셸은 주석을 넘기고 따옴표 안의 #과 here document 본문을 본다. 산술의 <<는 here document가 아니다")
        void violations_shell_skipsCommentsAndReadsHeredoc() {
            // Given
            String source = """
                    #!/bin/bash
                    # 서버를 내린다
                    echo "#$n 번째를 지웠다"  # 끝 주석은 넘긴다
                    x=$((1 << 24))
                    echo "백업을 마쳤습니다"
                    cat <<EOF
                    복원했다
                    EOF
                    """;

            // When
            List<String> found = violations("infra/server/x", source, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("infra/server/x:3: \"지웠다\" | echo \"#$n 번째를 지웠다\"",
                    "infra/server/x:7: \"복원했다\" | 복원했다");
        }
    }

    @Nested
    @DisplayName("findings 테스트")
    class FindingsTest {

        @Test
        @DisplayName("내려받다는 은어가 아니다")
        void findings_download_isNotSlang() {
            // When
            List<String> found = findings("이미지를 내려받았습니다");

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("합니다체는 넘기고 아니다와 합니다체로 바꾼 은어는 잡는다")
        void findings_politeAndSlang_separatesPoliteFromPlain() {
            // When
            List<String> polite = findings("만들었습니다. 입니다. 합니다%n");
            List<String> plain = findings("설정이 아니다%n값은 ec2다. 서버를 띄웁니다");

            // Then
            assertThat(polite).isEmpty();
            assertThat(plain).containsExactly("아니다", "다", "은어 띄웁");
        }
    }
}
