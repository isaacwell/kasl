package dev.isaacwell.kasl.infra.deploy;

import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Pipeline;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.release.ReleaseStore;
import dev.isaacwell.kasl.infra.servers.ProductionConfirm;
import dev.isaacwell.kasl.infra.servers.ServerInfo;
import dev.isaacwell.kasl.infra.servers.ServersConf;
import dev.isaacwell.kasl.infra.servers.SshTarget;
import dev.isaacwell.kasl.infra.site.SiteConf;

/**
 * 운영자 PC에서 직접 실행하는 배포({@code ./kasl ops deploy}). 자동 배포는 없다. 절차는 {@code docs/manual/operator/04-deploy.md}에 있다.
 *
 * <p>
 * 운영에 쓰는 이미지는 릴리스 빌드 VM에서 빌드한 것이다. SSH 키가 하드웨어 보안 키에 있어 실행 중에 터치가 필요하다(시스템의 {@code ssh}를 그대로 부른다). 서버는 별칭으로 부른다: 접속 정보는
 * 서버 파일 {@code deploy/servers/<별칭>.conf}, 사이트 코드와 도메인은 {@code deploy/site.conf}에서 읽는다.
 *
 * <pre>
 *   ./kasl ops deploy &lt;서버 별칭&gt; &lt;이미지&gt; [--maintenance] [--db-image &lt;DB 이미지&gt;] [--concurrent-statement-timeout &lt;시간&gt;] [--yes]
 *   예: ./kasl ops deploy prod localhost/demo:1.4.0
 *       ./kasl ops deploy prod localhost/demo:1.4.0 --db-image localhost/demo-db:1.4.0   (pgaudit DB 이미지도 바꿀 때)
 * </pre>
 *
 * <ul>
 * <li>{@code --db-image}: {@code ./kasl release build}가 앱 이미지와 함께 만들어 이 PC에 올린 pgaudit DB 이미지. 함께 보내고, 서버가 기존 앱을 멈춘 뒤
 * DB를 그 이미지로 다시 띄운다(ops 역할에 pgaudit을 켠다). 주지 않으면 DB는 그대로다. DB가 다시 뜨는 동안 사이트는 점검 중이다.
 * <li>{@code --concurrent-statement-timeout}: 이 배포의 스키마 변경에서만 CONCURRENTLY가 든 파일의 문장 실행 한도(기본 30m)를 올린다(90m, 2h). 색인
 * 만들기가 한도에 걸려 실패했을 때, 서버에서 migrate-repair로 뒷정리한 뒤 이 값을 붙여 다시 배포한다.
 * <li>앞 단계(이 명령이 하지 않는 것): 배포할 커밋의 CI 결과 확인 → 릴리스 빌드 VM에서 그 커밋으로 이미지 빌드 → 그 이미지와 화면 패키지의 취약점을 검사(release scan) → 이미지를 이
 * PC의 Podman에 올림.
 * <li>이 명령의 차례:
 * <ol>
 * <li>SSH에 닿기 전에 서버 파일을 검사한다.
 * <li>이 PC의 이미지 id를 보관소에 있는 그 버전 릴리스 기록의 {@code IMAGE_ID}·{@code DB_IMAGE_ID}와 비교한다({@link ReleaseIds}). 다르거나 기록이 없거나
 * 검사용 릴리스면 멈춘다. 그 버전의 SBOM이 보관소에 있는지도 본다.
 * <li>서버 정보({@code kasl-deploy info})를 읽어 서버 도구의 버전이 배포하는 KASL 버전과 같은지, 서버의 기록(사이트, 별칭, 운영 서버인지)이 이 저장소·서버 파일과 같은지 본다.
 * <li>요약(서버의 지금 이미지 → 이번 이미지, 서버의 site.conf가 다르면 경고)을 보이고 확인을 받는다({@link ProductionConfirm}). 운영 서버는 별칭을 입력해야 하고
 * {@code --yes}를 받지 않는다.
 * <li>이미지를 보내고({@code podman save | zstd | ssh … kasl-deploy load}, 압축은 {@link ImageTransfer}) SBOM을
 * 보낸다({@link SbomTransfer}).
 * <li>서버의 {@code kasl-deploy run}을 부르고, 성공하면 이 PC의 배포 기록({@code <보관소>/<사이트>/deployments.log})에 별칭과 운영 서버인지를 함께 남긴다.
 * </ol>
 * <li>무중단 배포({@code DEPLOY_STRATEGY=blue-green})의 서버면 점검 모드 없이 새 앱으로 전환하고 끝난다. {@code --maintenance}나
 * {@code --db-image}를 지정했거나 배포 방식을 변경한 뒤 첫 배포면 아래와 같다.
 * <li>끝나면 점검 모드가 켜져 있다. 서버에서 {@code kasl-cmd <사이트> issue-preview-link}로 받은 확인 링크로 확인한 뒤 {@code maint off <사이트>}로 끈다.
 * <li>한 명령 안의 SSH 접속은 연결 하나를 함께 쓴다(리눅스·macOS, {@link SshTarget}): 보안 키를 한 번 터치한다.
 * <li>검사용 릴리스는 운영 서버가 아닌 서버에도 보내지 않는다(개발 서버는 같은 릴리스의 예행 연습이다).
 * <li>운영 서버는 x86_64다. 다른 아키텍처의 서버로 테스트할 때만 {@code KASL_DEPLOY_ARCH}로 바꾼다.
 * <li>서버의 배포가 도는 동안 SSH가 끊겨도 서버는 끝까지 한다({@code kasl-deploy}). 이 명령은 255로 끝나며 결과를 보는 방법을 알린다.
 * <li>종료 코드: 0 성공, 1 오류({@code 오류: …}), 2 사용법. 전송·서버 명령이 실패하면 그 종료 코드(pipefail)로 끝나고 덧붙이는 알림은 없다.
 * </ul>
 */
