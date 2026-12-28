package dev.isaacwell.kasl.repotools.checklaws;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.ReleaseVersions;
import dev.isaacwell.kasl.repotools.checkpins.Http;

/**
 * {@code ./kasl-repo check laws}: 기준 자료({@value LawList#FILE})의 번호·시행일이 국가법령정보센터의 현행과 같은지, 모르는 시행 예정이 있는지, 원문을 다시 대조할
 * 때가 됐는지 본다. 알리기만 한다.
 *
 * <ul>
 * <li>결과가 날짜와 바깥 출처에 따라 달라지므로 전체 검사({@code check all})에는 넣지 않는다. 월 1회 워크플로({@code .github/workflows/laws.yml})는 날짜만
 * 본다({@code --offline}): 조회는 등록한 PC에서만 된다.
 * <li>종료 코드: 0(모두 같음), 1(할 일이 있음), 4(할 일은 없지만 확인하지 못한 것이 있음).
 * </ul>
 */
public final class CheckLawsCommand implements Command {

    static final String USAGE = """
            사용법: ./kasl-repo check laws [--offline] [--summary <파일>]
                    ./kasl-repo check laws --offline --release <버전>
              KASL이 반영한 법령·고시(scripts/laws.txt)의 번호와 시행일이 국가법령정보센터의 현행과 같은지,
              목록에 없는 시행 예정이 있는지, 시행일이 된 예정이나 원문을 다시 대조할 때가 된 자료가 있는지 봅니다.
              아무것도 고치지 않습니다. 할 일이 있으면 실패(1), 확인하지 못한 것만 있으면 4로 끝납니다.
              조회에는 환경 변수 KASL_LAW_API_KEY(국가법령정보센터 Open API의 인증 값)가 필요하고,
              신청할 때 등록한 PC에서만 됩니다. 인증 값은 출력하지 않습니다.
              --offline          조회하지 않고 날짜만 봅니다
              --release <버전>   그 버전을 릴리스할 수 있는지 봅니다(원문 대조 6개월, 시행된 예정, CHANGELOG의 "법령 반영")
              --summary <파일>   결과 표(마크다운)를 그 파일 끝에 덧붙입니다(GitHub Actions의 작업 요약)""";

    /** 월간 실행을 하는 날({@code laws.yml}의 예약과 같다). */
    static final int MONTHLY_DAY = 2;

    private final @Nullable LawSource source;

    private final Clock clock;

    /** 실제 출처로 만든다. */
    public CheckLawsCommand() {
        this(null, Clock.system(LawGate.ZONE));
    }

    CheckLawsCommand(@Nullable LawSource source, Clock clock) {
        this.source = source;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "check laws";
    }

