package dev.isaacwell.kasl.repotools.linuxcheck;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Launcher;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.ExecutableBits;

/**
 * 리눅스 검사 컨테이너. {@code check deploy}가 서버 스크립트·{@code systemd-analyze}·Quadlet 생성기·{@code visudo}·{@code nft}를 운영 서버와 같은
 * Ubuntu LTS 안에서 돌린다. 리눅스 호스트도 같은 컨테이너를 쓰므로 OS마다 결과가 같다.
 *
 * <ul>
 * <li>이미지는 저장소의 {@value #CONTAINERFILE}로 이 PC에서 빌드한다(자기 아키텍처. 레지스트리에 올리지 않는다). 이름은
 * {@value #IMAGE_NAME}{@code :<Containerfile 내용 해시 16자>}라 파일이 그대로면 다시 쓰고 고치면 새로 빌드한다. 빌드는 PC 전체 잠금 안에서 한 번에 하나만 한다.
 * <li>컨테이너와 볼륨은 {@value #CONTAINER_PREFIX}{@code <실행 id>}로 만들고 끝나면(중단해도) 지운다. 네트워크 없이(루프백만), 이 PC의 사용자로
 * ({@code --userns=keep-id}) 돈다.
 * <li><b>이 PC의 폴더를 붙이지 않는다</b>: 작업 폴더는 볼륨({@value #BOX_ROOT}, 리눅스 파일 시스템)의 {@value #WORK}이고, 검사할 저장소의 파일은 띄울 때
 * {@value #SRC}에 복사해 넣는다(권한은 리눅스·macOS는 이 PC의 것, Windows는 {@link ExecutableBits#byContent}가 정한 것). Windows의 공유 폴더는 모든
 * 파일이 0777로 보이고 경로가 {@code C:\…}라 서버 스크립트·systemd·visudo의 권한 검사와 경로가 맞지 않는다. 검사(Java)는 파일을 {@link #fs()}(컨테이너 안에 띄운 파일
 * 통로)로 읽고 쓴다.
 * <li>명령은 {@code podman exec}로 돌린다({@link #wrap}). 명령의 낱말과 환경 변수는 base64로 바꿔 넘기고 컨테이너 안의 진입점({@code box-exec})이 푼다:
 * Windows의 Java는 인자 안의 큰따옴표를 이스케이프하지 않는다. 환경 변수는 이 PC의 것을 물려받지 않고 준 것과 이미지의 것만 쓴다.
 * <li><b>막는 것</b>: 명령의 낱말이나 환경 변수에 이 PC의 저장소·작업 폴더 경로나 Windows 경로({@code C:\})가 들어 있으면 띄우기 전에
 * {@link IllegalArgumentException}으로 멈춘다({@link #requireBoxArgument}). 이 PC의 작업 폴더({@code Proc.dir})도 받지 않는다. 리눅스에서도 같은
 * 검사가 돌아(이 PC의 저장소 경로는 컨테이너 안에 없다) Windows에서만 드러날 잘못을 리눅스의 검사에서도 잡는다.
 * </ul>
 *
 * 쓸 수 없으면({@link #open}이 이유를 돌려준다) 부르는 쪽이 리눅스 검사를 건너뛴 검사로 적는다.
 */
public final class LinuxBox implements Launcher {

