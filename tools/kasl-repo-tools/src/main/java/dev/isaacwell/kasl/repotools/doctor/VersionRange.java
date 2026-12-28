package dev.isaacwell.kasl.repotools.doctor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * {@code package.json}의 {@code engines} 버전 조건 가운데 이 저장소가 쓰는 형식만 읽는다: 빈칸으로 나눈 비교({@code >=22.12.0 <25}), {@code ||}로 나눈
 * 대안, 비교 기호가 없는 버전(그 버전과 같아야 하고, 적지 않은 자리는 무엇이든 맞다). 모르는 형식이면 판단하지 않는다(null).
 */
final class VersionRange {

    private static final Pattern COMPARATOR = Pattern
            .compile("(>=|<=|>|<|=)?v?([0-9]+)(?:\\.([0-9]+))?(?:\\.([0-9]+))?");

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final Pattern VERSION = Pattern.compile("v?([0-9]+)\\.([0-9]+)\\.([0-9]+).*");

    private VersionRange() {
    }

    /** {@code v24.23.0}, {@code 11.21.3} 같은 버전을 세 자리 숫자로. 모르는 형식이면 null. */
    static int @Nullable [] parse(String version) {
        Matcher matcher = VERSION.matcher(version.strip());
        if (!matcher.matches()) {
            return null;
        }
        return new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3))};
    }

    /** 버전이 조건을 채우는가. 버전이나 조건을 읽지 못하면 null. */
    static @Nullable Boolean satisfies(String version, String range) {
        int[] actual = parse(version);
        if (actual == null) {
            return null;
        }
        boolean any = false;
        for (String alternative : range.split("\\|\\|", -1)) {
            Boolean result = all(actual, alternative.strip());
            if (result == null) {
                return null;
            }
            any |= result;
        }
        return any;
    }

    private static @Nullable Boolean all(int[] actual, String alternative) {
        List<String> parts = new ArrayList<>();
        for (String part : WHITESPACE.split(alternative, -1)) {
            if (!part.isEmpty()) {
                parts.add(part);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        boolean ok = true;
        for (String part : parts) {
            Matcher matcher = COMPARATOR.matcher(part);
            if (!matcher.matches()) {
                return null;
            }
            String operator = matcher.group(1) == null ? "=" : matcher.group(1);
            int[] bound = {Integer.parseInt(matcher.group(2)), number(matcher.group(3)),
                    number(matcher.group(4))};
            boolean partial = matcher.group(3) == null || matcher.group(4) == null;
            int compared = compare(actual, bound);
            ok &= switch (operator) {
                case ">=" -> compared >= 0;
                case ">" -> compared > 0;
                case "<=" -> compared <= 0;
                case "<" -> compared < 0;
                default -> partial ? prefixEquals(actual, matcher) : compared == 0;
            };
        }
        return ok;
    }

    private static boolean prefixEquals(int[] actual, Matcher matcher) {
        for (int index = 0; index < 3; index++) {
            String group = matcher.group(index + 2);
            if (group != null && Integer.parseInt(group) != actual[index]) {
                return false;
            }
        }
        return true;
    }

    private static int number(@Nullable String text) {
        return text == null ? 0 : Integer.parseInt(text);
    }

    private static int compare(int[] a, int[] b) {
        for (int index = 0; index < 3; index++) {
            int compared = Integer.compare(a[index], b[index]);
            if (compared != 0) {
                return compared;
            }
        }
        return 0;
    }
}