    @Override
    public String summary() {
        return "반영한 법령·고시가 개정됐는지, 원문을 다시 대조할 때가 됐는지 알립니다(월 1회)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    /** 결과 한 줄의 구분. */
    enum Status {
        CHANGED("다름"), UNKNOWN_NEXT("모르는 시행 예정"), IN_FORCE("시행일 지남"), DUE("정기 점검 때"), UNCHECKED("확인 못함");

        final String label;

        Status(String label) {
            this.label = label;
        }
    }

    /** 결과 한 줄. */
    record Line(Status status, String name, String text) {
    }

    @Override
    public int run(Context context, List<String> args) {
        boolean offline = false;
        String release = null;
        Path summaryFile = null;
        for (int index = 0; index < args.size(); index++) {
            String arg = args.get(index);
            if (arg.equals("--offline")) {
                offline = true;
            } else if (arg.equals("--release") && index + 1 < args.size() && ReleaseVersions.valid(args.get(index
                    + 1))) {
                release = args.get(++index);
            } else if (arg.equals("--summary") && index + 1 < args.size()) {
                summaryFile = context.cwd()
                        .resolve(args.get(++index));
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        LocalDate today = LocalDate.now(clock);
        if (release != null) {
            if (!offline || summaryFile != null) {
                throw DevToolException.usage(USAGE);
            }
            return release(context, release, today);
        }
        List<LawList.Row> rows;
        try {
            rows = LawList.read(context.root());
        } catch (IllegalArgumentException e) {
            throw DevToolException.fail("법령 목록을 읽지 못했습니다: " + e.getMessage());
        }
        List<Line> lines = new ArrayList<>();
        if (!offline) {
            lines.addAll(lookUp(context, rows, today));
        }
        lines.addAll(dates(rows, today));
        return finish(context, lines, rows.size(), offline, summaryFile);
    }

    private static int release(Context context, String version, LocalDate today) {
        List<String> problems = LawGate.check(context.root(), version, today);
        if (problems.isEmpty()) {
            context.out()
                    .println("통과: " + version + "의 법령 확인 조건이 맞습니다");
            return Exit.OK;
        }
        context.err()
                .println("릴리스(" + version + ") 전에 법령 확인이 필요합니다:");
        for (String problem : problems) {
            context.err()
                    .println("  - " + problem);
        }
        return Exit.FAIL;
    }

    private List<Line> lookUp(Context context, List<LawList.Row> rows, LocalDate today) {
        LawSource lookup = source;
        if (lookup == null) {
            String key = context.env(OpenLawSource.KEY_ENV);
            if (key == null || key.isBlank()) {
                return List.of(new Line(Status.UNCHECKED, "국가법령정보센터", "환경 변수 " + OpenLawSource.KEY_ENV
                        + "가 없어 조회하지 않았습니다. 날짜만 보려면 --offline을 붙이세요"));
            }
            lookup = new OpenLawSource(Http.system("kasl-check-laws"), key.strip());
        }
        List<Line> lines = new ArrayList<>();
        for (LawList.Row row : rows) {
            if (row.kind()
                    .official()) {
                lines.addAll(compare(row, lookup, today));
            }
        }
        return lines;
    }

    /** 자료 하나를 출처와 비교한다. 같으면 빈 목록. */
    static List<Line> compare(LawList.Row row, LawSource source, LocalDate today) {
        List<LawSource.Version> versions;
        try {
            versions = source.versions(row);
        } catch (Http.Unreachable e) {
            return List.of(new Line(Status.UNCHECKED, row.label(), String.valueOf(e.getMessage())));
        }
        List<Line> lines = new ArrayList<>();
        // 응답의 현행·시행 예정 표시에 기대지 않고 시행일로 가른다
        LawSource.Version current = versions.stream()
                .filter(version -> !version.effective()
                        .isAfter(today))
                .max(Comparator.comparing(LawSource.Version::effective)
                        .thenComparing(LawSource.Version::promulgated))
                .orElse(null);
        if (current == null) {
            lines.add(new Line(Status.UNCHECKED, row.label(), "응답에 현행 버전이 없습니다"));
        } else if (!current.number()
                .equals(row.number())
                || !current.effective()
                        .equals(row.effective())) {
            lines.add(new Line(Status.CHANGED, row.label(), "제" + row.number() + "호(" + row.effective() + " 시행) → 제"
                    + current.number() + "호(" + current.effective() + " 시행). 볼 곳: " + String.join(", ", row.files())));
        }
        for (LawSource.Version version : versions) {
            if (version.effective()
                    .isAfter(today)
                    && row.nexts()
                            .stream()
                            .noneMatch(next -> next.effective()
                                    .equals(version.effective())
                                    && version.number()
                                            .equals(next.number()))) {
                // 번호를 적지 않은 줄은 아는 것으로 치지 않는다: 같은 날 시행되는 다른 개정이 더해져도 모르게 된다
                boolean numberless = row.nexts()
                        .stream()
                        .anyMatch(next -> next.number() == null && next.effective()
                                .equals(version.effective()));
                lines.add(new Line(Status.UNKNOWN_NEXT, row.label(), "제" + version.number() + "호가 " + version
                        .effective() + "에 시행됩니다. "
                        + (numberless
                                ? "그 시행일의 next 줄에 적은 할 일이 이 개정의 것인지 보고 번호를 적으세요"
                                : "바뀌는 조문을 보고 next 줄을 더하세요")));
            }
        }
        lines.addAll(missingNexts(row, versions, today));
        return lines;
    }

    /** 아직 시행 전인 예정이 응답에 없는 것. 시행일이 바뀌었거나 응답이 덜 온 것일 수 있다. 행정규칙은 출처가 시행 예정을 주지 않아 보지 않는다. */
    private static List<Line> missingNexts(LawList.Row row, List<LawSource.Version> versions, LocalDate today) {
        List<Line> lines = new ArrayList<>();
        if (row.kind() == LawList.Kind.ADMRUL) {
            return lines;
        }
        for (LawList.Next next : row.nexts()) {
            if (!LawGate.inForce(next, today) && versions.stream()
                    .noneMatch(version -> version.effective()
                            .equals(next.effective())
                            && (next.number() == null || version.number()
                                    .equals(next.number())))) {
                String number = next.number() == null ? "" : "제" + next.number() + "호, ";
                lines.add(new Line(Status.UNCHECKED, row.label(), "시행 예정(" + number + next.effective()
                        + ")이 응답에 없습니다. 시행일이 바뀌었는지 보세요"));
            }
        }
        return lines;
    }

    /** 날짜만으로 아는 것. 다음 월간 실행 전에 원문 대조의 기한이 오면 미리 알린다. */
    static List<Line> dates(List<LawList.Row> rows, LocalDate today) {
        LocalDate thisMonth = today.withDayOfMonth(MONTHLY_DAY);
        LocalDate nextRun = today.isBefore(thisMonth) ? thisMonth : thisMonth.plusMonths(1);
        List<Line> lines = new ArrayList<>();
        for (LawList.Row row : rows) {
            for (LawList.Next next : row.nexts()) {
                if (LawGate.inForce(next, today)) {
                    lines.add(new Line(Status.IN_FORCE, row.label(),
                            next.effective() + "에 시행되었습니다. 할 일을 마치고 next 줄을 지우세요: "
                                    + next.todo()));
                }
            }
        }
        List<LawList.Row> oldest = new ArrayList<>(rows);
        oldest.sort(Comparator.comparing(LawList.Row::checked, Comparator.nullsFirst(Comparator.naturalOrder())));
        for (LawList.Row row : oldest) {
            LocalDate deadline = row.deadline();
            if (deadline == null) {
                lines.add(new Line(Status.DUE, row.label(), "원문을 대조한 날이 없습니다"));
            } else if (deadline.isBefore(nextRun)) {
                lines.add(new Line(Status.DUE, row.label(), "기한 " + deadline + "(원문을 대조한 날 " + row.checked() + ")"));
            }
        }
        return lines;
    }

    private static int finish(Context context, List<Line> lines, int total, boolean offline,
            @Nullable Path summaryFile) {
        Map<Status, Integer> counts = new LinkedHashMap<>();
        for (Status status : Status.values()) {
            counts.put(status, 0);
        }
        for (Line line : lines) {
            counts.merge(line.status(), 1, Integer::sum);
            context.out()
                    .println("  [" + line.status().label + "] " + line.name() + ": " + line.text());
        }
        StringBuilder counted = new StringBuilder("자료 " + total + "건");
        counts.forEach((status, count) -> {
            if (count > 0) {
                counted.append(", ")
                        .append(status.label)
                        .append(' ')
                        .append(count);
            }
        });
        if (offline) {
            counted.append(", 현행 버전은 조회하지 않음(--offline)");
        }
        int unchecked = counts.getOrDefault(Status.UNCHECKED, 0);
        boolean failed = lines.size() > unchecked;
        String verdict = failed
                ? "실패: 할 일이 있습니다. docs/dev-setup/daily-work.md의 \"법령 확인\" 순서로 보세요"
                : unchecked > 0 ? "확인하지 못한 것이 있습니다. 같다고 볼 수 없으니 다시 돌리세요" : "통과: 할 일이 없습니다";
        context.out()
                .println("\n== check laws 요약");
        context.out()
                .println(counted);
        context.out()
                .println(verdict);
        context.out()
                .flush();
        if (summaryFile != null) {
            writeSummary(summaryFile, lines, counted.toString(), verdict);
        }
        return failed ? Exit.FAIL : unchecked > 0 ? Exit.ENVIRONMENT : Exit.OK;
    }

    /** 마크다운 요약을 파일 끝에 덧붙인다. */
    private static void writeSummary(Path file, List<Line> lines, String counted, String verdict) {
        StringBuilder text = new StringBuilder("## 법령 확인\n\n").append(verdict)
                .append("\n\n")
                .append(counted)
                .append("\n\n");
        if (!lines.isEmpty()) {
            text.append("| 구분 | 자료 | 내용 |\n| --- | --- | --- |\n");
            for (Line line : lines) {
                text.append("| ")
                        .append(line.status().label)
                        .append(" | ")
                        .append(cell(line.name()))
                        .append(" | ")
                        .append(cell(line.text()))
                        .append(" |\n");
            }
        }
        try {
            Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String cell(String text) {
        return text.replace("|", "\\|")
                .replace("\n", " ");
    }
}