    /** 이미지 정의(저장소 루트에 대한 상대 경로). */
    public static final String CONTAINERFILE = "tools/kasl-repo-tools/src/main/linux-check/Containerfile";
    /** 명령의 진입점(저장소 루트에 대한 상대 경로). 이미지에 넣지 않고 띄울 때 복사한다(이미지 태그는 Containerfile만 본다). */
    static final String EXEC_SOURCE = "tools/kasl-repo-tools/src/main/linux-check/box-exec.sh";
    /** 파일 통로(저장소 루트에 대한 상대 경로). */
    static final String FS_SOURCE = "tools/kasl-repo-tools/src/main/linux-check/box-fs.py";
    /** 이미지 이름(태그는 Containerfile 내용 해시). */
    public static final String IMAGE_NAME = "localhost/kasl-dev-linux-check";
    /** 컨테이너와 볼륨 이름 접두어. {@code check all}이 중단 뒤 {@code kasl-dev-}로 남은 것을 찾는다. */
    public static final String CONTAINER_PREFIX = "kasl-dev-linuxbox-";
    /** 컨테이너 안의 PATH(Ubuntu 이미지의 기본값). 스크립트에 가짜 명령 폴더를 앞에 붙일 때 쓴다. */
    public static final String PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin";
    /** 볼륨을 붙이는 곳. */
    public static final String BOX_ROOT = "/kasl";
    /** 작업 폴더(볼륨 안). */
    public static final String WORK = BOX_ROOT + "/work";
    /** 저장소에서 복사해 넣은 파일(볼륨 안, 저장소와 같은 상대 경로). */
    public static final String SRC = BOX_ROOT + "/src";
    /** 진입점과 파일 통로를 두는 곳(볼륨이 아니라 컨테이너의 파일 시스템). */
    static final String HELPERS = "/tmp/kasl-box";
    static final String EXEC = HELPERS + "/box-exec";
    static final String FS = HELPERS + "/box-fs.py";
    /** 이미지 빌드를 한 번에 하나만 하는 PC 전체 잠금의 이름. */
    static final String BUILD_LOCK = "linux-check-image";

    /** Windows 경로(드라이브 문자 뒤 {@code :\}). 리눅스 명령의 낱말에는 나오지 않는다. */
    private static final Pattern WINDOWS_PATH = Pattern.compile("(?<![A-Za-z0-9])[A-Za-z]:\\\\");

    private final String podman;
    private final String container;
    private final String volume;
    private final String image;
    private final List<String> hostPaths;
    private final Runnable remove;
    private final Cleanups.Registration cleanup;
    private @Nullable ChannelFs fs;
    private @Nullable Boolean unshare;

    private LinuxBox(String podman, String container, String volume, String image, List<String> hostPaths,
            Runnable remove, Cleanups.Registration cleanup) {
        this.podman = podman;
        this.container = container;
        this.volume = volume;
        this.image = image;
        this.hostPaths = hostPaths;
        this.remove = remove;
        this.cleanup = cleanup;
    }

    /** {@link #open}의 결과: 컨테이너, 또는 쓸 수 없는 이유. */
    public record Opened(@Nullable LinuxBox box, String reason) {
    }

    /** 이미지 태그: Containerfile 내용(줄 끝을 LF로 맞춘 것)의 sha256 앞 16자. Windows에서 CRLF로 받아도 같은 태그다. */
    public static String imageTag(String containerfile) {
        return FileOps.sha256(containerfile.replace("\r\n", "\n"))
                .substring(0, 16);
    }

