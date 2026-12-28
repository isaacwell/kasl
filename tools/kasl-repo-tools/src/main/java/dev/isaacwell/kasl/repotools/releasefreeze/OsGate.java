package dev.isaacwell.kasl.repotools.releasefreeze;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.repotools.checkos.OsCheckLine;

/**
 * 마이너 릴리스의 OS 확인 조건. {@code release freeze}가 {@value OsCheckLine#RECORDS}에서 Windows·macOS의 마지막 {@code check os} 결과 줄을
 * 읽고, 그 커밋 뒤로 OS에 따라 달라지는 경로({@link #SENSITIVE_PATHS})가 바뀌지 않았는지 본다. 기록이 없거나, 커밋하지 않은 트리의 기록이거나, 그 뒤로 그 경로가 바뀌었으면 멈춘다.
 * 패치 릴리스는 보지 않는다.
 */
public final class OsGate {

    /**
     * OS에 따라 달라지는 경로. {@code /}로 끝나면 그 아래 전부, 아니면 그 파일이다. 경로를 바꾸면 {@code OsGateTest}가 모두 있는지 본다.
     * <ul>
     * <li>{@code tools/}: 개발용 명령, 새 사이트 생성기와 사이트 템플릿(사이트 실행 스크립트 {@code kasl}·{@code kasl.cmd}·{@code gradlew.bat}), 검사
     * 도구 목록({@code check-images.env})
     * <li>{@code infra/kasl-infra-tools/}: 운영자 명령(이 PC에서 도는 ssh·podman 호출)
     * <li>{@code backend/gradle-plugin/}: 빌드 규칙(프로세스 띄우기, 경로)
     * <li>실행 스크립트, Gradle 래퍼, Node 버전, 줄 끝 규칙, 운영 이미지 목록(검사 컨테이너가 받는 이미지)
     * </ul>
     */
    public static final List<String> SENSITIVE_PATHS = List.of("tools/", "infra/kasl-infra-tools/",
            "backend/gradle-plugin/", "kasl-repo", "kasl-repo.cmd", "gradlew", "gradlew.bat", "gradle/wrapper/",
            "frontend/.nvmrc", "frontend/scripts/", ".gitattributes", "infra/server/deploy/images.env");

    /** 확인을 요구하는 OS와 사람이 읽는 이름. */
    static final List<List<String>> REQUIRED = List.of(List.of(OsCheckLine.WINDOWS, "Windows"),
            List.of(OsCheckLine.MACOS, "macOS"));

    /** 알림에 보이는 바뀐 파일 수의 상한. */
    static final int SHOWN_CHANGES = 10;

    /** git에서 읽는 것. 테스트는 가짜를 넣는다. */
    public interface Git {

        /** 그 커밋에서 지금 커밋({@code HEAD})까지 바뀐 파일(저장소 루트 기준 경로). 그 커밋이 없으면 비어 있다. */
        Optional<List<String>> changedSince(String commit);
    }

    private OsGate() {
    }

    /** 그 경로가 OS에 따라 달라지는 경로인가. */
    static boolean sensitive(String path) {
        for (String entry : SENSITIVE_PATHS) {
            if (entry.endsWith("/") ? path.startsWith(entry) : path.equals(entry)) {
                return true;
            }
        }
        return false;
    }

    /** 실제 저장소로 확인한다. 문제가 없으면 빈 목록. */
    public static List<String> check(Path root) {
        Path records = root.resolve(OsCheckLine.RECORDS);
        List<String> lines;
        try {
            lines = Files.exists(records) ? Files.readAllLines(records, StandardCharsets.UTF_8) : List.of();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return problems(lines, commit -> changedSince(root, commit));
    }

    /**
     * 기록 파일의 줄로 확인한다. 문제가 없으면 빈 목록.
     *
     * @param lines
     *            기록 파일의 줄({@code #} 주석과 빈 줄은 건너뛴다)
     * @param git
     *            바뀐 파일을 읽는 것
     */
    static List<String> problems(List<String> lines, Git git) {
        List<String> problems = new ArrayList<>();
        List<OsCheckLine> records = new ArrayList<>();
        for (String line : lines) {
            String stripped = line.strip();
            if (stripped.isEmpty() || stripped.startsWith("#")) {
                continue;
            }
            Optional<OsCheckLine> record = OsCheckLine.parse(stripped);
            if (record.isEmpty()) {
                problems.add(OsCheckLine.RECORDS + "에 모양이 다른 줄이 있습니다(check os가 찍은 줄을 그대로 넣으세요): " + stripped);
            } else {
                records.add(record.get());
            }
        }
        for (List<String> os : REQUIRED) {
            OsCheckLine last = null;
            for (OsCheckLine record : records) {
                if (record.os()
                        .equals(os.getFirst())) {
                    last = record;
                }
            }
            String problem = problem(os.get(1), last, git);
            if (problem != null) {
                problems.add(problem);
            }
        }
        return List.copyOf(problems);
    }

    private static @Nullable String problem(String osName, @Nullable OsCheckLine last, Git git) {
        String rerun = " " + osName + " PC에서 ./kasl-repo check os를 돌려 통과한 결과 줄을 " + OsCheckLine.RECORDS + "에 더해 커밋하세요";
        if (last == null) {
            return osName + "의 OS 확인 기록이 없습니다." + rerun;
        }
        if (!last.committed()) {
            return osName + "의 마지막 기록이 커밋하지 않은 트리를 확인한 것입니다(commit=" + last.commit() + ")." + rerun;
        }
        Optional<List<String>> changed = git.changedSince(last.commit());
        if (changed.isEmpty()) {
            return osName + "의 마지막 기록의 커밋을 이 저장소에서 찾지 못했습니다(" + last.commit() + ")." + rerun;
        }
        List<String> touched = changed.get()
                .stream()
                .filter(OsGate::sensitive)
                .toList();
        if (touched.isEmpty()) {
            return null;
        }
        String shown = String.join(", ", touched.subList(0, Math.min(SHOWN_CHANGES, touched.size())))
                + (touched.size() > SHOWN_CHANGES ? " 외 " + (touched.size() - SHOWN_CHANGES) + "개" : "");
        return osName + "의 마지막 기록(" + last.date() + ", " + last.commit()
                .substring(0, 12) + ") 뒤로 OS에 따라 달라지는 파일 " + touched.size() + "개가 바뀌었습니다: " + shown + "." + rerun;
    }

    private static Optional<List<String>> changedSince(Path root, String commit) {
        ProcResult exists = git(root, "cat-file", "-e", commit + "^{commit}");
        if (!exists.ok()) {
            return Optional.empty();
        }
        ProcResult diff = git(root, "diff", "--name-only", "--no-renames", commit, "HEAD", "--");
        if (!diff.ok()) {
            return Optional.empty();
        }
        return Optional.of(diff.lines()
                .stream()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .toList());
    }

    private static ProcResult git(Path root, String... args) {
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString(), "-c", "core.quotepath=false"));
        command.addAll(List.of(args));
        return Proc.of(command)
                .capture()
                .stderr(Sink.discard())
                .run();
    }
}
