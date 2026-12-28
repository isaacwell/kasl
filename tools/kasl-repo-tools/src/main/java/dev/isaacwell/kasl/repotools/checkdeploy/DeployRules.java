package dev.isaacwell.kasl.repotools.checkdeploy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 서버 파일의 규칙 검사.
 *
 * <ul>
 * <li>{@link #uploadLimits}: 앞단(Caddy)의 업로드 한도({@code @upload}의 {@code max_size})가 앱의 요청
 * 한도({@code spring.servlet.multipart.max-request-size})보다 작으면 실패한다. 앱 쪽에는 코어 기본값이 든 자바 파일과 사이트의
 * {@code application.yaml}(템플릿 포함)을 준다. Caddy 템플릿은 사이트 템플릿과 데모가 함께 쓰므로, 주석이 아닌 값을 모두 모아 가장 큰 값과 비교한다. 단위:
 * 스프링(DataSize)의 KB·MB·GB는 1024의 거듭제곱, Caddy의 KB·MB·GB는 1000의 거듭제곱(KiB·MiB·GiB가 1024)이다.
 * <li>{@link #readonlyTmpfs}: 모든 컨테이너 유닛이 읽기 전용 루트({@code ReadOnly=true})이고, DB({@code <사이트>-db.container})를 뺀 모두에
 * {@code ReadOnlyTmpfs=false}가 있는지 본다. DB에는 두지 않는다(PostgreSQL이 {@code /dev/shm}을 쓴다).
 * </ul>
 *
 * 결과 코드: 0 통과, 1 규칙 위반, 2 입력을 읽지 못함({@code 오류: …}).
 */
final class DeployRules {

    /** 검사 결과: 코드(0, 1, 2), 표준 출력의 줄, 오류 줄. */
    record Result(int code, List<String> lines, List<String> errors) {
    }

    private static final Map<String, Long> SPRING_UNITS = Map.of("", 1L, "B", 1L, "KB", 1024L, "MB", 1024L * 1024,
            "GB", 1024L * 1024 * 1024, "TB", 1024L * 1024 * 1024 * 1024);
    private static final Map<String, Long> CADDY_UNITS = Map.ofEntries(Map.entry("", 1L), Map.entry("B", 1L),
            Map.entry("K", 1000L), Map.entry("KB", 1000L), Map.entry("KI", 1024L), Map.entry("KIB", 1024L),
            Map.entry("M", 1000L * 1000), Map.entry("MB", 1000L * 1000), Map.entry("MI", 1024L * 1024),
            Map.entry("MIB", 1024L * 1024), Map.entry("G", 1000L * 1000 * 1000), Map.entry("GB", 1000L * 1000 * 1000),
            Map.entry("GI", 1024L * 1024 * 1024), Map.entry("GIB", 1024L * 1024 * 1024));

    private static final Pattern SIZE = Pattern.compile("\\s*(\\d+)\\s*([A-Za-z]*)\\s*",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern JAVA_LIMIT = Pattern
            .compile("\"spring\\.servlet\\.multipart\\.max-request-size\",\\s*\"([^\"]+)\"",
                    Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern YAML_LIMIT = Pattern.compile("^[^#]*\\bmax-request-size:\\s*['\"]?([^'\"#\\s]+)",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern PROPERTIES_LIMIT = Pattern.compile(
            "^[^#]*spring\\.servlet\\.multipart\\.max-request-size[=:]\\s*['\"]?([^'\"#\\s]+)",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern UPLOAD_BLOCK = Pattern.compile("request_body\\s+@upload\\s*\\{([^}]*)\\}",
            Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern MAX_SIZE = Pattern.compile("^\\s*max_size\\s+(\\S+)\\s*$",
            Pattern.MULTILINE | Pattern.UNIX_LINES | Pattern.UNICODE_CHARACTER_CLASS);

    private DeployRules() {
    }

    private static final class InputError extends Exception {

        private static final long serialVersionUID = 1L;

        InputError(String message) {
            super(message);
        }
    }

    private record Limit(String source, String value, long size) {
    }

    /** 앱의 요청 한도가 든 파일들과 Caddyfile들로 업로드 한도를 비교한다. */
    static Result uploadLimits(List<Path> apps, List<Path> caddies) {
        List<String> lines = new ArrayList<>();
        try {
            if (apps.isEmpty() || caddies.isEmpty()) {
                throw new InputError("비교할 앱의 설정 파일이나 Caddyfile이 없습니다");
            }
            List<Limit> limits = new ArrayList<>();
            for (Path path : apps) {
                limits.addAll(appLimits(path));
            }
            boolean hasJava = apps.stream()
                    .anyMatch(path -> fileName(path).endsWith(".java"));
            if (!hasJava || limits.isEmpty()) {
                throw new InputError("앱의 요청 한도(코어 기본값)를 찾지 못했습니다");
            }
            Limit largest = limits.getFirst();
            for (Limit limit : limits) {
                if (limit.size() > largest.size()) {
                    largest = limit;
                }
            }
            boolean ok = true;
            for (Path path : caddies) {
                Limit caddy = caddyUploadLimit(path);
                String common = "@upload max_size " + caddy.value() + "(" + grouped(caddy.size()) + "바이트)";
                String app = "앱의 요청 한도 " + largest.value() + "(" + grouped(largest.size()) + "바이트, "
                        + largest.source() + ")";
                if (caddy.size() < largest.size()) {
                    lines.add(fileName(path) + ": " + common + "가 " + app + "보다 작습니다");
                    ok = false;
                } else {
                    lines.add(fileName(path) + ": " + common + " ≥ " + app);
                }
            }
            return new Result(ok ? 0 : 1, lines, List.of());
        } catch (InputError e) {
            return new Result(2, lines, List.of("오류: " + e.getMessage()));
        } catch (UncheckedIOException e) {
            return new Result(2, lines, List.of("오류: " + e.getMessage()));
        }
    }

    /** Quadlet 폴더들의 컨테이너 유닛이 읽기 전용 루트인지 본다. */
    static Result readonlyTmpfs(List<Path> folders) {
        List<String> lines = new ArrayList<>();
        try {
            if (folders.isEmpty()) {
                throw new InputError("Quadlet 폴더를 주세요");
            }
            List<Path> units = new ArrayList<>();
            for (Path folder : folders) {
                units.addAll(containerUnits(folder));
            }
            if (units.isEmpty()) {
                throw new InputError("컨테이너 유닛이 없습니다");
            }
            boolean ok = true;
            for (Path unit : units) {
                List<String> stripped = Texts.splitLines(readText(unit))
                        .stream()
                        .map(String::strip)
                        .toList();
                List<String> readOnly = stripped.stream()
                        .filter(line -> line.startsWith("ReadOnly="))
                        .toList();
                List<String> tmpfs = stripped.stream()
                        .filter(line -> line.startsWith("ReadOnlyTmpfs="))
                        .toList();
                String name = fileName(unit);
                if (!readOnly.equals(List.of("ReadOnly=true"))) {
                    lines.add(name + ": ReadOnly=true가 (한 번) 없습니다");
                    ok = false;
                }
                if (name.endsWith("-db.container")) {
                    if (!tmpfs.isEmpty()) {
                        lines.add(name + ": DB에는 ReadOnlyTmpfs를 두지 않습니다(PostgreSQL이 /dev/shm을 씁니다)");
                        ok = false;
                    }
                } else if (!tmpfs.equals(List.of("ReadOnlyTmpfs=false"))) {
                    lines.add(name + ": ReadOnlyTmpfs=false가 (한 번) 없습니다");
                    ok = false;
                }
            }
            if (ok) {
                lines.add("컨테이너 유닛 " + units.size() + "개: 읽기 전용 루트, DB 밖은 모두 ReadOnlyTmpfs=false");
            }
            return new Result(ok ? 0 : 1, lines, List.of());
        } catch (InputError e) {
            return new Result(2, lines, List.of("오류: " + e.getMessage()));
        } catch (UncheckedIOException e) {
            return new Result(2, lines, List.of("오류: " + e.getMessage()));
        }
    }

    private static long parseSize(String value, Map<String, Long> units, String where) throws InputError {
        Matcher matcher = SIZE.matcher(value);
        Long unit = matcher.matches()
                ? units.get(matcher.group(2)
                        .toUpperCase(Locale.ROOT))
                : null;
        if (unit == null) {
            throw new InputError("크기를 읽지 못했습니다(" + where + "): " + pythonRepr(value));
        }
        return Long.parseLong(matcher.group(1)) * unit;
    }

    private static List<Limit> appLimits(Path path) throws InputError {
        String text = readText(path);
        List<String> found = new ArrayList<>();
        if (fileName(path).endsWith(".java")) {
            Matcher matcher = JAVA_LIMIT.matcher(text);
            while (matcher.find()) {
                found.add(matcher.group(1));
            }
        } else {
            // yaml(템플릿 포함): 주석이 아닌 줄의 max-request-size 값. 따옴표는 벗긴다
            for (Pattern pattern : List.of(YAML_LIMIT, PROPERTIES_LIMIT)) {
                for (String line : Texts.splitLines(text)) {
                    Matcher matcher = pattern.matcher(line);
                    if (matcher.lookingAt()) {
                        found.add(matcher.group(1));
                    }
                }
            }
        }
        List<Limit> limits = new ArrayList<>();
        for (String value : found) {
            limits.add(new Limit(fileName(path), value, parseSize(value, SPRING_UNITS, fileName(path))));
        }
        return limits;
    }

    private static Limit caddyUploadLimit(Path path) throws InputError {
        String text = readText(path);
        List<String> blocks = new ArrayList<>();
        Matcher matcher = UPLOAD_BLOCK.matcher(text);
        while (matcher.find()) {
            blocks.add(matcher.group(1));
        }
        String name = fileName(path);
        if (blocks.size() != 1) {
            throw new InputError(name + ": request_body @upload 블록이 하나가 아닙니다(" + blocks.size() + "개)");
        }
        List<String> sizes = new ArrayList<>();
        Matcher size = MAX_SIZE.matcher(blocks.getFirst());
        while (size.find()) {
            sizes.add(size.group(1));
        }
        if (sizes.size() != 1) {
            throw new InputError(name + ": @upload의 max_size가 하나가 아닙니다");
        }
        return new Limit(name, sizes.getFirst(), parseSize(sizes.getFirst(), CADDY_UNITS, name));
    }

    private static List<Path> containerUnits(Path folder) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.filter(path -> fileName(path).endsWith(".container"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String readText(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String fileName(Path path) {
        Path name = path.getFileName();
        return name == null ? path.toString() : name.toString();
    }

    /** 천 단위마다 쉼표를 넣은 수. */
    static String grouped(long value) {
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.ROOT);
        format.setGroupingUsed(true);
        return format.format(value);
    }

    private static String pythonRepr(String value) {
        return Texts.quotedList(List.of(value))
                .substring(1, Texts.quotedList(List.of(value))
                        .length() - 1);
    }
}
