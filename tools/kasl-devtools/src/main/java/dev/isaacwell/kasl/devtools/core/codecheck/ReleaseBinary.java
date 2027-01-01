package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;

/**
 * 공식 릴리스의 실행 파일 하나. CI는 컨테이너를 쓰지 않으므로 이미지뿐인 도구(hadolint, actionlint, shellcheck, gitleaks)를 이것으로 받는다: 고정한 주소에서 받고
 * sha256을 고정값과 대조한 뒤에만 쓴다. 받은 것은 사용자 캐시({@code $XDG_CACHE_HOME/kasl/check-tools}, 없으면
 * {@code ~/.cache/kasl/check-tools})에 두고 다시 쓴다.
 *
 * @param url
 *            https 주소. {@code .tar.gz}면 풀어서 그 안의 실행 파일을 쓰고, 아니면 받은 파일을 그대로 쓴다
 * @param sha256
 *            받은 파일의 sha256(소문자 16진수)
 */
public record ReleaseBinary(String url, String sha256) {

    private static final Pattern PINNED = Pattern.compile("^(https://[^\\s@]+)@sha256:([0-9a-f]{64})$");

    /**
     * 이 PC에 맞는 고정값의 이름({@code BIN_<도구>_LINUX_AMD64}, {@code BIN_<도구>_LINUX_ARM64}). 리눅스 x86_64·aarch64가 아니면 null(CI 러너는
     * 이 둘이다).
     *
     * @param tool
     *            도구 이름(대문자, 예: {@code HADOLINT})
     */
    public static @Nullable String key(String tool) {
        return key(tool, Os.isLinux(), Os.containerArch());
    }

    /** OS와 CPU로 고른다. 테스트가 쓴다. */
    static @Nullable String key(String tool, boolean linux, String containerArch) {
        if (!linux || !(containerArch.equals("amd64") || containerArch.equals("arm64"))) {
            return null;
        }
        return "BIN_" + tool + "_LINUX_" + containerArch.toUpperCase(Locale.ROOT);
    }

    /**
     * 고정값({@code <https 주소>@sha256:<다이제스트>})을 읽는다.
     *
     * @throws DevToolException
     *             형식이 틀렸을 때
     */
    public static ReleaseBinary parse(String name, String value) {
        Matcher matcher = PINNED.matcher(value);
        if (!matcher.matches()) {
            throw DevToolException
                    .fail(CheckTools.RESOURCE + "의 " + name + "가 https 주소와 sha256으로 고정되지 않았습니다: " + value);
        }
        return new ReleaseBinary(matcher.group(1), matcher.group(2));
    }

    /** 받은 도구를 두는 곳. */
    public static Path cacheDir(Map<String, String> env) {
        String xdg = env.get("XDG_CACHE_HOME");
        Path base = xdg != null && !xdg.isBlank()
                ? Path.of(xdg)
                : Path.of(System.getProperty("user.home"), ".cache");
        return base.resolve("kasl")
                .resolve("check-tools");
    }

    /**
     * 받아 둔 실행 파일. 없으면 받아서 sha256을 대조하고 푼다.
     *
     * @param cache
     *            받은 도구를 두는 곳
     * @param name
     *            도구 이름
     * @param executable
     *            실행 파일의 이름
     * @param say
     *            내려받기 전에 알릴 곳
     * @return 실행 파일
     * @throws DevToolException
     *             받지 못했거나 sha256이 다르거나 풀지 못했을 때
     */
    public Path install(Path cache, String name, String executable, Consumer<String> say) {
        Path dir = cache.resolve(name + "-" + sha256.substring(0, 16));
        Path installed = dir.resolve(executable);
        if (Files.isRegularFile(installed) && Files.isExecutable(installed)) {
            return installed;
        }
        try {
            Files.createDirectories(cache);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Path temp = FileOps.tempDir(cache, name + "-download-");
        try {
            String fileName = url.substring(url.lastIndexOf('/') + 1);
            Path download = temp.resolve(fileName);
            say.accept(name + "를 공식 릴리스에서 받습니다: " + url);
            download(download);
            String actual = FileOps.sha256(download);
            if (!actual.equals(sha256)) {
                throw DevToolException.fail(name + "의 sha256이 고정값과 다릅니다(받은 파일 " + actual + "): " + url);
            }
            Path staged = Files.createDirectories(temp.resolve("staged"));
            Path binary = unpack(download, temp.resolve("unpacked"), executable);
            Files.move(binary, staged.resolve(executable));
            FileOps.makeExecutable(staged.resolve(executable));
            if (Files.isDirectory(dir)) {
                FileOps.deleteRecursively(dir);
            }
            Files.move(staged, dir, StandardCopyOption.ATOMIC_MOVE);
            return installed;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            FileOps.deleteRecursively(temp);
        }
    }

    private void download(Path target) {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(10))
                .GET()
                .build();
        try {
            HttpResponse<Path> response = client.send(request, HttpResponse.BodyHandlers.ofFile(target));
            if (response.statusCode() != 200) {
                throw DevToolException.fail("받지 못했습니다(" + response.statusCode() + "): " + url);
            }
        } catch (IOException e) {
            throw DevToolException.fail("받지 못했습니다(" + e.getMessage() + "): " + url);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw DevToolException.fail("다운로드를 중단했습니다: " + url);
        }
    }

    /**
     * 받은 파일에서 실행 파일을 꺼낸다. {@code .tar.gz}면 {@code into}에 풀고 그 안에서 이름이 {@code executable}인 파일을 찾는다. 아니면 받은 파일이 실행 파일이다.
     */
    static Path unpack(Path download, Path into, String executable) throws IOException {
        Files.createDirectories(into);
        if (!download.getFileName()
                .toString()
                .endsWith(".tar.gz")) {
            return Files.move(download, into.resolve(executable));
        }
        ProcResult result = Proc.of(List.of("tar", "-xzf", download.toString(), "-C", into.toString()))
                .capture()
                .mergeStderr()
                .timeout(Duration.ofMinutes(5))
                .run();
        if (!result.ok()) {
            throw DevToolException.fail("풀지 못했습니다(tar): " + download.getFileName() + " " + result.stdout()
                    .strip());
        }
        try (Stream<Path> files = Files.walk(into)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName()
                            .toString()
                            .equals(executable))
                    .findFirst()
                    .orElseThrow(() -> DevToolException.fail("받은 파일에 " + executable + "가 없습니다: " + download
                            .getFileName()));
        }
    }
}
