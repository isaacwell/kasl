package dev.isaacwell.kasl.repotools.pgdeps;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * PostgreSQL 의존 목록(docs/postgres-dependencies.md "부록: 파일 목록")이 코드와 맞는지 본다.
 *
 * <p>
 * 운영 코드의 Java 파일과 스키마 변경 SQL 파일에서 직접 SQL을 쓰는 파일과 PostgreSQL 전용 표현이 든 파일을 찾아 표로 만든다. 문서의 표와 글자 하나까지 같아야 통과하고, 다르면 새 표를
 * 실패 메시지에 낸다. 그 표를 문서에 붙이고, 새 표현이면 본문의 분류도 함께 고친다.
 *
 * <p>
 * Java 파일은 문자열 상수(텍스트 블록 포함)만 본다. 주석과 메소드 참조({@code Foo::bar})를 SQL 형변환으로 잘못 세지 않기 위해서다. 정규식으로 세는 근사치라서 이 목록은 "새 의존이
 * 생겼다"를 알리는 데 쓰고, 정확한 분류는 문서가 한다.
 */
class PostgresDependenciesTest {

    private static final String DOC = "docs/postgres-dependencies.md";
    private static final String BEGIN = "<!-- pg-inventory:begin -->";
    private static final String END = "<!-- pg-inventory:end -->";

    /** 위치 칸: 코어·모듈의 공개 패키지에서 직접 SQL을 쓰는 파일(규칙 위반이라 있으면 테스트가 실패한다). */
    private static final String PUBLIC_PACKAGE = "공개 패키지";

    /** 표에 적는 이름과 찾는 정규식. 순서가 표의 순서다. */
    private static final Map<String, Pattern> TOKENS = createTokens();

    /** 문자열 상수가 이 말로 시작하면 SQL 문장으로 본다(대문자만. JPQL과 로그 문구를 덜 잡도록). */
    private static final Pattern SQL_STATEMENT = Pattern
            .compile(
                    "^\\s*(SELECT|INSERT|UPDATE|DELETE|WITH|CREATE|ALTER|DROP|LOCK|SET|GRANT|REVOKE|TRUNCATE|CALL)\\s");
    /** 직접 SQL을 실행하는 수단. JPA의 JPQL(@Query)은 넣지 않는다. */
    private static final Pattern RAW_SQL_API = Pattern
            .compile("\\bJdbcClient\\b|\\bJdbcTemplate\\b|\\bjava\\.sql\\.|createNativeQuery|nativeQuery\\s*=\\s*true");
    /** 드라이버 오류 코드(SQLSTATE)를 직접 보는 곳. 값은 PostgreSQL의 코드다(예: 55P03). */
    private static final Pattern SQL_STATE = Pattern.compile("\\bgetSQLState\\s*\\(");

