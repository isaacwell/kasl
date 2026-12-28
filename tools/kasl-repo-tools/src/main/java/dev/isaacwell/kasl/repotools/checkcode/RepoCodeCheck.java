package dev.isaacwell.kasl.repotools.checkcode;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckSteps;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckTools;
import dev.isaacwell.kasl.devtools.core.codecheck.SemgrepStep;
import dev.isaacwell.kasl.devtools.core.codecheck.SemgrepVerdict;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolLaunch;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolMode;
import dev.isaacwell.kasl.devtools.core.codecheck.TreeCopy;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;

/**
 * KASL 저장소의 정적 분석 검사.
 *
 * <ol>
 * <li><b>semgrep</b>: 사이트와 같은 규칙 파일({@value #RULES})로 지금 트리 전체를 본다. 데모 사이트와 사이트 템플릿에는 예외를 두지 않는다. 경로 예외는
 * {@link #PATH_EXCEPTIONS}뿐이고, 그 밖의 예외는 그 줄의 예외 주석(규칙 id와 까닭)이다({@link SemgrepVerdict}).
 * <li><b>규칙의 견본</b>: 견본({@value #SAMPLES})의 {@code ruleid:} 다음 줄은 모두 잡고 그 밖의 줄은 잡지 않는지.
 * <li><b>hadolint</b>: 지금 트리의 Containerfile·Dockerfile 전부.
 * <li><b>actionlint·zizmor</b>: 두 곳의 워크플로를 본다. zizmor는 Dependabot 설정({@value #DEPENDABOT})도 본다.
 * <ul>
 * <li>사이트 템플릿의 CI 워크플로: 사이트가 받는 그대로 플랫폼마다 따로 본다. Forgejo는 템플릿의 {@code .forgejo/actionlint.yaml}을 설정으로 쓰고, GitHub은 설정이
 * 없다.
 * <li>이 저장소의 GitHub Actions 워크플로({@value #REPO_WORKFLOWS}): GitHub의 러너 라벨을 쓰므로 설정 파일이 없다.
 * </ul>
 * </ol>
 *
 * 셸 스크립트의 shellcheck는 {@code check deploy}(③)가 본다. 도구는 이 PC에 깔린 것을 쓰지 않고 고정 버전({@code check-images.env})을 받아 돌린다
 * ({@link ToolMode#PINNED}). 받지 못한 도구는 건너뛴 검사로 적고, {@code requireTools}면 실패다.
 */
public final class RepoCodeCheck {

    /** 규칙 파일(사이트가 받는 것과 같은 파일). */
    static final String RULES = "tools/kasl-devtools/src/main/resources/dev/isaacwell/kasl/devtools/release/semgrep.yml";

    /** 규칙의 견본 폴더. */
    static final String SAMPLES = "tools/kasl-devtools/src/test/resources/dev/isaacwell/kasl/devtools/release/semgrep-samples";

    /** 견본 파일(이름 → semgrep이 볼 이름). */
    static final Map<String, String> SAMPLE_FILES = Map.of("Sample.java.txt", "Sample.java", "sample.tsx.txt",
            "sample.tsx");

    /** 저장소에만 두는 경로 예외. 사이트에 가는 코드(코어, 선택 모듈, 데모, 템플릿)에는 두지 않는다. */
    static final List<SemgrepVerdict.PathException> PATH_EXCEPTIONS = List.of(
            new SemgrepVerdict.PathException("kasl-java-process-exec", "tools/",
                    "개발용 명령(kasl-devtools, 새 사이트 생성기, 저장소 검사)은 외부 명령을 실행하는 것이 본래 하는 일입니다. 앱 코드가 아닙니다"),
            new SemgrepVerdict.PathException("kasl-java-process-exec", "infra/kasl-infra-tools/",
                    "운영자 명령(배포, 비밀 값, 서버 도구)은 외부 명령(podman, ssh)을 실행하는 것이 본래 하는 일입니다. 앱 코드가 아닙니다"));

    /** 이 저장소의 워크플로 폴더. */
    static final String REPO_WORKFLOWS = ".github/workflows/";

    /** 이 저장소의 Dependabot 설정. */
    static final String DEPENDABOT = ".github/dependabot.yml";

    private static final Pattern RULE_ID_MARK = Pattern.compile("ruleid: ([\\w-]+)");

    private RepoCodeCheck() {
    }

