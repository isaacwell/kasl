package dev.isaacwell.kasl.devtools.core.upgrade;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 업그레이드 안내 파일 하나({@code kasl/upgrade/<버전>.txt}): 그 버전으로 올릴 때 사이트가 할 일을 사람 글과 검사로 적는다.
 *
 * <pre>
 * # 주석: 줄 맨 앞이 #인 줄은 버린다
 * 머리글. 첫 항목 앞의 줄은 버전의 안내로 그대로 보인다
 *
 * == required 지울 파일: 옛 CI 설정           ← 항목. 종류 required(남으면 release build가 거부한다) | advice(알리기만 한다)
 * 이 버전부터 쓰지 않는다. 지운다.             ← 본문(사람 글). 그대로 보인다
 * ? absent ci/old.yml                          ← 검사. 항목의 검사가 모두 통과하면 그 항목을 마친 것이다
 * ? not-contains README.md "ci/old.yml"
 * </pre>
 *
 * 검사(경로는 사이트 루트에 대한 상대 경로, {@code /} 구분, {@code ..} 없음):
 * <ul>
 * <li>{@code exists <경로>}, {@code absent <경로>}: 파일이나 폴더가 있다 / 없다. 경로에 {@code *}, {@code ?}가 있으면 glob이다({@code **}는 폴더
 * 여럿. {@code node_modules}, {@code build}, {@code dist}, {@code .gradle}, {@code .git}은 보지 않는다)</li>
 * <li>{@code contains <경로> <글>}, {@code not-contains <경로> <글>}: 파일에 글이 있다 / 없다(파일이 없으면 not-contains는 통과)</li>
 * <li>{@code yaml-key <경로> <키>}: YAML 파일에 점으로 이은 키가 있다({@code kasl.admin.path}. 들여쓴 블록 맵만 본다)</li>
 * <li>{@code json-value <경로> <JSON 포인터> <값>}: JSON 파일의 그 자리 값이 같다({@code /engines/node})</li>
 * <li>{@code gradle-min <버전>}: Gradle wrapper의 버전이 이 버전 이상이다</li>
 * </ul>
 * 인자는 빈칸으로 나눈다. 빈칸이 든 인자는 큰따옴표로 감싸고, 그 안에서 {@code \"}, {@code \\}, {@code \n}, {@code \t}를 쓴다.
 *
 * @param version
 *            버전
 * @param intro
 *            머리글 줄
 * @param items
 *            항목
 */
public record UpgradeNotes(String version, List<String> intro, List<Item> items) {

    /** 검사의 종류. */
    public static final Set<String> CHECK_KINDS = Set.of("exists", "absent", "contains", "not-contains", "yaml-key",
            "json-value", "gradle-min");

    public UpgradeNotes {
        intro = List.copyOf(intro);
        items = List.copyOf(items);
    }

    /** 항목의 종류. */
    public enum Level {
        /** 남으면 {@code release build}가 거부한다. */
        REQUIRED,
        /** 알리기만 한다. */
        ADVICE
    }

    /**
     * 항목 하나.
     *
     * @param level
     *            종류
     * @param title
     *            제목
     * @param body
     *            본문 줄
     * @param checks
     *            검사(없으면 사람이 확인할 일)
     * @param line
     *            파일의 줄 번호
     */
    public record Item(Level level, String title, List<String> body, List<Check> checks, int line) {

        public Item {
            body = List.copyOf(body);
            checks = List.copyOf(checks);
        }
    }

    /**
     * 검사 하나.
     *
     * @param kind
     *            종류({@link #CHECK_KINDS})
     * @param args
     *            인자
     * @param line
     *            파일의 줄 번호
     */
    public record Check(String kind, List<String> args, int line) {

        public Check {
            args = List.copyOf(args);
        }

        /** 보이는 모양({@code absent ci/}). */
        public String describe() {
            StringBuilder out = new StringBuilder(kind);
            for (String arg : args) {
                out.append(' ');
                boolean quote = arg.isEmpty() || arg.chars()
                        .anyMatch(c -> c == ' ' || c == '"' || c == '\\' || c == '\n' || c == '\t');
                out.append(quote
                        ? '"' + arg.replace("\\", "\\\\")
                                .replace("\"", "\\\"")
                                .replace("\n", "\\n")
                                .replace("\t", "\\t") + '"'
                        : arg);
            }
            return out.toString();
        }
    }

    /**
     * 안내 파일을 읽는다.
     *
     * @throws IllegalArgumentException
     *             형식이 틀렸을 때(줄 번호를 알린다)
     */
    public static UpgradeNotes parse(String version, String text) {
        List<String> intro = new ArrayList<>();
        List<Item> items = new ArrayList<>();
        Level level = null;
        String title = "";
        int itemLine = 0;
        List<String> body = new ArrayList<>();
        List<Check> checks = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            int number = i + 1;
            String line = lines[i].endsWith("\r") ? lines[i].substring(0, lines[i].length() - 1) : lines[i];
            if (line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("==")) {
                if (level != null) {
                    items.add(new Item(level, title, trim(body), checks, itemLine));
                }
                String[] head = line.substring(2)
                        .strip()
                        .split("\\s+", 2);
                level = switch (head[0].toLowerCase(Locale.ROOT)) {
                    case "required" -> Level.REQUIRED;
                    case "advice" -> Level.ADVICE;
                    default -> throw error(version, number, "항목의 종류는 required나 advice여야 합니다: " + head[0]);
                };
                title = head.length > 1 ? head[1].strip() : "";
                if (title.isEmpty()) {
                    throw error(version, number, "항목에 제목이 없습니다");
                }
                itemLine = number;
                body = new ArrayList<>();
                checks = new ArrayList<>();
            } else if (line.startsWith("?")) {
                if (level == null) {
                    throw error(version, number, "검사는 항목(== …) 안에 두어야 합니다");
                }
                checks.add(parseCheck(version, number, line.substring(1)));
            } else if (level == null) {
                intro.add(line);
            } else {
                body.add(line);
            }
        }
        if (level != null) {
            items.add(new Item(level, title, trim(body), checks, itemLine));
        }
        return new UpgradeNotes(version, trim(intro), items);
    }

    /** 검사 줄({@code ?} 뒤)을 읽는다. */
    static Check parseCheck(String version, int number, String text) {
        List<String> words = split(version, number, text);
        if (words.isEmpty()) {
            throw error(version, number, "검사가 비었습니다");
        }
        String kind = words.getFirst();
        List<String> args = words.subList(1, words.size());
        int expected = switch (kind) {
            case "exists", "absent", "gradle-min" -> 1;
            case "contains", "not-contains", "yaml-key" -> 2;
            case "json-value" -> 3;
            default -> throw error(version, number, "모르는 검사: " + kind + " (사용할 수 있는 것: " + String.join(", ",
                    CHECK_KINDS.stream()
                            .sorted()
                            .toList())
                    + ")");
        };
        if (args.size() != expected) {
            throw error(version, number, kind + "의 인자는 " + expected + "개입니다: " + text.strip());
        }
        if (!kind.equals("gradle-min")) {
            String path = args.getFirst();
            if (path.isEmpty() || path.startsWith("/") || path.contains("\\") || path.matches("[A-Za-z]:.*")
                    || List.of(path.split("/"))
                            .contains("..")) {
                throw error(version, number, "경로는 사이트 루트에 대한 상대 경로입니다(/ 구분, .. 없음): " + path);
            }
        }
        return new Check(kind, args, number);
    }

    private static List<String> split(String version, int number, String text) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean inWord = false;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    quoted = false;
                } else if (c == '\\' && i + 1 < text.length()) {
                    char next = text.charAt(++i);
                    word.append(switch (next) {
                        case 'n' -> '\n';
                        case 't' -> '\t';
                        default -> next;
                    });
                } else {
                    word.append(c);
                }
            } else if (c == ' ' || c == '\t') {
                if (inWord) {
                    words.add(word.toString());
                    word.setLength(0);
                    inWord = false;
                }
            } else {
                inWord = true;
                if (c == '"') {
                    quoted = true;
                } else {
                    word.append(c);
                }
            }
        }
        if (quoted) {
            throw error(version, number, "큰따옴표가 닫히지 않았습니다");
        }
        if (inWord) {
            words.add(word.toString());
        }
        return words;
    }

    private static List<String> trim(List<String> lines) {
        int start = 0;
        int end = lines.size();
        while (start < end && lines.get(start)
                .isBlank()) {
            start++;
        }
        while (end > start && lines.get(end - 1)
                .isBlank()) {
            end--;
        }
        return lines.subList(start, end);
    }

    private static IllegalArgumentException error(String version, int line, String message) {
        return new IllegalArgumentException("업그레이드 안내 " + version + ".txt 줄 " + line + ": " + message);
    }
}
