package dev.isaacwell.kasl.repotools.checkpins;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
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
import dev.isaacwell.kasl.devtools.release.Containers;
import dev.isaacwell.kasl.repotools.checkpins.Judge.Release;
import dev.isaacwell.kasl.repotools.checkpins.Judge.Verdict;
import dev.isaacwell.kasl.repotools.checkpins.PinList.Pin;

/**
 * {@code ./kasl-repo check pins}: Dependabot이 보지 못하는 고정 버전·다이제스트({@value PinList#FILE})에 배포 뒤 7일이 지난 새 버전이나 같은 태그의 새
 * 빌드가 있는지, 고정한 이미지에 고칠 수 있는 HIGH 이상 취약점이 있는지 본다. 알리기만 한다: 고정 값을 바꾸지 않는다.
 *
 * <ul>
 * <li>결과가 날짜와 바깥 출처에 따라 달라지므로 전체 검사({@code check all})에는 넣지 않는다. 주 1회 워크플로({@code .github/workflows/pins.yml})가 돌린다.
 * <li>종료 코드: 0(올릴 것 없음), 1(올릴 것·새 빌드·받아들이지 않은 취약점·만료된 받아들임이 있음), 4(그런 것은 없지만 확인하지 못한 것이 있음).
 * </ul>
 */
public final class CheckPinsCommand implements Command {

    static final String USAGE = """
            사용법: ./kasl-repo check pins [--no-scan] [--summary <파일>]
              Dependabot이 보지 못하는 고정 버전·다이제스트(scripts/pins.txt)에 배포 뒤 7일이 지난 새 버전이나
              같은 태그의 새 빌드가 있는지 봅니다. 고정한 이미지마다 고칠 수 있는 HIGH 이상 취약점도 봅니다
              (고정 버전의 trivy 컨테이너가 레지스트리의 linux/amd64 이미지를 읽습니다. podman이 필요합니다).
              목록에 scan=built가 있는 줄(앱 이미지)은 기반 이미지가 아니라 그 Containerfile로 만든 이미지를 봅니다.
              고정 값은 바꾸지 않습니다. 올릴 것이 있으면 실패(1), 바깥에 닿지 못해 확인하지 못한 것만 있으면 4로 끝납니다.
              받아들인 취약점은 scripts/pins-accepted.txt에 취약점 번호나 <경로>|<패키지>|<버전>을
              오늘부터 90일 안의 만료일, 근거와 함께 적습니다. 받아들인 것은 요약에 건수와 번호로 남습니다.
              --no-scan          이미지 취약점 검사를 하지 않습니다(새 버전만 봅니다)
              --summary <파일>   결과 표(마크다운)를 그 파일 끝에 덧붙입니다(GitHub Actions의 작업 요약)
              환경 변수 GITHUB_TOKEN이 있으면 GitHub API에 함께 보냅니다(익명 한도는 시간당 60번).""";

    private final @Nullable Lookup lookup;

    private final @Nullable ImageScan scan;

    private final @Nullable BuiltImageScan builtScan;

    private final Clock clock;

    /** 실제 출처로 만든다. */
    public CheckPinsCommand() {
        this(null, null, null, Clock.system(ZoneId.systemDefault()));
    }

    CheckPinsCommand(@Nullable Lookup lookup, @Nullable ImageScan scan, @Nullable BuiltImageScan builtScan,
            Clock clock) {
        this.lookup = lookup;
        this.scan = scan;
        this.builtScan = builtScan;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "check pins";
    }

    @Override
    public String summary() {
        return "Dependabot이 보지 못하는 고정 버전에 7일이 지난 새 버전·새 빌드·이미지 취약점이 있는지 알립니다(주 1회)";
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
        UPDATE("올릴 것"), REBUILT("새 빌드"), VULNERABLE("취약점"), EXPIRED("만료된 받아들임"), WAITING("기다림"), ACCEPTED(
                "받아들임"), UNCHECKED("확인 못함");

        final String label;

        Status(String label) {
            this.label = label;
        }

        boolean fails() {
            return this == UPDATE || this == REBUILT || this == VULNERABLE || this == EXPIRED;
        }
    }

    /** 결과 한 줄. */
    record Line(Status status, String names, String text) {
    }

