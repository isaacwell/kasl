package dev.isaacwell.kasl.repotools.checklaws;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.repotools.TrackedFiles;
import dev.isaacwell.kasl.repotools.checklaws.LawList.Kind;
import dev.isaacwell.kasl.repotools.checklaws.LawList.Row;

/**
 * 공개 파일에 적은 법령 번호·식별자·안내서 버전이 기준 자료({@code scripts/laws.txt})와 같은지 본다. 법이 개정돼 기준 자료의 번호를 고치면 옛 번호를 적은 자리마다 실패하므로, 한 곳씩
 * 원문과 다시 비교하게 된다.
 *
 * <p>
 * 여러 법령이 같은 번호를 쓰기도 한다(여러 시행령을 한 대통령령으로 고친 때). 법률과 대통령령의 번호는 인용 앞의 가장 가까운 법령 이름으로 어느 법령의 것인지 가려 비교한다. 한계: 앞에 목록의 이름이 없는
 * 인용과 고시·규칙의 번호는 목록에 있는 번호인지만 보고, 약칭(망법, 아청법)은 이름으로 읽지 않는다. 그래서 번호를 고치기 전에 옛 번호를 검색해 자리를 적어 둔다
 * ({@code docs/dev-setup/daily-work.md} "법령 확인").
 */
class LawCitationsTest {

    private static final Pattern NUMBER = Pattern.compile("(법률|대통령령|총리령|부령|규칙|고시|훈령|예규)제(\\d+(?:-\\d+)?)호");

    private static final Pattern KEY = Pattern
            .compile("(?<![A-Za-z0-9_-])[RT]-[A-Z][A-Z0-9]*(?:-[A-Z0-9]+)*(?![A-Za-z0-9_-])");

    /** 번호가 없는 자료를 버전과 함께 적은 것. */
    private static final Pattern GUIDE = Pattern.compile("(?:안내서|지침|가이드라인|관리모델)\\((20\\d\\d\\.\\d+(?:\\.\\d+)?)");

    /** 앞의 법령 이름으로 가려 비교하는 번호의 종류. */
    private static final Map<String, Set<Kind>> KINDS = Map.of("법률", Set.of(Kind.LAW), "대통령령", Set.of(Kind.DECREE));

    private static final Pattern REVISION = Pattern.compile("INTERNAL_PLAN_ITEMS_REVISION = \"([^\"]+)\"");

    private static final Set<String> BINARY = Set.of("png", "jpg", "jpeg", "gif", "webp", "avif", "ico", "pdf", "woff",
            "woff2", "jar", "zip", "gz", "mp4", "bin");

