package dev.isaacwell.kasl.devtools.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * KASL 버전 번호(SemVer 2.0.0). 순서는 SemVer의 규칙이다: 숫자 셋을 차례로 비교하고, 같으면 프리릴리스(pre-release)가 있는 쪽이 앞이다
 * ({@code 1.0.0-rc.1 < 1.0.0}). 프리릴리스는 점으로 나눈 식별자마다 비교한다: 숫자 식별자는 수로, 글자 식별자는 ASCII 순서로, 숫자 식별자가 글자 식별자보다 앞이고, 앞 식별자가
 * 모두 같으면 식별자가 적은 쪽이 앞이다. 그래서 {@code 0.2.0-SNAPSHOT < 0.2.0-rc.1 < 0.2.0}이다(대문자가 소문자보다 앞). 빌드 정보({@code +…})는 순서에 쓰지
 * 않는다.
 *
 * @param major
 *            첫째 수
 * @param minor
 *            둘째 수
 * @param patch
 *            셋째 수
 * @param preRelease
 *            프리릴리스 식별자. 없으면 빈 목록
 */
public record SemVer(long major, long minor, long patch, List<String> preRelease) implements Comparable<SemVer> {

    private static final Pattern FORMAT = Pattern.compile(
            "(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?");

    public SemVer {
        preRelease = List.copyOf(preRelease);
    }

    /** 버전 번호를 읽는다. 형식이 틀리면 {@link IllegalArgumentException}. */
    public static SemVer parse(String text) {
        SemVer version = tryParse(text);
        if (version == null) {
            throw new IllegalArgumentException("버전 번호 형식이 아닙니다(SemVer): " + text);
        }
        return version;
    }

    /** 버전 번호를 읽는다. 형식이 틀리면 null. */
    public static @Nullable SemVer tryParse(String text) {
        Matcher matcher = FORMAT.matcher(text);
        if (!matcher.matches()) {
            return null;
        }
        List<String> pre = new ArrayList<>();
        String tag = matcher.group(4);
        if (tag != null) {
            pre.addAll(List.of(tag.split("\\.", -1)));
        }
        try {
            return new SemVer(Long.parseLong(matcher.group(1)), Long.parseLong(matcher.group(2)),
                    Long.parseLong(matcher.group(3)), pre);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 두 버전을 비교한다. */
    public static int compare(String a, String b) {
        return parse(a).compareTo(parse(b));
    }

    @Override
    public int compareTo(SemVer other) {
        int result = Long.compare(major, other.major);
        if (result == 0) {
            result = Long.compare(minor, other.minor);
        }
        if (result == 0) {
            result = Long.compare(patch, other.patch);
        }
        if (result != 0) {
            return result;
        }
        if (preRelease.isEmpty() || other.preRelease.isEmpty()) {
            return Boolean.compare(preRelease.isEmpty(), other.preRelease.isEmpty());
        }
        for (int i = 0; i < Math.min(preRelease.size(), other.preRelease.size()); i++) {
            int part = compareIdentifier(preRelease.get(i), other.preRelease.get(i));
            if (part != 0) {
                return part;
            }
        }
        return Integer.compare(preRelease.size(), other.preRelease.size());
    }

    private static int compareIdentifier(String a, String b) {
        boolean numericA = a.chars()
                .allMatch(Character::isDigit);
        boolean numericB = b.chars()
                .allMatch(Character::isDigit);
        if (numericA && numericB) {
            return a.length() != b.length() ? Integer.compare(a.length(), b.length()) : a.compareTo(b);
        }
        if (numericA != numericB) {
            return numericA ? -1 : 1;
        }
        return a.compareTo(b);
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch + (preRelease.isEmpty() ? "" : "-" + String.join(".", preRelease));
    }
}
