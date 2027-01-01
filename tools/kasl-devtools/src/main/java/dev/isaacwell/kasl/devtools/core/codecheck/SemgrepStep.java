package dev.isaacwell.kasl.devtools.core.codecheck;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.JsonNode;

import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * semgrep 단계: 지금 트리의 복사본을 KASL 규칙만으로 검사하고 {@link SemgrepVerdict}로 판정한다. 바깥에서 규칙을 받지 않고 사용 정보를 보내지
 * 않는다({@code --metrics off}). 버전 확인을 끈다({@code SEMGREP_ENABLE_VERSION_CHECK=0}): 네트워크가 없는 곳에서는 결과를 다 쓴 뒤에도 끝나지 않을 수 있다.
 * 동시 작업은 둘이다({@code -j 2}).
 */
public final class SemgrepStep {

    /**
     * 파일 하나에 규칙 하나를 맞춰 보는 시간 상한(초, semgrep {@code --timeout}, 기본 5). 넘으면 그 파일은 보지 못한 것이라 실패로
     * 센다({@link SemgrepVerdict}). 상한은 CPU 시간이 아니라 경과 시간(wall-clock)이라 PC가 바쁘면 같은 파일도 몇십 배 느려진다: 혼자 돌 때 0.1초인 파일이
     * {@code check all}과 함께 돌면 5초를 넘기기도 한다. 끝나지 않는 규칙만 잡도록 여유를 두어 30초로 둔다.
     */
    public static final String FILE_TIMEOUT_SECONDS = "30";

    /** semgrep에 주는 환경 변수. */
    public static final Map<String, String> ENV = Map.of("SEMGREP_ENABLE_VERSION_CHECK", "0");

    private SemgrepStep() {
    }

    /**
     * 돌리고 판정한다.
     *
     * @param work
     *            작업 폴더. 그 안의 {@code tree}(지금 트리의 복사본)와 {@code rules}(규칙 파일)를 쓴다
     * @param tree
     *            {@code work} 안의 훑을 폴더 이름
     * @param rules
     *            {@code work} 안의 규칙 파일 이름
     * @param files
     *            {@code tree}의 파일
     * @param rulesText
     *            규칙 파일의 글
     * @return 판정. 도구를 준비하지 못했거나 결과를 읽지 못했으면 null(이미 실패나 건너뜀으로 적었다)
     */
    public static SemgrepVerdict.@Nullable Verdict run(CheckSteps steps, String check, PinnedTool tool, Path work,
            String tree,
            String rules, List<String> files, String rulesText, List<SemgrepVerdict.PathException> exceptions) {
        ToolLaunch launch = steps.launch(check, tool, work, tree);
        if (launch == null) {
            return null;
        }
        ProcResult result = scan(launch, scanArgs("../" + rules, true));
        JsonNode json = read(steps, check, result);
        if (json == null) {
            return null;
        }
        SemgrepVerdict.Verdict verdict = SemgrepVerdict.judge(json, work.resolve(tree), files,
                SemgrepVerdict.ruleIds(rulesText), exceptions);
        report(steps, check, verdict);
        return verdict;
    }

    /**
     * semgrep 실행 결과를 읽는다. 읽지 못하면(시간 초과, 0이 아닌 종료 코드, 결과 JSON이 아닌 출력) 오류 출력을 찍고 실패로 적은 뒤 null.
     */
    public static @Nullable JsonNode read(CheckSteps steps, String check, ProcResult result) {
        try {
            return SemgrepVerdict.read(result);
        } catch (SemgrepVerdict.UnreadableOutput e) {
            String stderr = result.stderr()
                    .strip();
            if (!stderr.isEmpty()) {
                steps.out()
                        .println(stderr);
            }
            steps.fail(check + ": 결과를 읽지 못했습니다(" + e.getMessage() + ")");
            return null;
        }
    }

    /** semgrep을 부르는 인자({@code --disable-nosem}이면 예외 주석을 semgrep이 보지 않는다). */
    public static List<String> scanArgs(String rules, boolean disableNosem) {
        List<String> args = new ArrayList<>(List.of("scan", "--config", rules, "--metrics", "off", "--json"));
        if (disableNosem) {
            args.add("--disable-nosem");
        }
        args.addAll(List.of("--timeout", FILE_TIMEOUT_SECONDS, "--no-git-ignore", "--quiet", "-j", "2", "."));
        return args;
    }

    /** semgrep 프로세스를 돌린다(출력을 모으고 시간 제한을 둔다). */
    public static ProcResult scan(ToolLaunch launch, List<String> args) {
        return launch.proc(args, ENV)
                .capture()
                .stderr(Sink.capture())
                .timeout(CheckSteps.STEP_TIMEOUT)
                .run();
    }

    /** 판정을 찍고 실패를 센다. */
    public static void report(CheckSteps steps, String check, SemgrepVerdict.Verdict verdict) {
        for (SemgrepVerdict.Finding finding : verdict.findings()) {
            steps.out()
                    .println(finding.describe());
        }
        for (String problem : verdict.problems()) {
            steps.out()
                    .println(problem);
        }
        steps.out()
                .printf("결과 %d건, 예외로 둔 것 %d건%n", verdict.findings()
                        .size(), verdict.excused());
        if (!verdict.ok()) {
            steps.fail(check + " (꼭 필요한 예외는 그 줄이나 윗줄에 'nosemgrep: <규칙 id> -- <이유>' 주석을 작성합니다)");
        }
    }
}
