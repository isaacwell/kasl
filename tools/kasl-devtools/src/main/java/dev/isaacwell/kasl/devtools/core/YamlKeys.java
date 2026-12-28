package dev.isaacwell.kasl.devtools.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * YAML 파일의 키 경로를 점으로 이어 모은다({@code kasl:} 아래 {@code admin:} 아래 {@code path:} → {@code kasl.admin.path}). 업그레이드 안내의
 * {@code yaml-key} 검사와 사이트 코드 읽기({@link SiteCode})가 쓴다. YAML 라이브러리를 들이지 않으려고 사이트 설정 파일(Spring의
 * {@code application.yaml})에 쓰는 형식만 읽는다: 들여쓴 블록 맵, 주석, 따옴표 키, 여러 줄 글({@code |}, {@code >}). 목록(-) 안의 맵과 한 줄
 * 맵({@code {a: 1}})의 키는 모으지 않는다. Spring처럼 점이 든 키({@code kasl.admin.path: x})는 이어 쓴 키와 같게 본다.
 */
public final class YamlKeys {

    private static final Pattern KEY = Pattern
            .compile(
                    "^( *)(\"(?:[^\"\\\\]|\\\\.)*\"|'(?:[^']|'')*'|[^\\s#'\"\\-?:,\\[\\]{}][^#:]*?|-[^\\s#:][^#:]*?)\\s*:(?:\\s+(.*))?$");

    private YamlKeys() {
    }

    /** 키 경로들. */
    public static Set<String> of(String text) {
        return scalars(text).keySet();
    }

    /**
     * 키 경로와 그 줄의 값. 값은 같은 줄에 쓴 글(따옴표를 벗기고, 따옴표 밖의 {@code # 주석}을 뗀다)이고, 아래에 블록이 오는 키나 여러 줄 글은 빈 문자열이다.
     */
    public static Map<String, String> scalars(String text) {
        Map<String, String> keys = new LinkedHashMap<>();
        Deque<Entry> stack = new ArrayDeque<>();
        int blockIndent = -1;
        for (String raw : text.split("\n", -1)) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            int indent = indentOf(line);
            if (blockIndent >= 0) {
                if (line.isBlank() || indent > blockIndent) {
                    continue;
                }
                blockIndent = -1;
            }
            String content = line.strip();
            if (content.isEmpty() || content.startsWith("#") || content.equals("---") || content.equals("...")) {
                continue;
            }
            if (content.startsWith("- ") || content.equals("-")) {
                // 목록의 항목: 그 안의 키는 모으지 않는다. 더 깊은 줄도 이 항목에 속한다
                while (!stack.isEmpty() && stack.peek().indent >= indent) {
                    stack.pop();
                }
                stack.push(new Entry(indent, null));
                continue;
            }
            Matcher matcher = KEY.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            while (!stack.isEmpty() && stack.peek().indent >= indent) {
                stack.pop();
            }
            boolean insideList = stack.stream()
                    .anyMatch(entry -> entry.key == null);
            String key = unquote(matcher.group(2)
                    .strip());
            String value = matcher.group(3) == null
                    ? ""
                    : matcher.group(3)
                            .strip();
            if (value.startsWith("|") || value.startsWith(">")) {
                blockIndent = indent;
            }
            stack.push(new Entry(indent, key));
            if (insideList) {
                continue;
            }
            StringBuilder path = new StringBuilder();
            stack.descendingIterator()
                    .forEachRemaining(entry -> {
                        if (!path.isEmpty()) {
                            path.append('.');
                        }
                        path.append(entry.key);
                    });
            keys.put(path.toString(), scalar(value));
        }
        return keys;
    }

    /** 같은 줄의 값: 여러 줄 글의 표시는 빈 값, 따옴표는 벗기고 따옴표 밖의 {@code # 주석}은 뗀다. */
    private static String scalar(String value) {
        if (value.startsWith("|") || value.startsWith(">")) {
            return "";
        }
        if (value.startsWith("\"") || value.startsWith("'")) {
            char quote = value.charAt(0);
            int end = value.indexOf(quote, 1);
            while (quote == '\'' && end >= 0 && end + 1 < value.length() && value.charAt(end + 1) == '\'') {
                end = value.indexOf(quote, end + 2);
            }
            if (end > 0) {
                return unquote(value.substring(0, end + 1));
            }
            return value;
        }
        int comment = value.indexOf(" #");
        return (comment >= 0 ? value.substring(0, comment) : value).strip();
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }
        return indent;
    }

    private static String unquote(String key) {
        if (key.length() >= 2 && key.startsWith("\"") && key.endsWith("\"")) {
            return key.substring(1, key.length() - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\");
        }
        if (key.length() >= 2 && key.startsWith("'") && key.endsWith("'")) {
            return key.substring(1, key.length() - 1)
                    .replace("''", "'");
        }
        return key;
    }

    private record Entry(int indent, @Nullable String key) {
    }
}
