package dev.isaacwell.kasl.repotools.checklaws;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 릴리스의 법령 확인 조건. 마이너·패치 모두 본다: 패치만 내는 동안에도 법은 바뀐다. {@code release freeze}와 릴리스 워크플로({@code check laws --offline
 * --release})가 같은 판단을 쓴다. 네트워크를 쓰지 않는다.
 *
 * <ol>
 * <li>모든 자료에 원문을 대조한 날이 있고, 그날에서 {@value LawList#VALID_MONTHS}개월이 지나지 않았다
 * <li>시행일이 된 시행 예정이 남아 있지 않다
 * <li>{@value #CHANGELOG}의 그 버전 구역에 "{@value #SECTION}"이 있고, 그 안에 "{@value #BASE}"의 날짜가 있다
 * </ol>
 */
public final class LawGate {

    static final String CHANGELOG = "CHANGELOG.md";

    static final String SECTION = "### 법령 반영";

    static final String BASE = "법령 확인 기준일";

    private static final Pattern BASE_DATE = Pattern.compile(BASE + ": *(\\d{4}-\\d{2}-\\d{2})(?!\\d)");

    /** 시행일은 한국 날짜로 센다. CI의 시간대는 UTC다. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private LawGate() {
    }

    /** 실제 저장소를 오늘 날짜로 확인한다. 문제가 없으면 빈 목록. */
    public static List<String> check(Path root, String version) {
        return check(root, version, LocalDate.now(ZONE));
    }

    static List<String> check(Path root, String version, LocalDate today) {
        try {
            return problems(LawList.read(root), Files.readAllLines(root.resolve(CHANGELOG), StandardCharsets.UTF_8),
                    version, today);
        } catch (IllegalArgumentException e) {
            return List.of(String.valueOf(e.getMessage()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<String> problems(List<LawList.Row> rows, List<String> changelog, String version, LocalDate today) {
        List<String> problems = new ArrayList<>();
        for (LawList.Row row : rows) {
            LocalDate deadline = row.deadline();
            if (deadline == null) {
                problems.add(row.label() + ": 원문을 대조한 날이 없습니다. 원문을 대조하고 " + LawList.FILE + "의 checked를 적으세요");
            } else if (today.isAfter(deadline)) {
                problems.add(row.label() + ": 원문을 대조한 지 " + LawList.VALID_MONTHS + "개월이 지났습니다(대조한 날 " + row.checked()
                        + ", 기한 " + deadline + "). 원문을 다시 대조하고 checked를 고치세요");
            }
            for (LawList.Next next : row.nexts()) {
                if (inForce(next, today)) {
                    problems.add(passed(row, next));
                }
            }
        }
        List<String> section = section(changelog, version);
        if (section.isEmpty()) {
            problems.add(CHANGELOG + "의 " + version + " 구역에 \"" + SECTION + "\"이 없습니다. 반영한 법령 변경을 적고, 없으면 없다고 적으세요");
        } else if (section.stream()
                .noneMatch(LawGate::hasBaseDate)) {
            problems.add(CHANGELOG + "의 " + version + " 구역의 \"" + SECTION + "\"에 \"" + BASE + ": yyyy-MM-dd\"가 없습니다. "
                    + LawList.FILE + "에서 가장 오래된 checked를 적으세요");
        }
        return List.copyOf(problems);
    }

    /** 시행일이 됐는가. */
    static boolean inForce(LawList.Next next, LocalDate today) {
        return !today.isBefore(next.effective());
    }

    static String passed(LawList.Row row, LawList.Next next) {
        return row.label() + ": 시행 예정이던 변경이 " + next.effective() + "에 시행되었습니다. 할 일을 마치고 next 줄을 지우세요: " + next.todo();
    }

    /** 그 버전 구역의 "법령 반영" 절(제목 줄부터 다음 제목 앞까지). 없으면 빈 목록. */
    private static List<String> section(List<String> changelog, String version) {
        List<String> section = new ArrayList<>();
        boolean inVersion = false;
        boolean inSection = false;
        for (String line : changelog) {
            if (line.startsWith("## ")) {
                inVersion = line.equals("## " + version) || line.startsWith("## " + version + " ");
                inSection = false;
            } else if (line.startsWith("### ")) {
                inSection = inVersion && line.strip()
                        .equals(SECTION);
            }
            if (inSection) {
                section.add(line);
            }
        }
        return section;
    }

    /** 기준일 줄에 실제로 있는 날짜가 있는가. "릴리스할 때 적습니다" 같은 안내 글은 치지 않는다. */
    private static boolean hasBaseDate(String line) {
        Matcher matcher = BASE_DATE.matcher(line);
        if (!matcher.find()) {
            return false;
        }
        try {
            LocalDate.parse(matcher.group(1));
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
