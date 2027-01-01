package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.codecheck.MigrationMarks;

/**
 * 사이트의 {@code check code}·{@code check leaks} 명령. CI의 비밀 값 없는 작업에서 실행한다. 검사는 {@link SiteCodeCheck}(semgrep, shellcheck,
 * hadolint, actionlint, zizmor, squawk)와 {@link SiteLeaksCheck}(gitleaks)가 한다.
 *
 * <ul>
 * <li>도구는 고정 버전({@code kasl/check-images.env})이다: 이 PC에 같은 버전이 있으면 그것을, 없으면 고정 이미지 컨테이너(또는 uvx, 공식 릴리스)를 쓴다. CI
 * ({@code CI=true})는 컨테이너 없이 같은 버전의 도구를 쓰거나 받는다.
 * <li>준비하지 못한 도구는 개발 PC에서 건너뛴 검사로 적고(종료 코드 77), {@code --strict}와 CI에서는 실패다(1).
 * <li>단계마다 {@code == <도구>} 줄을 찍고 돌린다. 하나라도 실패하면 끝까지 돈 뒤 1로 끝난다.
 * </ul>
 */
public final class SiteScan implements CommandAction {

    static final String CODE = "code";

    static final String LEAKS = "leaks";

    static final String STRICT = "--strict";

    static final String CODE_USAGE = """
            사용법: ./kasl check code [--strict]
              정적 분석(semgrep, shellcheck, hadolint, actionlint, zizmor, squawk)을 실행합니다. 도구는 고정 버전을 사용합니다(이 PC에 같은 버전이 없으면
              고정 이미지나 uv로 받습니다). 준비하지 못한 도구는 건너뛴 검사로 기록하고, --strict와 CI(CI=true)에서는 실패합니다""";

    static final String LEAKS_USAGE = """
            사용법: ./kasl check leaks [--strict]
              git 기록 전체에서 비밀 값 유출을 찾습니다(gitleaks, 고정 버전). 도구를 준비하지 못하면 건너뛴 검사로 기록하고, --strict와 CI(CI=true)에서는
              실패합니다""";

    private static final Pattern SHEBANG = Pattern.compile("^#!.*\\b(ba)?sh\\b");

    /** 등록할 경로: {@code check leaks}, {@code check code}. 무엇을 검사할지는 고정 인자로 넘긴다. */
    public static List<Command> commands() {
        SiteScan scan = new SiteScan();
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        return List.of(
                new Alias("check leaks", scan, List.of(LEAKS), "git 기록에서 비밀 값 유출을 찾습니다(gitleaks)", LEAKS_USAGE,
                        Section.CHECK, site),
                new Alias("check code", scan, List.of(CODE),
                        "정적 분석을 실행합니다(semgrep, shellcheck, hadolint, actionlint, zizmor, squawk)", CODE_USAGE,
                        Section.CHECK, site));
    }

    @Override
    public int run(Context context, List<String> args) {
        String target = args.isEmpty() ? "" : args.getFirst();
        List<String> rest = args.isEmpty() ? List.of() : args.subList(1, args.size());
        return switch (target) {
            case CODE -> code(context, strict(rest, CODE_USAGE));
            case LEAKS -> leaks(context, strict(rest, LEAKS_USAGE));
            default -> throw DevToolException.usage(CODE_USAGE + "\n" + LEAKS_USAGE);
        };
    }

    private static boolean strict(List<String> args, String usage) {
        if (args.isEmpty()) {
            return false;
        }
        if (args.size() == 1 && args.getFirst()
                .equals(STRICT)) {
            return true;
        }
        throw DevToolException.usage(usage);
    }

    /**
     * gitleaks로 git 기록 전체를 본다.
     *
     * @param strict
     *            준비하지 못한 도구를 실패로 볼지
     * @return 종료 코드(통과 0, 실패 1, 건너뛴 검사만 있으면 77)
     */
    public static int leaks(Context context, boolean strict) {
        return SiteLeaksCheck.run(context.root(), SiteCodeCheck.steps(context.out(), context.env(), strict));
    }

    /**
     * 정적 분석 도구를 차례로 돌린다.
     *
     * @param strict
     *            준비하지 못한 도구를 실패로 볼지
     * @return 종료 코드(통과 0, 실패 1, 건너뛴 검사만 있으면 77)
     */
    public static int code(Context context, boolean strict) {
        return SiteCodeCheck.run(context.root(), SiteCodeCheck.steps(context.out(), context.env(), strict),
                context.err());
    }

    /** 셸 스크립트: {@code *.sh}이거나 첫 64바이트에 {@code #!…sh}/{@code #!…bash} 줄이 있는 파일. 없는 파일(지운 채 커밋하지 않은 것)은 뺀다. */
    static List<String> shellFiles(Path root, List<String> tracked) {
        List<String> found = new ArrayList<>();
        for (String file : tracked) {
            Path path = root.resolve(file);
            if (!Files.isRegularFile(path)) {
                continue;
            }
            if (file.endsWith(".sh") || hasShellShebang(path)) {
                found.add(file);
            }
        }
        return found;
    }

    private static boolean hasShellShebang(Path file) {
        byte[] head;
        try (InputStream in = Files.newInputStream(file)) {
            head = in.readNBytes(64);
        } catch (IOException e) {
            return false;
        }
        for (String line : new String(head, StandardCharsets.UTF_8).split("\n", -1)) {
            if (SHEBANG.matcher(line)
                    .find()) {
                return true;
            }
        }
        return false;
    }

    /** 첫 줄이 점검 표시가 아닌 스키마 변경 파일. */
    static List<String> migrations(Path root, List<String> files) {
        List<String> found = new ArrayList<>();
        for (String file : files) {
            if (!MigrationMarks.maintenance(MigrationMarks.read(root.resolve(file)))) {
                found.add(file);
            }
        }
        return found;
    }

    /** squawk의 무시 주석이 있는 스키마 변경 파일. */
    static List<String> ignoringSquawk(Path root, List<String> files) {
        return files.stream()
                .filter(file -> MigrationMarks.ignoresSquawk(MigrationMarks.read(root.resolve(file))))
                .toList();
    }

    /** 점검 표시도, 이전 앱과 함께 동작한다는 표시도 없는 스키마 변경 파일. 무중단 배포가 거부하고 점검 모드로만 배포할 수 있다. */
    static List<String> undeclared(Path root, List<String> files) {
        return files.stream()
                .filter(file -> {
                    String sql = MigrationMarks.read(root.resolve(file));
                    return !MigrationMarks.maintenance(sql) && !MigrationMarks.compatible(sql);
                })
                .toList();
    }

    /** {@code deploy/site.conf}가 무중단 배포({@code DEPLOY_STRATEGY=blue-green})를 선택했는가. 권장 인프라를 사용하지 않아 파일이 없으면 아니다. */
    static boolean blueGreen(Path root) {
        return EnvFile.readIfExists(root.resolve("deploy/site.conf"))
                .getOrDefault("DEPLOY_STRATEGY", "")
                .replace("\"", "")
                .strip()
                .equals("blue-green");
    }
}