public final class DeployCommand implements Command {

    /** 연결이 끊기거나 접속하지 못했을 때의 {@code ssh}의 종료 코드. 서버 명령의 종료 코드는 그대로 나온다. */
    private static final int SSH_DISCONNECTED = 255;

    @Override
    public String name() {
        return "ops deploy";
    }

    @Override
    public String summary() {
        return "운영 서버에 배포합니다(운영자 PC)";
    }

    @Override
    public String usage() {
        return DeployArgs.USAGE;
    }

    @Override
    public Section section() {
        return Section.OPS;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) {
        return run(context, args, new FileInputStream(FileDescriptor.in), Confirm.isTerminal());
    }

    /**
     * @param stdin
     *            확인 답을 읽을 곳. 한 바이트씩 읽어 답 뒤의 입력을 하위 프로세스(ssh)에 남긴다
     * @param terminal
     *            표준 입력이 터미널인가. 운영 서버의 확인은 터미널에서만 받는다
     */
    static int run(Context context, List<String> args, InputStream stdin, boolean terminal) {
        Path root = context.root();
        DeployArgs deploy = DeployArgs.parse(args, () -> SiteConf.load(root)
                .get("SITE"));
        Map<String, String> siteConf = SiteConf.load(root);
        ServersConf.Server server = ServersConf.require(root, deploy.alias(), siteConf);
        for (String tool : List.of("podman", "ssh")) {
            if (!Tools.has(tool)) {
                throw DeployArgs.die(tool + " 명령이 없습니다");
            }
        }
        if (!imageExists(deploy.image())) {
            throw DeployArgs.die("이 PC에 이미지가 없습니다: " + deploy.image());
        }
        String imageId = inspect(deploy.image(), "{{.Id}}");
        String architecture = inspect(deploy.image(), "{{.Architecture}}");
        String expected = context.env("KASL_DEPLOY_ARCH", "amd64");
        if (!architecture.equals(expected)) {
            throw DeployArgs.die("서버는 " + expected + " 인데 이미지의 아키텍처가 " + architecture + " 입니다");
        }
        String dbImageId = null;
        String dbImage = deploy.dbImage();
        if (dbImage != null) {
            if (!deploy.dbImageWellFormed()) {
                throw DeployArgs
                        .die("DB 이미지는 localhost/" + deploy.site()
                                + "-db:<버전> 형식이어야 합니다(./kasl release build가 만든 것): "
                                + dbImage);
            }
            if (!imageExists(dbImage)) {
                throw DeployArgs.die("이 PC에 DB 이미지가 없습니다: " + dbImage + " (./kasl release load로 불러오세요)");
            }
            dbImageId = inspect(dbImage, "{{.Id}}");
            if (!inspect(dbImage, "{{.Architecture}}").equals(expected)) {
                throw DeployArgs.die("서버는 " + expected + " 인데 DB 이미지의 아키텍처가 다릅니다");
            }
        }

        // 이 버전의 릴리스 기록: 이 PC의 id가 기록의 IMAGE_ID·DB_IMAGE_ID와 다르면 이미지를 보내기 전에 멈추고, 서버에는 기록의 값을 보낸다
        String version = SbomTransfer.version(deploy.image());
        ReleaseStore store = ReleaseStore.of(context);
        ReleaseIds ids = ReleaseIds.expected(store, deploy, version, imageId, dbImageId);
        // 이 버전의 SBOM: release load가 이 PC의 보관소에 둔 것. 없으면 이미지를 보내기 전에 멈춘다
        Map<String, Path> sboms = SbomTransfer.find(store, deploy.site(), version);

        PrintStream out = context.out();
        try (SshTarget ssh = SshTarget.open(server, Os.current(), Path.of(System.getProperty("user.home")),
                context.err())) {
            // 서버 도구의 버전과 서버의 기록을 먼저 본다
            ServerInfo info = ServerInfo.from(Proc.of(ssh.command(ServerInfo.command(deploy.site())))
                    .capture()
                    .run());
            info.verifyVersion(KaslVersion.current(), server.alias());
            info.verifyIdentity(deploy.site(), server);
            deploy.verifyStrategy(info);

            String domain = siteConf.getOrDefault("SITE_DOMAIN", "");
            deploy.summary(ids.imageId(), server, domain, info, FileOps.sha256(root.resolve(SiteConf.PATH)))
                    .forEach(out::println);
            // 운영 주체의 법적 성격: 빠지거나 받지 않는 운영 주체의 종류, "모름"이 남았으면 경고만 한다
            LegalProfileCheck.warnings(root)
                    .forEach(context.err()::println);
            ProductionConfirm.confirm(context, server, deploy.site(), domain, "배포합니다.", deploy.yes(), stdin, terminal);

            out.println("이미지 전송 중…");
            transfer(deploy.image(), ssh.command(deploy.loadCommand()));
            if (dbImage != null) {
                out.println("DB 이미지 전송 중…");
                transfer(dbImage, ssh.command(deploy.loadCommand()));
            }

            out.println("SBOM 전송 중… (" + String.join(", ", sboms.keySet()) + ")");
            out.flush();
            SbomTransfer.send(sboms, deploy.site(), version, (command, file) -> Proc.of(ssh.command(command))
                    .stdinFile(file)
                    .run());

            out.println("서버에서 배포를 실행합니다…");
            out.flush();
            int code = Proc.of(ssh.interactive(deploy.runCommand(ids.imageId(), ids.dbImageId())))
                    .stdinInherit()
                    .run()
                    .exitCode();
            if (code == 0) {
                // 이 PC의 배포 기록: sbom find가 운영 서버의 버전을 여기서 읽는다
                store.recordDeployment(deploy.site(), server.alias(), server.display(), server.production(),
                        deploy.image(), ids.imageId(), version);
                out.println("배포 기록: " + store.siteDir(deploy.site())
                        .resolve("deployments.log"));
            } else if (code == SSH_DISCONNECTED) {
                disconnected(deploy, server, deploy.zeroDowntime(info)).forEach(context.err()::println);
            }
            return code;
        }
    }

