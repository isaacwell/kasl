package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 실제 서버 E2E의 로그 누출 검사. 띄운 앱의 기록({@code app.log} 등)에서 두 가지를 찾는다.
 *
 * <ol>
 * <li><b>표시 값</b>: E2E가 쓴 비밀스러운 값. 상태 폴더의 {@value #MARKERS_FILE}에 Gradle의 검사와 같은 형식으로 쌓인다({@code +값}은 찾을 값, {@code !값}은
 * 일부러 내보낸 값). 설정·확인 링크의 토큰은 실제 서버 E2E 명령이, 브라우저의 쿠키와 비밀번호 칸에 넣은 값은 {@code @isaacwell/kasl/testing/e2e-real}의
 * {@code test}가 알아서 알리고, 그 밖의 값은 테스트가 {@code registerLogLeakMarker(값)}으로 알린다. 값은 부분 문자열로 찾고, {@value #HEAD_FROM}자 이상인
 * 값은 앞 {@value #HEAD_LENGTH}자만 찍혀도 잡는다.
 * <li><b>개인정보·비밀 값의 모양</b>: 이메일, 주민등록·외국인등록번호, 전화번호, JWT, 인증 헤더, {@code password=…} 형식. 알리지 않은 값도 잡는다. 모양은
 * {@code log-leak-shapes.txt}에 있고 Gradle 플러그인의 테스트 출력 검사와 같은 파일이다.
 * </ol>
 *
 * <p>
 * 찾은 값은 다시 찍지 않는다(앞 몇 글자와 길이만). 이 검사의 결과도 화면과 기록에 남는다.
 */
public final class LogLeaks {

    /** 상태 폴더 안의 표시 값 파일 이름. Playwright 쪽 도구도 같은 이름을 쓴다. */
    public static final String MARKERS_FILE = "log-leak-markers.txt";

    /** 받는 값의 최소 길이(kasl-test의 {@code LogLeakMarkers.MIN_LENGTH}와 같다). */
    public static final int MIN_LENGTH = 8;

    static final int HEAD_FROM = 16;
    static final int HEAD_LENGTH = 12;
    static final String MARKER_PREFIX = "+";
    static final String ALLOWED_PREFIX = "!";
    private static final String SHAPES_RESOURCE = "log-leak-shapes.txt";
    private static final int REPORT_LIMIT = 20;

    private static volatile List<Shape> shapes = List.of();

    private LogLeaks() {
    }

    /** 개인정보·비밀 값의 모양 하나({@code log-leak-shapes.txt}의 한 줄). */
    public record Shape(String name, boolean needsDigit, Pattern pattern) {

        /** 한 줄에서 이 모양인 값들. 이름 있는 그룹 {@code v}가 있으면 그 부분이 값이다. */
        public List<String> values(String line) {
            boolean valueGroup = pattern.pattern()
                    .contains("(?<v>");
            List<String> found = new ArrayList<>();
            Matcher matcher = pattern.matcher(line);
            while (matcher.find()) {
                String value = valueGroup ? matcher.group("v") : matcher.group();
                if (value != null && (!needsDigit || value.chars()
                        .anyMatch(c -> c >= '0' && c <= '9'))) {
                    found.add(value);
                }
            }
            return found;
        }
    }

    /** 찾은 누출 하나: 종류(표시 값이면 {@code marker}, 앞부분만이면 {@code marker-head}, 아니면 모양 이름), 값, 나온 파일 이름, 그 파일에서 처음 나온 줄 번호. */
    public record Finding(String kind, String value, String file, int line) {

        /** 값 전체를 찍지 않는 형태: 앞 두 글자와 길이. */
        public String masked() {
            return LogLeaks.masked(value);
        }
    }

    private static String masked(String value) {
        return value.substring(0, Math.min(2, value.length())) + "…(" + value.length() + "자)";
    }

    /** 표시 값 파일의 내용: 찾을 값과 일부러 내보낸 값. */
    public record Markers(Set<String> find, Set<String> allowed) {
    }

    /** 이 도구에 든 모양 목록. */
    public static List<Shape> shapes() {
        List<Shape> loaded = shapes;
        if (loaded.isEmpty()) {
            try (InputStream in = LogLeaks.class.getResourceAsStream(SHAPES_RESOURCE)) {
                if (in == null) {
                    throw new IllegalStateException("로그 누출 검사의 모양 파일이 없습니다: " + SHAPES_RESOURCE);
                }
                loaded = parseShapes(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            shapes = loaded;
        }
        return loaded;
    }

    /** 모양 파일을 읽는다. 줄은 {@code 이름<탭>조건<탭>정규식}이고 {@code #}으로 시작하는 줄과 빈 줄은 건너뛴다. 틀린 줄이 있으면 예외. */
    static List<Shape> parseShapes(String text) {
        List<Shape> parsed = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length != 3 || !(parts[1].equals("-") || parts[1].equals("digit"))) {
                throw new IllegalArgumentException("로그 누출 검사의 모양 파일의 줄이 틀렸습니다: "
                        + line.substring(0, Math.min(40, line.length())));
            }
            parsed.add(new Shape(parts[0], parts[1].equals("digit"), Pattern.compile(parts[2])));
        }
        return List.copyOf(parsed);
    }

    /** 표시 값 파일을 읽는다. 없으면 빈 것. 종류 표시({@code +}·{@code !})가 없는 줄이 있으면 예외(조용히 빠지지 않게). */
    public static Markers readMarkers(Path file) {
        Set<String> find = new LinkedHashSet<>();
        Set<String> allowed = new LinkedHashSet<>();
        if (!Files.isRegularFile(file)) {
            return new Markers(find, allowed);
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            if (line.startsWith(MARKER_PREFIX)) {
                find.add(line.substring(MARKER_PREFIX.length()));
            } else if (line.startsWith(ALLOWED_PREFIX)) {
                allowed.add(line.substring(ALLOWED_PREFIX.length()));
            } else {
                throw DevToolException.fail("로그 누출 검사: 표시 값 파일에 종류 표시(+ 또는 !)로 시작하지 않는 줄이 있습니다: " + file);
            }
        }
        find.removeAll(allowed);
        for (String value : find) {
            if (value.length() < MIN_LENGTH) {
                throw DevToolException
                        .fail("로그 누출 검사: " + MIN_LENGTH + "자보다 짧은 표시 값이 있습니다(찾을 수 없어 조용히 검사에서 제외됩니다): " + file);
            }
        }
        return new Markers(find, allowed);
    }

    /** 찾을 값을 표시 값 파일에 더한다. 짧거나 줄바꿈이 든 값은 거부한다(찾을 수 없는 값이다). */
    public static void register(Path file, Collection<String> values) {
        StringBuilder lines = new StringBuilder();
        for (String value : values) {
            if (value.length() < MIN_LENGTH || value.contains("\n") || value.contains("\r")) {
                throw new IllegalArgumentException("로그 누출 검사가 찾을 수 없는 표시 값입니다(길이 " + value.length() + ")");
            }
            lines.append(MARKER_PREFIX)
                    .append(value)
                    .append('\n');
        }
        try {
            Path parent = file.toAbsolutePath()
                    .getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, lines.toString(), StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 기록 파일들에서 표시 값과 모양을 찾는다. 없는 파일은 건너뛴다. */
    public static List<Finding> scan(List<Path> logs, Markers markers) {
        return scan(logs, markers, shapes());
    }

    static List<Finding> scan(List<Path> logs, Markers markers, List<Shape> shapeList) {
        List<Finding> found = new ArrayList<>();
        for (Path log : logs) {
            if (!Files.isRegularFile(log)) {
                continue;
            }
            String name = log.getFileName()
                    .toString();
            List<String> lines;
            try {
                // 앱 기록에 깨진 바이트가 있어도 멈추지 않는다
                lines = new String(Files.readAllBytes(log), StandardCharsets.UTF_8).lines()
                        .toList();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            // 같은 값은 파일마다 처음 나온 줄 하나만 알린다
            Map<String, Integer> whole = new LinkedHashMap<>();
            Map<String, Integer> head = new LinkedHashMap<>();
            Map<List<String>, Finding> shaped = new LinkedHashMap<>();
            int number = 0;
            for (String line : lines) {
                number++;
                for (String marker : markers.find()) {
                    if (line.contains(marker)) {
                        whole.putIfAbsent(marker, number);
                    } else if (marker.length() >= HEAD_FROM && line.contains(marker.substring(0, HEAD_LENGTH))) {
                        head.putIfAbsent(marker, number);
                    }
                }
                for (Shape shape : shapeList) {
                    for (String value : shape.values(line)) {
                        if (markers.allowed()
                                .stream()
                                .noneMatch(allowed -> allowed.contains(value))) {
                            shaped.putIfAbsent(List.of(shape.name(), value),
                                    new Finding(shape.name(), value, name, number));
                        }
                    }
                }
            }
            found.addAll(shaped.values());
            whole.forEach((marker, first) -> found.add(new Finding("marker", marker, name, first)));
            head.forEach((marker, first) -> {
                if (!whole.containsKey(marker)) {
                    found.add(new Finding("marker-head", marker, name, first));
                }
            });
        }
        return List.copyOf(found);
    }

    /**
     * 글에서 표시 값과 개인정보·비밀 값의 모양을 {@link Finding#masked()}의 형태로 가린다. 밖에 내놓는 자료(CI의 기록과 첨부)에 쓴다. {@link #scan}이 찾는 것을 모두
     * 가린다: 표시 값의 앞부분만 있어도 가리고, 일부러 내보낸 값은 두 검사가 똑같이 둔다.
     */
    public static String mask(String text, Markers markers) {
        String masked = text;
        // 다른 값을 품은 긴 값부터 가린다(짧은 것부터 가리면 긴 값의 나머지가 남는다)
        List<String> longestFirst = markers.find()
                .stream()
                .sorted(Comparator.comparingInt(String::length)
                        .reversed())
                .toList();
        for (String marker : longestFirst) {
            masked = masked.replace(marker, masked(marker));
        }
        for (String marker : longestFirst) {
            if (marker.length() >= HEAD_FROM) {
                masked = masked.replace(marker.substring(0, HEAD_LENGTH),
                        masked(marker));
            }
        }
        StringBuilder result = new StringBuilder();
        for (String line : masked.split("(?<=\n)", -1)) {
            String rest = line;
            for (Shape shape : shapes()) {
                for (String value : shape.values(rest)) {
                    if (markers.allowed()
                            .stream()
                            .noneMatch(allowed -> allowed.contains(value))) {
                        rest = rest.replace(value, masked(value));
                    }
                }
            }
            result.append(rest);
        }
        return result.toString();
    }

    /** 찾은 것을 사람이 읽을 글로. 값 전체는 찍지 않는다. */
    public static String report(String where, List<Finding> found) {
        StringBuilder text = new StringBuilder("로그 누출(" + where
                + "): 개인정보·비밀 값(E2E가 알린 값, 또는 이메일·주민등록번호·전화번호·토큰의 모양)이 앱 기록에서 발견되었습니다\n");
        int shown = 0;
        for (Finding finding : found) {
            if (shown == REPORT_LIMIT) {
                text.append("  …그 밖에 ")
                        .append(found.size() - REPORT_LIMIT)
                        .append("건\n");
                break;
            }
            text.append("  ")
                    .append(finding.kind())
                    .append(' ')
                    .append(finding.masked())
                    .append(": ")
                    .append(finding.file())
                    .append(':')
                    .append(finding.line())
                    .append('\n');
            shown++;
        }
        text.append("  콜론 뒤의 숫자는 기록에서 값이 처음 나온 줄입니다. 그 줄을 열어 값을 남긴 로그를 찾아 수정하세요. 값의 앞부분(")
                .append(HEAD_LENGTH)
                .append("자)만 나와도 누출로 봅니다. 그 줄에 폴더·패키지·계정 이름처럼 값과 앞부분만 같은 글자가 있으면 E2E에서 사용하는 값을 겹치지 않게 변경하세요");
        return text.toString();
    }

    /** 링크에서 {@code #} 뒤의 토큰. 없거나 짧으면 null. */
    public static @Nullable String fragment(String link) {
        int hash = link.indexOf('#');
        if (hash < 0) {
            return null;
        }
        String token = link.substring(hash + 1);
        return token.length() < MIN_LENGTH || token.contains("\n") ? null : token;
    }
}
