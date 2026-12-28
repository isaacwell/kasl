package dev.isaacwell.kasl.newsite.text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 터미널에 보이는 안내의 줄 만들기. 한 줄에 한 가지만 적고, 주소·명령·경로는 줄 끝에 둔다(복사하거나 누를 때 괄호·마침표·조사가 붙지 않게).
 *
 * <ul>
 * <li>항목({@link #item}): 이름과 값의 줄. 이어진 항목끼리 열을 맞춘다. 한글은 두 칸으로 센다.
 * <li>글({@link #line}, {@link #text}): 화면 너비({@value #WIDTH}칸)를 넘으면 문장마다 줄을 나누고 띄어쓰기에서 꺾는다.
 * 명령({@code ./kasl start --no-app})의 가운데에서는 꺾지 않는다.
 * <li>색이나 특수 문자를 쓰지 않는다(Windows 명령 프롬프트에서도 같게 보인다).
 * </ul>
 *
 * 만든 글({@link #toString})에는 끝의 줄 바꿈이 없다. 이미 만든 글을 너비에 맞게 나누기만 하려면 {@link #fold}를 쓴다.
 */
public final class GuideText {

    /** 한 줄의 너비(칸). 긴 경로와 주소, 명령은 넘을 수 있다. */
    public static final int WIDTH = 80;

    /** 항목과 글의 들여쓰기. */
    private static final String INDENT = "  ";

    /** 항목의 열 사이. */
    private static final int GAP = 3;

    /** 설명 열이 이보다 오른쪽에서 시작하면 그 열에 맞춰 꺾지 않는다(남는 너비가 너무 좁다). */
    private static final int MAX_HANG = 44;

    /** 이름과 설명을 빈칸 둘 이상으로 띄운 줄. 첫 묶음이 설명 앞까지다. */
    private static final Pattern COLUMNS = Pattern.compile("^( *\\S+(?: \\S+)*  +)(\\S.*)$");

    /** 들여 쓴 줄 가운데 목록의 항목이나 명령으로 시작하는 것. */
    private static final Pattern ITEM = Pattern.compile("^(?:- |\\d+[.)] |[①-⑳] |\\.[/\\\\])");

    /** 사용법의 첫 줄. */
    private static final String USAGE = "사용법: ";

    /** 문장을 마치지 않은 줄의 끝: 쉼표, 또는 끝맺는 말이 아닌 한글. */
    private static final Pattern UNFINISHED = Pattern.compile("(?:,|[가-힣&&[^다요까음함임]])$");

    private static final Pattern LEADING = Pattern.compile("^( *)(.*)$");

    /** 문장의 끝(…다. …요.) 뒤의 빈칸. */
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[다요]\\.) +");

    private final List<String> lines = new ArrayList<>();

    /** 아직 줄로 만들지 않은, 이어진 항목들. */
    private final List<List<String>> items = new ArrayList<>();

    /** 들여 쓰지 않은 글(제목이나 결과). */
    public GuideText line(String text) {
        flush();
        lines.addAll(List.of(fold(text)
                .split("\n", -1)));
        return this;
    }

    /** 들여 쓴 글. */
    public GuideText text(String text) {
        flush();
        for (String line : text.split("\n", -1)) {
            lines.addAll(List.of(fold(INDENT + line)
                    .split("\n", -1)));
        }
        return this;
    }

    /** 들여 쓴 명령·경로·주소 하나. 길어도 꺾지 않는다. */
    public GuideText command(String command) {
        flush();
        lines.add(INDENT + INDENT + command);
        return this;
    }

    /** 빈 줄. */
    public GuideText blank() {
        flush();
        lines.add("");
        return this;
    }

    /**
     * 이름과 값. 바로 이어진 항목끼리 열을 맞춘다.
     *
     * @param cells
     *            이름, 값. 값을 여러 열로 나눠도 된다
     */
    public GuideText item(String... cells) {
        items.add(List.of(cells));
        return this;
    }

    private void flush() {
        List<Integer> widths = new ArrayList<>();
        for (List<String> item : items) {
            // 마지막 칸의 너비는 뒤에 오는 것이 없어 세지 않는다
            for (int i = 0; i < item.size() - 1; i++) {
                int width = columns(item.get(i));
                if (i < widths.size()) {
                    widths.set(i, Math.max(widths.get(i), width));
                } else {
                    widths.add(width);
                }
            }
        }
        for (List<String> item : items) {
            StringBuilder line = new StringBuilder(INDENT);
            for (int i = 0; i < item.size() - 1; i++) {
                line.append(pad(item.get(i), widths.get(i) + GAP));
            }
            String last = item.getLast();
            // 주소·경로·명령은 꺾지 않는다. 글과 쉼표로 이은 목록만 꺾는다
            boolean prose = last.contains(", ") || last.chars()
                    .anyMatch(c -> c >= 0x1100);
            int hang = columns(line.toString());
            lines.add(prose && hang + columns(last) > WIDTH ? wrap(line.toString(), last, hang) : line + last);
        }
        items.clear();
    }

    @Override
    public String toString() {
        flush();
        return String.join("\n", lines);
    }

    /**
     * 너비를 넘는 줄만 나눈다. 이름과 설명을 빈칸 둘 이상으로 띄운 줄은 설명 열에 맞춰 꺾고, 다른 줄은 문장마다 줄을 나눈 뒤 꺾는다. 너비 안의 줄은 그대로다.
     */
    public static String fold(String text) {
        List<String> folded = new ArrayList<>();
        List<String> given = List.of(text.split("\n", -1));
        for (int i = 0; i < given.size(); i++) {
            String line = given.get(i);
            if (columns(line) > WIDTH) {
                while (i + 1 < given.size() && continues(line, given.get(i + 1))) {
                    i++;
                    line += " " + given.get(i)
                            .strip();
                }
                line = foldLine(line);
            }
            folded.add(line);
        }
        return String.join("\n", folded);
    }

    /** 다음 줄이 이 줄의 문장을 잇는가. 그대로 두고 접으면 짧은 토막 줄이 남는다. */
    private static boolean continues(String line, String next) {
        int indent = line.length() - line.stripLeading()
                .length();
        int nextIndent = next.length() - next.stripLeading()
                .length();
        String text = next.stripLeading();
        return UNFINISHED.matcher(line)
                .find() && indent > 0 && nextIndent >= indent && !text.isEmpty() && !ITEM.matcher(text)
                        .lookingAt()
                && !COLUMNS.matcher(next)
                        .matches();
    }

    private static String foldLine(String line) {
        Matcher columns = COLUMNS.matcher(line);
        Matcher leading = LEADING.matcher(line);
        if (columns.matches()) {
            int column = columns(columns.group(1));
            if (column <= MAX_HANG) {
                return wrap(columns.group(1), columns.group(2), column);
            }
            // 이름이 길어 설명의 너비가 좁으면 설명을 다음 줄로 보낸다
            String below = " ".repeat(line.length() - line.stripLeading()
                    .length()) + INDENT + INDENT;
            return columns.group(1)
                    .stripTrailing() + "\n" + wrap(below, columns.group(2), below.length());
        }
        if (!leading.matches()) {
            return line;
        }
        String indent = leading.group(1);
        // 들여 쓴 글은 같은 열에서 잇는다. 목록과 명령, 들여 쓰지 않은 글은 다음 줄이 새 항목으로 보이지 않게 더 들여 쓴다
        int hang = indent.isEmpty() || ITEM.matcher(leading.group(2))
                .lookingAt() ? indent.length() + INDENT.length() : indent.length();
        if (line.startsWith(USAGE)) {
            hang = columns(USAGE) + INDENT.length();
        }
        List<String> sentences = new ArrayList<>();
        for (String sentence : sentences(leading.group(2))) {
            // 들여 쓰지 않은 글은 첫 문장이 결과이고 다음 문장은 그 설명이다
            boolean detail = indent.isEmpty() && !sentences.isEmpty();
            sentences.add(wrap(detail ? INDENT : indent, sentence, hang));
        }
        return String.join("\n", sentences);
    }

    /** 문장들. 괄호 안의 문장 끝에서는 나누지 않는다. */
    private static List<String> sentences(String text) {
        List<String> sentences = new ArrayList<>();
        for (String part : SENTENCE_END.split(text, -1)) {
            if (!sentences.isEmpty() && opened(sentences.getLast())) {
                sentences.set(sentences.size() - 1, sentences.getLast() + " " + part);
            } else {
                sentences.add(part);
            }
        }
        return sentences;
    }

    private static boolean opened(String text) {
        return text.chars()
                .filter(c -> c == '(')
                .count() > text.chars()
                        .filter(c -> c == ')')
                        .count();
    }

    /** {@code head} 뒤에 글을 잇고, 너비를 넘으면 {@code hang}칸 들여 쓴 다음 줄로 넘긴다. */
    private static String wrap(String head, String text, int hang) {
        StringBuilder result = new StringBuilder(head);
        int width = columns(head);
        boolean first = true;
        for (String chunk : chunks(text)) {
            int size = columns(chunk);
            if (first) {
                result.append(chunk);
                width += size;
                first = false;
            } else if (width + 1 + size <= WIDTH) {
                result.append(' ')
                        .append(chunk);
                width += 1 + size;
            } else {
                result.append('\n')
                        .append(" ".repeat(hang))
                        .append(chunk);
                width = hang + size;
            }
        }
        return result.toString();
    }

    /** 꺾지 않는 조각들. 영문·숫자·기호로 끝난 말 뒤에 영문·숫자로 시작하는 말이 오면 한 명령으로 보고 잇는다. */
    private static List<String> chunks(String text) {
        List<String> chunks = new ArrayList<>();
        for (String word : text.split(" ", -1)) {
            if (!chunks.isEmpty() && joined(chunks.getLast(), word)) {
                chunks.set(chunks.size() - 1, chunks.getLast() + " " + word);
            } else {
                chunks.add(word);
            }
        }
        return chunks;
    }

    private static boolean joined(String before, String word) {
        if (before.isEmpty() || word.isEmpty()) {
            return false;
        }
        char end = before.charAt(before.length() - 1);
        char start = word.charAt(0);
        return end < 0x80 && ",:;)]".indexOf(end) < 0 && start < 0x80 && "[(".indexOf(start) < 0;
    }

    /** 화면 칸 수로 오른쪽을 채운다. 이미 넘으면 그대로. */
    public static String pad(String text, int columns) {
        return text + " ".repeat(Math.max(0, columns - columns(text)));
    }

    /** 화면 칸 수: 한글(완성형·자모)과 한자, 전각 문자는 두 칸. */
    public static int columns(String text) {
        return text.codePoints()
                .map(code -> wide(code) ? 2 : 1)
                .sum();
    }

    private static boolean wide(int code) {
        return (code >= 0x1100 && code <= 0x115F) || (code >= 0x3000 && code <= 0x303F)
                || (code >= 0x3130 && code <= 0x318F) || (code >= 0x4E00 && code <= 0x9FFF)
                || (code >= 0xAC00 && code <= 0xD7A3) || (code >= 0xFF01 && code <= 0xFF60);
    }
}
