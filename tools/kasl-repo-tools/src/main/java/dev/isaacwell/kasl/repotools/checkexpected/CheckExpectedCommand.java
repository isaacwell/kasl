package dev.isaacwell.kasl.repotools.checkexpected;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.ChildOutput;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.text.PyText;

/**
 * {@code check expected}: 단계의 기록에서 "돌지 않은 검사"를 고정해 둔 기대와 비교한다.
 *
 * <pre>
 *   ./kasl-repo check expected &lt;단계&gt; &lt;그 단계의 기록 파일&gt; [기대 파일(기본 scripts/check-expected.txt)]
 * </pre>
 *
 * <p>
 * {@code ./kasl-repo check all}이 통과한 단계마다 부른다. 단계가 통과해도 그 안에서 돌지 않은 검사가 요약에 잡히지 않는 두 곳을 본다.
 * <ul>
 * <li>Playwright의 skipped: 실행마다 찍히는 요약({@code "  N skipped"}, {@code "  N did not run"}, {@code "  N passed (…)"})에서 돌지
 * 않은 수를 실행 순서대로 모아, 기대 파일의 {@code playwright <단계> <수> <수> …}와 비교한다. 기대 파일에는 엔진 조건 같은 의도된 건수만 고정해 둔다. 다르면 실패다: 테스트가 조용히
 * skip으로 바뀌었거나, 고정해 둔 수를 고치지 않은 것이다. 한 단계에 줄이 여럿이면 어느 하나와 같으면 된다(엔진 하나를 돌리지 못해 실행 수가 달라지는 경우. 그때는 그 명령이 SKIPPED 줄을 따로
 * 낸다).
 * <li>Gradle 로그 누출 검사의 "표시 값이 없어 검사하지 않았습니다": 이 줄이 나온 작업이 기대 파일에 어떻게 적혔는지로 정한다.
 * <ul>
 * <li>{@code leak-scan <단계> <테스트 작업>}: 표시 값이 있어야 하는 작업이다. 이 줄이 나오거나 결과 줄이 아예 없으면 실패다.
 * <li>{@code leak-scan-none <단계> <테스트 작업>}: 앱 로그를 만들지 않아 표시 값이 없는 것이 정상인 작업이다(이유를 기대 파일에 적는다).
 * <li>둘 다 없음: {@code SKIPPED: …} 줄로 드러낸다({@code check all}이 건너뛴 검사로 센다).
 * </ul>
 * </ul>
 *
 * <p>
 * 기대 파일에 그 단계의 줄이 없으면 아무것도 보지 않는다. 종료 코드: 0 같음, 1 다름(기대 파일이 없거나 틀린 경우도), 2 사용법.
 */
public final class CheckExpectedCommand implements Command {

    static final String USAGE = "./kasl-repo check expected <단계> <그 단계의 기록 파일> [기대 파일(기본 scripts/check-expected.txt)]";

    private static final Pattern ANSI = Pattern.compile("\\x1b\\[[0-9;]*[A-Za-z]");
    private static final Pattern NOT_RUN = Pattern.compile("^\\s+(\\d+) (skipped|did not run)\\s*$", PyText.UNICODE);
    private static final Pattern PASSED = Pattern.compile("^\\s+(\\d+) passed \\(", PyText.UNICODE);
    /** Gradle이 찍는 줄만(줄 맨 앞, 작업 경로는 ":"로 시작). 이 명령이 기록에 덧붙인 자기 출력(SKIPPED 줄, 단계 요약)은 다시 읽지 않는다. */
    private static final Pattern LEAK = Pattern.compile("^로그 누출 검사\\((:\\S+)\\): (.*)$", PyText.UNICODE);
    /**
     * 검사한 작업의 결과 줄("표시 값 N개와 …"). 숫자 뒤의 글은 보지 않는다: Gradle 플러그인의 {@code LogLeakScan.Result.summary()} 문구가 바뀌어도 읽어야 한다.
     * 테스트가 플러그인의 문구로 이 패턴을 확인한다.
     */
    private static final Pattern LEAK_SCANNED = Pattern.compile("표시 값 (\\d+)", PyText.UNICODE);

    @Override
    public String name() {
        return "check expected";
    }

