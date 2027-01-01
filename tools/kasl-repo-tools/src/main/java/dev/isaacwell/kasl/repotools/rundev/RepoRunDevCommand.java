package dev.isaacwell.kasl.repotools.rundev;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.InstalledModules;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.rundev.RunDev;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevOptions;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevSettings;
import dev.isaacwell.kasl.repotools.CheckoutId;
import dev.isaacwell.kasl.repotools.KaslDev;
import dev.isaacwell.kasl.repotools.DevServicesCommand;
import dev.isaacwell.kasl.repotools.e2ereal.E2eReal;

/**
 * KASL 저장소의 {@code demo dev}: 데모 사이트를 개발 서버로 실행한다. 하는 일은 kasl-devtools의 {@link RunDev}이고, 여기서는 데모의 값만 정한다.
 *
 * <ul>
 * <li>개발용 컨테이너는 {@code demo start --no-app}과 같은 것(사이트 코드 {@code demo}, {@code demo-<작업 트리 id>-dev-*}, 접속 정보
 * {@code build/dev-services/demo.env})이고 {@code demo start}와 같은 컨테이너·데이터를 쓴다(동시에 띄울 수는 없다). 실제 서버 E2E
 * ({@code test e2e demo}, 사이트 코드 {@code demoe2e}, {@code build/e2e-real})와는 이름·포트·상태 폴더가 달라 함께 돌 수 있다.
 * <li>준비: {@code frontend/node_modules}가 없거나 잠금 파일과 다르면 {@code npm ci}, 데모 프론트의
 * 링크({@code frontend/scripts/link-demo-site.js}), 코어 프론트 빌드(데모의 Vite가 코어의 {@code dist}를 읽는다),
 * {@code ./gradlew --quiet :demo-site:bootDevJar}.
 * <li>Vite: {@code examples/demo-site/frontend}에서 {@code KASL_DEMO_PORT}·{@code KASL_DEMO_BACKEND}로 실행한다. 데모의
 * {@code vite.config.ts}는 {@code KASL_DEMO_BACKEND}가 있으면 가짜 API 대신 그 백엔드로 넘긴다. 화면 포트는 5350부터 빈 포트다.
 * <li>첫 관리자의 아이디는 {@value #BOOTSTRAP_USERNAME}이다.
 * </ul>
 */
public final class RepoRunDevCommand implements Command {

    static final String BOOTSTRAP_USERNAME = "dev-owner";

    /** 국내 IP 목록의 견본(저장소 루트 기준). 없으면 접속기록 점검이 "판정하지 못했습니다"만 보여 운영에서 볼 화면과 달라진다. */
    static final String KR_IP_RANGES = "tools/kasl-repo-tools/src/main/demo/kr-ip-ranges";

    @Override
    public String name() {
        return "demo dev";
    }

    @Override
    public String summary() {
        return "데모 사이트를 개발 서버로 실행합니다(개발용 컨테이너, 백엔드, Vite. Ctrl+C로 끝냅니다)";
    }

    @Override
    public String usage() {
        return RunDevOptions.usage(KaslDev.PROGRAM + " demo dev");
    }

    @Override
    public Section section() {
        return Section.RUN;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        RunDevOptions.parse(args, usage());
        Tools.require("podman");
        Tools.require("node");
        Tools.require(Tools.npm());
        Path root = context.root();
        return RunDev.main(context, args, settings(root, Tools.gradlew(root), Tools.npm(),
                FrontendModules.state(root.resolve("frontend"))));
    }

    /** 데모 사이트의 설정. */
    public static RunDevSettings settings(Path root, Path gradlew, String npm, InstalledModules.State modules) {
        Path frontend = root.resolve("frontend");
        List<RunDevSettings.Step> prepare = new ArrayList<>();
        if (modules != InstalledModules.State.CURRENT) {
            prepare.add(new RunDevSettings.Step(FrontendModules.ciCommand(npm), frontend, FrontendModules.notice(root,
                    frontend, modules)));
        }
        prepare.add(new RunDevSettings.Step(List.of("node", frontend.resolve("scripts/link-demo-site.js")
                .toString()), root));
        prepare.add(new RunDevSettings.Step(List.of(npm, "--prefix", frontend.toString(), "run", "build", "-w",
                "@isaacwell/kasl"), root));
        prepare.add(new RunDevSettings.Step(List.of(gradlew.toString(), "--quiet", ":demo-site:bootDevJar"), root));
        return new RunDevSettings(root, root.resolve("build/run-dev"), "run-dev-" + CheckoutId.of(root),
                DevServicesCommand::settings, prepare, () -> E2eReal.demoJar(root),
                root.resolve("examples/demo-site/frontend"),
                frontend.resolve("node_modules/vite/bin/vite.js"), "KASL_DEMO_PORT", "KASL_DEMO_BACKEND", 5350,
                BOOTSTRAP_USERNAME, List.of("--kasl.access.kr-ip-ranges-file=" + root.resolve(KR_IP_RANGES)),
                (Os.isWindows() ? ".\\kasl-repo.cmd" : KaslDev.PROGRAM) + " demo");
    }
}
