package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * CI에서 이미지를 빌드하고(레지스트리에 올리지 않음) 취약점을 검사한다. 안내는 {@code docs/site-guide/release-deploy.md}에 있다.
 *
 * <pre>
 *   ./kasl build image &lt;이미지 파일&gt;    ./gradlew build가 만든 jar로 이미지를 만들어 파일(tar)로 저장합니다
 *   ./kasl check image &lt;이미지 파일&gt;    trivy 컨테이너가 소켓 없이 이미지 파일과 화면 패키지의 목록을 읽는다. 수정 가능한 HIGH 이상이면 실패
 * </pre>
 *
 * <ul>
 * <li>환경 변수(build): {@code KASL_IMAGE_TAG}(이미지 이름, 기본 {@code localhost/ci-image:scan}), {@code KASL_IMAGE_PLATFORM}(기본
 * {@code linux/amd64}. 개발 PC에서 직접 띄워 보거나 x86_64 에뮬레이션이 없으면 그 PC의 것), {@code KASL_IMAGE_SKIP_BUILD=1}(이미 만든 jar를 쓴다).
 * <li>이미지 파일의 상대 경로는 사이트 루트에 대해 푼다.
 * <li>Containerfile은 KASL 기본값이다. 사이트 루트에 {@code Containerfile}이 있으면 그것을 쓰고 경고한다. 빌드 문맥은 실행 jar 하나만 든 임시 폴더다.
 * <li>build는 실행 jar의 프론트 SBOM을 {@code <이미지 파일>.sbom-frontend.cdx.json}으로 이미지 파일 곁에 두고 check가 함께
 * 검사한다({@link VulnerabilityScan}). jar에 없으면 build가, 곁에 없으면 check가 멈춘다.
 * <li>여기서 만든 이미지는 운영에 쓰지 않는다. 운영 이미지는 릴리스 빌드 VM에서 {@code release build}가 다시 만들고, {@code release scan}이 같은
 * 검사({@link VulnerabilityScan})로 본다.
 * <li>trivy는 설치하지 않는다: 다이제스트로 고정한 공식 이미지를 루트 없는 Podman으로 돌린다({@link Trivy}). 취약점 DB는 볼륨 {@value Trivy#CACHE_VOLUME}에
 * 둔다.
 * <li>종료 코드: 0, 1(도구 없음, jar가 하나가 아님, 화면 패키지의 목록 없음, 화면 패키지의 취약점), 2(사용법). 빌드·podman·trivy가 실패하면 그 종료 코드.
 * </ul>
 */
public final class ImageCommand implements CommandAction {

    static final String USAGE = """
            사용법: ./kasl build image <이미지 파일>    ./gradlew build가 만든 jar로 이미지를 만들어 파일(tar)로 저장합니다
                   ./kasl check image <이미지 파일>    이미지 파일과 화면 패키지의 취약점을 검사합니다. 수정 가능한 HIGH 이상이 있으면 실패합니다""";

    private final Containers containers;

    public ImageCommand() {
        this(Containers.podman());
    }

    ImageCommand(Containers containers) {
        this.containers = containers;
    }

    /** 등록할 경로: {@code build image}(CI의 이미지 빌드)와 {@code check image}(취약점 검사). 하위 명령은 고정 인자로 넘긴다. */
    public static List<Command> commands() {
        ImageCommand image = new ImageCommand();
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        return List.of(
                new Alias("build image", image, List.of("build"), "CI용 앱 이미지를 빌드해 이미지 파일로 저장합니다(운영에 사용하지 않습니다)", USAGE,
                        Section.BUILD_TEST, site),
                new Alias("check image", image, List.of("scan"), "이미지 파일과 화면 패키지의 취약점을 검사합니다(trivy 컨테이너)", USAGE,
                        Section.CHECK,
                        site));
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        if (args.size() != 2) {
            throw DevToolException.usage(USAGE);
        }
        Path archive = context.root()
                .resolve(args.get(1));
        return switch (args.getFirst()) {
            case "build" -> build(context, archive);
            case "scan" -> scan(context, archive);
            default -> throw DevToolException.usage(USAGE);
        };
    }

    private int build(Context context, Path archive) throws IOException {
        // 이미지 이름과 CPU 종류. 개발 PC에서 직접 띄워 보려면 KASL_IMAGE_PLATFORM을 그 PC의 것(linux/arm64)으로 준다
        String tag = context.env("KASL_IMAGE_TAG", "localhost/ci-image:scan");
        String platform = context.env("KASL_IMAGE_PLATFORM", "linux/amd64");
        Path root = context.root();
        if (!containers.available()) {
            throw DevToolException.fail("도구가 없습니다: podman");
        }
        if (!context.flag("KASL_IMAGE_SKIP_BUILD")) {
            Containers.orExit(Proc.of(Tools.gradlew(root)
                    .toString(), "build", "--no-daemon")
                    .dir(root)
                    .run());
        }
        // 실행 jar는 하나다(-plain.jar는 라이브러리가 들지 않은 jar라 뺀다)
        List<String> jars = AppImage.executableJars(root);
        if (jars.size() != 1) {
            throw DevToolException.fail("실행 jar가 하나가 아닙니다: " + AppImage.describe(jars));
        }
        Path parent = archive.toAbsolutePath()
                .getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        AppImage.deleteIfExists(archive);
        Path frontendSbom = Sboms.besideImage(archive);
        AppImage.deleteIfExists(frontendSbom);
        if (!Sboms.extract(root.resolve(jars.getFirst()), Sboms.JAR_FRONTEND, frontendSbom)) {
            throw DevToolException.fail("실행 jar에 화면 패키지의 목록(SBOM)이 없습니다: " + Sboms.JAR_FRONTEND
                    + " (프론트 빌드를 건너뛰지 않았는지 확인하세요)");
        }
        Path temp = AppImage.tempDir(root, "image-");
        context.cleanups()
                .register("이미지 빌드 문맥 삭제", () -> FileOps.deleteRecursively(temp));
        // 운영 서버는 x86_64다. Containerfile에 실행 단계(RUN)가 있어 다른 CPU의 PC에서는 에뮬레이션이 필요하다(없으면 안내와 함께 실패한다)
        AppImage.build(containers, root, jars.getFirst(), platform, tag, temp, context.err());
        containers.save(tag, archive);
        return Exit.OK;
    }

    private int scan(Context context, Path archive) {
        Path frontendSbom = Sboms.besideImage(archive);
        if (containers.available() && Files.isRegularFile(archive) && !Files.isRegularFile(frontendSbom)) {
            throw DevToolException.fail(new GuideText()
                    .line("오류: 이미지 파일 곁에 화면 패키지의 목록(SBOM)이 없어 취약점을 검사할 수 없습니다.")
                    .item("없는 파일", frontendSbom.toString())
                    .text("CI용 이미지이면 이미지 파일을 다시 만듭니다.")
                    .command("./kasl build image <이미지 파일>")
                    .text("릴리스의 이미지이면 릴리스 검사를 사용합니다.")
                    .command("./kasl release scan <이미지 파일>")
                    .toString());
        }
        return VulnerabilityScan.run(context, containers, Map.of("앱 이미지", archive), frontendSbom);
    }
}
