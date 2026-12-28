package dev.isaacwell.kasl.devtools.core;

import java.io.PrintStream;
import java.util.List;
import java.util.TreeSet;

/**
 * 건너뛴 검사. 돌리지 못한 검사는 {@code SKIPPED: <검사>: <이유>} 한 줄로 표준 출력에 낸다. {@code check all}이 단계의 기록에서 이 줄을 모아 요약에 적는다. 단계 전체를
 * 건너뛰면 그 줄을 낸 뒤 {@link Exit#SKIPPED}(77)로 끝낸다.
 *
 * <pre>{@code
 * Skips.report(out, "squawk", "uv가 없습니다");
 * // 단계 전체를 건너뛸 때
 * Skips.report(out, "WebKit E2E", "Playwright 이미지가 없고 받을 수도 없습니다");
 * return Exit.SKIPPED;
 * }</pre>
 */
public final class Skips {

    /** 줄 머리. {@code check all}이 이것으로 찾는다. */
    public static final String PREFIX = "SKIPPED: ";

    private Skips() {
    }

    /** {@code SKIPPED: <검사>: <이유>}. */
    public static String line(String check, String reason) {
        return PREFIX + check + ": " + reason;
    }

    /** 줄을 찍는다. */
    public static void report(PrintStream out, String check, String reason) {
        out.println(line(check, reason));
        out.flush();
    }

    /**
     * 기록에서 건너뛴 검사를 모은다: 줄 머리를 뗀 나머지를 중복 없이 문자 코드 순서로 정렬한다.
     */
    public static List<String> collect(Iterable<String> lines) {
        TreeSet<String> found = new TreeSet<>();
        for (String line : lines) {
            String text = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
            if (text.startsWith(PREFIX)) {
                found.add(text.substring(PREFIX.length()));
            }
        }
        return List.copyOf(found);
    }
}
