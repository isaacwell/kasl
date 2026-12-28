package dev.isaacwell.kasl.devtools.site.swizzle;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 꺼낸 파일의 첫 줄: {@code // kasl-swizzled <부품> <방식> from <버전>} (코어 프론트 패키지와의 약속). CSS는 {@code /* … *}{@code /}, HTML은
 * {@code <!-- … -->}로 감싼다. {@code upgrade}가 이 줄로 꺼낸 버전을 알아 새 버전의 원본과의 차이를 보인다.
 *
 * @param id
 *            부품
 * @param mode
 *            {@code wrap} | {@code copy}
 * @param version
 *            꺼낸 버전
 */
public record SwizzleHeader(String id, String mode, String version) {

    /** 표시의 낱말. */
    public static final String MARKER = "kasl-swizzled";

    private static final Pattern LINE = Pattern.compile(MARKER + " (\\S+) (wrap|copy) from (\\S+)");

    /** 대상 파일의 형식에 맞춘 첫 줄(줄바꿈 없음). */
    public String line(String targetPath) {
        String body = MARKER + " " + id + " " + mode + " from " + version;
        String lower = targetPath.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".css")) {
            return "/* " + body + " */";
        }
        if (lower.endsWith(".html")) {
            return "<!-- " + body + " -->";
        }
        return "// " + body;
    }

    /** 파일의 첫 줄에서 읽는다. 표시가 없으면 null. */
    public static @Nullable SwizzleHeader parse(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        Matcher matcher = LINE.matcher(first);
        return matcher.find() ? new SwizzleHeader(matcher.group(1), matcher.group(2), matcher.group(3)) : null;
    }
}
