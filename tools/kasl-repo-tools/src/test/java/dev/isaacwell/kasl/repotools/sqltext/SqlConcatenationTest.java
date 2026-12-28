package dev.isaacwell.kasl.repotools.sqltext;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 운영 코드의 SQL을 문자열 여러 개를 {@code +}로 이어 쓰지 않는지 본다. 여러 줄 SQL은 텍스트 블록, 한 줄에 들어가면 문자열 하나로 쓴다.
 *
 * <p>
 * 대상은 백엔드 모듈, 데모 사이트, 새 사이트 템플릿, 개발용 명령({@code tools/*})의 {@code src/main/java}다. Java 소스를 문자열 상수, 텍스트 블록, {@code +}, 그
 * 밖의 것으로 나눈다(주석과 문자 상수는 건너뛴다). 문자열 바로 뒤에 {@code +}와 문자열이 오고 둘 중 하나가 SQL 낱말(대문자)로 시작하거나 끝나면 위반이다.
 *
 * <p>
 * 테이블 이름·열 목록 상수처럼 식을 사이에 넣는 것({@code "SELECT " + COLUMNS + " FROM t"})은 기계로 확실히 가를 수 없어 잡지 않는다. 그런 것도 한 줄을 넘으면 텍스트 블록과
 * {@code formatted}로 쓴다.
 *
 * <p>
 * 예외({@link #ALLOWED})는 파일과 줄의 글자를 적고 이유를 함께 둔다. 쓰이지 않는 예외도 실패로 본다.
 */
class SqlConcatenationTest {

    /** SQL 낱말. 대문자만 본다(로그·안내 문구의 영어를 덜 잡도록). */
    private static final String KEYWORDS = "SELECT|INSERT|UPDATE|DELETE|FROM|WHERE|AND|OR|NOT|SET|VALUES|ORDER BY|GROUP BY"
            + "|HAVING|JOIN|ON|USING|RETURNING|LIMIT|OFFSET|UNION|WITH|AS|IN|IS|NULL|EXISTS|CASE|WHEN|THEN|ELSE|END"
            + "|DISTINCT|BETWEEN|LIKE|ILIKE|ESCAPE|DESC|ASC|INTO|FOR UPDATE";
    private static final Pattern STARTS_WITH_SQL = Pattern.compile("^\\s*(" + KEYWORDS + ")\\b");
    private static final Pattern ENDS_WITH_SQL = Pattern.compile("\\b(" + KEYWORDS + ")\\s*$");

    /**
     * 예외.
     *
     * @param path
     *            저장소 루트에 대한 파일 경로
     * @param text
     *            그 줄에 든 글자 그대로
     * @param reason
     *            이유
     */
    record Allowed(String path, String text, String reason) {
    }

    static final List<Allowed> ALLOWED = List.of();

    /** 낱말 하나: 문자열({@code text}가 그 내용), {@code +}, 그 밖의 것. */
    record Token(Kind kind, String text, int line) {
    }

    enum Kind {
        STRING, PLUS, OTHER
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 검사할 Java 파일. */
    static List<Path> sources(Path root) throws IOException {
        List<Path> javaRoots = new ArrayList<>();
        for (String parent : List.of("backend", "tools")) {
            try (Stream<Path> modules = Files.list(root.resolve(parent))) {
                for (Path module : modules.sorted()
                        .toList()) {
                    javaRoots.add(module.resolve("src/main/java"));
                }
            }
        }
        javaRoots.add(root.resolve("examples/demo-site/backend/src/main/java"));
        javaRoots.add(root.resolve("tools/kasl-new-site/src/main/site-template/backend/src/main/java"));
        List<Path> files = new ArrayList<>();
        for (Path dir : javaRoots) {
            files.addAll(RepoTree.files(dir)
                    .stream()
                    .filter(path -> path.getFileName()
                            .toString()
                            .endsWith(".java"))
                    .toList());
        }
        return files;
    }

    /** Java 소스를 낱말로 나눈다. 주석, 문자 상수, 공백은 버린다. 문자열의 이스케이프는 풀지 않는다. */
    static List<Token> tokens(String source) {
        List<Token> tokens = new ArrayList<>();
        int line = 1;
        int i = 0;
        int length = source.length();
        while (i < length) {
            char c = source.charAt(i);
            int start = i;
            if (source.startsWith("//", i)) {
                int next = source.indexOf('\n', i);
                i = next < 0 ? length : next;
            } else if (source.startsWith("/*", i)) {
                int next = source.indexOf("*/", i + 2);
                i = next < 0 ? length : next + 2;
            } else if (source.startsWith("\"\"\"", i)) {
                int end = i + 3;
                while (end < length && !source.startsWith("\"\"\"", end)) {
                    end += source.charAt(end) == '\\' ? 2 : 1;
                }
                tokens.add(new Token(Kind.STRING, source.substring(i + 3, Math.min(end, length)), line));
                i = Math.min(end + 3, length);
            } else if (c == '"' || c == '\'') {
                int end = i + 1;
                while (end < length && source.charAt(end) != c) {
                    end += source.charAt(end) == '\\' ? 2 : 1;
                }
                if (c == '"') {
                    tokens.add(new Token(Kind.STRING, source.substring(i + 1, Math.min(end, length)), line));
                }
                i = Math.min(end + 1, length);
            } else if (c == '+') {
                // ++와 +=는 이어 쓰기가 아니다
                boolean joined = i + 1 < length && (source.charAt(i + 1) == '+' || source.charAt(i + 1) == '=');
                tokens.add(new Token(joined ? Kind.OTHER : Kind.PLUS, joined ? source.substring(i, i + 2) : "+", line));
                i += joined ? 2 : 1;
            } else if (Character.isWhitespace(c)) {
                i++;
            } else {
                tokens.add(new Token(Kind.OTHER, String.valueOf(c), line));
                i++;
            }
            for (int at = start; at < i; at++) {
                if (source.charAt(at) == '\n') {
                    line++;
                }
            }
        }
        return tokens;
    }

    private static boolean sqlEdge(String text) {
        return STARTS_WITH_SQL.matcher(text)
                .find()
                || ENDS_WITH_SQL.matcher(text)
                        .find();
    }

    /** 한 파일에서 찾은 줄 번호와 앞 문자열. 예외에 든 것은 {@code used}에 더하고 뺀다. */
    static List<String> violations(String path, String source, Set<Allowed> used) {
        List<String> lines = source.lines()
                .toList();
        List<Token> tokens = tokens(source);
        List<String> found = new ArrayList<>();
        for (int i = 0; i + 2 < tokens.size(); i++) {
            Token left = tokens.get(i);
            Token plus = tokens.get(i + 1);
            Token right = tokens.get(i + 2);
            if (left.kind() != Kind.STRING || plus.kind() != Kind.PLUS || right.kind() != Kind.STRING) {
                continue;
            }
            if (!sqlEdge(left.text()) && !sqlEdge(right.text())) {
                continue;
            }
            String lineText = lines.get(Math.min(plus.line(), lines.size()) - 1);
            Allowed allowed = ALLOWED.stream()
                    .filter(entry -> entry.path()
                            .equals(path) && lineText.contains(entry.text()))
                    .findFirst()
                    .orElse(null);
            if (allowed != null) {
                used.add(allowed);
                continue;
            }
            found.add(path + ":" + plus.line() + ": \"" + left.text()
                    .strip() + "\" + \""
                    + right.text()
                            .strip()
                    + "\"");
        }
        return found;
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("운영 코드에 + 로 이어 쓴 SQL이 없다(예외 목록의 것만 남는다)")
        void violations_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();
            Set<Allowed> used = new LinkedHashSet<>();

            // When
            for (Path file : sources(root)) {
                String path = root.relativize(file)
                        .toString()
                        .replace('\\', '/');
                found.addAll(violations(path, Files.readString(file, StandardCharsets.UTF_8), used));
            }

            // Then
            assertThat(found).as("+로 이어 쓴 SQL(파일:줄: 앞 문자열 + 뒤 문자열). 텍스트 블록으로 바꾸고, 꼭 필요하면 ALLOWED에 이유와 함께 두세요")
                    .isEmpty();
            assertThat(ALLOWED).as("쓰이지 않는 예외")
                    .allMatch(used::contains);
        }

        @Test
        @DisplayName("SQL 낱말로 끝나거나 시작하는 문자열을 다음 문자열과 이으면 잡는다")
        void violations_joinedSqlLiterals_reportsEach() {
            // Given
            String source = """
                    class A {
                        String a = "SELECT id FROM t WHERE "
                                + "id = :id";
                        String b = "SELECT id FROM t"
                                + " WHERE id = :id";
                        String c = \"""
                                SELECT id FROM t
                                \""" + "ORDER BY id";
                    }
                    """;

            // When
            List<String> found = violations("A.java", source, new LinkedHashSet<>());

            // Then
            assertThat(found).containsExactly("A.java:3: \"SELECT id FROM t WHERE\" + \"id = :id\"",
                    "A.java:5: \"SELECT id FROM t\" + \"WHERE id = :id\"",
                    "A.java:8: \"SELECT id FROM t\" + \"ORDER BY id\"");
        }

        @Test
        @DisplayName("텍스트 블록, 식을 사이에 넣은 이어 쓰기, SQL이 아닌 문구, 주석과 소문자 영어는 잡지 않는다")
        void violations_otherStrings_findsNone() {
            // Given
            String source = """
                    class A {
                        String a = \"""
                                SELECT id FROM t
                                 WHERE id = :id
                                \""";
                        String b = "SELECT " + COLUMNS + " FROM t WHERE id = :id";
                        String c = "이름: " + "값";
                        String d = "select a value from the list " + "or type one";
                        // String e = "SELECT 1 " + "FROM t";
                        char f = '"';
                        int g = h++ + 1;
                    }
                    """;

            // When
            List<String> found = violations("A.java", source, new LinkedHashSet<>());

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("sources 테스트")
    class SourcesTest {

        @Test
        @DisplayName("백엔드 모듈, 데모 사이트, 새 사이트 템플릿, 개발용 명령의 운영 코드를 찾고 테스트 코드는 넣지 않는다")
        void sources_repository_findsMainCodeOnly() throws IOException {
            // Given
            Path root = repoRoot();

            // When
            List<String> found = sources(root).stream()
                    .map(file -> root.relativize(file)
                            .toString()
                            .replace('\\', '/'))
                    .toList();

            // Then
            assertThat(found)
                    .contains(
                            "backend/kasl-core/src/main/java/dev/isaacwell/kasl/publishing/internal/ContentTables.java",
                            "examples/demo-site/backend/src/main/java/org/example/demo/memberpost/MemberPostRepository.java",
                            "tools/kasl-repo-tools/src/main/java/dev/isaacwell/kasl/repotools/checkupgrade/CheckUpgradeCommand.java")
                    .noneMatch(path -> path.contains("/src/test/"));
        }
    }
}