    /** 서버의 배포가 도는 동안 SSH가 끊겼을 때의 안내. 서버는 끝까지 하므로 바로 다시 배포하지 않고 결과부터 보게 한다. */
    static List<String> disconnected(DeployArgs deploy, ServersConf.Server server, boolean zeroDowntime) {
        List<String> next = zeroDowntime
                ? List.of("  3. 배포되었으면 사이트를 확인합니다. 방문자의 요청을 이미 새 앱이 받습니다.")
                : List.of("  3. 배포되었으면 확인 링크로 확인하고 점검 모드를 비활성화합니다.",
                        "       kasl-cmd " + deploy.site() + " issue-preview-link --reason=\"배포 확인\"",
                        "       maint off " + deploy.site());
        List<String> lines = new ArrayList<>(List.of("", "SSH 연결이 끊겼습니다. 서버는 시작한 배포를 끝까지 계속합니다.", "",
                "이어서 할 일", "  1. WireGuard를 확인하고 서버에 다시 접속합니다.",
                "       ssh " + (server.sshPort() == 22 ? "" : "-p " + server.sshPort() + " ") + server.sshUser() + "@"
                        + server.sshHost(),
                "  2. 배포가 끝났는지와 결과를 봅니다.", "       kasl-deploy status " + deploy.site()));
        lines.addAll(next);
        lines.addAll(List.of("     시작하지 못했거나 실패했으면 이 명령을 다시 실행합니다.", "",
                "이 PC의 배포 기록(sbom find가 읽습니다)에는 이번 배포가 남지 않습니다."));
        return List.copyOf(lines);
    }

    private static void transfer(String image, List<String> sink) {
        Pipeline.Result result = ImageTransfer.send(List.of("podman", "save", image), sink);
        if (!result.ok()) {
            // 하위 명령이 이미 오류를 찍었으므로 종료 코드만 넘긴다
            throw new DevToolException(result.exitCode(), "");
        }
    }

    private static boolean imageExists(String image) {
        return Proc.of("podman", "image", "exists", image)
                .run()
                .ok();
    }

    private static String inspect(String image, String format) {
        return Proc.of("podman", "image", "inspect", "--format", format, image)
                .capture()
                .run()
                .orThrow()
                .out();
    }
}
