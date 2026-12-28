package dev.isaacwell.kasl.repotools.text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 글을 유니코드 기준으로 줄과 낱말로 나눈다. 규칙은 Python의 {@code str.splitlines()}, {@code str.strip()}, {@code str.split()}과 같다. Java의
 * {@link String#lines()}, {@link String#strip()}, {@code split("\\s+")}는 나누는 글자가 더 적어({@code U+0085} 등) 줄 번호나 낱말 수가
 * 달라진다.
 */
public final class PyText {

    /** 정규식 플래그: {@code \w \d \s \b}와 대소문자 무시를 유니코드 기준으로 한다. */
    public static final int UNICODE = Pattern.UNICODE_CHARACTER_CLASS | Pattern.UNICODE_CASE;

    /** 문자 코드(코드 포인트) 순서. Python의 문자열 정렬과 같다(Java의 {@code compareTo}는 UTF-16 단위로 비교한다). */
    public static final Comparator<String> CODE_POINT_ORDER = PyText::compareCodePoints;

    private static final char LINE_SEPARATOR = (char) 0x2028;
    private static final char PARAGRAPH_SEPARATOR = (char) 0x2029;

    private PyText() {
    }

    /**
     * Python {@code str.splitlines()}: {@code \n \r \r\n \v \f \x1c \x1d \x1e \x85 U+2028 U+2029}에서 나누고 끝의 줄바꿈 뒤에는 빈 줄을
     * 두지 않는다.
     */
    public static List<String> splitlines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        int length = text.length();
        int i = 0;
        while (i < length) {
            char c = text.charAt(i);
            if (isLineBreak(c)) {
                lines.add(text.substring(start, i));
                if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') {
                    i++;
                }
                start = i + 1;
            }
            i++;
        }
        if (start < length) {
            lines.add(text.substring(start));
        }
        return lines;
    }

    private static boolean isLineBreak(char c) {
        return switch (c) {
            case '\n', '\r', '\u000b', '\u000c', '\u001c', '\u001d', '\u001e', '\u0085', LINE_SEPARATOR,
                    PARAGRAPH_SEPARATOR ->
                true;
            default -> false;
        };
    }

    /** Python {@code str.isspace()}의 한 글자. */
    public static boolean isSpace(int c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085';
    }

    /** Python {@code str.strip()}. */
    public static String strip(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    /** Python {@code str.lstrip()}. */
    public static String lstrip(String text) {
        int start = 0;
        while (start < text.length() && isSpace(text.charAt(start))) {
            start++;
        }
        return text.substring(start);
    }

    /** Python {@code str.split()}(인자 없음): 빈칸 글자가 이어진 곳에서 나누고 빈 칸은 버린다. */
    public static List<String> split(String text) {
        List<String> fields = new ArrayList<>();
        int i = 0;
        int length = text.length();
        while (i < length) {
            while (i < length && isSpace(text.charAt(i))) {
                i++;
            }
            int start = i;
            while (i < length && !isSpace(text.charAt(i))) {
                i++;
            }
            if (i > start) {
                fields.add(text.substring(start, i));
            }
        }
        return fields;
    }

    private static int compareCodePoints(String a, String b) {
        int i = 0;
        int j = 0;
        while (i < a.length() && j < b.length()) {
            int ca = a.codePointAt(i);
            int cb = b.codePointAt(j);
            if (ca != cb) {
                return Integer.compare(ca, cb);
            }
            i += Character.charCount(ca);
            j += Character.charCount(cb);
        }
        return Integer.compare(a.length() - i, b.length() - j);
    }
}