    private static Map<String, Pattern> createTokens() {
        Map<String, Pattern> tokens = new LinkedHashMap<>();
        tokens.put("RETURNING", ci("\\bRETURNING\\b"));
        tokens.put("ON CONFLICT", ci("\\bON\\s+CONFLICT\\b"));
        tokens.put("SKIP LOCKED", ci("\\bSKIP\\s+LOCKED\\b"));
        tokens.put("행 잠금", ci("\\bFOR\\s+(NO\\s+KEY\\s+)?(UPDATE|SHARE)\\b"));
        tokens.put("LOCK TABLE", ci("\\bLOCK\\s+TABLE\\b"));
        tokens.put("advisory", ci("\\bpg_(try_)?advisory"));
        tokens.put("pg_카탈로그", ci("\\bpg_[a-z_]+|\\bto_regclass\\b|\\bhas_[a-z_]+_privilege\\b"));
        tokens.put("::형변환", ci("::\\s*[a-z]"));
        tokens.put("ILIKE", ci("\\bILIKE\\b"));
        tokens.put("jsonb", ci("\\bjsonb"));
        tokens.put("배열", ci("\\bARRAY\\s*\\[|\\w\\[\\]|\\bANY\\s*\\(|\\bunnest\\b|\\bstring_to_array\\b|@>|<@"));
        tokens.put("inet", ci("\\b(inet|cidr)\\b|<<=|>>=|\\bhost\\(|\\bmasklen\\b"));
        tokens.put("FILTER", ci("\\bFILTER\\s*\\(\\s*WHERE\\b"));
        tokens.put("DISTINCT ON", ci("\\bDISTINCT\\s+ON\\b"));
        tokens.put("LIMIT/OFFSET", ci("\\b(LIMIT|OFFSET)\\b"));
        tokens.put("generate_series", ci("\\bgenerate_series\\b"));
        tokens.put("now()", ci("\\bnow\\s*\\(\\)|\\bclock_timestamp\\b|\\bstatement_timestamp\\b"));
        tokens.put("interval", ci("\\binterval\\b|\\bmake_interval\\b|\\bextract\\s*\\(\\s*epoch\\b|\\bdate_trunc\\b"));
        tokens.put("세션 설정",
                ci("\\b(lock_timeout|statement_timeout|search_path)\\b|\\bset_config\\b|\\bcurrent_setting\\b"));
        tokens.put("CONCURRENTLY", ci("\\bCONCURRENTLY\\b"));
        tokens.put("SECURITY DEFINER", ci("\\bSECURITY\\s+DEFINER\\b"));
        tokens.put("감사 함수", ci("\\bkasl_audit\\.(seal|verify_seal|purge|purge_review_records)\\s*\\("));
        tokens.put("plpgsql", ci("\\bplpgsql\\b|\\$\\$"));
        tokens.put("TRIGGER", ci("\\bCREATE\\s+(CONSTRAINT\\s+)?TRIGGER\\b"));
        tokens.put("RLS", ci("\\bROW\\s+LEVEL\\s+SECURITY\\b|\\bCREATE\\s+POLICY\\b"));
        tokens.put("LISTEN/NOTIFY", ci("\\b(LISTEN|NOTIFY)\\s|\\bpg_notify\\b"));
        tokens.put("timestamptz", ci("\\btimestamptz\\b"));
        tokens.put("bytea", ci("\\bbytea\\b"));
        tokens.put("IDENTITY", ci("\\bAS\\s+IDENTITY\\b"));
        tokens.put("부분 색인", ci("\\bCREATE\\s+(UNIQUE\\s+)?INDEX\\b[^;]*\\bWHERE\\b"));
        tokens.put("GIN", ci("\\bUSING\\s+(gin|gist)\\b"));
        tokens.put("열 권한", ci("\\bGRANT\\s+(SELECT|INSERT|UPDATE)\\s*\\("));
        tokens.put("NOT VALID", ci("\\bNOT\\s+VALID\\b"));
        return tokens;
    }

