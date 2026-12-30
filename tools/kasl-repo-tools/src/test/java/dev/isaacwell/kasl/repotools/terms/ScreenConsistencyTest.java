package dev.isaacwell.kasl.repotools.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * 화면 사이의 일관성 가운데 백엔드가 정하는 것을 본다.
 *
 * <ul>
 * <li><b>대시보드 할 일의 이름</b>({@code kasl.*review.<사유>.label})은 서로 다르다. 같으면 할 일 목록에 같은 이름이 여러 줄로 보여 구분할 수 없다. 내려받는 점검 기록의
 * 이름({@code kasl.review.export.})과 이행 점검의 값 이름({@code kasl.review.plan.value.})은 할 일이 아니라 넘긴다.</li>
 * <li><b>사람에게 보이는 날짜</b>: 알림 글의 값({@code List.of(…)}), 메시지 값({@code new Object[]{…}}), 이메일의 사실 행·문단({@code .fact(…)},
 * {@code .paragraph(…)})과 오류 문구의 값({@code InvalidInputException.of(…)})에 날짜 이름의 값을 {@code toString()}으로 넣지 않는다. 화면은
 * "2026. 12. 20."인데 서버 문구만 "2026-12-20"이면 한 카드에 두 표기가 섞인다. 날짜는 {@code LocalDate} 그대로 알림에 주거나
 * {@code KstTime.formatDate}로 바꾼다. 감사 로그의 세부({@code .detail(…)})·CSV 칸처럼 기계가 읽는 값은 ISO 표기 그대로다.</li>
 * </ul>
 */
class ScreenConsistencyTest {

    /** 할 일 이름 키(모듈마다 {@code kasl.review.alert.}, {@code kasl.report.review.} 등). */
    static final Pattern ALERT_LABEL = Pattern
            .compile("^(kasl\\.(?:[\\w-]+\\.)*review\\.[\\w.-]+\\.label)\\s*=\\s*(.*)$");

    /** 할 일이 아닌 이름 키. */
    static final List<String> NOT_ALERTS = List.of("kasl.review.export.", "kasl.review.plan.value.", "kasl.settings.");

    /** 날짜 이름의 값을 {@code toString()}으로 바꾸는 곳. */
    static final Pattern DATE_TO_STRING = Pattern.compile(
            "\\b(\\w*(?:On|Date|Day|today|earliest|latest|until|Until))\\b(?:\\(\\))?\\s*\\.toString\\(\\)");

    /** 사람에게 보이는 글에 값을 넣는 호출의 여는 자리(괄호 앞의 글). */
    static final Pattern SCREEN_CALL = Pattern
            .compile("(?:List\\.of|Object\\[\\]\\s*|\\.fact|\\.paragraph|InvalidInputException\\.of)\\s*[({]\\s*$");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 한국어 기본 사전(언어별 파일 제외)의 할 일 이름. 키 → 이름. */
    static Map<String, String> alertLabels(Path root) throws IOException {
        Map<String, String> labels = new LinkedHashMap<>();
        for (String path : ForbiddenTermsTest.targets(root)) {
            if (!path.endsWith(".properties")) {
                continue;
            }
            for (String line : Files.readAllLines(root.resolve(path), StandardCharsets.UTF_8)) {
                Matcher matcher = ALERT_LABEL.matcher(line);
                if (matcher.matches() && NOT_ALERTS.stream()
                        .noneMatch(prefix -> matcher.group(1)
                                .startsWith(prefix))) {
                    labels.put(matcher.group(1), matcher.group(2)
                            .strip());
                }
            }
        }
        return labels;
    }

    /** 같은 이름을 쓰는 할 일 키 묶음("이름: 키, 키"). */
    static List<String> duplicates(Map<String, String> labels) {
        Map<String, List<String>> byName = new LinkedHashMap<>();
        labels.forEach((key, name) -> byName.computeIfAbsent(name, ignored -> new ArrayList<>())
                .add(key));
        List<String> found = new ArrayList<>();
        byName.forEach((name, keys) -> {
            if (keys.size() > 1) {
                found.add(name + ": " + String.join(", ", keys));
            }
        });
        return found;
    }

    /**
     * 자바 소스 하나에서 사람에게 보이는 글에 날짜를 {@code toString()}으로 넣는 곳. 주석 줄은 보지 않는다. 바로 감싼 괄호가 {@link #SCREEN_CALL}의 호출일 때만 잡는다(감사
     * 로그 세부·CSV 칸은 넘긴다).
     */
    static List<String> dateToStrings(String path, String source) {
        StringBuilder code = new StringBuilder();
        for (String line : source.split("\n", -1)) {
            String trimmed = line.strip();
            boolean comment = trimmed.startsWith("*") || trimmed.startsWith("//") || trimmed.startsWith("/*");
            code.append(comment ? "" : line)
                    .append('\n');
        }
        String text = code.toString();
        List<String> found = new ArrayList<>();
        Matcher matcher = DATE_TO_STRING.matcher(text);
        while (matcher.find()) {
            int open = enclosingOpen(text, matcher.start());
            if (open < 0) {
                continue;
            }
            String before = text.substring(Math.max(0, open - 40), open + 1);
            if (SCREEN_CALL.matcher(before)
                    .find()) {
                int line = (int) text.substring(0, matcher.start())
                        .chars()
                        .filter(c -> c == '\n')
                        .count() + 1;
                found.add(path + ":" + line + ": " + matcher.group(1) + ".toString()");
            }
        }
        return found;
    }

