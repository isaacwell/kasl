package dev.isaacwell.kasl.devtools.core;

import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code ./kasl <경로> [인자…]}를 명령에 나눠 준다.
 *
 * <ul>
 * <li>경로는 낱말 1~3개이고 가장 긴 경로가 이긴다({@code check deploy}가 {@code check}보다 먼저 맞는다).
 * <li>등록 키는 (경로, 작업 트리 종류)다. 지금 작업 트리의 종류({@link Workspace#kind()})에 맞는 명령만 쓴다. 다른 종류의 명령이면 어디서 쓰는지 알리고 2로 끝난다.
 * {@link Workspace.Kind#UNKNOWN}에서는 {@code help}와 {@code --list}만 된다.
 * <li>경로 바로 뒤의 낱말이 {@code -}로 시작하지 않는데 그 경로에 하위 명령이 있으면 사용법 오류(2)다. 하위 명령이 없는 경로는 남은 인자를 모두 명령에 넘긴다.
 * <li>명령 그룹 이름만 주면({@code ./kasl run}) 그 그룹의 명령을 표준 오류에 찍고 2로 끝난다.
 * <li>경로 바로 뒤의 {@code --help}, {@code -h}는 디스패처가 받아 {@code help <경로>}와 같게 처리한다.
 * <li>{@code help}, {@code --help}, {@code -h}: 구역별 명령 목록(표준 출력, 0). {@code help <경로>}: 그 명령이나 명령 그룹의 사용법.
 * <li>{@code --list}: 한 줄에 경로 하나와 한 줄 설명(표준 출력, 0). 지금 종류의 것만, 숨긴 것은 빼고, 접지 않는다. 경로와 설명 사이는 빈칸 2개 이상이다.
 * {@code --list --all}은 모든 종류의 것을 찍고 지금 종류에서 쓸 수 없는 것에 종류를 붙인다.
 * <li>인자 없음: 구역별 명령 목록(표준 오류, 2). 스크립트에서 빈 변수로 불린 것을 통과로 보지 않게 한다.
 * <li>모르는 명령: 알림과 비슷한 명령(낱말 안의 {@code -}를 빈칸으로 보고 편집 거리 2 이하)을 찍고 2로 끝난다.
 * </ul>
 *
 * 명령이 {@link DevToolException}을 던지면 알림을 표준 오류에 찍고 그 종료 코드로 끝난다. 다른 예외는 {@code 오류: …}와 1이다. 끝나면 늘
 * {@link Cleanups#runAll()}을 부른다.
 */
public final class Dispatcher {

    /** 경로의 낱말. 소문자, 숫자, {@code -}이고 {@code -}로 시작하지 않는다. */
    private static final Pattern WORD = Pattern.compile("[a-z0-9][a-z0-9-]*");

    /** 경로의 최대 낱말 수. */
    private static final int MAX_WORDS = 3;

    /** {@code help}의 구역 안에서 한 명령 그룹이 이보다 많으면 하위 명령을 한 줄로 접는다. */
    static final int FOLD_LIMIT = 4;

    /** 비슷한 명령으로 보는 편집 거리. */
    private static final int SUGGEST_DISTANCE = 2;

    /** 비슷한 명령을 몇 개까지 알리는가. */
    private static final int SUGGEST_LIMIT = 3;

    private record Key(String path, Workspace.Kind kind) {
    }

    /** 맞은 명령과 그 경로가 차지한 인자 수. */
    private record Match(Command command, int words) {
    }

    private final String program;
    private final List<Command> commands;
    private final Map<Key, Command> byKey = new LinkedHashMap<>();
    private final @Nullable String unknownHint;

    /**
     * @param program
     *            사용법에 찍을 이름(예: {@code ./kasl})
     * @param commands
     *            명령들. 경로 형식이 틀리거나, 종류가 비었거나, (경로, 종류)가 겹치면 {@link IllegalArgumentException}
     */
    public Dispatcher(String program, List<Command> commands) {
        this(program, commands, null);
    }

    /**
     * @param unknownHint
     *            모르는 명령일 때 덧붙일 안내(예: {@code kaslInfra=none} 사이트의 권장 인프라 안내). 없으면 null
     */
    public Dispatcher(String program, List<Command> commands, @Nullable String unknownHint) {
        this.program = program;
        this.unknownHint = unknownHint;
        this.commands = List.copyOf(commands);
        for (Command command : this.commands) {
            String path = command.name();
            if (!validPath(path)) {
                throw new IllegalArgumentException("명령 경로의 형식이 틀립니다(소문자 단어 1~" + MAX_WORDS + "개를 빈칸 하나로 구분): \"" + path
                        + "\"");
            }
            if (path.equals("help") || path.startsWith("help ")) {
                throw new IllegalArgumentException("help는 디스패처가 사용하는 이름입니다: " + path);
            }
            Set<Workspace.Kind> kinds = command.workspaces();
            if (kinds.isEmpty() || kinds.contains(Workspace.Kind.UNKNOWN)) {
                throw new IllegalArgumentException("명령의 작업 트리 종류는 KASL·SITE 가운데 하나 이상이어야 합니다: " + path + " " + kinds);
            }
            for (Workspace.Kind kind : kinds) {
                if (byKey.putIfAbsent(new Key(path, kind), command) != null) {
                    throw new IllegalArgumentException("명령이 겹칩니다: " + path + " (" + label(kind) + ")");
                }
            }
        }
    }

    private static boolean validPath(String path) {
        String[] words = path.split(" ", -1);
        if (words.length > MAX_WORDS) {
            return false;
        }
        for (String word : words) {
            if (!WORD.matcher(word)
                    .matches()) {
                return false;
            }
        }
        return true;
    }

    /** 등록한 모든 명령(등록 차례). */
    public List<Command> commands() {
        return commands;
    }

    /** (경로, 종류)로 등록한 명령. 없으면 비어 있다. */
    public Optional<Command> command(String path, Workspace.Kind kind) {
        return Optional.ofNullable(byKey.get(new Key(path, kind)));
    }

    /** 나눠 주고 종료 코드를 돌려준다. {@code System.exit}은 부르지 않는다. */
    public int dispatch(Context context, String... args) {
        try {
            return dispatchInner(context, Arrays.asList(args));
        } finally {
            context.cleanups()
                    .runAll();
        }
    }

    private int dispatchInner(Context context, List<String> args) {
        Workspace.Kind kind = context.workspace()
                .kind();
        if (args.isEmpty()) {
            context.err()
                    .print(GuideText.fold(overview(kind)));
            return Exit.USAGE;
        }
        String first = args.getFirst();
        List<String> rest = args.subList(1, args.size());
        if (first.equals("help") || isHelp(first)) {
            return rest.isEmpty() ? printOverview(context, kind) : help(context, kind, rest);
        }
        if (first.equals("--list")) {
            if (rest.isEmpty() || rest.equals(List.of("--all"))) {
                context.out()
                        .print(list(kind, !rest.isEmpty()));
                return Exit.OK;
            }
            context.err()
                    .println("사용법: " + program + " --list [--all]");
            return Exit.USAGE;
        }
        if (kind == Workspace.Kind.UNKNOWN) {
            context.err()
                    .println(new GuideText().line("저장소 루트를 찾지 못했습니다. KASL 저장소나 사이트 프로젝트 폴더 안에서 실행하세요.")
                            .blank()
                            .item("찾은 자리", context.root()
                                    .toString())
                            .item("명령 목록", program + " help"));
            return Exit.USAGE;
        }
        Set<Workspace.Kind> active = EnumSet.of(kind);
        Match match = longest(active, args);
        String group = longestGroup(active, args);
        // 명령보다 긴 그룹이 맞으면 그룹으로 본다: 경로 check x y만 있을 때 check x는 명령 check(인자 x)가 아니라 그룹 check x다
        if (match != null && (group == null || words(group) <= match.words())) {
            Command command = match.command();
            List<String> after = args.subList(match.words(), args.size());
            if (!after.isEmpty() && isHelp(after.getFirst())) {
                context.out()
                        .print(GuideText.fold(commandHelp(command)));
                return Exit.OK;
            }
            if (!after.isEmpty() && !after.getFirst()
                    .startsWith("-")) {
                List<String> subs = children(active, command.name(), false);
                if (!subs.isEmpty()) {
                    return notSubcommand(context, command.name(), after.getFirst(), subs);
                }
            }
            return run(context, command, List.copyOf(after));
        }
        if (group != null) {
            List<String> after = args.subList(words(group), args.size());
            if (after.isEmpty()) {
                context.err()
                        .print(GuideText.fold(groupHelp(active, group)));
                return Exit.USAGE;
            }
            if (isHelp(after.getFirst())) {
                context.out()
                        .print(GuideText.fold(groupHelp(active, group)));
                return Exit.OK;
            }
            return notSubcommand(context, group, after.getFirst(), children(active, group, false));
        }
        return unknown(context, kind, args);
    }

    private int printOverview(Context context, Workspace.Kind kind) {
        context.out()
                .print(GuideText.fold(overview(kind)));
        return Exit.OK;
    }

    private static boolean isHelp(String arg) {
        return arg.equals("--help") || arg.equals("-h");
    }

    private int run(Context context, Command command, List<String> args) {
        try {
            return command.run(context, args);
        } catch (DevToolException e) {
            String message = e.getMessage();
            if (message != null && !message.isBlank()) {
                context.err()
                        .println(GuideText.fold(message));
            }
            return e.exitCode();
        } catch (UncheckedIOException e) {
            context.err()
                    .println("오류: " + e.getMessage());
            return Exit.FAIL;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            context.err()
                    .println("오류: 중단되었습니다");
            return Exit.FAIL;
        } catch (Exception e) {
            context.err()
                    .println("오류: " + e);
            e.printStackTrace(context.err());
            return Exit.FAIL;
        }
    }

    private int notSubcommand(Context context, String path, String given, List<String> subs) {
        context.err()
                .println(new GuideText().line(path + "의 하위 명령이 아닙니다: " + given)
                        .blank()
                        .item("사용할 수 있는 것", String.join(", ", subs))
                        .item("자세한 사용법", program + " help " + path));
        return Exit.USAGE;
    }

    private int unknown(Context context, Workspace.Kind kind, List<String> args) {
        PrintStream err = context.err();
        for (Workspace.Kind other : EnumSet.of(Workspace.Kind.KASL, Workspace.Kind.SITE)) {
            if (other == kind) {
                continue;
            }
            Set<Workspace.Kind> there = EnumSet.of(other);
            Match match = longest(there, args);
            String path = match != null
                    ? match.command()
                            .name()
                    : longestGroup(there, args);
            if (path != null) {
                err.println("이 명령은 " + label(other) + "에서 사용합니다: " + program + " " + path);
                return Exit.USAGE;
            }
        }
        err.println("모르는 명령입니다: " + args.getFirst());
        List<String> similar = suggest(EnumSet.of(kind), args.getFirst());
        if (!similar.isEmpty()) {
            err.println("비슷한 명령: " + String.join(", ", similar));
        }
        if (unknownHint != null) {
            err.println(GuideText.fold(unknownHint));
        }
        err.println("명령 목록: " + program + " help");
        return Exit.USAGE;
    }

    private int help(Context context, Workspace.Kind kind, List<String> args) {
        Set<Workspace.Kind> kinds = visibleKinds(kind);
        String path = String.join(" ", args);
        if (validPath(path)) {
            if (!children(kinds, path, true).isEmpty()) {
                context.out()
                        .print(GuideText.fold(groupHelp(kinds, path)));
                return Exit.OK;
            }
            for (Workspace.Kind each : kinds) {
                Command command = byKey.get(new Key(path, each));
                if (command != null) {
                    context.out()
                            .print(GuideText.fold(commandHelp(command)));
                    return Exit.OK;
                }
            }
        }
        return unknown(context, kind, args);
    }

    /** UNKNOWN에서는 모든 종류를 보인다. */
    private static Set<Workspace.Kind> visibleKinds(Workspace.Kind kind) {
        return kind == Workspace.Kind.UNKNOWN ? EnumSet.of(Workspace.Kind.KASL, Workspace.Kind.SITE) : EnumSet.of(kind);
    }

    private static String label(Workspace.Kind kind) {
        return switch (kind) {
            case KASL -> "KASL 저장소";
            case SITE -> "사이트 프로젝트";
            case UNKNOWN -> "알 수 없는 폴더";
        };
    }

    private static int words(String path) {
        return path.split(" ", -1).length;
    }

    private static boolean usable(Command command, Set<Workspace.Kind> kinds) {
        for (Workspace.Kind kind : kinds) {
            if (command.workspaces()
                    .contains(kind)) {
                return true;
            }
        }
        return false;
    }

    /** 앞에서부터 경로의 낱말이 될 수 있는 인자의 수(최대 {@link #MAX_WORDS}). */
    private static int pathWords(List<String> args) {
        int count = 0;
        while (count < Math.min(MAX_WORDS, args.size()) && WORD.matcher(args.get(count))
                .matches()) {
            count++;
        }
        return count;
    }

    private @Nullable Match longest(Set<Workspace.Kind> kinds, List<String> args) {
        for (int words = pathWords(args); words >= 1; words--) {
            String path = String.join(" ", args.subList(0, words));
            for (Workspace.Kind kind : kinds) {
                Command command = byKey.get(new Key(path, kind));
                if (command != null) {
                    return new Match(command, words);
                }
            }
        }
        return null;
    }

    /** 인자의 앞부분 가운데 가장 긴 명령 그룹(그 아래에 명령이 있는 경로). */
    private @Nullable String longestGroup(Set<Workspace.Kind> kinds, List<String> args) {
        for (int words = Math.min(pathWords(args), MAX_WORDS - 1); words >= 1; words--) {
            String path = String.join(" ", args.subList(0, words));
            if (!children(kinds, path, true).isEmpty()) {
                return path;
            }
        }
        return null;
    }

    /** {@code path} 바로 아래 낱말들(등록 차례, 겹침 없음). */
    private List<String> children(Set<Workspace.Kind> kinds, String path, boolean withHidden) {
        String prefix = path + " ";
        Set<String> subs = new LinkedHashSet<>();
        for (Command command : commands) {
            if (usable(command, kinds) && (withHidden || !command.hidden()) && command.name()
                    .startsWith(prefix)) {
                subs.add(command.name()
                        .substring(prefix.length())
                        .split(" ", -1)[0]);
            }
        }
        return List.copyOf(subs);
    }

    /** 보이는 명령(숨기지 않음, 종류에 맞음)을 경로가 겹치지 않게 등록 차례로. */
    private List<Command> visible(Set<Workspace.Kind> kinds) {
        Map<String, Command> byPath = new LinkedHashMap<>();
        for (Command command : commands) {
            if (!command.hidden() && usable(command, kinds)) {
                byPath.putIfAbsent(command.name(), command);
            }
        }
        return List.copyOf(byPath.values());
    }

    private List<String> suggest(Set<Workspace.Kind> kinds, String word) {
        String given = word.replace('-', ' ');
        Set<String> candidates = new LinkedHashSet<>();
        for (Command command : visible(kinds)) {
            String[] parts = command.name()
                    .split(" ", -1);
            for (int i = 1; i <= parts.length; i++) {
                candidates.add(String.join(" ", Arrays.copyOfRange(parts, 0, i)));
            }
        }
        record Scored(String path, int distance) {
        }
        List<Scored> scored = new ArrayList<>();
        for (String candidate : candidates) {
            int distance = distance(given, candidate);
            if (distance <= SUGGEST_DISTANCE) {
                scored.add(new Scored(candidate, distance));
            }
        }
        scored.sort(Comparator.comparingInt(Scored::distance));
        return scored.stream()
                .limit(SUGGEST_LIMIT)
                .map(Scored::path)
                .toList();
    }

    /** 레벤시테인 편집 거리. */
    static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    // ---- 출력 ----

    private record Line(String left, String right) {
    }

    private static String render(List<Line> lines, String indent) {
        // 설명 없는 줄(구역 제목)은 폭에 넣지 않는다
        int width = 0;
        for (Line line : lines) {
            if (!line.right()
                    .isEmpty()) {
                width = Math.max(width, GuideText.columns(line.left()));
            }
        }
        StringBuilder text = new StringBuilder();
        for (Line line : lines) {
            text.append(indent);
            if (line.right()
                    .isEmpty()) {
                text.append(line.left());
            } else {
                text.append(line.left())
                        .append(" ".repeat(width - GuideText.columns(line.left()) + 2))
                        .append(line.right());
            }
            text.append('\n');
        }
        return text.toString();
    }

    /** {@code --list}: 한 줄에 경로 하나. */
    String list(Workspace.Kind kind, boolean all) {
        Set<Workspace.Kind> kinds = all || kind == Workspace.Kind.UNKNOWN
                ? EnumSet.of(Workspace.Kind.KASL, Workspace.Kind.SITE)
                : EnumSet.of(kind);
        List<Line> lines = new ArrayList<>();
        for (Command command : commands) {
            if (command.hidden() || !usable(command, kinds)) {
                continue;
            }
            String summary = command.summary();
            if (!command.workspaces()
                    .contains(kind)) {
                List<String> labels = new ArrayList<>();
                for (Workspace.Kind each : EnumSet.copyOf(command.workspaces())) {
                    labels.add(label(each));
                }
                summary += "  (" + String.join("·", labels) + "에서)";
            }
            lines.add(new Line(command.name(), summary));
        }
        return render(lines, "");
    }

    /** {@code help}, 인자 없음: 구역별로 접은 목록. */
    String overview(Workspace.Kind kind) {
        Set<Workspace.Kind> kinds = visibleKinds(kind);
        StringBuilder text = new StringBuilder();
        text.append("사용법: ")
                .append(program)
                .append(" <명령> [인자…]   (Windows 명령 프롬프트: ")
                .append(program.startsWith("./") ? program.substring(2) : program)
                .append(" <명령>)\n");
        // "사용법: "은 고정폭 터미널에서 8칸(한글 한 글자가 2칸)이다
        String pad = " ".repeat(8);
        text.append(pad)
                .append(program)
                .append(" help <명령>   명령의 자세한 사용법\n");
        text.append(pad)
                .append(program)
                .append(" --list        명령 목록(한 줄에 하나)\n");
        if (kind == Workspace.Kind.UNKNOWN) {
            text.append("저장소 밖이라 모든 명령을 표시합니다. 명령은 KASL 저장소나 사이트 프로젝트 폴더 안에서 실행하세요.\n");
        }
        List<Command> shown = visible(kinds);
        List<Line> lines = new ArrayList<>();
        List<Integer> titles = new ArrayList<>();
        for (Section section : Section.values()) {
            List<Command> inSection = shown.stream()
                    .filter(command -> command.section() == section)
                    .toList();
            if (inSection.isEmpty()) {
                continue;
            }
            titles.add(lines.size());
            lines.add(new Line(section.title(), ""));
            lines.addAll(folded(inSection));
        }
        // 구역 제목은 들여 쓰지 않고, 명령 줄은 두 칸 들여 쓴다. 폭은 명령 줄끼리 맞춘다
        List<Line> commandLines = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (!titles.contains(i)) {
                commandLines.add(lines.get(i));
            }
        }
        String[] rendered = render(commandLines, "  ").split("\n", -1);
        int next = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (titles.contains(i)) {
                text.append('\n')
                        .append(lines.get(i)
                                .left())
                        .append('\n');
            } else {
                text.append(rendered[next++])
                        .append('\n');
            }
        }
        return text.toString();
    }

    /** 한 구역의 명령을 명령 그룹(첫 낱말)으로 모아, 많으면 하위 명령을 한 줄로 접는다. */
    private static List<Line> folded(List<Command> inSection) {
        Map<String, List<Command>> groups = new LinkedHashMap<>();
        for (Command command : inSection) {
            groups.computeIfAbsent(command.name()
                    .split(" ", -1)[0], key -> new ArrayList<>())
                    .add(command);
        }
        List<Line> lines = new ArrayList<>();
        for (Map.Entry<String, List<Command>> group : groups.entrySet()) {
            List<Command> members = group.getValue();
            if (members.size() <= FOLD_LIMIT) {
                for (Command command : members) {
                    lines.add(new Line(command.name(), command.summary()));
                }
                continue;
            }
            Set<String> subs = new LinkedHashSet<>();
            for (Command command : members) {
                if (command.name()
                        .equals(group.getKey())) {
                    lines.add(new Line(command.name(), command.summary()));
                } else {
                    subs.add(command.name()
                            .split(" ", -1)[1]);
                }
            }
            lines.add(new Line(group.getKey() + " <하위 명령>", String.join(", ", subs)));
        }
        return lines;
    }

    /** {@code help <명령 그룹>}: 그룹의 모든 명령(숨긴 것 포함). */
    private String groupHelp(Set<Workspace.Kind> kinds, String group) {
        StringBuilder text = new StringBuilder();
        text.append("사용법: ")
                .append(program)
                .append(' ')
                .append(group)
                .append(" <하위 명령> [인자…]\n\n");
        List<Line> lines = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Command command : commands) {
            String path = command.name();
            if (usable(command, kinds) && (path.equals(group) || path.startsWith(group + " ")) && seen.add(path)) {
                lines.add(new Line(path, command.summary()));
            }
        }
        text.append(render(lines, "  "));
        text.append("\n명령의 자세한 사용법은 ")
                .append(program)
                .append(" help <명령>으로 보세요.\n");
        return text.toString();
    }

    /** {@code help <경로>}, {@code <경로> --help}: 명령의 사용법. */
    private String commandHelp(Command command) {
        StringBuilder text = new StringBuilder();
        text.append(program)
                .append(' ')
                .append(command.name())
                .append(": ")
                .append(command.summary())
                .append('\n');
        String usage = command.usage();
        if (!usage.equals(command.summary())) {
            text.append('\n')
                    .append(usage);
            if (!usage.endsWith("\n")) {
                text.append('\n');
            }
        }
        return text.toString();
    }
}
