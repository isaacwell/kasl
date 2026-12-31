package dev.isaacwell.kasl.devtools.release;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckSteps;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckTools;
import dev.isaacwell.kasl.devtools.core.codecheck.MigrationMarks;
import dev.isaacwell.kasl.devtools.core.codecheck.PinnedTool;
import dev.isaacwell.kasl.devtools.core.codecheck.SemgrepStep;
import dev.isaacwell.kasl.devtools.core.codecheck.SquawkSamples;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolLaunch;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolMode;
import dev.isaacwell.kasl.devtools.core.codecheck.TreeCopy;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 사이트의 정적 분석 검사. 명령({@code check code}, {@link SiteScan})은 {@link #run}을 부르기만 한다.
 *
 * <ul>
 * <li>semgrep(KASL 규칙만, 예외는 그 줄의 예외 주석), shellcheck, hadolint, actionlint·zizmor({@code .github/workflows}와
 * {@code .forgejo/workflows}의 워크플로 전부: {@code kaslCi}와 관계없이 있는 파일을 본다. 사이트가 직접 쓴 워크플로도 같은 기준이다), squawk(스키마 변경 SQL).
 * <li>지금 트리의 복사본을 본다({@code build/}·{@code node_modules}·git이 무시하는 파일은 보지 않는다).
 * <li>도구는 고정 버전({@code kasl/check-images.env})이고, 개발 PC와 CI가 도구를 가져오는 방식은 {@link ToolMode}가 정한다. 준비하지 못한 도구는 개발 PC에서
 * 건너뛴 검사로 적고, {@code --strict}와 CI에서는 실패다.
 * <li>단계마다 {@code == <도구>} 줄을 찍는다. 하나가 실패해도 끝까지 돈다.
 * </ul>
 */
public final class SiteCodeCheck {

    private SiteCodeCheck() {
    }

    /** 이 검사의 진행(방식은 환경 변수로 정한다). */
    public static CheckSteps steps(PrintStream out, Map<String, String> env, boolean requireTools) {
        return new CheckSteps(out, ToolMode.site(env), requireTools);
    }

    /**
     * 검사한다.
     *
     * @param root
     *            사이트 저장소 루트
     * @param err
     *            사이트가 squawk 설정을 덮어쓸 때의 경고를 찍을 곳
     * @return 종료 코드(통과 0, 실패 1, 건너뛴 검사만 있으면 77)
     */
    public static int run(Path root, CheckSteps steps, PrintStream err) {
        Path work = FileOps.tempDir(root.resolve("build/kasl-check-code"), "run-");
        try {
            List<String> files = TreeCopy.copy(root, work.resolve("tree"));
            Path tree = work.resolve("tree");
            EnvFile pins = CheckTools.bundled();

            steps.begin("semgrep");
            ReleaseResources.extract(ReleaseResources.SEMGREP, work.resolve("rules.yml"));
            SemgrepStep.run(steps, "semgrep", CheckTools.semgrep(pins), work, "tree", "rules.yml", files,
                    ReleaseResources.text(ReleaseResources.SEMGREP), List.of());

            List<String> shellFiles = SiteScan.shellFiles(tree, files);
            if (!shellFiles.isEmpty()) {
                step(steps, "shellcheck", CheckTools.shellcheck(pins), work, List.of("--external-sources"), shellFiles);
            }
            List<String> containerFiles = matching(files, "Containerfile", "Dockerfile");
            if (!containerFiles.isEmpty()) {
                step(steps, "hadolint", CheckTools.hadolint(pins), work, List.of("--no-color"), containerFiles);
            }
            List<String> allWorkflows = new ArrayList<>();
            for (WorkflowGroup group : workflowGroups(tree, files)) {
                step(steps, "actionlint (" + group.folder() + ")", CheckTools.actionlint(pins), work, group.options(),
                        group.files());
                allWorkflows.addAll(group.files());
            }
            if (!allWorkflows.isEmpty()) {
                step(steps, "zizmor", CheckTools.zizmor(pins), work, List.of("--offline"), allWorkflows);
            }
            // 스키마 변경 SQL: 첫 줄에 "-- kasl:maintenance-required"를 적은 파일은 사이트를 멈추고 적용하겠다고 선언한 것이라 보지 않는다
            List<String> sql = new ArrayList<>();
            for (String file : files) {
                if (file.startsWith("backend/src/main/resources/db/site/") && file.endsWith(".sql")) {
                    sql.add(file);
                }
            }
            boolean blueGreen = SiteScan.blueGreen(tree);
            checkMarks(steps, tree, sql, blueGreen);
            List<String> migrations = SiteScan.migrations(tree, sql);
            if (!migrations.isEmpty()) {
                ReleaseResources.Choice config = ReleaseResources.choose(tree, ".squawk.toml", ReleaseResources.SQUAWK,
                        work.resolve("squawk"), err);
                String configFile = config.path()
                        .toAbsolutePath()
                        .toString();
                step(steps, "squawk", CheckTools.squawk(pins), work, List.of("--config", configFile), migrations);
                if (blueGreen && config.site()) {
                    checkSiteSquawkConfig(steps, CheckTools.squawk(pins), work, configFile);
                }
            }
            return steps.exit();
        } finally {
            FileOps.deleteRecursively(work);
        }
    }

    /** 스키마 변경 파일의 표시: squawk의 무시 주석은 실패, 무중단 배포를 선택한 사이트에는 점검 모드로 배포될 파일을 알린다. */
    static void checkMarks(CheckSteps steps, Path tree, List<String> sql, boolean blueGreen) {
        List<String> ignoring = SiteScan.ignoringSquawk(tree, sql);
        List<String> undeclared = blueGreen ? SiteScan.undeclared(tree, sql) : List.of();
        if (ignoring.isEmpty() && undeclared.isEmpty()) {
            return;
        }
        steps.begin("스키마 변경 파일의 표시");
        for (String file : ignoring) {
            steps.fail(file + ": squawk의 무시 주석(squawk-ignore)을 사용할 수 없습니다. 규칙에 걸리는 변경이 꼭 필요하면 주석을 삭제하고 첫 줄에 "
                    + MigrationMarks.MAINTENANCE + " 를 작성하세요(점검 모드로 배포합니다)");
        }
        for (String file : undeclared) {
            steps.out()
                    .println(GuideText
                            .fold("알림: " + file + ": 이 파일이 포함된 배포는 점검 모드로 실행됩니다. 적용한 뒤에도 이전 버전의 앱이 함께 동작하면 첫 줄에 "
                                    + MigrationMarks.COMPATIBLE + " <이유> 를 작성하세요. 이미 배포한 파일은 수정하지 마세요"));
        }
    }

    /** 사이트가 덮어쓴 squawk 설정이 이전 앱과 함께 동작할 수 없는 변경의 규칙을 제외하지 않았는지 견본으로 확인한다(무중단 배포를 선택한 사이트만). */
    private static void checkSiteSquawkConfig(CheckSteps steps, PinnedTool tool, Path work, String configFile) {
        steps.begin("squawk 설정(.squawk.toml)");
        ToolLaunch launch = steps.launch("squawk 설정", tool, work, "squawk-samples");
        if (launch == null) {
            return;
        }
        List<String> args = new ArrayList<>(List.of("--config", configFile));
        args.addAll(SquawkSamples.OPTIONS);
        args.addAll(SquawkSamples.write(work.resolve("squawk-samples"), SquawkSamples.incompatible()));
        ProcResult result = launch.proc(args, Map.of())
                .capture()
                .mergeStderr()
                .timeout(CheckSteps.STEP_TIMEOUT)
                .run();
        List<String> missed = SquawkSamples.missed(SquawkSamples.incompatible(), result.stdout());
        if (!missed.isEmpty()) {
            steps.fail(".squawk.toml이 무중단 배포에 필요한 규칙을 제외했습니다: " + String.join(", ", missed)
                    + ". 이 규칙들을 다시 활성화하고, 필요한 변경은 첫 줄에 " + MigrationMarks.MAINTENANCE + " 를 작성하세요");
        }
    }

    /**
     * actionlint를 한 번 부를 워크플로 묶음.
     *
     * @param folder
     *            워크플로가 든 플랫폼 폴더({@code .github}, {@code .forgejo})
     * @param options
     *            설정 파일 옵션(있으면 {@code -config-file <파일>})
     * @param files
     *            워크플로 파일(트리에 대한 경로)
     */
    record WorkflowGroup(String folder, List<String> options, List<String> files) {
    }

    /**
     * 플랫폼 폴더마다의 워크플로와 actionlint 설정. 설정은 그 폴더의 {@code actionlint.yaml}(또는 {@code .yml})이 있으면 {@code -config-file}로
     * 고정한다: 복사본에는 {@code .git}이 없어 actionlint가 설정을 찾아 위로 올라가지 않게 한다. Forgejo의 설정은 직접 둔 러너의 라벨을 등록한다.
     */
    static List<WorkflowGroup> workflowGroups(Path tree, List<String> files) {
        List<WorkflowGroup> groups = new ArrayList<>();
        for (String folder : List.of(".github", ".forgejo")) {
            List<String> workflows = new ArrayList<>();
            for (String file : files) {
                if (file.startsWith(folder + "/workflows/") && (file.endsWith(".yml") || file.endsWith(".yaml"))) {
                    workflows.add(file);
                }
            }
            if (workflows.isEmpty()) {
                continue;
            }
            List<String> options = List.of();
            for (String name : List.of("actionlint.yaml", "actionlint.yml")) {
                String config = folder + "/" + name;
                if (files.contains(config) && Files.isRegularFile(tree.resolve(config))) {
                    options = List.of("-config-file", config);
                    break;
                }
            }
            groups.add(new WorkflowGroup(folder, options, workflows));
        }
        return groups;
    }

    private static void step(CheckSteps steps, String name, PinnedTool tool,
            Path work, List<String> options, List<String> files) {
        steps.begin(name);
        ToolLaunch launch = steps.launch(name, tool, work, "tree");
        if (launch == null) {
            return;
        }
        List<String> args = new ArrayList<>(options);
        args.addAll(TreeCopy.fileArgs(files));
        steps.run(name, launch, args, Map.of());
    }

    /** 이름이 그것인 파일. */
    static List<String> matching(List<String> files, String... names) {
        List<String> found = new ArrayList<>();
        for (String file : files) {
            String name = file.substring(file.lastIndexOf('/') + 1);
            for (String wanted : names) {
                if (name.equals(wanted)) {
                    found.add(file);
                }
            }
        }
        return found;
    }
}
