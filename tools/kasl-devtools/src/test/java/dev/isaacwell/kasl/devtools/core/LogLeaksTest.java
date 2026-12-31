package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogLeaksTest {

    @TempDir
    Path dir;

    private Path createLog(String name, String text) throws IOException {
        Path log = dir.resolve(name);
        Files.writeString(log, text, StandardCharsets.UTF_8);
        return log;
    }

    @Nested
    @DisplayName("shapes 테스트")
    class ShapesTest {

        @Test
        @DisplayName("이 도구의 모양 파일은 Gradle 플러그인의 것과 글자까지 같다(테스트 출력과 실제 서버 E2E가 같은 모양을 찾는다)")
        void shapes_sameFileAsGradlePlugin() throws IOException {
            // Given
            Path plugin = Path
                    .of("../../backend/gradle-plugin/src/main/resources/dev/isaacwell/kasl/gradle/log-leak-shapes.txt");
            String bundled;
            try (InputStream in = LogLeaks.class.getResourceAsStream("log-leak-shapes.txt")) {
                assertThat(in).isNotNull();
                bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }

            // When
            String pluginText = Files.readString(plugin, StandardCharsets.UTF_8);

            // Then
            assertThat(bundled).isEqualTo(pluginText);
        }

        @Test
        @DisplayName("모양 파일을 읽어 이름을 돌려준다")
        void shapes_bundledFile_isParsed() {
            // When
            List<String> names = LogLeaks.shapes()
                    .stream()
                    .map(LogLeaks.Shape::name)
                    .toList();

            // Then
            assertThat(names).contains("email", "resident-number", "mobile-phone", "phone", "jwt", "auth-header",
                    "secret-value");
        }

        @Test
        @DisplayName("틀린 모양 줄은 조용히 건너뛰지 않고 예외로 거부한다")
        void parseShapes_badLine_throws() {
            // When, Then
            assertThatThrownBy(() -> LogLeaks.parseShapes("email\tsometimes\t.*\n"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        @Test
        @DisplayName("앱 기록에 나온 이메일 모양을 파일 이름과 함께 찾는다")
        void scan_emailInLog_isFound() throws IOException {
            // Given
            Path log = createLog("app.log", "2026 INFO 가입 신청: visitor-0199@example.org\n2026 INFO 끝\n");

            // When
            List<LogLeaks.Finding> found = LogLeaks.scan(List.of(log), new LogLeaks.Markers(Set.of(), Set.of()));

            // Then
            assertThat(found).containsExactly(new LogLeaks.Finding("email", "visitor-0199@example.org", "app.log", 1));
        }

        @Test
        @DisplayName("알린 표시 값이 나오면 찾고, 긴 값은 앞부분만 나와도 앞부분만 나왔다고 찾는다")
        void scan_markers_wholeAndHead() throws IOException {
            // Given
            Path log = createLog("app.log", "token Another-Good-Password-2 보냄\nlink Zx9_secretTo… 잘림\n");
            LogLeaks.Markers markers = new LogLeaks.Markers(Set.of("Another-Good-Password-2", "Zx9_secretToken-0123"),
                    Set.of());

            // When
            List<LogLeaks.Finding> found = LogLeaks.scan(List.of(log), markers);

            // Then
            assertThat(found).containsExactlyInAnyOrder(
                    new LogLeaks.Finding("marker", "Another-Good-Password-2", "app.log", 1),
                    new LogLeaks.Finding("marker-head", "Zx9_secretToken-0123", "app.log", 2));
        }

        @Test
        @DisplayName("같은 값이 여러 줄에 나오면 처음 나온 줄 하나만 알린다")
        void scan_repeatedValue_reportsFirstLine() throws IOException {
            // Given
            Path log = createLog("app.log", "시작\na-0199@example.org\n중간\na-0199@example.org\n");

            // When
            List<LogLeaks.Finding> found = LogLeaks.scan(List.of(log), new LogLeaks.Markers(Set.of(), Set.of()));

            // Then
            assertThat(found).containsExactly(new LogLeaks.Finding("email", "a-0199@example.org", "app.log", 2));
        }

        @Test
        @DisplayName("흔한 앱 기록(시작 줄, DB 주소, 버전)은 잡지 않고, 없는 파일은 건너뛴다")
        void scan_ordinaryLog_isClean() throws IOException {
            // Given
            String start = "2026-12-11T18:12:22.895+09:00  INFO 1719417 --- [main] Starting DemoApplication v0.1.0 using Java 25.0.5.1";
            String database = "Database: jdbc:postgresql://127.0.0.1:15432/demoe2e?currentSchema=site (PostgreSQL 18.6)";
            Path log = createLog("app.log", String.join("\n", start, database));

            // When
            List<LogLeaks.Finding> found = LogLeaks.scan(List.of(log, dir.resolve("none.log")),
                    new LogLeaks.Markers(Set.of(), Set.of()));

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("일부러 내보낸 값에 든 모양은 뺀다")
        void scan_allowedShape_isIgnored() throws IOException {
            // Given
            Path log = createLog("app.log", "운영자 연락처 ops-contact@example.org\n");

            // When
            List<LogLeaks.Finding> found = LogLeaks.scan(List.of(log),
                    new LogLeaks.Markers(Set.of(), Set.of("ops-contact@example.org")));

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("readMarkers 테스트")
    class ReadMarkersTest {

        @Test
        @DisplayName("+ 줄은 찾을 값, ! 줄은 일부러 내보낸 값이고, 일부러 내보낸 값은 찾을 값에서 빠진다")
        void readMarkers_kinds_areSeparated() throws IOException {
            // Given
            Path file = createLog(LogLeaks.MARKERS_FILE,
                    "+!bang-secret-0199\n+printed-value-0199\n!printed-value-0199\n");

            // When
            LogLeaks.Markers markers = LogLeaks.readMarkers(file);

            // Then
            assertThat(markers.find()).containsExactly("!bang-secret-0199");
        }

        @Test
        @DisplayName("종류 표시가 없는 줄이 있으면 실패한다")
        void readMarkers_unknownLine_fails() throws IOException {
            // Given
            Path file = createLog(LogLeaks.MARKERS_FILE, "plain-value-0199\n");

            // When, Then
            assertThatThrownBy(() -> LogLeaks.readMarkers(file)).isInstanceOf(DevToolException.class);
        }

        @Test
        @DisplayName("짧은 표시 값이 있으면 조용히 빼지 않고 실패한다")
        void readMarkers_shortValue_fails() throws IOException {
            // Given
            Path file = createLog(LogLeaks.MARKERS_FILE, "+short\n");

            // When, Then
            assertThatThrownBy(() -> LogLeaks.readMarkers(file)).isInstanceOf(DevToolException.class);
        }
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("값을 + 줄로 더하고, readMarkers가 그대로 읽는다")
        void register_values_areReadBack() {
            // Given
            Path file = dir.resolve("state")
                    .resolve(LogLeaks.MARKERS_FILE);

            // When
            LogLeaks.register(file, List.of("setup-token-0199-abcd"));
            LogLeaks.register(file, List.of("preview-token-0199-abcd"));

            // Then
            assertThat(LogLeaks.readMarkers(file)
                    .find()).containsExactly("setup-token-0199-abcd", "preview-token-0199-abcd");
        }

        @Test
        @DisplayName("찾을 수 없는 짧은 값은 예외로 거부한다")
        void register_shortValue_throws() {
            // When, Then
            assertThatThrownBy(() -> LogLeaks.register(dir.resolve(LogLeaks.MARKERS_FILE), List.of("short")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("report 테스트")
    class ReportTest {

        @Test
        @DisplayName("보고에는 값 전체를 찍지 않고 앞 두 글자와 길이만 보인다")
        void report_masksValues() {
            // Given
            List<LogLeaks.Finding> found = List
                    .of(new LogLeaks.Finding("email", "visitor-0199@example.org", "app.log", 7));

            // When
            String text = LogLeaks.report("실제 서버 E2E", found);

            // Then
            assertThat(text).contains("email vi…(24자): app.log:7\n", "폴더·패키지·계정 이름")
                    .doesNotContain("visitor-0199");
        }
    }

    @Nested
    @DisplayName("fragment 테스트")
    class FragmentTest {

        @Test
        @DisplayName("링크의 # 뒤 토큰을 돌려주고, 없거나 짧으면 null이다")
        void fragment_tokenAfterHash() {
            // When, Then
            assertThat(LogLeaks.fragment("http://localhost:18400/kasl-admin/setup#AbCdEf0123456789")).isEqualTo(
                    "AbCdEf0123456789");
            assertThat(LogLeaks.fragment("http://localhost:18400/kasl-admin/setup")).isNull();
            assertThat(LogLeaks.fragment("http://localhost/x#short")).isNull();
        }
    }

    @Nested
    @DisplayName("mask 테스트")
    class MaskTest {

        @Test
        @DisplayName("표시 값(앞부분만 있어도)과 모양을 가리고 일부러 내보낸 값과 다른 글은 둔다. 가린 글에서는 scan이 아무것도 찾지 않는다")
        void mask_markersAndShapes(@TempDir Path logs) throws IOException {
            // Given
            LogLeaks.Markers markers = new LogLeaks.Markers(Set.of("session-value-0123456789", "session-value"),
                    Set.of("shown@example.com"));
            String text = "쿠키 session-value-0123456789 끝\n앞부분 session-valu…\n메일 kim@example.com, shown@example.com\n";

            // When
            String masked = LogLeaks.mask(text, markers);

            // Then
            assertThat(masked).isEqualTo("쿠키 se…(24자) 끝\n앞부분 se…(24자)…\n메일 ki…(15자), shown@example.com\n");
            Path log = Files.writeString(logs.resolve("masked.log"), masked);
            assertThat(LogLeaks.scan(List.of(log), markers)).isEmpty();
        }
    }
}
