package dev.isaacwell.kasl.repotools.checkleaks;

import java.util.regex.Pattern;

/**
 * 허용 목록의 경로에 쓰는 glob. {@code *}는 {@code /}도 넘고, {@code ?}는 한 글자, {@code [abc]}·{@code [!abc]}는 글자 집합이다. Windows에서도
 * 대소문자를 구분한다: 비교하는 경로는 git이 주는 {@code /} 경로다.
 */
final class Glob {

    private Glob() {
    }

    static Pattern compile(String glob) {
        StringBuilder regex = new StringBuilder();
        int i = 0;
        int n = glob.length();
        while (i < n) {
            char c = glob.charAt(i);
            i++;
            if (c == '*') {
                while (i < n && glob.charAt(i) == '*') {
                    i++;
                }
                regex.append(".*");
            } else if (c == '?') {
                regex.append('.');
            } else if (c == '[') {
                int j = i;
                if (j < n && glob.charAt(j) == '!') {
                    j++;
                }
                if (j < n && glob.charAt(j) == ']') {
                    j++;
                }
                while (j < n && glob.charAt(j) != ']') {
                    j++;
                }
                if (j >= n) {
                    regex.append("\\[");
                } else {
                    String stuff = glob.substring(i, j);
                    i = j + 1;
                    regex.append('[')
                            .append(charClass(stuff))
                            .append(']');
                }
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    private static String charClass(String stuff) {
        StringBuilder result = new StringBuilder();
        int start = 0;
        if (stuff.startsWith("!")) {
            result.append('^');
            start = 1;
        } else if (stuff.startsWith("^")) {
            result.append("\\^");
            start = 1;
        }
        for (int k = start; k < stuff.length(); k++) {
            char c = stuff.charAt(k);
            if (c == '\\' || c == '[' || c == ']' || c == '&' || c == '^') {
                result.append('\\');
            }
            result.append(c);
        }
        return result.toString();
    }

    static boolean matches(String glob, String path) {
        return compile(glob).matcher(path)
                .matches();
    }
}