    /**
     * 검사한다.
     *
     * @param root
     *            저장소 루트
     * @param steps
     *            진행과 결과({@code new CheckSteps(out, ToolMode.PINNED, requireTools)})
     * @return 종료 코드(통과 0, 실패 1, 건너뛴 검사만 있으면 77)
     */
    public static int run(Path root, CheckSteps steps) {
        Path work = FileOps.tempDir(root.resolve("build/check-code"), "run-");
        try {
            List<String> files = TreeCopy.copy(root, work.resolve("tree"));
            String rulesText = Files.readString(root.resolve(RULES), StandardCharsets.UTF_8);
            Files.writeString(work.resolve("rules.yml"), rulesText, StandardCharsets.UTF_8);
            EnvFile pins = EnvFile.read(root.resolve(CheckImages.FILE));

            steps.begin("semgrep (KASL 규칙, 저장소 전체)");
            SemgrepStep.run(steps, "semgrep", CheckTools.semgrep(pins), work, "tree", "rules.yml", files, rulesText,
                    PATH_EXCEPTIONS);

            steps.begin("semgrep 규칙의 견본");
            samples(steps, pins, root, work);

            steps.begin("hadolint");
            List<String> containerFiles = containerFiles(files);
            ToolLaunch hadolint = steps.launch("hadolint", CheckTools.hadolint(pins), work, "tree");
            List<String> hadolintArgs = new ArrayList<>(List.of("--no-color"));
            hadolintArgs.addAll(TreeCopy.fileArgs(containerFiles));
            if (hadolint != null && steps.run("hadolint", hadolint, hadolintArgs, Map.of())) {
                steps.out()
                        .println("Containerfile " + containerFiles.size() + "개 통과");
            }

            String template = "tree/" + Workspace.SITE_TEMPLATE;
            List<String> allTemplateWorkflows = new ArrayList<>();
            for (Map.Entry<String, List<String>> platform : templateWorkflows(files).entrySet()) {
                String folder = platform.getKey();
                List<String> workflows = platform.getValue();
                allTemplateWorkflows.addAll(workflows);
                steps.begin("actionlint (사이트 템플릿의 " + folder + " 워크플로)");
                ToolLaunch actionlint = steps.launch("actionlint", CheckTools.actionlint(pins), work, template);
                if (actionlint != null) {
                    List<String> args = new ArrayList<>(actionlintOptions(folder));
                    args.addAll(TreeCopy.fileArgs(workflows));
                    steps.run("actionlint", actionlint, args, Map.of());
                }
            }
            steps.begin("zizmor (사이트 템플릿의 워크플로)");
            ToolLaunch zizmor = steps.launch("zizmor", CheckTools.zizmor(pins), work, template);
            if (zizmor != null) {
                List<String> args = new ArrayList<>(List.of("--offline"));
                args.addAll(TreeCopy.fileArgs(allTemplateWorkflows));
                steps.run("zizmor", zizmor, args, Map.of());
            }

            List<String> repoWorkflows = repoWorkflows(files);
            if (repoWorkflows.isEmpty()) {
                steps.fail("저장소의 워크플로가 없습니다: " + REPO_WORKFLOWS);
                return steps.exit();
            }
            steps.begin("actionlint (저장소의 워크플로)");
            ToolLaunch repoActionlint = steps.launch("actionlint", CheckTools.actionlint(pins), work, "tree");
            if (repoActionlint != null) {
                steps.run("actionlint", repoActionlint, TreeCopy.fileArgs(repoWorkflows), Map.of());
            }
            steps.begin("zizmor (저장소의 워크플로와 Dependabot 설정)");
            ToolLaunch repoZizmor = steps.launch("zizmor", CheckTools.zizmor(pins), work, "tree");
            if (repoZizmor != null) {
                List<String> args = new ArrayList<>(List.of("--offline"));
                args.addAll(TreeCopy.fileArgs(zizmorTargets(files)));
                steps.run("zizmor", repoZizmor, args, Map.of());
            }
            return steps.exit();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            FileOps.deleteRecursively(work);
        }
    }

    /** 이 검사가 쓰는 고정 이미지(받아 둘 것). zizmor는 uv로 받는 패키지라 넣지 않는다. */
    public static List<String> pinnedImages(Path root) {
        EnvFile pins = EnvFile.read(root.resolve(CheckImages.FILE));
        return List.of(CheckTools.image(pins, "IMAGE_SEMGREP"), CheckTools.image(pins, "IMAGE_HADOLINT"),
                CheckTools.image(pins, "IMAGE_ACTIONLINT"));
    }

    /** 지금 트리의 Containerfile·Dockerfile. */
    static List<String> containerFiles(List<String> files) {
        List<String> found = new ArrayList<>();
        for (String file : files) {
            String name = file.substring(file.lastIndexOf('/') + 1);
            if (name.equals("Containerfile") || name.equals("Dockerfile")) {
                found.add(file);
            }
        }
        return found;
    }

    /** 사이트 템플릿의 CI 플랫폼 폴더(사이트가 고른 CI마다 하나). */
    static final List<String> TEMPLATE_CI_FOLDERS = List.of(".github", ".forgejo");