    private static Pattern ci(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 한 파일의 결과: 위치(직접 SQL을 어디서 쓰는가)와 찾은 표현. */
    private record Entry(String place, List<String> tokens) {
    }

    @Nested
    @DisplayName("inventory 테스트")
    class InventoryTest {

        @Test
        @DisplayName("문서의 파일 목록이 운영 코드에서 다시 만든 목록과 같다(다르면 새 목록을 실패 메시지에 낸다)")
        void inventory_documentTable_matchesSources() throws IOException {
            // Given
            Path root = repoRoot();
            String document = Files.readString(root.resolve(DOC), StandardCharsets.UTF_8);

            // When
            String actual = render(scan(root));

            // Then
            assertThat(recorded(document))
                    .as("%s의 목록이 코드와 다릅니다. 아래 표로 바꾸고, 새 표현이나 새 예외면 본문(분류·예외 목록)도 고치세요:%n%s", DOC,
                            actual)
                    .isEqualTo(actual);
        }

        @Test
        @DisplayName("핵심·선택 모듈의 공개 패키지에는 직접 SQL을 쓰는 파일이 없다(직접 SQL은 *.internal의 저장소 클래스에 둔다)")
        void inventory_rawSqlOutsideInternal_none() throws IOException {
            // Given
            Path root = repoRoot();

            // When
            List<String> publicPackageFiles = scan(root).entrySet()
                    .stream()
                    .filter(entry -> entry.getValue()
                            .place()
                            .equals(PUBLIC_PACKAGE))
                    .map(Map.Entry::getKey)
                    .toList();

            // Then
            assertThat(publicPackageFiles)
                    .as("새 직접 SQL은 *.internal 패키지의 저장소 클래스에 두세요")
                    .isEmpty();
        }
    }

    @Nested
    @DisplayName("literals 테스트")
    class LiteralsTest {

        @Test
        @DisplayName("문자열 상수와 텍스트 블록만 꺼내고 주석과 메소드 참조는 건너뛴다")
        void literals_javaSource_returnsOnlyStringContents() {
            // Given
            String source = """
                    // "주석 속 SELECT"
                    /* "블록 주석" */
                    list.forEach(Foo::text);
                    char c = '"';
                    String a = "SELECT 1::text \\" x";
                    String b = \"""
                        UPDATE t SET a = 1 RETURNING id
                        \""";
                    """;

            // When
            List<String> literals = literals(source);

            // Then
            assertThat(literals).hasSize(2);
            assertThat(literals.get(0)).isEqualTo("SELECT 1::text \\\" x");
            assertThat(literals.get(1)).contains("RETURNING id");
        }
    }

    // --- 목록 만들기 -----------------------------------------------------------------------

    private static Map<String, Entry> scan(Path root) throws IOException {
        Map<String, Entry> entries = new TreeMap<>();
        for (Path file : sources(root)) {
            String relative = root.relativize(file)
                    .toString()
                    .replace('\\', '/');
            String text = Files.readString(file, StandardCharsets.UTF_8);
            @Nullable
            Entry entry = relative.endsWith(".sql") ? scanSql(text) : scanJava(relative, text);
            if (entry != null) {
                entries.put(relative, entry);
            }
        }
        return entries;
    }

    private static List<Path> sources(Path root) throws IOException {
        List<Path> files = new ArrayList<>();
        List<Path> javaRoots = new ArrayList<>();
        List<Path> sqlRoots = new ArrayList<>();
        try (Stream<Path> modules = Files.list(root.resolve("backend"))) {
            for (Path module : modules.sorted()
                    .toList()) {
                javaRoots.add(module.resolve("src/main/java"));
                sqlRoots.add(module.resolve("src/main/resources/db"));
            }
        }
        javaRoots.add(root.resolve("examples/demo-site/backend/src/main/java"));
        sqlRoots.add(root.resolve("examples/demo-site/backend/src/main/resources/db"));
        javaRoots.add(root.resolve("tools/kasl-new-site/src/main/site-template/backend/src/main/java"));
        sqlRoots.add(root.resolve("tools/kasl-new-site/src/main/site-template/backend/src/main/resources/db"));
        for (Path dir : javaRoots) {
            files.addAll(walk(dir, ".java"));
        }
        for (Path dir : sqlRoots) {
            files.addAll(walk(dir, ".sql"));
        }
        return files;
    }

    private static List<Path> walk(Path dir, String suffix) throws IOException {
        return RepoTree.files(dir)
                .stream()
                .filter(path -> path.getFileName()
                        .toString()
                        .endsWith(suffix))
                .toList();
    }

    private static Entry scanSql(String text) {
        String body = text.replaceAll("--[^\\n]*", "");
        List<String> found = tokensIn(body);
        return new Entry("스키마 변경", found);
    }

    private static @Nullable Entry scanJava(String relative, String text) {
        List<String> literals = literals(text);
        boolean rawSql = RAW_SQL_API.matcher(text)
                .find()
                && literals.stream()
                        .anyMatch(literal -> SQL_STATEMENT.matcher(literal)
                                .find());
        // 직접 SQL이 없는 파일의 문자열(설정 이름, 문구 키)은 SQL이 아니므로 표현을 세지 않는다
        List<String> found = new ArrayList<>(rawSql ? tokensIn(String.join("\n", literals)) : List.of());
        if (SQL_STATE.matcher(text)
                .find()) {
            found.add("SQLSTATE");
        }
        if (!rawSql && found.isEmpty()) {
            return null;
        }
        return new Entry(rawSql ? place(relative) : "—", found);
    }

    /** 직접 SQL을 쓰는 Java 파일의 위치. 직접 SQL은 {@code *.internal} 패키지의 저장소 클래스에 둔다는 규칙에 맞지 않는 곳은 {@value #PUBLIC_PACKAGE}다. */
    private static String place(String relative) {
        if (relative.startsWith("examples/") || relative.startsWith("tools/")) {
            return "사이트";
        }
        if (relative.startsWith("backend/kasl-test/")) {
            return "kasl-test";
        }
        if (relative.contains("/internal/")) {
            return "internal";
        }
        if (relative.contains("/dev/isaacwell/kasl/db/")) {
            return "db";
        }
        return PUBLIC_PACKAGE;
    }

    private static List<String> tokensIn(String text) {
        List<String> found = new ArrayList<>();
        for (Map.Entry<String, Pattern> token : TOKENS.entrySet()) {
            if (token.getValue()
                    .matcher(text)
                    .find()) {
                found.add(token.getKey());
            }
        }
        return found;
    }

    private static String render(Map<String, Entry> entries) {
        StringBuilder table = new StringBuilder();
        table.append("| 파일 | 위치 | PostgreSQL 전용 표현 |\n");
        table.append("| --- | --- | --- |\n");
        for (Map.Entry<String, Entry> entry : entries.entrySet()) {
            String tokens = entry.getValue()
                    .tokens()
                    .isEmpty()
                            ? "—"
                            : String.join(", ", entry.getValue()
                                    .tokens());
            table.append("| `")
                    .append(entry.getKey())
                    .append("` | ")
                    .append(entry.getValue()
                            .place())
                    .append(" | ")
                    .append(tokens)
                    .append(" |\n");
        }
        return table.toString();
    }

    private static String recorded(String document) {
        int begin = document.indexOf(BEGIN);
        int end = document.indexOf(END);
        if (begin < 0 || end < begin) {
            return "";
        }
        return document.substring(begin + BEGIN.length(), end)
                .strip() + "\n";
    }

    /** Java 소스의 문자열 상수와 텍스트 블록의 내용(이스케이프는 풀지 않음). 주석과 문자 상수는 건너뛴다. */
    static List<String> literals(String source) {
        List<String> literals = new ArrayList<>();
        int i = 0;
        int length = source.length();
        while (i < length) {
            char c = source.charAt(i);
            if (source.startsWith("//", i)) {
                int next = source.indexOf('\n', i);
                i = next < 0 ? length : next;
            } else if (source.startsWith("/*", i)) {
                int next = source.indexOf("*/", i + 2);
                i = next < 0 ? length : next + 2;
            } else if (c == '\'') {
                i = skipQuoted(source, i + 1, '\'');
            } else if (source.startsWith("\"\"\"", i)) {
                int start = i + 3;
                int end = start;
                while (end < length && !source.startsWith("\"\"\"", end)) {
                    end += source.charAt(end) == '\\' ? 2 : 1;
                }
                literals.add(source.substring(start, Math.min(end, length)));
                i = end + 3;
            } else if (c == '"') {
                int end = skipQuoted(source, i + 1, '"');
                literals.add(source.substring(i + 1, Math.max(i + 1, end - 1)));
                i = end;
            } else {
                i++;
            }
        }
        return literals;
    }

    /** 닫는 따옴표 다음 위치. */
    private static int skipQuoted(String source, int from, char quote) {
        int i = from;
        while (i < source.length() && source.charAt(i) != quote) {
            i += source.charAt(i) == '\\' ? 2 : 1;
        }
        return Math.min(i + 1, source.length());
    }
}