    @Override
    public String summary() {
        return "단계 기록의 돌지 않은 검사를 고정값과 비교합니다(check all이 부릅니다)";
    }

    @Override
    public String usage() {
        return "사용법: " + USAGE;
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    /** {@code check all}이 부르는 내부 명령이라 목록에서 숨긴다. */
    @Override
    public boolean hidden() {
        return true;
    }

    @Override
    public int run(Context context, List<String> args) {
        if (args.size() != 2 && args.size() != 3) {
            context.err()
                    .println(USAGE);
            return Exit.USAGE;
        }
        String step = args.get(0);
        Path log = context.cwd()
                .resolve(args.get(1));
        Path expectedFile = args.size() == 3
                ? context.cwd()
                        .resolve(args.get(2))
                : context.root()
                        .resolve("scripts/check-expected.txt");
        if (!Files.isRegularFile(expectedFile)) {
            throw DevToolException.fail("기대 파일이 없습니다: " + displayPath(args, expectedFile));
        }
        Expected expected = readExpected(expectedFile, displayPath(args, expectedFile), step);
        List<String> lines = new ArrayList<>();
        for (String line : PyText.splitlines(readLog(log))) {
            lines.add(ANSI.matcher(line)
                    .replaceAll(""));
        }
        return compare(context.out(), step, expected, lines, expectedFile.getFileName()
                .toString());
    }

    /** 알림에 쓸 기대 파일의 표시: 인자로 받았으면 그 글자, 아니면 절대 경로. */
    private static String displayPath(List<String> args, Path expectedFile) {
        return args.size() == 3 ? args.get(2) : expectedFile.toString();
    }

    private static String readLog(Path log) {
        try {
            return ChildOutput.decode(Files.readAllBytes(log));
        } catch (IOException e) {
            throw DevToolException.fail("기록 파일을 읽지 못했습니다: " + log + " (" + e.getMessage() + ")");
        }
    }

    /** 기대 파일에서 그 단계의 줄. */
    record Expected(List<List<Long>> playwright, List<String> leakTasks, List<String> leakNone) {

        Expected(List<List<Long>> playwright, List<String> leakTasks) {
            this(playwright, leakTasks, List.of());
        }
    }

    static Expected readExpected(Path path, String display, String step) {
        String text;
        try {
            text = Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw DevToolException.fail("기대 파일을 읽지 못했습니다: " + display + " (" + e.getMessage() + ")");
        }
        return parseExpected(text, display, step);
    }

    static Expected parseExpected(String text, String display, String step) {
        List<List<Long>> playwright = new ArrayList<>();
        List<String> leakTasks = new ArrayList<>();
        List<String> leakNone = new ArrayList<>();
        int number = 0;
        for (String raw : PyText.splitlines(text)) {
            number++;
            int hash = raw.indexOf('#');
            List<String> fields = PyText.split(hash < 0 ? raw : raw.substring(0, hash));
            if (fields.isEmpty()) {
                continue;
            }
            if (fields.size() < 3 || !(fields.get(0)
                    .equals("playwright")
                    || fields.get(0)
                            .equals("leak-scan")
                    || fields.get(0)
                            .equals("leak-scan-none"))) {
                throw DevToolException.fail(display + ":" + number + ": 알 수 없는 줄입니다: " + raw);
            }
            if (!fields.get(1)
                    .equals(step)) {
                continue;
            }
            List<String> rest = fields.subList(2, fields.size());
            if (fields.get(0)
                    .equals("playwright")) {
                List<Long> counts = new ArrayList<>();
                for (String field : rest) {
                    if (!isDigits(field)) {
                        throw DevToolException.fail(display + ":" + number + ": playwright 줄의 수가 숫자가 아닙니다: " + raw);
                    }
                    counts.add(Long.parseLong(field));
                }
                playwright.add(counts);
            } else if (fields.get(0)
                    .equals("leak-scan")) {
                leakTasks.addAll(rest);
            } else {
                leakNone.addAll(rest);
            }
        }
        return new Expected(playwright, leakTasks, leakNone);
    }

    private static boolean isDigits(String field) {
        return !field.isEmpty() && field.chars()
                .allMatch(Character::isDigit);
    }

    /** 기록의 줄(ANSI 색을 뗀 것)을 기대와 비교하고 결과를 찍는다. 종료 코드를 돌려준다. */
    static int compare(PrintStream out, String step, Expected expected, List<String> lines, String expectedName) {
        List<String> problems = new ArrayList<>();

        if (!expected.playwright()
                .isEmpty()) {
            List<Long> runs = playwrightRuns(lines);
            String shown = join(runs, " ");
            if (shown.isEmpty()) {
                shown = "(실행 없음)";
            }
            if (expected.playwright()
                    .contains(runs)) {
                out.println(
                        "돌지 않은 Playwright 테스트(" + step + "): 실행 " + runs.size() + "번에 " + shown + "건으로 고정해 둔 수와 같습니다");
            } else {
                List<String> wanted = new ArrayList<>();
                for (List<Long> counts : expected.playwright()) {
                    wanted.add(join(counts, " "));
                }
                problems.add("Playwright가 돌리지 않은 테스트(skipped·did not run)의 수가 고정해 둔 수와 다릅니다(" + step
                        + "): 실행 순서대로 " + shown + "건, 기대 " + String.join(" 또는 ", wanted)
                        + "건. 테스트가 조용히 skip으로 바뀌지 않았는지 보고, 의도한 변화이면 " + expectedName + "을 고치세요");
            }
        }

        List<String> leakTasks = expected.leakTasks();
        if (!leakTasks.isEmpty()) {
            Map<String, Long> scanned = new HashMap<>();
            List<String> unscanned = new ArrayList<>();
            for (String line : lines) {
                Matcher match = LEAK.matcher(line);
                if (!match.find()) {
                    continue;
                }
                Matcher counted = LEAK_SCANNED.matcher(match.group(2));
                if (counted.find()) {
                    scanned.put(match.group(1), Long.parseLong(counted.group(1)));
                } else {
                    unscanned.add(match.group(1));
                }
            }
            boolean leakProblem = false;
            for (String task : leakTasks) {
                if (unscanned.contains(task)) {
                    problems.add("로그 누출 검사(" + task + "): 표시 값이 있어야 하는 작업인데 알린 표시 값이 없어 검사하지 못했습니다");
                    leakProblem = true;
                } else if (scanned.getOrDefault(task, 0L) < 1) {
                    problems.add("로그 누출 검사(" + task + "): 표시 값이 있어야 하는 작업인데 검사 결과 줄이 없습니다(테스트 작업이 실행되지 않았습니다)");
                    leakProblem = true;
                }
            }
            for (String task : unscanned) {
                if (expected.leakNone()
                        .contains(task)) {
                    out.println("로그 누출 검사(" + task + "): 앱 로그를 만들지 않는 작업으로 적어 둔 작업이라 표시 값이 없습니다");
                } else if (!leakTasks.contains(task)) {
                    out.println("SKIPPED: 로그 누출 검사(" + task + "): 이 작업의 테스트가 알린 표시 값이 없어 검사하지 못했습니다");
                }
            }
            if (!leakProblem) {
                out.println("로그 누출 검사(" + step + "): 표시 값이 있어야 하는 작업 " + leakTasks.size() + "개를 모두 검사했습니다");
            }
        }

        for (String problem : problems) {
            out.println("실패: " + problem);
        }
        out.flush();
        return problems.isEmpty() ? Exit.OK : Exit.FAIL;
    }

    /** 실행마다 돌지 않은 테스트의 수. 통과한 테스트가 하나도 없이 끝난 실행의 수도 넣는다. */
    static List<Long> playwrightRuns(List<String> lines) {
        List<Long> runs = new ArrayList<>();
        long pending = 0;
        for (String line : lines) {
            Matcher notRun = NOT_RUN.matcher(line);
            if (notRun.lookingAt()) {
                pending += Long.parseLong(notRun.group(1));
            } else if (PASSED.matcher(line)
                    .lookingAt()) {
                runs.add(pending);
                pending = 0;
            }
        }
        if (pending != 0) {
            runs.add(pending);
        }
        return runs;
    }

    private static String join(List<Long> numbers, String separator) {
        List<String> parts = new ArrayList<>();
        for (Long number : numbers) {
            parts.add(number.toString());
        }
        return String.join(separator, parts);
    }
}