    private static Path root() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 빈칸과 주석의 줄 머리(*, //, #, --)를 뺀 글. 줄바꿈이나 띄어쓰기로 나뉜 인용도 찾고, 찾은 자리의 줄 번호를 안다. */
    private record Compact(String text, List<Integer> lines) {

        static Compact of(String source) {
            StringBuilder text = new StringBuilder();
            List<Integer> lines = new ArrayList<>();
            int number = 0;
            for (String line : source.split("\n", -1)) {
                number++;
                String body = line.strip()
                        .replaceFirst("^(?:/?\\*+|//+|#+|--|>)", "");
                for (int index = 0; index < body.length(); index++) {
                    char each = body.charAt(index);
                    // 낫표는 안내서 이름과 버전 사이에 들 수 있어 뺀다
                    if (!Character.isWhitespace(each) && "「」『』".indexOf(each) < 0) {
                        text.append(each);
                        lines.add(number);
                    }
                }
            }
            return new Compact(text.toString(), lines);
        }

        int line(int offset) {
            return lines.get(offset);
        }
    }

    /** 글에 나오는 법률·대통령령의 이름과 그 식별자. */
    private static final class Names {

        private final Map<String, String> keys = new TreeMap<>(Comparator.comparingInt(String::length)
                .reversed()
                .thenComparing(Comparator.naturalOrder()));

        private final Pattern pattern;

        /** 시행령은 법률의 이름으로 찾는다("같은 법 시행령"은 앞에 나온 법률의 것이다). 가운뎃점은 두 글자를 섞어 쓴다. */
        Names(List<Row> rows) {
            for (Row row : rows) {
                if (row.kind() == Kind.LAW || row.kind() == Kind.DECREE) {
                    keys.put(plain(row.name()).replaceFirst("시행령$", ""), row.key());
                }
            }
            pattern = Pattern.compile(String.join("|", keys.keySet()
                    .stream()
                    .map(Pattern::quote)
                    .toList()));
        }

        private static String plain(String name) {
            return name.replaceAll("\\s+", "")
                    .replace('·', 'ㆍ');
        }

        /** 그 자리 앞에서 가장 가까운 이름의 식별자. 없으면 null. */
        @Nullable
        String before(String text, int offset) {
            Matcher matcher = pattern.matcher(plain(text.substring(0, offset)));
            String found = null;
            while (!keys.isEmpty() && matcher.find()) {
                found = keys.get(matcher.group());
            }
            return found;
        }
    }

    /** 기준 자료와 다른 인용. {@code 파일:줄 내용}. */
    private static List<String> problems(Map<String, String> files, List<Row> rows) {
        Set<String> keys = new HashSet<>();
        for (Row row : rows) {
            keys.add(row.key());
        }
        Names names = new Names(rows);
        List<String> problems = new ArrayList<>();
        files.forEach((file, source) -> {
            Compact compact = Compact.of(source);
            Matcher number = NUMBER.matcher(compact.text());
            while (number.find()) {
                String place = file + ":" + compact.line(number.start()) + " " + number.group();
                String key = names.before(compact.text(), number.start());
                if (!known(rows, number.group(1), number.group(2))) {
                    problems.add(place);
                } else if (key != null && KINDS.containsKey(number.group(1)) && !known(rows.stream()
                        .filter(row -> row.key()
                                .equals(key))
                        .toList(), number.group(1), number.group(2))) {
                    problems.add(place + "(" + key + ")");
                }
            }
            Matcher guide = GUIDE.matcher(compact.text());
            while (guide.find()) {
                if (!known(rows, compact.text()
                        .substring(0, guide.start(1)), guide)) {
                    problems.add(file + ":" + compact.line(guide.start()) + " " + guide.group());
                }
            }
            int line = 0;
            for (String each : source.split("\n", -1)) {
                line++;
                Matcher key = KEY.matcher(each);
                while (key.find()) {
                    if (!keys.contains(key.group())) {
                        problems.add(file + ":" + line + " " + key.group());
                    }
                }
            }
        });
        return problems;
    }

    private static boolean known(List<Row> rows, String type, String number) {
        Set<Kind> kinds = KINDS.getOrDefault(type, Set.of(Kind.RULE, Kind.ADMRUL));
        return rows.stream()
                .anyMatch(row -> kinds.contains(row.kind()) && (number.equals(row.number()) || row.also()
                        .contains(number)));
    }

    /** 앞의 글이 어느 자료의 인용 머리말로 끝나고 버전이 그 자료의 것과 같은가. 머리말이 여럿 맞으면 가장 긴 것으로 가른다. */
    private static boolean known(List<Row> rows, String before, Matcher guide) {
        Row found = null;
        int length = 0;
        for (Row row : rows) {
            for (String cite : row.cites()) {
                if (cite.length() > length && before.endsWith(cite)) {
                    found = row;
                    length = cite.length();
                }
            }
        }
        return found != null && guide.group(1)
                .equals(found.number());
    }

    private static Map<String, String> publicFiles() throws IOException, InterruptedException {
        Map<String, String> files = new TreeMap<>();
        for (String file : TrackedFiles.list(root(), "backend/*/src/main/*", "frontend/packages/*/src/*", "docs",
                "tools/kasl-new-site/src/main", "examples", "README.md")) {
            Path path = root().resolve(file);
            String extension = file.substring(file.lastIndexOf('.') + 1);
            if (!BINARY.contains(extension) && Files.isRegularFile(path)) {
                files.put(file, new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    @Nested
    @DisplayName("저장소 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("공개 파일의 법령 번호, 식별자, 안내서 버전이 모두 기준 자료와 같다")
        void citations_matchLawList() throws IOException, InterruptedException {
            // Given
            Map<String, String> files = publicFiles();

            // When
            List<String> problems = problems(files, LawList.read(root()));

            // Then
            assertThat(files).containsKeys("README.md", "docs/scale-thresholds.md",
                    "backend/kasl-core/src/main/resources/messages/kasl/policy.properties");
            assertThat(problems).as("법령 인용이 %s와 다릅니다. 그 자리를 원문과 비교하고 인용이나 기준 자료를 고치세요", LawList.FILE)
                    .isEmpty();
        }

        @Test
        @DisplayName("인용 머리말이 있는 자료는 공개 파일이 실제로 그 버전으로 인용한다(머리말의 오타를 잡는다)")
        void cites_areUsed() throws IOException, InterruptedException {
            // Given
            List<String> texts = new ArrayList<>();
            publicFiles().values()
                    .forEach(source -> texts.add(Compact.of(source)
                            .text()));

            // When
            List<String> unused = new ArrayList<>();
            for (Row row : LawList.read(root())) {
                for (String cite : row.cites()) {
                    if (texts.stream()
                            .noneMatch(text -> text.contains(cite + row.number()))) {
                        unused.add(row.label() + ": " + cite);
                    }
                }
            }

            // Then
            assertThat(unused).as("%s의 cite를 쓰는 인용이 없습니다", LawList.FILE)
                    .isEmpty();
        }

        @Test
        @DisplayName("이행 점검 체크리스트의 고시 번호는 안전성 확보조치 기준의 번호와 같다")
        void internalPlanRevision_matchesSafetyNotice() throws IOException {
            // Given
            String source = Files.readString(root().resolve(
                    "backend/kasl-core/src/main/java/dev/isaacwell/kasl/compliance/ComplianceDefaults.java"),
                    StandardCharsets.UTF_8);

            // When
            Matcher revision = REVISION.matcher(source);

            // Then
            assertThat(revision.find()).isTrue();
            assertThat(LawList.read(root())).filteredOn(row -> row.key()
                    .equals("R-SAFE"))
                    .extracting(Row::number)
                    .containsExactly(revision.group(1));
        }

        @Test
        @DisplayName("반영한 파일(at)이 모두 있다")
        void files_exist() {
            // When
            List<String> missing = new ArrayList<>();
            for (Row row : LawList.read(root())) {
                for (String file : row.files()) {
                    if (!Files.isRegularFile(root().resolve(file))) {
                        missing.add(row.label() + ": " + file);
                    }
                }
            }

            // Then
            assertThat(missing).as("%s의 at에 없는 파일이 있습니다", LawList.FILE)
                    .isEmpty();
        }
    }

    @Nested
    @DisplayName("견본 테스트")
    class SampleTest {

        private static final List<Row> ROWS = LawFixtures.rows(LawFixtures.LAWS
                + "R-SAFE admrul id=1 no=2026-9 ef=2026-07-01 checked=- also=2025-9 at=x name=기준\n");

        private static List<String> check(String source) {
            return problems(Map.of("a.md", source), ROWS);
        }

        @Test
        @DisplayName("기준 자료와 같은 인용, 남겨 두기로 한 번호, 버전이 없는 인용은 통과한다")
        void sample_matching() {
            // When, Then
            assertThat(
                    check("법률 제21445호, 고시 제2026-9호, 개인정보보호위원회고시 제2025-9호, R-SAFE 제4조, 작성지침 (2026. 4.) 3쪽, 작성지침(72쪽)"))
                    .isEmpty();
        }

        @Test
        @DisplayName("번호·종류·식별자·버전이 다른 인용을 파일과 줄로 알린다. 줄이 나뉜 인용도 찾는다")
        void sample_differing() {
            // When, Then
            assertThat(check("처음\n법률 제20000호")).containsExactly("a.md:2 법률제20000호");
            assertThat(check("대통령령 제21445호")).containsExactly("a.md:1 대통령령제21445호");
            assertThat(check(" * 앞 (고시\n * 제2024-1호)")).containsExactly("a.md:1 고시제2024-1호");
            assertThat(check("R-NONE 제1조")).containsExactly("a.md:1 R-NONE");
            assertThat(check("작성지침(2025.4.)")).containsExactly("a.md:1 지침(2025.4");
            assertThat(check("「모르는 안내서」(2025. 4.)")).containsExactly("a.md:1 안내서(2025.4");
        }

        @Test
        @DisplayName("안내서 버전은 연·월·일까지 읽어 비교한다")
        void sample_guideDay() {
            // Given
            List<Row> rows = LawFixtures.rows(
                    "R-G guide id=- no=2026.1.26 ef=- checked=- cite=투명성가이드라인( at=x name=투명성 가이드라인");

            // When, Then
            assertThat(problems(Map.of("a.md", "투명성 가이드라인(2026. 1. 26.)"), rows)).isEmpty();
            assertThat(problems(Map.of("a.md", "투명성 가이드라인(2026. 1. 27.)"), rows)).containsExactly(
                    "a.md:1 가이드라인(2026.1.27");
            assertThat(problems(Map.of("a.md", "작성지침(2026. 4. 1.)"), ROWS)).containsExactly("a.md:1 지침(2026.4.1");
        }

        @Test
        @DisplayName("다른 법령이 같은 번호를 쓰고 있어도, 인용 앞의 법령 이름으로 가려 옛 번호를 알린다")
        void sample_sharedNumber() {
            // Given
            List<Row> rows = LawFixtures.rows("""
                    R-A law id=1 no=100 ef=2026-01-01 checked=- at=x name=가나 보호법
                    R-A decree id=2 no=300 ef=2026-01-01 checked=- also=250 at=x name=가나 보호법 시행령
                    R-B law id=3 no=101 ef=2026-01-01 checked=- at=x name=다라ㆍ마바의 이용에 관한 법률
                    R-B decree id=4 no=200 ef=2026-01-01 checked=- at=x name=다라ㆍ마바의 이용에 관한 법률 시행령
                    R-C decree id=5 no=200 ef=2026-01-01 checked=- at=x name=휴일에 관한 규정
                    """);

            // When, Then
            assertThat(problems(Map.of("a.md", """
                    가나 보호법 제1조 (법률 제100호). 같은 법 시행령 제2조 (대통령령 제300호), 앞의 것은 대통령령 제250호
                    「다라·마바의 이용에 관한 법률」 제1조 (법률 제101호)
                    | 같은 법 시행령 별표 1 (대통령령 제200호)
                    「휴일에 관한 규정」(대통령령 제200호)
                    """), rows)).isEmpty();
            assertThat(problems(Map.of("a.md", "가나 보호법 제1조 (법률 제100호).\n같은 법 시행령 제2조 (대통령령 제200호)"), rows))
                    .containsExactly("a.md:2 대통령령제200호(R-A)");
            assertThat(problems(Map.of("a.md", "가나 보호법 제1조, 다라·마바의 이용에 관한 법률 제1조 (법률 제100호)"), rows))
                    .containsExactly("a.md:1 법률제100호(R-B)");
            assertThat(problems(Map.of("a.md", "휴일에 관한 규정(법률 제100호)"), rows)).containsExactly(
                    "a.md:1 법률제100호(R-C)");
        }

        @Test
        @DisplayName("앞에 목록의 법령 이름이 없으면 번호만 비교한다")
        void sample_numberOnlyWithoutName() {
            // When, Then
            assertThat(check("(법률 제21445호) 개인정보 보호법")).isEmpty();
        }
    }
}
