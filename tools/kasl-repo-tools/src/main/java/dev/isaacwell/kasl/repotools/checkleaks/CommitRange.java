package dev.isaacwell.kasl.repotools.checkleaks;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * {@code check leaks --commits <범위>}의 커밋 범위(예: {@code origin/main..HEAD}). 공개 저장소에서는 push한 커밋이 이력째 공개되므로 지금 트리만이 아니라 범위
 * 안의 커밋도 본다. 범위는 이 PC의 git으로 커밋 해시({@code <해시>}, {@code ^<해시>})로 풀어 gitleaks 컨테이너와 경로 검사가 같은 커밋을 보게 한다.
 */
final class CommitRange {

    /** 풀린 범위의 한 줄: 커밋 해시, 또는 앞에 {@code ^}를 붙인 뺄 커밋. */
    private static final Pattern REV = Pattern.compile("\\^?[0-9a-f]{40}(?:[0-9a-f]{24})?");

    private CommitRange() {
    }

    /**
     * 명령줄에서 받은 범위의 형식을 본다. 빈칸이 없어야 하고(gitleaks가 빈칸으로 나눈다) {@code -}로 시작하지 않아야 한다(git 옵션으로 읽히지 않게).
     *
     * @return 문제가 없으면 null, 있으면 그 이유
     */
    static @Nullable String problem(String range) {
        if (range.isEmpty()) {
            return "범위가 비어 있습니다";
        }
        if (range.startsWith("-")) {
            return "범위는 -로 시작할 수 없습니다";
        }
        if (range.codePoints()
                .anyMatch(Character::isWhitespace)) {
            return "범위에 빈칸을 넣을 수 없습니다";
        }
        return null;
    }

    /**
     * 범위를 커밋 해시로 푼다({@code git rev-parse <범위> --}).
     *
     * @return {@code <해시>}, {@code ^<해시>} 줄
     * @throws DevToolException
     *             풀지 못하면(없는 커밋, 얕은 복제에 없는 커밋)
     */
    static List<String> resolve(Path root, String range) {
        String problem = problem(range);
        if (problem != null) {
            throw DevToolException.fail("커밋 범위를 읽을 수 없습니다: " + problem);
        }
        ProcResult result = git(root, "rev-parse", range, "--");
        if (!result.ok()) {
            throw DevToolException.fail("커밋 범위를 풀지 못했습니다(" + range + "): " + result.stderr()
                    .strip() + ". 얕은 복제면 범위의 커밋을 받아 오세요(CI는 fetch-depth: 0)");
        }
        List<String> revs = new ArrayList<>();
        for (String line : result.stdout()
                .split("\n", -1)) {
            String rev = line.strip();
            if (rev.isEmpty() || rev.equals("--")) {
                continue;
            }
            if (!REV.matcher(rev)
                    .matches()) {
                throw DevToolException.fail("커밋 범위를 풀지 못했습니다(" + range + "): 커밋 해시가 아닌 줄이 나왔습니다");
            }
            revs.add(rev);
        }
        if (revs.stream()
                .noneMatch(rev -> !rev.startsWith("^"))) {
            throw DevToolException.fail("커밋 범위를 풀지 못했습니다(" + range + "): 포함할 커밋이 없습니다");
        }
        return List.copyOf(revs);
    }

    /**
     * 범위 안의 커밋이 더하거나 고치거나 지운 파일. 이름을 바꾼 파일은 옛 이름과 새 이름 둘 다 낸다({@code --no-renames}). 합친 커밋 자체의 차이는 보지 않는다: 합쳐진 커밋들이 범위에
     * 함께 들어 있다.
     */
    static List<String> touchedFiles(Path root, List<String> revs) {
        List<String> command = new ArrayList<>(List.of("log", "--no-renames", "--format=", "--name-only", "-z"));
        command.addAll(revs);
        command.add("--");
        ProcResult result = git(root, command.toArray(String[]::new));
        if (!result.ok()) {
            throw DevToolException.fail("커밋 범위의 파일 목록을 얻지 못했습니다(git log): " + result.stderr()
                    .strip());
        }
        List<String> names = new ArrayList<>();
        for (String name : result.stdout()
                .split("\0", -1)) {
            String stripped = name.strip();
            if (!stripped.isEmpty()) {
                names.add(stripped);
            }
        }
        return names;
    }

    /**
     * gitleaks가 범위에서 봐야 하는 커밋 수. 이 수와 gitleaks가 알린 수가 다르면 보지 못한 커밋이 있다.
     *
     * <p>
     * gitleaks는 {@code git log -p -U0}의 차이를 읽어 센다(v8.30에서 확인). 그래서 합친 커밋이 아니고, 통째로 지운 파일이 아닌 파일에 글자 차이(줄 수가 0보다 큰 것)가
     * 하나라도 있는 커밋만 센다. 그림만 바꾼 커밋, 이름만 바꾼 커밋, 파일을 통째로 지우기만 한 커밋, 빈 커밋은 세지 않는다.
     */
    static long expectedCommits(Path root, List<String> revs) {
        List<String> command = new ArrayList<>(
                List.of("log", "--no-merges", "--find-renames", "--raw", "--numstat", "--format=tformat:@"));
        command.addAll(revs);
        command.add("--");
        ProcResult result = git(root, command.toArray(String[]::new));
        if (!result.ok()) {
            throw DevToolException.fail("커밋 범위의 커밋 수를 얻지 못했습니다(git log): " + result.stderr()
                    .strip());
        }
        long count = 0;
        boolean counted = false;
        Set<String> deleted = new HashSet<>();
        for (String line : result.stdout()
                .split("\n", -1)) {
            if (line.equals("@")) {
                count += counted ? 1 : 0;
                counted = false;
                deleted.clear();
                continue;
            }
            String[] parts = line.split("\t", 3);
            if (line.startsWith(":")) {
                // 바뀐 상태 줄: ":<옛 모드> <새 모드> <옛 해시> <새 해시> <상태>\t<경로>"
                if (parts.length >= 2 && parts[0].endsWith(" D")) {
                    deleted.add(parts[1]);
                }
                continue;
            }
            if (parts.length == 3 && parts[0].matches("[0-9]+") && parts[1].matches("[0-9]+")
                    && Long.parseLong(parts[0]) + Long.parseLong(parts[1]) > 0 && !deleted.contains(parts[2])) {
                counted = true;
            }
        }
        return count + (counted ? 1 : 0);
    }

    private static ProcResult git(Path root, String... args) {
        Path git = Tools.find("git")
                .orElseThrow(() -> DevToolException.fail("git이 설치되어 있지 않습니다"));
        List<String> command = new ArrayList<>(List.of(git.toString(), "-C", root.toString()));
        command.addAll(List.of(args));
        return Proc.of(command)
                .stdout(Sink.capture())
                .stderr(Sink.capture())
                .run();
    }
}
