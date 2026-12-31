package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 검사 단계의 진행과 결과. 단계마다 {@code == <이름>} 줄을 찍고 돌린다. 하나가 실패해도 끝까지 돈다. 도구를 준비하지 못한 단계는 건너뛴 검사({@code SKIPPED:} 줄)로 적고,
 * {@code requireTools}(CI, {@code --strict})면 실패로 센다.
 */
public final class CheckSteps {

    /** 한 도구가 돌 수 있는 가장 긴 시간. */
    public static final Duration STEP_TIMEOUT = Duration.ofMinutes(20);

    private final PrintStream out;
    private final ToolMode mode;
    private final boolean requireTools;
    private boolean failed;
    private boolean skipped;

    public CheckSteps(PrintStream out, ToolMode mode, boolean requireTools) {
        this.out = out;
        this.mode = mode;
        this.requireTools = requireTools || mode == ToolMode.CI;
    }

    /** 검사가 찍는 곳. */
    public PrintStream out() {
        return out;
    }

    /** 단계의 머리 줄. */
    public void begin(String name) {
        out.println();
        out.println("== " + name);
        out.flush();
    }

    /**
     * 도구를 준비한다. 쓸 수 없으면 건너뛴 검사(또는 실패)로 적고 null.
     *
     * @param check
     *            건너뛴 검사에 적을 검사 이름
     */
    public @Nullable ToolLaunch launch(String check, PinnedTool tool, Path mount, String workDir) {
        ToolLaunch launch = ToolLaunch.prepare(tool, mode, mount, workDir, out::println);
        String missing = launch.unavailable();
        if (missing == null) {
            out.println(tool.name() + ": " + launch.how());
            return launch;
        }
        if (requireTools) {
            fail(check + ": 도구를 준비하지 못했습니다: " + missing);
        } else {
            Skips.report(out, check, missing);
            skipped = true;
        }
        return null;
    }

    /** 도구를 돌리고 출력을 찍는다. 0이 아니면 실패로 센다. */
    public boolean run(String check, ToolLaunch launch, List<String> args, Map<String, String> env) {
        ProcResult result = launch.proc(args, env)
                .capture()
                .mergeStderr()
                .timeout(STEP_TIMEOUT)
                .run();
        String output = result.stdout()
                .strip();
        if (!output.isEmpty()) {
            out.println(output);
        }
        if (!result.ok()) {
            fail(check + " (종료 코드 " + result.exitCode() + ")");
            return false;
        }
        return true;
    }

    /** 실패 한 줄. */
    public void fail(String line) {
        out.println(GuideText.fold("실패: " + line));
        out.flush();
        failed = true;
    }

    /** 실패가 있었는가. */
    public boolean failed() {
        return failed;
    }

    /** 종료 코드: 실패가 있으면 1, 건너뛴 검사만 있으면 77, 아니면 0. */
    public int exit() {
        out.flush();
        if (failed) {
            return Exit.FAIL;
        }
        return skipped ? Exit.SKIPPED : Exit.OK;
    }
}