    /** 사이트 템플릿의 워크플로(템플릿 루트에 대한 경로)를 플랫폼 폴더({@link #TEMPLATE_CI_FOLDERS}의 순서)마다. 워크플로가 없는 폴더는 넣지 않는다. */
    static Map<String, List<String>> templateWorkflows(List<String> files) {
        String prefix = Workspace.SITE_TEMPLATE + "/";
        Map<String, List<String>> found = new LinkedHashMap<>();
        for (String folder : TEMPLATE_CI_FOLDERS) {
            List<String> workflows = new ArrayList<>();
            for (String file : files) {
                if (file.startsWith(prefix + folder + "/workflows/")
                        && (file.endsWith(".yml") || file.endsWith(".yaml"))) {
                    workflows.add(file.substring(prefix.length()));
                }
            }
            if (!workflows.isEmpty()) {
                found.put(folder, workflows);
            }
        }
        return found;
    }

    /** 플랫폼 폴더의 actionlint 설정 옵션: Forgejo는 직접 둔 러너의 라벨을 등록한 설정, GitHub은 러너 라벨을 actionlint가 알아 설정이 없다. */
    static List<String> actionlintOptions(String folder) {
        return folder.equals(".forgejo") ? List.of("-config-file", ".forgejo/actionlint.yaml") : List.of();
    }

    /** 이 저장소의 워크플로(저장소 루트에 대한 경로). */
    static List<String> repoWorkflows(List<String> files) {
        List<String> found = new ArrayList<>();
        for (String file : files) {
            if (file.startsWith(REPO_WORKFLOWS) && (file.endsWith(".yml") || file.endsWith(".yaml"))) {
                found.add(file);
            }
        }
        return found;
    }

    /** zizmor가 볼 이 저장소의 파일: 워크플로와 Dependabot 설정(있으면). */
    static List<String> zizmorTargets(List<String> files) {
        List<String> targets = new ArrayList<>(repoWorkflows(files));
        if (files.contains(DEPENDABOT)) {
            targets.add(DEPENDABOT);
        }
        return targets;
    }

    /**
     * 견본의 기대: {@code ruleid: <규칙 id>} 주석 바로 다음 줄({@code <파일>:<줄>:<규칙 id>}).
     *
     * @param files
     *            semgrep이 볼 이름 → 글
     */
    static Set<String> expectedSampleFindings(Map<String, String> files) {
        Set<String> expected = new TreeSet<>();
        for (Map.Entry<String, String> file : files.entrySet()) {
            List<String> lines = file.getValue()
                    .lines()
                    .toList();
            for (int i = 0; i < lines.size(); i++) {
                Matcher matcher = RULE_ID_MARK.matcher(lines.get(i));
                if (matcher.find()) {
                    expected.add(file.getKey() + ":" + (i + 2) + ":" + matcher.group(1));
                }
            }
        }
        return expected;
    }

    private static void samples(CheckSteps steps, EnvFile pins, Path root, Path work) throws IOException {
        Path dir = Files.createDirectories(work.resolve("samples"));
        Map<String, String> texts = new TreeMap<>();
        for (Map.Entry<String, String> sample : SAMPLE_FILES.entrySet()) {
            String text = Files.readString(root.resolve(SAMPLES)
                    .resolve(sample.getKey()), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve(sample.getValue()), text, StandardCharsets.UTF_8);
            texts.put(sample.getValue(), text);
        }
        ToolLaunch semgrep = steps.launch("semgrep 규칙의 견본", CheckTools.semgrep(pins), work, "samples");
        if (semgrep == null) {
            return;
        }
        ProcResult result = SemgrepStep.scan(semgrep, SemgrepStep.scanArgs("../rules.yml", false));
        JsonNode json = SemgrepStep.read(steps, "semgrep 규칙의 견본", result);
        if (json == null) {
            return;
        }
        Set<String> found = new TreeSet<>();
        for (SemgrepVerdict.Finding finding : SemgrepVerdict.findings(json)) {
            found.add(Path.of(finding.path())
                    .getFileName() + ":" + finding.line() + ":" + finding.ruleId());
        }
        Set<String> expected = expectedSampleFindings(texts);
        List<String> errors = SemgrepVerdict.errors(json);
        errors.forEach(steps.out()::println);
        Set<String> missed = new TreeSet<>(expected);
        missed.removeAll(found);
        Set<String> extra = new TreeSet<>(found);
        extra.removeAll(expected);
        missed.forEach(line -> steps.out()
                .println("잡지 못함: " + line));
        extra.forEach(line -> steps.out()
                .println("잡지 말아야 할 줄을 잡음: " + line));
        if (!errors.isEmpty() || !missed.isEmpty() || !extra.isEmpty()) {
            steps.fail("semgrep 규칙의 견본");
            return;
        }
        steps.out()
                .println("견본의 ruleid " + expected.size() + "곳을 모두 잡고 그 밖의 줄은 잡지 않았습니다");
    }

    /** 이 검사의 진행: 고정 버전을 받아 쓴다. */
    public static CheckSteps steps(PrintStream out, boolean requireTools) {
        return new CheckSteps(out, ToolMode.PINNED, requireTools);
    }
}
