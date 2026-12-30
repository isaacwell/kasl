package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * 고정 버전의 도구를 띄우는 방법 하나. {@link #prepare}가 방식({@link ToolMode})에 맞춰 고르고, 쓸 수 없으면 {@link #unavailable()}에 까닭을 둔다.
 *
 * <p>
 * 도구는 {@code mount} 폴더 안의 {@code workDir}에서 돈다. 인자의 경로는 {@code workDir}에 대한 상대 경로로 준다: 컨테이너는 {@code mount}를
 * {@code /src}에 읽기 전용으로 붙이고(네트워크 없음, SELinux 레이블은 바꾸지 않는다) 그 안의 같은 자리에서 돈다.
 */
public final class ToolLaunch {

    /** 컨테이너 안에서 {@code mount}를 붙이는 자리. */
    static final String CONTAINER_ROOT = "/src";

    private static int containers;

    private final PinnedTool tool;
    private final List<String> prefix;
    private final boolean container;
    private final String how;
    private final @Nullable String unavailable;
    private final Path mount;
    private final String workDir;

    private ToolLaunch(PinnedTool tool, List<String> prefix, boolean container, String how,
            @Nullable String unavailable, Path mount, String workDir) {
        this.tool = tool;
        this.prefix = List.copyOf(prefix);
        this.container = container;
        this.how = how;
        this.unavailable = unavailable;
        this.mount = mount;
        this.workDir = workDir;
    }

    /** 이미지를 이 PC의 Podman에 준비한다(없으면 받는다). 준비되면 null, 아니면 까닭이다: Podman이 없거나 받지 못했다(Podman 오류의 마지막 줄을 붙인다). */
    public static @Nullable String prepareImage(String image, Consumer<String> say) {
        if (!Tools.has("podman")) {
            return "podman이 없습니다";
        }
        if (Podman.using("podman")
                .imageExists(image)) {
            return null;
        }
        say.accept("검사에 사용할 이미지를 내려받습니다: " + image);
        ProcResult result = Proc.of("podman", "pull", "--quiet", image)
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .timeout(Duration.ofMinutes(10))
                .run();
        if (result.ok()) {
            return null;
        }
        return "이미지를 받지 못했습니다: " + image + lastLine(result.stderr());
    }

    /**
     * 방식에 맞춰 띄우는 방법을 고른다.
     *
     * @param mount
     *            도구가 볼 폴더(컨테이너면 읽기 전용으로 붙인다)
     * @param workDir
     *            {@code mount} 안의 작업 폴더({@code /}로 나눈 상대 경로, 루트면 빈 글)
     * @param say
     *            내려받기 전에 알릴 곳
     */
    public static ToolLaunch prepare(PinnedTool tool, ToolMode mode, Path mount, String workDir,
            Consumer<String> say) {
        if (mode != ToolMode.PINNED && localMatches(tool)) {
            return new ToolLaunch(tool, List.of(tool.executable()), false, "이 PC의 " + tool.name() + " " + tool
                    .version(), null, mount, workDir);
        }
        String image = tool.image();
        String pypi = tool.pypiPackage();
        ReleaseBinary binary = mode == ToolMode.PINNED ? null : tool.binary();
        String missing = null;
        if (mode != ToolMode.CI && image != null) {
            missing = prepareImage(image, say);
            if (missing == null) {
                return new ToolLaunch(tool, List.of(), true, "고정 이미지 " + image, null, mount, workDir);
            }
            // 이미지를 쓸 수 없으면 같은 버전을 PyPI나 공식 릴리스에서 받는다
        }
        if (pypi != null) {
            List<String> uvx = uvx(tool, pypi);
            String pypiMissing = preparePypi(uvx, pypi, say);
            if (pypiMissing != null) {
                return unavailable(tool, pypiMissing, mount, workDir);
            }
            return new ToolLaunch(tool, uvx, false, "uvx " + pypi, null, mount, workDir);
        }
        if (binary != null) {
            try {
                Path installed = binary.install(ReleaseBinary.cacheDir(System.getenv()), tool.name(), tool
                        .executable(), say);
                return new ToolLaunch(tool, List.of(installed.toString()), false, "공식 릴리스 " + binary.url(), null,
                        mount, workDir);
            } catch (DevToolException | UncheckedIOException e) {
                return unavailable(tool, tool.name() + " " + tool.version() + "을 공식 릴리스에서 받지 못했습니다: " + e
                        .getMessage(), mount, workDir);
            }
        }
        if (missing != null) {
            return unavailable(tool, missing, mount, workDir);
        }
        return unavailable(tool, tool.name() + " " + tool.version()
                + "이 이 PC에 없고 이 PC에 맞는 공식 릴리스의 고정값도 없습니다(CI는 리눅스 x86_64·aarch64에서 받습니다)", mount, workDir);
    }

    private static List<String> uvx(PinnedTool tool, String pypi) {
        String excludeNewer = tool.pypiExcludeNewer();
        if (excludeNewer == null) {
            return List.of("uv", "tool", "run", "--isolated", "--from", pypi, tool.executable());
        }
        return CheckTools.uvx(pypi, excludeNewer, tool.executable());
    }

    private static ToolLaunch unavailable(PinnedTool tool, String reason, Path mount, String workDir) {
        return new ToolLaunch(tool, List.of(), false, "", reason, mount, workDir);
    }

    private static boolean localMatches(PinnedTool tool) {
        if (!Tools.has(tool.executable())) {
            return false;
        }
        List<String> command = new ArrayList<>();
        command.add(tool.executable());
        command.addAll(tool.versionArgs());
        ProcResult result = Proc.of(command)
                .capture()
                .mergeStderr()
                .timeout(Duration.ofMinutes(1))
                .run();
        return result.ok() && tool.matchesVersion(result.stdout());
    }

    private static @Nullable String preparePypi(List<String> uvx, String pypi, Consumer<String> say) {
        if (!Tools.has("uv")) {
            return "uv가 없어 " + pypi + "를 받을 수 없습니다";
        }
        say.accept(pypi + "를 준비합니다(처음 한 번은 내려받습니다)");
        List<String> version = new ArrayList<>(uvx);
        version.add("--version");
        ProcResult result = Proc.of(version)
                .capture()
                .stderr(Sink.capture())
                .timeout(Duration.ofMinutes(10))
                .run();
        if (result.ok()) {
            return null;
        }
        return pypi + "를 받지 못했습니다" + lastLine(result.stderr());
    }

    private static String lastLine(String text) {
        List<String> lines = text.strip()
                .lines()
                .toList();
        return lines.isEmpty()
                ? ""
                : " (" + lines.getLast()
                        .strip() + ")";
    }

    /** 쓸 수 없으면 그 까닭. */
    public @Nullable String unavailable() {
        return unavailable;
    }

    /** 고른 방법(사람이 읽는 글). */
    public String how() {
        return how;
    }

    /** 고정 이미지 컨테이너로 도는가. */
    public boolean container() {
        return container;
    }

    /**
     * 도구를 부르는 프로세스. 쓸 수 없으면 멈춘다.
     *
     * @param env
     *            도구에 줄 환경 변수
     */
    public Proc proc(List<String> args, Map<String, String> env) {
        if (unavailable != null) {
            throw new IllegalStateException(tool.name() + ": " + unavailable);
        }
        List<String> command = new ArrayList<>();
        if (container) {
            String image = tool.image();
            if (image == null) {
                throw new IllegalStateException(tool.name());
            }
            command.addAll(List.of("podman", "run", "--rm", "--name", containerName(), "--network", "none",
                    "--security-opt", "label=disable", "--volume",
                    mount.toAbsolutePath() + ":" + CONTAINER_ROOT + ":ro",
                    "--workdir", workDir.isEmpty() ? CONTAINER_ROOT : CONTAINER_ROOT + "/" + workDir));
            for (Map.Entry<String, String> entry : env.entrySet()) {
                command.add("--env");
                command.add(entry.getKey() + "=" + entry.getValue());
            }
            command.add(image);
            command.addAll(tool.imageCommand());
            command.addAll(args);
            return Proc.of(command);
        }
        command.addAll(prefix);
        command.addAll(args);
        return Proc.of(command)
                .dir(workDir.isEmpty() ? mount : mount.resolve(workDir))
                .env(env);
    }

    private String containerName() {
        synchronized (ToolLaunch.class) {
            containers++;
            return "kasl-dev-" + tool.name() + "-" + RunId.current() + "-" + containers;
        }
    }
}