    @Override
    public int run(Context context, List<String> args) {
        boolean scanImages = true;
        Path summaryFile = null;
        for (int index = 0; index < args.size(); index++) {
            String arg = args.get(index);
            if (arg.equals("--no-scan")) {
                scanImages = false;
            } else if (arg.equals("--summary") && index + 1 < args.size()) {
                summaryFile = context.cwd()
                        .resolve(args.get(++index));
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        Path root = context.root();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, clock.getZone());
        List<Pin> pins = new ArrayList<>();
        List<AcceptedList.Entry> accepted;
        try {
            for (PinList.Row row : PinList.read(root.resolve(PinList.FILE))) {
                pins.add(PinList.resolve(root, row));
            }
            accepted = AcceptedList.read(root.resolve(AcceptedList.FILE), today);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw DevToolException.fail("고정 버전 목록을 읽지 못했습니다: " + e.getMessage());
        }
        Lookup source = lookup != null ? lookup : new Sources(Http.system(), context.env("GITHUB_TOKEN"));

        ZoneId zone = clock.getZone();
        List<Line> lines = new ArrayList<>();
        Set<String> waitingNames = new HashSet<>();
        int upToDate = 0;
        context.out()
                .println("== 새 버전 (" + pins.size() + "자리)");
        context.out()
                .flush();
        for (List<Pin> group : PinList.group(pins)
                .values()) {
            List<Line> found = versions(group, source, now, zone);
            if (found.isEmpty()) {
                upToDate += group.size();
            }
            if (found.stream()
                    .anyMatch(line -> line.status() == Status.WAITING)) {
                for (Pin pin : group) {
                    waitingNames.add(pin.row()
                            .name());
                }
            }
            print(context, found);
            lines.addAll(found);
        }

        Set<String> names = new HashSet<>();
        for (Pin pin : pins) {
            names.add(pin.row()
                    .name());
        }
        List<Line> acceptedLines = new ArrayList<>();
        for (AcceptedList.Entry entry : accepted) {
            if (!names.contains(entry.name())) {
                acceptedLines.add(new Line(Status.EXPIRED, entry.name(), AcceptedList.FILE + "의 이름이 " + PinList.FILE
                        + "에 없습니다(" + entry.id() + ")"));
            } else if (!entry.active(today)) {
                acceptedLines.add(new Line(Status.EXPIRED, entry.name(), entry.id() + "를 받아들인 기간(" + entry.until()
                        + "까지)이 지났습니다. 다시 보고 지우거나 날짜를 옮기세요"));
            }
        }

        Map<AcceptedList.Entry, List<String>> used = new LinkedHashMap<>();
        if (scanImages) {
            context.out()
                    .println("\n== 이미지 취약점 (고칠 수 있는 HIGH 이상, linux/amd64)");
            context.out()
                    .flush();
            ImageScan scanner = scan != null ? scan : ImageScan.trivy();
            BuiltImageScan builtScanner = builtScan != null
                    ? builtScan
                    : BuiltImageScan.podman(Containers.podman());
            Map<String, List<Pin>> images = new LinkedHashMap<>();
            for (Pin pin : pins) {
                if (pin.row()
                        .scanBuilt()) {
                    ImageScan built = reference -> builtScanner.scan(root.resolve(pin.row()
                            .file()), root.resolve("build/check-pins"));
                    List<Line> found = vulnerabilities(pin.value(), List.of(pin), built, accepted, today, waitingNames,
                            used);
                    print(context, found);
                    lines.addAll(found);
                } else if (pin.digest() != null) {
                    images.computeIfAbsent(pin.source() + "@" + pin.digest(), key -> new ArrayList<>())
                            .add(pin);
                }
            }
            for (Map.Entry<String, List<Pin>> image : images.entrySet()) {
                List<Line> found = vulnerabilities(image.getKey(), image.getValue(), scanner, accepted, today,
                        waitingNames, used);
                print(context, found);
                lines.addAll(found);
            }
        }
        print(context, acceptedLines);
        lines.addAll(acceptedLines);

        return finish(context, lines, used, upToDate, pins.size(), scanImages, summaryFile);
    }

    /** 출처와 버전이 같은 줄들({@link PinList#group})의 새 버전·새 빌드. 7일이 안 된 것은 기다림으로 적고, 새것이 없으면 빈 목록. */
    static List<Line> versions(List<Pin> group, Lookup source, Instant now, ZoneId zone) {
        Pin pin = group.get(0);
        String names = names(group);
        List<Line> found = new ArrayList<>();
        try {
            Verdict verdict = Judge.judge(pin.version(), pin.allowed(), source.releases(pin), now);
            if (verdict.ready() != null) {
                found.add(new Line(Status.UPDATE, names, pin.version() + " → " + verdict.ready()
                        .version() + released(verdict.ready(), zone)));
            }
            if (verdict.waiting() != null) {
                Release waiting = verdict.waiting();
                Instant released = waiting.released();
                found.add(new Line(Status.WAITING, names,
                        waiting.version() + (released == null
                                ? " (배포일을 알 수 없어 기다림으로 둡니다)"
                                : " (" + day(released, zone) + " 배포, " + day(Judge.until(released), zone) + "부터)")));
            }
            if (pin.digest() != null && pin.row()
                    .rebuilds()) {
                Lookup.Build build = source.build(pin);
                if (build != null && !build.digest()
                        .isEmpty() && !build.digest()
                                .equals(pin.digest())) {
                    Instant pushed = build.pushed();
                    String text = "같은 태그 " + pin.version() + "의 새 빌드 " + build.digest() + (pushed == null
                            ? ""
                            : " (" + day(pushed, zone) + " push)");
                    if (Judge.waited(pushed, now)) {
                        found.add(new Line(Status.REBUILT, names, text));
                    } else {
                        found.add(new Line(Status.WAITING, names, text + (pushed == null
                                ? ", push한 날을 알 수 없어 기다림으로 둡니다"
                                : ", " + day(Judge.until(pushed), zone) + "부터")));
                    }
                }
            }
        } catch (Http.Unreachable e) {
            found.add(new Line(Status.UNCHECKED, names, String.valueOf(e.getMessage())));
        }
        return found;
    }

    /** 이미지 하나의 취약점. 받아들인 것은 받아들임으로, 그 밖은 취약점으로 적는다. 받아들인 취약점의 번호는 {@code used}에 받아들인 목록의 줄별로 모은다. */
    static List<Line> vulnerabilities(String reference, List<Pin> group, ImageScan scanner,
            List<AcceptedList.Entry> accepted, LocalDate today, Set<String> waiting,
            Map<AcceptedList.Entry, List<String>> used) {
        String names = names(group);
        List<Line> found = new ArrayList<>();
        List<ImageScan.Finding> findings;
        try {
            findings = scanner.scan(reference);
        } catch (Http.Unreachable e) {
            return List.of(new Line(Status.UNCHECKED, names, String.valueOf(e.getMessage())));
        }
        for (ImageScan.Finding finding : findings) {
            AcceptedList.Entry entry = null;
            for (AcceptedList.Entry candidate : accepted) {
                if (candidate.matches(finding) && candidate.active(today)
                        && group.stream()
                                .anyMatch(pin -> pin.row()
                                        .name()
                                        .equals(candidate.name()))) {
                    entry = candidate;
                    break;
                }
            }
            String text = finding.id() + " " + finding.severity() + " " + finding.pkg() + " " + finding.installed()
                    + " → " + finding.fixed() + (finding.target()
                            .isEmpty() ? "" : " [" + finding.target() + "]");
            if (entry != null) {
                used.computeIfAbsent(entry, key -> new ArrayList<>())
                        .add(finding.id());
                found.add(
                        new Line(Status.ACCEPTED, names, text + " (" + entry.until() + "까지: " + entry.reason() + ")"));
            } else {
                found.add(new Line(Status.VULNERABLE, names, text));
            }
        }
        boolean vulnerable = found.stream()
                .anyMatch(line -> line.status() == Status.VULNERABLE);
        boolean newerWaiting = group.stream()
                .anyMatch(pin -> waiting.contains(pin.row()
                        .name()));
        if (vulnerable && newerWaiting) {
            // 이미지마다 한 번만 적는다
            found.add(new Line(Status.WAITING, names,
                    "7일이 안 된 새 버전이 있습니다: 위 취약점 가운데 공개된 HIGH 이상을 고치는 버전이면 기다리지 않고 올릴 수 있습니다(근거를 남깁니다)"));
        }
        return found;
    }

    private static int finish(Context context, List<Line> lines, Map<AcceptedList.Entry, List<String>> used,
            int upToDate, int total, boolean scanned, @Nullable Path summaryFile) {
        Map<Status, Integer> counts = new LinkedHashMap<>();
        for (Status status : Status.values()) {
            counts.put(status, 0);
        }
        for (Line line : lines) {
            counts.merge(line.status(), 1, Integer::sum);
        }
        StringBuilder counted = new StringBuilder("최신 " + upToDate + "/" + total + "자리");
        for (Map.Entry<Status, Integer> count : counts.entrySet()) {
            if (count.getValue() > 0) {
                counted.append(", ")
                        .append(count.getKey().label)
                        .append(' ')
                        .append(count.getValue());
            }
        }
        if (!scanned) {
            counted.append(", 이미지 취약점은 보지 않음(--no-scan)");
        }
        boolean failed = lines.stream()
                .anyMatch(line -> line.status()
                        .fails());
        boolean unchecked = counts.getOrDefault(Status.UNCHECKED, 0) > 0;
        String verdict = failed
                ? "실패: 새 버전으로 바꾸거나 고칠 것이 있습니다. 고정 값(태그·다이제스트·주석의 날짜)을 바꾸는 PR을 여세요"
                : unchecked ? "확인하지 못한 것이 있습니다(바깥에 닿지 못함). 다시 돌리세요" : "통과: 올릴 것이 없습니다";
        context.out()
                .println("\n== check pins 요약");
        context.out()
                .println(counted);
        List<String> acceptedSummary = acceptedSummary(used);
        for (String line : acceptedSummary) {
            context.out()
                    .println(line);
        }
        context.out()
                .println(verdict);
        context.out()
                .flush();
        if (summaryFile != null) {
            writeSummary(summaryFile, lines, counted + (acceptedSummary.isEmpty()
                    ? ""
                    : "\n\n" + String.join("\n", acceptedSummary)), verdict);
        }
        return failed ? Exit.FAIL : unchecked ? Exit.ENVIRONMENT : Exit.OK;
    }

    /**
     * 받아들여 실패로 세지 않은 취약점을 목록 줄마다 묶어 적는다. 경로 단위로 받아들이면 그 파일의 새 취약점도 조용히 받아들이므로 요약에서 건수와 번호를 늘 보인다.
     */
    static List<String> acceptedSummary(Map<AcceptedList.Entry, List<String>> used) {
        if (used.isEmpty()) {
            return List.of();
        }
        int total = 0;
        for (List<String> ids : used.values()) {
            total += ids.size();
        }
        List<String> summary = new ArrayList<>();
        summary.add("받아들인 취약점 " + total + "건(" + AcceptedList.FILE + ", 만료일에 다시 봅니다):");
        for (Map.Entry<AcceptedList.Entry, List<String>> item : used.entrySet()) {
            AcceptedList.Entry entry = item.getKey();
            summary.add("  - " + entry.name() + " " + entry.id() + " (" + entry.until() + "까지) " + item.getValue()
                    .size() + "건: " + String.join(", ", item.getValue()));
        }
        return summary;
    }

    /** 마크다운 요약을 파일 끝에 덧붙인다. */
    static void writeSummary(Path file, List<Line> lines, String counted, String verdict) {
        StringBuilder text = new StringBuilder("## 고정 버전 점검\n\n").append(verdict)
                .append("\n\n")
                .append(counted)
                .append("\n\n");
        if (!lines.isEmpty()) {
            text.append("| 구분 | 이름 | 내용 |\n| --- | --- | --- |\n");
            for (Line line : lines) {
                text.append("| ")
                        .append(line.status().label)
                        .append(" | ")
                        .append(cell(line.names()))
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

    private static void print(Context context, List<Line> lines) {
        for (Line line : lines) {
            context.out()
                    .println("  [" + line.status().label + "] " + line.names() + ": " + line.text());
        }
        context.out()
                .flush();
    }

    private static String names(List<Pin> group) {
        List<String> names = new ArrayList<>();
        for (Pin pin : group) {
            names.add(pin.row()
                    .name());
        }
        return String.join(", ", names);
    }

    private static String released(Release release, ZoneId zone) {
        Instant released = release.released();
        return released == null ? "" : " (" + day(released, zone) + " 배포)";
    }

    private static String day(Instant instant, ZoneId zone) {
        return LocalDate.ofInstant(instant, zone)
                .toString();
    }
}
