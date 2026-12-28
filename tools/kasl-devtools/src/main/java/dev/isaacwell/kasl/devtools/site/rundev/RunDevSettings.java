package dev.isaacwell.kasl.devtools.site.rundev;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

/**
 * 사이트 저장소와 KASL 저장소의 {@code dev}가 다른 곳. 하는 일은 {@link RunDev}가 같게 한다.
 *
 * @param root
 *            저장소 루트(빌드와 앱의 작업 폴더)
 * @param stateDir
 *            상태 폴더({@code build/run-dev}): 기록, pid 파일, 설정 링크
 * @param lockName
 *            작업 트리마다 하나인 잠금의 이름({@code run-dev-<작업 트리 id>})
 * @param services
 *            개발용 컨테이너의 설정({@code start --no-app}과 같다)
 * @param prepare
 *            jar와 프론트를 준비하는 명령. {@code --skip-build}면 건너뛴다
 * @param jar
 *            실행 jar
 * @param frontendDir
 *            Vite를 실행할 폴더(프론트의 {@code vite.config.ts}가 있는 곳)
 * @param viteScript
 *            Vite의 실행 파일({@code node_modules/vite/bin/vite.js}). Windows에서 {@code npm.cmd}·{@code npx.cmd}를 거치면
 *            Ctrl+C마다 "일괄 작업을 끝내시겠습니까"를 물으므로 {@code node}로 직접 실행한다
 * @param portEnv
 *            Vite 포트를 넘기는 환경 변수(사이트 {@code KASL_DEV_PORT}, 데모 {@code KASL_DEMO_PORT})
 * @param backendEnv
 *            백엔드 주소를 넘기는 환경 변수(사이트 {@code KASL_DEV_BACKEND}, 데모 {@code KASL_DEMO_BACKEND})
 * @param webPortBase
 *            화면 포트를 고르기 시작하는 번호(사이트 5173, 데모 5350: Vite의 기본값과 같다)
 * @param bootstrapUsername
 *            첫 관리자의 아이디
 * @param extraAppArgs
 *            백엔드에 더 주는 인자
 * @param commands
 *            안내 문구에 넣을 명령 앞부분(사이트 {@code ./kasl}, Windows {@code .\kasl.cmd}, 데모 {@code ./kasl-repo demo})
 */
public record RunDevSettings(Path root, Path stateDir, String lockName, Function<Context, ServicesSettings> services,
        List<Step> prepare, Supplier<@Nullable Path> jar, Path frontendDir, Path viteScript, String portEnv,
        String backendEnv,
        int webPortBase, String bootstrapUsername, List<String> extraAppArgs, String commands) {

    /**
     * 준비 명령 하나.
     *
     * @param command
     *            명령
     * @param dir
     *            작업 폴더
     * @param notice
     *            돌리기 전에 화면에 알릴 한 줄(예: 프론트 의존성 자동 설치). 없으면 null
     */
    public record Step(List<String> command, Path dir, @Nullable String notice) {

        public Step {
            command = List.copyOf(command);
        }

        public Step(List<String> command, Path dir) {
            this(command, dir, null);
        }
    }

    public RunDevSettings {
        prepare = List.copyOf(prepare);
        extraAppArgs = List.copyOf(extraAppArgs);
    }
}
