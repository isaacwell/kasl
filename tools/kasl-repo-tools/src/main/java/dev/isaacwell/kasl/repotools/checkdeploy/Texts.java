package dev.isaacwell.kasl.repotools.checkdeploy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 글을 줄로 나누고, 검사 출력에 보일 글을 만드는 도구. */
final class Texts {

    private Texts() {
    }

    /** 글을 {@code \n}으로 나눈 줄들. 끝의 줄바꿈 뒤 빈 줄은 세지 않는다. */
    static List<String> lines(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(Arrays.asList(text.split("\n", -1)));
        if (text.endsWith("\n")) {
            lines.removeLast();
        }
        return lines;
    }

    /** 글의 줄들. {@code \n}·{@code \r\n}뿐 아니라 유니코드의 줄 경계 문자(U+0085, U+2028 등)에서도 나눈다. */
    static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (isLineBoundary(c)) {
                lines.add(text.substring(start, i));
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                start = i + 1;
            }
            i++;
        }
        if (start < text.length()) {
            lines.add(text.substring(start));
        }
        return lines;
    }

    private static boolean isLineBoundary(char c) {
        return switch (c) {
            case '\n', '\r', '\u000b', '\u000c', '\u001c', '\u001d', '\u001e', '\u0085', '\u2028', '\u2029' -> true;
            default -> false;
        };
    }

    /** {@code ['a', 'b']} 형식의 목록(오류 목록을 찍을 때). */
    static String quotedList(List<String> items) {
        List<String> quoted = new ArrayList<>();
        for (String item : items) {
            boolean single = item.contains("'") && !item.contains("\"");
            char quote = single ? '"' : '\'';
            StringBuilder builder = new StringBuilder().append(quote);
            for (int i = 0; i < item.length(); i++) {
                char c = item.charAt(i);
                if (c == '\\') {
                    builder.append("\\\\");
                } else if (c == quote) {
                    builder.append('\\')
                            .append(c);
                } else if (c == '\n') {
                    builder.append("\\n");
                } else {
                    builder.append(c);
                }
            }
            quoted.add(builder.append(quote)
                    .toString());
        }
        return "[" + String.join(", ", quoted) + "]";
    }

    /** 제어 문자가 보이는 글(실패 알림용). 특별한 글자가 없으면 그대로, 있으면 {@code $'…'} 안에 8진 이스케이프로 적는다. */
    static String shellQuote(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        boolean plain = !text.isEmpty() && text.chars()
                .allMatch(c -> Character.isLetterOrDigit(c) || "_-./:=@%+,".indexOf(c) >= 0);
        if (plain) {
            return text;
        }
        StringBuilder builder = new StringBuilder("$'");
        for (byte b : bytes) {
            int value = b & 0xff;
            if (value == '\'' || value == '\\') {
                builder.append('\\')
                        .append((char) value);
            } else if (value >= 0x20 && value < 0x7f) {
                builder.append((char) value);
            } else {
                builder.append(String.format("\\%03o", value));
            }
        }
        return builder.append('\'')
                .toString();
    }
}
