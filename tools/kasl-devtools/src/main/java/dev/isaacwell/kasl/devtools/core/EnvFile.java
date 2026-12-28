package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * {@code KEY=VALUE} 파일(상태 파일, {@code images.env}, {@code site.conf}, {@code release.env})을 실행하지 않고 읽는다.
 *
 * <p>
 * 줄 맨 앞의 {@code KEY=} 뒤를 그대로 값으로 쓴다(따옴표를 벗기지 않고 공백을 자르지 않는다). 같은 키가 여러 번 나오면 처음 것을 쓴다. {@code #}으로 시작하는 줄과 빈 줄,
 * {@code =}이 없는 줄은 건너뛴다. 줄 끝의 {@code \r}(Windows에서 고친 파일)은 뗀다.
 *
 * <pre>{@code
 * EnvFile images = EnvFile.read(root.resolve("deploy/images.env"));
 * String db = images.require("IMAGE_DB"); // 없으면 "<파일>에 값이 없습니다: IMAGE_DB"
 * EnvFile.writePrivate(state, List.of("# 머리말", "KEY=value")); // 권한 600, 임시 파일에 쓰고 옮긴다
 * }</pre>
 */
public final class EnvFile {

    private final Path path;
    private final Map<String, String> values;

    private EnvFile(Path path, Map<String, String> values) {
        this.path = path;
        this.values = values;
    }

    /** 파일을 읽는다. 없거나 읽지 못하면 {@link UncheckedIOException}. */
    public static EnvFile read(Path path) {
        try {
            return parse(path, Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 파일이 없으면 빈 것으로 읽는다({@code [[ -r file ]] && …}). */
    public static EnvFile readIfExists(Path path) {
        if (!Files.isReadable(path)) {
            return new EnvFile(path, Map.of());
        }
        return read(path);
    }

    /** 글을 읽는다. {@code path}는 알림에만 쓴다. */
    public static EnvFile parse(Path path, String text) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String raw : text.split("\n", -1)) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            values.putIfAbsent(line.substring(0, eq), line.substring(eq + 1));
        }
        return new EnvFile(path, Collections.unmodifiableMap(values));
    }

    public Path path() {
        return path;
    }

    /** 값. 없으면 null. 빈 값({@code KEY=})은 빈 문자열이다. */
    public @Nullable String get(String key) {
        return values.get(key);
    }

    /** 값. 없거나 비었으면 {@code fallback}. */
    public String getOrDefault(String key, String fallback) {
        String value = values.get(key);
        return value == null || value.isEmpty() ? fallback : value;
    }

    /** 비어 있지 않은 값. 없으면 {@code <파일>에 값이 없습니다: <키>}로 끝낸다. */
    public String require(String key) {
        String value = values.get(key);
        if (value == null || value.isEmpty()) {
            throw DevToolException.fail(path + "에 값이 없습니다: " + key);
        }
        return value;
    }

    public Map<String, String> asMap() {
        return values;
    }

    /**
     * 줄들을 파일로 쓴다(끝에 줄바꿈). 같은 폴더의 임시 파일에 쓰고 옮기므로 읽는 쪽이 반쯤 쓴 파일을 보지 않는다. POSIX면 권한을 600으로 만든다({@code umask 077}).
     * Windows에서는 권한을 따로 바꾸지 않는다(사용자 폴더의 기본 ACL).
     */
    public static void writePrivate(Path path, List<String> lines) {
        FileOps.writePrivateAtomically(path, text(lines));
    }

    /**
     * 줄마다 LF를 붙인 글. OS와 관계없이 LF다: {@code Files.write(path, lines)}는 Windows에서 CRLF로 써서, 다른 PC·컨테이너·셸이 읽는 파일이 OS마다 달라진다.
     */
    public static String text(List<String> lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line)
                    .append('\n');
        }
        return text.toString();
    }
}
