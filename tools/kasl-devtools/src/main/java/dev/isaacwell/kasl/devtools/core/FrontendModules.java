package dev.isaacwell.kasl.devtools.core;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;

/**
 * 프론트 의존성({@code node_modules}) 자동 설치. 프론트를 쓰는 명령이 {@code node_modules}가 없거나 잠금 파일과 다르면 잠금 파일대로 먼저 설치한다(사이트의
 * {@code ./kasl build}, 저장소의 {@code ./kasl-repo build}·{@code test unit}·{@code test ui}·{@code test e2e}·{@code demo}
 * 등).
 *
 * <ul>
 * <li>설치 명령은 {@code npm ci --ignore-scripts}다(Gradle의 {@code frontendInstall}과 같다. 의존성의 설치 스크립트를 돌리지 않는다). 저장소의
 * {@code frontend/.npmrc}도 {@code ignore-scripts=true}라 결과가 같다.
 * <li>폴더가 잠금 파일과 맞는지는 {@link InstalledModules}가 본다(Gradle의 {@code frontendInstall}과 같은 규칙과 표시). 설치가 깨져 다시 해야 하면 폴더를 지우고
 * 명령을 다시 실행하라고 안내한다({@link #reinstallAdvice}). npm 명령을 직접 치라고 안내하지 않는다.
 * <li>Windows는 {@link Tools#npm()}({@code npm.cmd})을 쓴다.
 * </ul>
 */
public final class FrontendModules {

    /** 설치 명령의 npm 뒤 인자. */
    static final List<String> CI_ARGS = List.of("ci", "--ignore-scripts");

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private FrontendModules() {
    }

    /** 한 명령을 돌리고 종료 코드를 받는다. 테스트는 가짜를 끼운다. */
    @FunctionalInterface
    public interface Installer {

        /**
         * 명령을 돌리고 종료 코드를 돌려준다.
         *
         * @param command
         *            명령
         * @param dir
         *            작업 폴더
         */
        int run(List<String> command, Path dir);
    }

    /**
     * 설치된 {@code node_modules}가 깨졌을 때(파일이 빠진 경우 등)의 안내. 폴더를 지우면 프론트를 쓰는 명령이 다시 설치한다.
     *
     * @param frontendLabel
     *            안내에 쓸 프론트 폴더의 이름(예: {@code frontend})
     */
    public static String reinstallAdvice(String frontendLabel) {
        return frontendLabel + "/node_modules 폴더를 삭제한 뒤 명령을 다시 실행하세요(폴더가 없으면 명령이 잠금 파일대로 다시 설치합니다)";
    }

    /** 설치 상태. */
    public static InstalledModules.State state(Path frontend) {
        return InstalledModules.state(frontend, text -> JSON.readValue(text, Map.class));
    }

    /** 설치 명령({@code frontend} 폴더에서 돌린다). */
    public static List<String> ciCommand(String npm) {
        return List.of(npm, CI_ARGS.get(0), CI_ARGS.get(1));
    }

    /**
     * 설치한다고 알리는 한 줄.
     *
     * @param root
     *            작업 공간 루트(알림에 상대 경로로 적는다)
     * @param frontend
     *            프론트 폴더
     * @param state
     *            설치 상태(없거나 맞지 않는 것)
     */
    public static String notice(Path root, Path frontend, InstalledModules.State state) {
        String where = root.relativize(frontend)
                .toString()
                .replace('\\', '/');
        String modules = (where.isEmpty() ? "" : where + "/") + "node_modules";
        return state == InstalledModules.State.MISSING
                ? modules + "가 없어 npm ci를 먼저 실행합니다"
                : modules + "가 package-lock.json과 달라 npm ci로 다시 설치합니다";
    }

    /**
     * {@code node_modules}가 없거나 잠금 파일과 다르면 알리고 설치한다.
     *
     * @return 종료 코드. 이미 맞으면 {@link Exit#OK}
     */
    public static int ensure(Path root, Path frontend, PrintStream out, String npm, Installer installer) {
        InstalledModules.State state = state(frontend);
        if (state == InstalledModules.State.CURRENT) {
            return Exit.OK;
        }
        List<String> command = ciCommand(npm);
        out.println(notice(root, frontend, state));
        out.println("== " + String.join(" ", command));
        out.flush();
        InstalledModules.beforeInstall(frontend);
        int code = installer.run(command, frontend);
        if (code == Exit.OK) {
            InstalledModules.afterInstall(frontend);
        }
        return code;
    }

    /** {@link #ensure}를 실제 npm으로 돌리고, 실패하면 {@link DevToolException}을 던진다. */
    public static void ensureOrFail(Path root, Path frontend, PrintStream out) {
        int code = ensure(root, frontend, out, Tools.npm(), (command, dir) -> Proc.of(command)
                .dir(dir)
                .run()
                .exitCode());
        if (code != Exit.OK) {
            throw new DevToolException(code, "프론트 의존성 설치가 실패했습니다: " + String.join(" ", ciCommand(Tools
                    .npm())));
        }
    }
}
