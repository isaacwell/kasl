package dev.isaacwell.kasl.repotools.terms;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 소스 코드에서 사람이 읽는 문자열을 문장이 이어진 그대로 꺼낸다: {@code +}로 이은 문자열은 하나로 합치고, 끼워 넣는 식은 자리 표시 한 글자({@link #HOLE})로 바꾼다. 문장 끝이 조각의
 * 경계에 걸려도 놓치지 않는다. 문자열마다 그것을 받는 호출의 이름({@link Message#call()})을 붙인다.
 *
 * <p>
 * Java·Kotlin, TypeScript·JavaScript, Python을 읽는다. 완전한 구문 분석이 아니다: 주석, 문자열, 텍스트 블록, 템플릿 문자열, 정규식 글자, 괄호의 짝만 가른다.
 */
final class SourceMessages {

    /** 문자열 사이에 끼워 넣는 식의 자리 표시. */
    static final char HOLE = '\uFFFC';

    /** 이 낱말 뒤의 {@code /}는 나눗셈이 아니라 정규식의 시작이다. */
    private static final Set<String> BEFORE_REGEX = Set.of("return", "typeof", "case", "in", "of", "delete", "void",
            "throw", "new", "else", "do", "await", "yield");

    /**
     * 이은 문자열 하나.
     *
     * @param call
     *            이 문자열을 받는 호출. {@code warn}, {@code new IllegalStateException}(생성자), {@code @DisplayName}(애너테이션),
     *            {@code console.error} (TypeScript·JavaScript는 점 앞의 이름까지). 호출의 인자가 아니면 빈 글자
     * @param text
     *            이스케이프를 푼 글자. 끼워 넣는 식은 {@link #HOLE}
     * @param lines
     *            글자마다의 줄 번호(1부터)
     */
    record Message(String call, String text, List<Integer> lines) {
    }

    private enum Kind {
        /** 문자열 조각. */
        TEXT,
        /** 이름이나 숫자. */
        WORD,
        /** 기호 한 글자(정규식은 통째로 {@code /}). */
        MARK,
        /** 템플릿 문자열에 끼워 넣는 식의 시작. */
        HOLE_OPEN,
        /** 끼워 넣는 식의 끝. 다음 토큰이 같은 문자열의 이어지는 조각이다. */
        HOLE_CLOSE
    }

    private record Token(Kind kind, String text, List<Integer> lines) {

        boolean is(char mark) {
            return kind == Kind.MARK && text.length() == 1 && text.charAt(0) == mark;
        }

        boolean opens() {
            return kind == Kind.HOLE_OPEN || is('(') || is('[') || is('{');
        }

        boolean closes() {
            return kind == Kind.HOLE_CLOSE || is(')') || is(']') || is('}');
        }
    }

    private final String source;
    private final boolean script;
    private final boolean python;
    private final List<Token> tokens = new ArrayList<>();
    private int at;
    private int line = 1;

    private SourceMessages(String path, String source) {
        this.source = source;
        this.script = path.matches(".*\\.(tsx?|js|mjs)");
        this.python = path.endsWith(".py");
    }

    /** 소스의 문자열을 나온 차례로 돌려준다. {@code path}의 확장자로 언어를 정한다. */
    static List<Message> of(String path, String source) {
        SourceMessages reader = new SourceMessages(path, source);
        reader.scan(false);
        return reader.join();
    }

    /** 토큰으로 나눈다. {@code hole}이면 템플릿 문자열의 끼워 넣는 식을 닫는 중괄호까지만 읽는다. */
    private void scan(boolean hole) {
        int depth = 0;
        while (at < source.length()) {
            char c = source.charAt(at);
            if (Character.isWhitespace(c)) {
                skip(1);
            } else if (python ? c == '#' : source.startsWith("//", at)) {
                skipTo(source.indexOf('\n', at));
            } else if (!python && source.startsWith("/*", at)) {
                int end = source.indexOf("*/", at + 2);
                skipTo(end < 0 ? end : end + 2);
            } else if (!script && source.startsWith("\"\"\"", at)) {
                skip(3);
                literal("\"\"\"", true);
            } else if (c == '"' || c == '\'') {
                skip(1);
                literal(String.valueOf(c), false);
            } else if (script && c == '`') {
                skip(1);
                template();
            } else if (script && c == '/' && regexCanStart()) {
                regex();
            } else if (Character.isJavaIdentifierPart(c)) {
                int from = at;
                while (at < source.length() && Character.isJavaIdentifierPart(source.charAt(at))) {
                    at++;
                }
                tokens.add(new Token(Kind.WORD, source.substring(from, at), List.of()));
            } else {
                at++;
                if (hole && c == '}' && depth == 0) {
                    return;
                }
                depth += c == '{' ? 1 : c == '}' ? -1 : 0;
                tokens.add(new Token(Kind.MARK, String.valueOf(c), List.of()));
            }
        }
    }

    private void skip(int count) {
        for (int k = 0; k < count && at < source.length(); k++) {
            if (source.charAt(at) == '\n') {
                line++;
            }
            at++;
        }
    }

    private void skipTo(int end) {
        skip((end < 0 ? source.length() : end) - at);
    }

    /** 여는 따옴표 뒤에서 시작해 닫는 따옴표까지 읽는다. 여러 줄 문자열이 아니면 줄 끝에서도 끝난다(JSX 글자의 홑따옴표가 뒤의 줄을 삼키지 않는다). */
    private void literal(String close, boolean multiline) {
        StringBuilder text = new StringBuilder();
        List<Integer> lines = new ArrayList<>();
        while (at < source.length() && !source.startsWith(close, at)
                && (multiline || source.charAt(at) != '\n')) {
            character(text, lines);
        }
        if (source.startsWith(close, at)) {
            skip(close.length());
        }
        tokens.add(new Token(Kind.TEXT, text.toString(), lines));
    }

    /** 템플릿 문자열. 조각마다 {@link Kind#TEXT} 하나이고, 사이의 식은 {@link Kind#HOLE_OPEN}과 {@link Kind#HOLE_CLOSE}로 감싼다. */
    private void template() {
        StringBuilder text = new StringBuilder();
        List<Integer> lines = new ArrayList<>();
        while (at < source.length() && source.charAt(at) != '`') {
            if (source.startsWith("${", at)) {
                tokens.add(new Token(Kind.TEXT, text.toString(), List.copyOf(lines)));
                tokens.add(new Token(Kind.HOLE_OPEN, "", List.of()));
                skip(2);
                scan(true);
                tokens.add(new Token(Kind.HOLE_CLOSE, "", List.of()));
                text.setLength(0);
                lines.clear();
            } else {
                character(text, lines);
            }
        }
        skip(1);
        tokens.add(new Token(Kind.TEXT, text.toString(), lines));
    }

    /** 문자열 안의 한 글자를 이스케이프를 풀어 읽는다. 줄 끝의 역슬래시(텍스트 블록의 줄 잇기)는 다음 줄의 들여쓰기까지 없앤다. */
    private void character(StringBuilder text, List<Integer> lines) {
        char c = source.charAt(at);
        int from = line;
        if (c != '\\' || at + 1 >= source.length()) {
            skip(1);
        } else {
            char next = source.charAt(at + 1);
            skip(2);
            if (next == '\n') {
                while (at < source.length() && (source.charAt(at) == ' ' || source.charAt(at) == '\t')) {
                    skip(1);
                }
                return;
            }
            c = switch (next) {
                case 'n', 'r', 't', 's' -> '\n';
                default -> next;
            };
        }
        text.append(c);
        lines.add(from);
    }

    private boolean regexCanStart() {
        if (tokens.isEmpty()) {
            return true;
        }
        Token before = tokens.getLast();
        return switch (before.kind()) {
            // 닫는 괄호 뒤는 나눗셈, <(JSX의 닫는 태그) 뒤는 태그 이름이다
            case MARK -> !before.closes() && !before.is('<');
            case WORD -> BEFORE_REGEX.contains(before.text());
            case HOLE_OPEN -> true;
            case TEXT, HOLE_CLOSE -> false;
        };
    }

    private void regex() {
        int end = at + 1;
        boolean set = false;
        while (end < source.length() && source.charAt(end) != '\n' && (set || source.charAt(end) != '/')) {
            char c = source.charAt(end);
            set = c == '[' || (set && c != ']');
            end += c == '\\' ? 2 : 1;
        }
        // 닫는 /가 없으면 나눗셈이다
        at = end < source.length() && source.charAt(end) == '/' ? end + 1 : at + 1;
        tokens.add(new Token(Kind.MARK, "/", List.of()));
    }

    /** 문자열 조각을 {@code +}와 템플릿의 이음을 따라 합친다. 끼워 넣는 식 안의 문자열은 따로 하나로 돌려준다. */
    private List<Message> join() {
        List<Message> messages = new ArrayList<>();
        boolean[] used = new boolean[tokens.size()];
        for (int k = 0; k < tokens.size(); k++) {
            if (tokens.get(k)
                    .kind() != Kind.TEXT || used[k]) {
                continue;
            }
            StringBuilder text = new StringBuilder();
            List<Integer> lines = new ArrayList<>();
            // 앞이 식이고 +로 이었으면(이름 + "다") 문장의 앞에 식이 있다
            if (k > 0 && tokens.get(k - 1)
                    .is('+')) {
                hole(text, lines);
            }
            int next = k;
            while (next < tokens.size()) {
                Token token = tokens.get(next);
                if (token.kind() == Kind.TEXT) {
                    used[next] = true;
                    text.append(token.text());
                    lines.addAll(token.lines());
                    next++;
                } else if (token.kind() == Kind.HOLE_OPEN) {
                    hole(text, lines);
                    next = afterGroup(next);
                } else if (token.is('+')) {
                    next++;
                    if (next < tokens.size() && tokens.get(next)
                            .kind() != Kind.TEXT) {
                        hole(text, lines);
                        next = afterOperand(next);
                    }
                } else {
                    break;
                }
            }
            messages.add(new Message(callOf(k), text.toString(), List.copyOf(lines)));
        }
        return messages;
    }

    private static void hole(StringBuilder text, List<Integer> lines) {
        text.append(HOLE);
        lines.add(lines.isEmpty() ? 0 : lines.getLast());
    }

    /** {@code from}의 여는 괄호와 짝이 맞는 닫는 괄호의 다음 자리. */
    private int afterGroup(int from) {
        int depth = 0;
        for (int k = from; k < tokens.size(); k++) {
            depth += tokens.get(k)
                    .opens()
                            ? 1
                            : tokens.get(k)
                                    .closes() ? -1 : 0;
            if (depth == 0) {
                return k + 1;
            }
        }
        return tokens.size();
    }

    /** {@code +} 뒤의 식이 끝나는 자리(다음 {@code +}, 쉼표, 바깥 괄호 등). */
    private int afterOperand(int from) {
        int k = from;
        while (k < tokens.size()) {
            Token token = tokens.get(k);
            if (token.opens()) {
                k = afterGroup(k);
            } else if (token.closes() || token.is('+') || token.is(',') || token.is(';') || token.is('?')
                    || token.is(':')) {
                return k;
            } else {
                k++;
            }
        }
        return k;
    }

    /** {@code at}의 문자열을 감싼 가장 가까운 괄호가 호출의 괄호이면 그 이름. 묶는 괄호는 넘고, 중괄호·대괄호면 빈 글자다. */
    private String callOf(int index) {
        int depth = 0;
        for (int k = index - 1; k >= 0; k--) {
            Token token = tokens.get(k);
            if (token.closes()) {
                depth++;
            } else if (token.opens() && depth > 0) {
                depth--;
            } else if (token.is(';') && depth == 0) {
                return "";
            } else if (token.opens()) {
                if (!token.is('(')) {
                    return "";
                }
                if (k > 0 && tokens.get(k - 1)
                        .kind() == Kind.WORD) {
                    return nameEndingAt(k - 1);
                }
            }
        }
        return "";
    }

    private String nameEndingAt(int index) {
        String name = tokens.get(index)
                .text();
        if (index == 0) {
            return name;
        }
        Token before = tokens.get(index - 1);
        if (before.is('@')) {
            return "@" + name;
        }
        if (before.kind() == Kind.WORD && before.text()
                .equals("new")) {
            return "new " + name;
        }
        if (script && before.is('.') && index > 1 && tokens.get(index - 2)
                .kind() == Kind.WORD) {
            return tokens.get(index - 2)
                    .text() + "." + name;
        }
        return name;
    }
}
