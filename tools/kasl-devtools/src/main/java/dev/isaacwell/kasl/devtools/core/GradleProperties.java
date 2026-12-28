package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.SiteCi;

/**
 * 사이트의 {@code gradle.properties}: {@code kaslVersion}(쓰는 KASL 버전), {@code kaslUpgradedVersion}(업그레이드 안내를 마친 버전),
 * {@code kaslCi}(CI를 어디서 돌리는가).
 */
public final class GradleProperties {

    /** 사이트가 쓰는 KASL 버전. */
    public static final String KASL_VERSION = "kaslVersion";

    /** 업그레이드 안내({@code upgrade})를 마친 KASL 버전. */
    public static final String KASL_UPGRADED_VERSION = "kaslUpgradedVersion";

    /** 사이트 저장소의 CI를 어디서 돌리는가({@link SiteCiSetting}). */
    public static final String KASL_CI = SiteCi.PROPERTY;

    private GradleProperties() {
    }

    /** 사이트 루트의 {@code gradle.properties}. */
    public static Path of(Path root) {
        return root.resolve("gradle.properties");
    }

    /** 값 하나(Java properties 규칙). 파일이나 키가 없거나 값이 비었으면 null. */
    public static @Nullable String get(Path file, String key) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        Properties properties = new Properties();
        try (Reader reader = new StringReader(Files.readString(file, StandardCharsets.UTF_8))) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String value = properties.getProperty(key);
        return value == null || value.isBlank() ? null : value.strip();
    }

    /**
     * 값 하나를 고친다. 그 키의 줄이 있으면 그 줄만 바꾸고(나머지 줄, 주석, 줄 끝은 그대로), 없으면 {@code kaslVersion} 줄 뒤(그것도 없으면 끝)에 더한다.
     */
    public static void set(Path file, String key, String value) throws IOException {
        String text = Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        String eol = text.contains("\r\n") ? "\r\n" : "\n";
        List<String> lines = new ArrayList<>(List.of(text.split("\r?\n", -1)));
        if (!lines.isEmpty() && lines.getLast()
                .isEmpty()) {
            lines.removeLast();
        }
        Pattern own = keyLine(key);
        Pattern anchor = keyLine(KASL_VERSION);
        int found = -1;
        int after = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (own.matcher(lines.get(i))
                    .lookingAt()) {
                found = i;
            } else if (anchor.matcher(lines.get(i))
                    .lookingAt()) {
                after = i + 1;
            }
        }
        String line = key + "=" + value;
        if (found >= 0) {
            lines.set(found, line);
        } else if (after >= 0) {
            lines.add(after, line);
        } else {
            lines.add(line);
        }
        Files.writeString(file, String.join(eol, lines) + eol, StandardCharsets.UTF_8);
    }

    private static Pattern keyLine(String key) {
        return Pattern.compile("\\s*" + Pattern.quote(key) + "\\s*[=:]");
    }
}