    /** {@code at} 앞에서 아직 닫히지 않은 가장 가까운 여는 괄호의 자리. 없으면 -1. */
    private static int enclosingOpen(String text, int at) {
        int depth = 0;
        for (int i = at - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if (c == ')' || c == '}' || c == ']') {
                depth++;
            } else if (c == '(' || c == '{' || c == '[') {
                if (depth == 0) {
                    return i;
                }
                depth--;
            } else if (c == ';') {
                return -1;
            }
        }
        return -1;
    }

    @Nested
    @DisplayName("duplicates 테스트")
    class DuplicatesTest {

        @Test
        @DisplayName("대시보드 할 일의 이름이 서로 다르다")
        void duplicates_repository_findsNone() throws IOException {
            // Given
            Map<String, String> labels = alertLabels(repoRoot());

            // When
            List<String> found = duplicates(labels);

            // Then
            assertThat(labels).as("할 일 이름 키")
                    .containsKey("kasl.review.alert.commercial-ciso-not-provider.label")
                    .containsKey("kasl.report.review.report-urgent.label")
                    .doesNotContainKey("kasl.review.export.access-review.label");
            assertThat(found).as("같은 이름의 할 일(이름: 키). 할 일 목록에서 무엇을 할지 구별되게 이름을 붙이세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("이름이 같은 키를 묶어 알린다")
        void duplicates_sameName_groupsKeys() {
            // Given
            Map<String, String> labels = new LinkedHashMap<>();
            labels.put("kasl.review.alert.a.label", "운영 주체의 법적 성격");
            labels.put("kasl.review.alert.b.label", "운영 주체의 법적 성격");
            labels.put("kasl.review.alert.c.label", "정기 권한 점검");

            // When
            List<String> found = duplicates(labels);

            // Then
            assertThat(found).containsExactly("운영 주체의 법적 성격: kasl.review.alert.a.label, kasl.review.alert.b.label");
        }
    }

    @Nested
    @DisplayName("dateToStrings 테스트")
    class DateToStringsTest {

        @Test
        @DisplayName("백엔드가 사람에게 보이는 글에 날짜를 ISO 표기(toString)로 넣지 않는다")
        void dateToStrings_repository_findsNone() throws IOException {
            // Given
            Path root = repoRoot();
            List<String> found = new ArrayList<>();
            List<Path> dirs = new ArrayList<>();
            try (Stream<Path> modules = Files.list(root.resolve("backend"))) {
                modules.sorted()
                        .forEach(module -> dirs.add(module.resolve("src/main/java")));
            }
            dirs.add(root.resolve("examples/demo-site/backend/src/main/java"));

            // When
            for (Path dir : dirs) {
                for (Path file : RepoTree.files(dir)) {
                    if (file.toString()
                            .endsWith(".java")) {
                        String path = root.relativize(file)
                                .toString()
                                .replace('\\', '/');
                        found.addAll(dateToStrings(path, Files.readString(file, StandardCharsets.UTF_8)));
                    }
                }
            }

            // Then
            assertThat(found).as("사람에게 보이는 글의 ISO 날짜(파일:줄: 값). LocalDate 그대로 알림에 주거나 KstTime.formatDate로 바꾸세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("알림 값·이메일 사실 행·오류 값의 날짜 toString은 잡고, 감사 로그 세부와 CSV 칸은 넘긴다")
        void dateToStrings_source_findsScreenTextOnly() {
            // Given
            String source = """
                    // List.of(dueOn.toString())
                    alerts.add(new ReviewAlert(type, "due", null, dueOn, List.of(dueOn.toString())));
                    builder.fact(KEY + "until", hold.expiresOn()
                            .toString());
                    throw InvalidInputException.of("resumeOn", "key", earliest.toString(), latest.toString());
                    entry.detail("expires_on", values.expiresOn()
                            .toString());
                    cells.add(report.dueOn().toString());
                    """;

            // When
            List<String> found = dateToStrings("A.java", source);

            // Then
            assertThat(found).containsExactly("A.java:2: dueOn.toString()", "A.java:3: expiresOn.toString()",
                    "A.java:5: earliest.toString()", "A.java:5: latest.toString()");
        }
    }
}