    /**
     * 볼륨과 컨테이너를 만들고(이미지가 없으면 먼저 빌드한다) 저장소의 파일을 {@value #SRC}에 넣는다.
     *
     * @param hostWork
     *            이 PC의 작업 폴더(이미지 빌드 기록과 오류 출력을 둔다. 컨테이너에 붙이지 않는다)
     * @param sources
     *            컨테이너에 넣을 저장소의 폴더·파일(저장소 루트에 대한 상대 경로, {@code /}로 나눔)
     */
    public static Opened open(Context context, Path root, Path hostWork, List<String> sources) {
        if (!Tools.has("podman")) {
            return new Opened(null, "리눅스 검사 컨테이너를 실행할 podman이 없습니다");
        }
        // 볼륨의 하위 폴더를 마운트하는 기능(subpath)이 없으면 Caddy 실험이 알기 어려운 오류로 실패하므로 건너뛰지 않고 여기서 실패로 멈춘다
        String versionProblem = podmanVersionProblem(Proc
                .of("podman", "version", "--format", "{{.Client.Version}}/{{.Server.Version}}")
                .capture()
                .stderr(Sink.discard())
                .run()
                .out());
        if (versionProblem != null) {
            throw DevToolException.fail(versionProblem);
        }
        removeStale(context);
        Path containerfile = root.resolve(CONTAINERFILE);
        String text;
        try {
            text = Files.readString(containerfile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new Opened(null, "리눅스 검사 이미지의 정의가 없습니다: " + CONTAINERFILE);
        }
        String image = IMAGE_NAME + ":" + imageTag(text);
        Podman engine = Podman.using("podman");
        Path log = hostWork.resolve("linux-check-image.log");
        // 빌드는 몇 분 걸리고 출력을 기록에만 쓰므로 무엇을 하는지 먼저 알린다. 이미지가 있으면(보통) 아무것도 찍지 않는다
        boolean missing = !engine.imageExists(image);
        long buildStart = System.nanoTime();
        if (missing) {
            context.out()
                    .println(GuideText.fold("리눅스 검사 이미지를 만듭니다(이미지 정의를 고친 뒤 처음 한 번, 몇 분 걸릴 수 있습니다. 기록: " + log + ")"));
        }
        String built = HostLocks.call(BUILD_LOCK, () -> build(engine, image, containerfile, text, log));
        if (built != null) {
            return new Opened(null, built);
        }
        if (missing) {
            context.out()
                    .println("리눅스 검사 이미지를 만들었습니다(" + seconds(buildStart) + "초)");
        }
        long start = System.nanoTime();
        context.out()
                .println("리눅스 검사 컨테이너를 실행합니다");
        String name = CONTAINER_PREFIX + RunId.current();
        Runnable remove = () -> {
            Proc.of("podman", "rm", "--force", "--ignore", "--time", "0", name)
                    .quiet()
                    .run();
            Proc.of("podman", "volume", "rm", "--force", name)
                    .quiet()
                    .run();
        };
        remove.run();
        Cleanups.Registration cleanup = context.cleanups()
                .register("리눅스 검사 컨테이너와 볼륨 지우기", remove);
        Path runErrors = hostWork.resolve("linux-check-run.err");
        boolean started = engine.command("volume", "create", "--label", "dev.isaacwell.kasl.purpose=check-deploy", name)
                .stdout(Sink.discard())
                .stderr(Sink.file(runErrors))
                .run()
                .ok()
                && engine.command("run", "--detach", "--rm", "--name", name, "--network", "none", "--userns=keep-id",
                        "--security-opt", "label=disable", "--volume", name + ":" + BOX_ROOT, image, "sleep",
                        "infinity")
                        .stdout(Sink.discard())
                        .stderr(Sink.file(runErrors))
                        .run()
                        .ok();
        if (!started) {
            remove.run();
            cleanup.close();
            return new Opened(null, "리눅스 검사 컨테이너를 실행하지 못했습니다(" + firstLine(runErrors) + ")");
        }
        List<String> hostPaths = List.of(root.toAbsolutePath()
                .normalize()
                .toString(),
                hostWork.toAbsolutePath()
                        .normalize()
                        .toString());
        LinuxBox box = new LinuxBox("podman", name, name, image, hostPaths, remove, cleanup);
        String problem = box.prepare(context, root, hostWork, sources);
        if (problem != null) {
            box.close();
            return new Opened(null, problem);
        }
        context.out()
                .println("리눅스 검사 컨테이너를 준비했습니다(" + seconds(start) + "초)");
        return new Opened(box, "");
    }

    private static long seconds(long startNanos) {
        return Math.round((System.nanoTime() - startNanos) / 1e9);
    }

    /** Podman의 최소 메이저 버전: 볼륨의 하위 폴더 붙이기({@code --mount type=volume,…,subpath=}). */
    public static final int MIN_PODMAN_MAJOR = 5;

    private static final Pattern MAJOR = Pattern.compile("^v?(\\d+)\\.");

    /**
     * {@code podman version --format {{.Client.Version}}/{{.Server.Version}}}의 출력이 {@value #MIN_PODMAN_MAJOR} 이상이 아니면
     * 이유. 서버(podman machine, 원격)가 있으면 그것을, 없으면 클라이언트를 본다. 컨테이너를 만드는 것은 서버다.
     */
    public static @Nullable String podmanVersionProblem(String output) {
        String text = output.strip();
        int slash = text.indexOf('/');
        String client = slash < 0
                ? text
                : text.substring(0, slash)
                        .strip();
        String server = slash < 0
                ? ""
                : text.substring(slash + 1)
                        .strip();
        String version = server.isEmpty() || server.startsWith("<") ? client : server;
        Matcher matcher = MAJOR.matcher(version);
        if (!matcher.find()) {
            return "Podman 버전을 읽지 못했습니다(" + (text.isEmpty() ? "출력 없음" : text) + "). Podman " + MIN_PODMAN_MAJOR
                    + " 이상 필요(볼륨 subpath)";
        }
        int major = Integer.parseInt(matcher.group(1));
        return major >= MIN_PODMAN_MAJOR
                ? null
                : "Podman " + MIN_PODMAN_MAJOR + " 이상 필요(볼륨 subpath), 지금 " + version
                        + ". 새 버전의 Podman을 설치하세요(macOS·Windows는 podman machine도 다시 만듭니다)";
    }

    /**
     * 이전에 강제로 끝난 실행(신호 KILL, 전원 등)이 남긴 {@value #CONTAINER_PREFIX}{@code <실행 id>} 컨테이너와 볼륨을 지운다. 그 실행 id의 프로세스가 없는 것만
     * 지운다: 다른 작업 트리에서 지금 도는 check deploy의 것은 건드리지 않는다.
     */
    private static void removeStale(Context context) {
        List<String> containers = RunId.staleNames(podmanNames("ps", "-a", "--format", "{{.Names}}"), CONTAINER_PREFIX,
                RunId::isStale);
        for (String name : containers) {
            Proc.of("podman", "rm", "--force", "--ignore", "--time", "0", name)
                    .quiet()
                    .run();
        }
        List<String> volumes = RunId.staleNames(podmanNames("volume", "ls", "--format", "{{.Name}}"), CONTAINER_PREFIX,
                RunId::isStale);
        for (String name : volumes) {
            Proc.of("podman", "volume", "rm", "--force", name)
                    .quiet()
                    .run();
        }
        if (!containers.isEmpty() || !volumes.isEmpty()) {
            List<String> all = new ArrayList<>(containers);
            volumes.stream()
                    .filter(volume -> !all.contains(volume))
                    .forEach(all::add);
            context.out()
                    .println("앞서 끝난 check deploy가 남긴 리눅스 검사 컨테이너·볼륨을 지웠습니다: " + String.join(" ", all));
        }
    }

    private static List<String> podmanNames(String... args) {
        List<String> command = new ArrayList<>(List.of("podman"));
        command.addAll(List.of(args));
        return Proc.of(command)
                .capture()
                .stderr(Sink.discard())
                .run()
                .lines();
    }

    /** 이미지가 없으면 빌드한다. 실패하면 이유, 아니면 null. */
    private static @Nullable String build(Podman engine, String image, Path containerfile, String text, Path log) {
        if (engine.imageExists(image)) {
            return null;
        }
        Path parent = containerfile.getParent();
        ProcResult result = engine
                .command("build", "--tag", image, "--label",
                        "dev.isaacwell.kasl.containerfile-sha256=" + FileOps.sha256(text.replace("\r\n", "\n")),
                        "--file",
                        containerfile.toString(), String.valueOf(parent))
                .stdout(Sink.file(log))
                .mergeStderr()
                .run();
        return result.ok() ? null : "리눅스 검사 이미지를 만들지 못했습니다(기록: " + log + ")";
    }

    /** 진입점과 파일 통로를 넣고, 작업 폴더를 만들고, 저장소의 파일을 넣는다. 문제가 있으면 이유. */
    private @Nullable String prepare(Context context, Path root, Path hostWork, List<String> sources) {
        for (Map.Entry<String, String> helper : Map.of(EXEC, EXEC_SOURCE, FS, FS_SOURCE)
                .entrySet()) {
            String body;
            try {
                body = Files.readString(root.resolve(helper.getValue()), StandardCharsets.UTF_8)
                        .replace("\r\n", "\n");
            } catch (IOException e) {
                return "리눅스 검사 컨테이너의 도우미가 없습니다: " + helper.getValue();
            }
            // 큰따옴표 없는 고정 스크립트(Windows의 인자 문제와 상관없다). 내용은 표준 입력으로 넘긴다
            boolean installed = Proc
                    .of(podman, "exec", "--interactive", container, "sh", "-c",
                            "mkdir -p " + HELPERS + " && cat >" + helper.getKey() + " && chmod 755 " + helper.getKey())
                    .stdin(body)
                    .quiet()
                    .run()
                    .ok();
            if (!installed) {
                return "리눅스 검사 컨테이너에 도우미를 넣지 못했습니다(" + helper.getKey() + ")";
            }
        }
        try {
            ChannelFs channel = ChannelFs.start(List.of(podman, "exec", "--interactive", container, "python3", FS),
                    context.cleanups(), hostWork.resolve("linux-check-fs.err"));
            fs = channel;
            channel.mkdirs(BoxPath.of(WORK));
            channel.mkdirs(BoxPath.of(SRC));
            List<BoxFs.Upload> files = uploads(root, sources, Os.isWindows());
            context.out()
                    .println("저장소 파일 " + files.size() + "개를 컨테이너에 넣습니다");
            channel.putAll(files);
        } catch (RuntimeException e) {
            return "리눅스 검사 컨테이너의 파일 통로를 열지 못했습니다(" + e.getMessage() + ")";
        }
        if (!Proc.of("true")
                .via(this)
                .quiet()
                .run()
                .ok()) {
            return "리눅스 검사 컨테이너에서 명령을 실행하지 못했습니다";
        }
        return null;
    }

    /**
     * 저장소의 파일을 {@value #SRC}에 넣는다. 권한은 리눅스·macOS에서는 이 PC의 파일과 같고, Windows에서는 내용으로 정한다({@link ExecutableBits#byContent}:
     * 첫 줄이 {@code #!}이면 755, 그 밖은 644). 링크는 넣지 않는다.
     */
    public static void upload(BoxFs fs, Path root, List<String> sources, boolean windows) {
        fs.putAll(uploads(root, sources, windows));
    }

    /** {@link #upload}가 넣을 파일(경로, 내용, 권한). */
    static List<BoxFs.Upload> uploads(Path root, List<String> sources, boolean windows) {
        List<BoxFs.Upload> uploads = new ArrayList<>();
        for (String source : sources) {
            Path start = root.resolve(source);
            List<Path> files;
            try (Stream<Path> walk = Files.walk(start)) {
                files = walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .sorted()
                        .toList();
            } catch (IOException e) {
                throw new IllegalStateException("컨테이너에 넣을 저장소 파일을 읽지 못했습니다: " + source, e);
            }
            for (Path file : files) {
                String relative = slashed(root.relativize(file));
                String mode = windows
                        ? ExecutableBits.byContent(root, file) ? "755" : "644"
                        : posixMode(file);
                try {
                    uploads.add(new BoxFs.Upload(BoxPath.of(SRC)
                            .resolve(relative), Files.readAllBytes(file), mode));
                } catch (IOException e) {
                    throw new IllegalStateException("저장소 파일을 읽지 못했습니다: " + relative, e);
                }
            }
        }
        return uploads;
    }

    /**
     * 상대 경로를 {@code /}로 잇는다. 이름 안의 {@code \}(리눅스·macOS에서는 이름의 글자, systemd의 {@code \x2d})를 구분자로 바꾸지 않는다.
     */
    public static String slashed(Path relative) {
        List<String> parts = new ArrayList<>();
        for (Path part : relative) {
            parts.add(part.toString());
        }
        return String.join("/", parts);
    }

    private static String posixMode(Path file) {
        try {
            return octal(Files.getPosixFilePermissions(file, LinkOption.NOFOLLOW_LINKS));
        } catch (IOException | UnsupportedOperationException e) {
            return "644";
        }
    }

    /** 권한 집합을 8진수({@code 755})로. */
    static String octal(Set<PosixFilePermission> permissions) {
        int bits = 0;
        for (PosixFilePermission permission : permissions) {
            bits |= switch (permission) {
                case OWNER_READ -> 0400;
                case OWNER_WRITE -> 0200;
                case OWNER_EXECUTE -> 0100;
                case GROUP_READ -> 040;
                case GROUP_WRITE -> 020;
                case GROUP_EXECUTE -> 010;
                case OTHERS_READ -> 04;
                case OTHERS_WRITE -> 02;
                case OTHERS_EXECUTE -> 01;
            };
        }
        return Integer.toOctalString(bits);
    }

    private static String firstLine(Path file) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return lines.isEmpty() ? "오류 출력 없음" : lines.getFirst();
        } catch (IOException e) {
            return "오류 출력 없음";
        }
    }

    public String container() {
        return container;
    }

    /** 작업 폴더와 넣은 저장소 파일이 든 볼륨의 이름. 다른 컨테이너(Caddy 실험)는 {@link #mountArgs}로 그 아래 폴더를 붙인다. */
    public String volume() {
        return volume;
    }

    public String image() {
        return image;
    }

    /** 컨테이너 안의 파일. */
    public BoxFs fs() {
        if (fs == null) {
            throw new IllegalStateException("리눅스 검사 컨테이너의 파일 통로가 열리지 않았습니다");
        }
        return fs;
    }

    /**
     * 다른 컨테이너에 볼륨 안의 폴더를 붙이는 인자({@code --mount type=volume,source=<볼륨>,target=<곳>,subpath=<폴더>[,readonly]}).
     *
     * @param folder
     *            볼륨 안의 폴더({@value #BOX_ROOT} 아래)
     */
    public List<String> mountArgs(BoxPath folder, String target, boolean readOnly) {
        return volumeMountArgs(volume, folder, target, readOnly);
    }

    static List<String> volumeMountArgs(String volume, BoxPath folder, String target, boolean readOnly) {
        BoxPath root = BoxPath.of(BOX_ROOT);
        if (!folder.startsWith(root) || folder.equals(root)) {
            throw new IllegalArgumentException("볼륨 밖의 폴더는 붙일 수 없습니다: " + folder);
        }
        return List.of("--mount", "type=volume,source=" + volume + ",target=" + target + ",subpath="
                + folder.relativeTo(root) + (readOnly ? ",readonly" : ""));
    }

    /** {@code podman exec -i <컨테이너> box-exec <base64로 바꾼 낱말…>}. 작업 폴더·입출력 파일은 {@link #launcher(BoxIo)}로 준다. */
    @Override
    public List<String> wrap(List<String> command, @Nullable Path dir, Map<String, String> env) {
        return execCommand(podman, container, hostPaths, BoxIo.NONE, command, dir, env);
    }

    /** 작업 폴더·입출력 파일을 컨테이너 안에서 정해 돌리는 {@link Launcher}. */
    public Launcher launcher(BoxIo io) {
        return (command, dir, env) -> execCommand(podman, container, hostPaths, io, command, dir, env);
    }

    static List<String> execCommand(String podman, String container, List<String> hostPaths, BoxIo io,
            List<String> command, @Nullable Path dir, Map<String, String> env) {
        if (dir != null) {
            throw new IllegalArgumentException(
                    "리눅스 검사 컨테이너의 명령에 이 PC의 작업 폴더를 주었습니다(BoxIo.in으로 컨테이너 안의 폴더를 줍니다): " + dir);
        }
        List<String> words = new ArrayList<>(io.options());
        env.forEach((name, value) -> {
            requireBoxArgument(value, hostPaths);
            words.add("env=" + name + "=" + value);
        });
        words.add("--");
        for (String arg : command) {
            requireBoxArgument(arg, hostPaths);
            words.add(arg);
        }
        List<String> exec = new ArrayList<>(List.of(podman, "exec", "--interactive", container, EXEC));
        for (String word : words) {
            exec.add(encode(word));
        }
        return exec;
    }

    /** 진입점({@code box-exec})이 푸는 낱말: {@code a} 뒤에 UTF-8의 base64. Windows의 명령줄에서도 깨지지 않는 글자만 쓴다. */
    static String encode(String word) {
        return "a" + Base64.getEncoder()
                .encodeToString(word.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 컨테이너에 넘길 낱말이나 환경 변수 값에 이 PC의 경로가 없는지 본다. 이 PC의 저장소·작업 폴더 경로(Windows는 대소문자를 가리지 않는다)나 Windows 경로 ({@code C:\})가
     * 있으면 {@link IllegalArgumentException}. 컨테이너에는 이 PC의 폴더를 붙이지 않으므로 그런 경로는 어느 OS에서나 잘못이다.
     */
    public static void requireBoxArgument(String value, List<String> hostPaths) {
        for (String host : hostPaths) {
            if (!ambiguousHostPath(host) && containsPath(value, host)) {
                throw new IllegalArgumentException(
                        "이 PC의 경로를 리눅스 검사 컨테이너의 명령에 넘기려 했습니다(컨테이너 안의 경로 BoxPath를 씁니다): " + value);
            }
        }
        if (WINDOWS_PATH.matcher(value)
                .find()) {
            throw new IllegalArgumentException(
                    "Windows 경로를 리눅스 검사 컨테이너의 명령에 넘기려 했습니다(컨테이너 안의 경로 BoxPath를 씁니다): " + value);
        }
    }

    /**
     * 문자열만으로는 컨테이너 안의 경로와 구분할 수 없는 이 PC의 경로인가: 세그먼트가 하나뿐인 짧은 경로({@code /tmp}, {@code /home}, {@code /})와
     * {@value #BOX_ROOT}와 겹치는 경로(같거나 그 안, 그 위). {@link #requireBoxArgument}는 이런 경로를 막지 않는다. Windows 경로는 그대로 막는다.
     */
    static boolean ambiguousHostPath(String host) {
        if (!host.startsWith("/")) {
            return false;
        }
        String trimmed = host.replaceAll("/+$", "");
        long segments = trimmed.chars()
                .filter(ch -> ch == '/')
                .count();
        return segments < 2 || trimmed.equals(BOX_ROOT) || trimmed.startsWith(BOX_ROOT + "/")
                || BOX_ROOT.startsWith(trimmed + "/");
    }

    /**
     * 값 안에 이 경로가 경로의 경계에서 들어 있는가: 앞은 값의 처음이거나 경로에 쓰지 않는 글자({@code =}, {@code :}, 공백 등), 뒤는 끝이거나 구분자이거나 경로에 쓰지 않는
     * 글자다({@code /home/me/kasl}은 {@code /home/me/kasl2}·{@code /x/home/me/kasl}에 걸리지 않는다). Windows 경로({@code \} 또는
     * {@code :}가 든 것)는 대소문자를 가리지 않는다.
     */
    static boolean containsPath(String value, String host) {
        String trimmed = host.replaceAll("[/\\\\]+$", "");
        if (trimmed.isEmpty()) {
            return false;
        }
        boolean ignoreCase = trimmed.indexOf('\\') >= 0 || trimmed.indexOf(':') >= 0;
        String haystack = ignoreCase ? value.toLowerCase(Locale.ROOT) : value;
        String needle = ignoreCase ? trimmed.toLowerCase(Locale.ROOT) : trimmed;
        int from = 0;
        while (true) {
            int at = haystack.indexOf(needle, from);
            if (at < 0) {
                return false;
            }
            int end = at + needle.length();
            boolean startOk = at == 0 || !isPathChar(haystack.charAt(at - 1));
            boolean endOk = end == haystack.length() || haystack.charAt(end) == '/' || haystack.charAt(end) == '\\'
                    || !isPathChar(haystack.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            from = at + 1;
        }
    }

    private static boolean isPathChar(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '.' || ch == '_' || ch == '-' || ch == '~' || ch == '/'
                || ch == '\\';
    }

    /** 이 낱말에 이 실행의 저장소·작업 폴더 경로가 없는지 본다. 다른 컨테이너의 명령을 만드는 쪽도 같은 규칙을 쓴다. */
    public void requireBoxArgument(String value) {
        requireBoxArgument(value, hostPaths);
    }

    /** 컨테이너 안에 이 명령이 있는가({@code command -v}). */
    public boolean has(String tool) {
        return Proc.of("sh", "-c", "command -v \"$1\"", "_", tool)
                .via(this)
                .quiet()
                .run()
                .ok();
    }

    /** 컨테이너 안의 이 경로가 실행할 수 있는 파일인가. */
    public boolean isExecutable(String path) {
        return Proc.of("test", "-x", path)
                .via(this)
                .quiet()
                .run()
                .ok();
    }

    /**
     * 권한 없는 사용자·네트워크 이름공간을 만들 수 있는가({@code unshare --user --map-root-user --net true}). {@code nft --check}가 이 안에서 돈다:
     * 컨테이너에 {@code NET_ADMIN}을 주지 않고, 새 이름공간의 root로 규칙을 해석만 한다. 엔진의 seccomp 설정에 따라 막힐 수 있어 실제로 해 본다.
     */
    public boolean canUnshare() {
        if (unshare == null) {
            unshare = Proc.of("unshare", "--user", "--map-root-user", "--net", "true")
                    .via(this)
                    .quiet()
                    .run()
                    .ok();
        }
        return unshare;
    }

    /** 파일 통로를 닫고 컨테이너와 볼륨을 지운다. */
    public void close() {
        if (fs != null) {
            fs.close();
        }
        remove.run();
        cleanup.close();
    }
}
