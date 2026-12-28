package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Podman;

/**
 * 검사 도구의 고정 버전 목록({@value #RESOURCE}). 이 도구의 리소스이고 KASL 저장소는 같은 파일을 경로로 읽는다. 값의 형식은 파일 머리말에 있다.
 */
public final class CheckTools {

    /** 리소스 이름(클래스패스). */
    public static final String RESOURCE = "kasl/check-images.env";

    private static final Pattern PINNED_IMAGE = Pattern
            .compile("^[a-z0-9./-]+:([A-Za-z0-9._-]+)@sha256:[0-9a-f]{64}$");
    private static final Pattern PINNED_PACKAGE = Pattern.compile("^[a-z0-9._-]+==([0-9]+(\\.[0-9]+)*)$");
    private static final Pattern DATE = Pattern.compile("^[0-9]{4}-[0-9]{2}-[0-9]{2}$");

    private CheckTools() {
    }

    /** 이 도구에 든 목록. */
    public static EnvFile bundled() {
        try (InputStream in = CheckTools.class.getClassLoader()
                .getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("리소스가 없습니다: " + RESOURCE);
            }
            return EnvFile.parse(Path.of(RESOURCE), new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 고정한 이미지를 다이제스트로({@code docker.io/zricethezav/gitleaks@sha256:…}). 없거나 버전과 다이제스트로 고정되지 않았으면 멈춘다.
     *
     * @param name
     *            {@code IMAGE_…} 이름
     */
    public static String image(EnvFile pins, String name) {
        return Podman.imageByDigest(pinnedImage(pins, name));
    }

    /** 고정한 PyPI 패키지({@code 이름==버전}). 없거나 버전으로 고정되지 않았으면 멈춘다. */
    public static String pypiPackage(EnvFile pins, String name) {
        String value = pins.require(name);
        if (!PINNED_PACKAGE.matcher(value)
                .matches()) {
            throw DevToolException.fail(pins.path() + "의 " + name + "가 버전으로 고정되지 않았습니다(이름==버전): " + value);
        }
        return value;
    }

    /** PyPI로 받을 때 고르는 파일의 마지막 날짜({@code PYPI_EXCLUDE_NEWER}, {@code YYYY-MM-DD}). 없거나 형식이 틀렸으면 멈춘다. */
    public static String pypiExcludeNewer(EnvFile pins) {
        String value = pins.require("PYPI_EXCLUDE_NEWER");
        if (!DATE.matcher(value)
                .matches()) {
            throw DevToolException.fail(pins.path() + "의 PYPI_EXCLUDE_NEWER가 날짜(YYYY-MM-DD)가 아닙니다: " + value);
        }
        return value;
    }

    /**
     * 고정한 PyPI 패키지를 uv로 부르는 명령의 앞부분({@code uv tool run --isolated --exclude-newer <날짜> --from <패키지>==<버전> <명령>}).
     */
    public static List<String> uvx(String pypiPackage, String excludeNewer, String executable) {
        return List.of("uv", "tool", "run", "--isolated", "--exclude-newer", excludeNewer, "--from", pypiPackage,
                executable);
    }

    /**
     * 이 PC에 맞는 공식 릴리스의 실행 파일({@code BIN_<도구>_LINUX_<CPU>}). 리눅스 x86_64·aarch64가 아니거나 목록에 없으면 null.
     *
     * @param tool
     *            도구 이름(대문자)
     */
    static @Nullable ReleaseBinary binary(EnvFile pins, String tool) {
        String key = ReleaseBinary.key(tool);
        if (key == null) {
            return null;
        }
        String value = pins.get(key);
        return value == null ? null : ReleaseBinary.parse(key, value);
    }

    /** 이미지 태그의 버전(앞의 {@code v}는 뗀다). */
    static String imageVersion(EnvFile pins, String name) {
        Matcher matcher = PINNED_IMAGE.matcher(pinnedImage(pins, name));
        if (!matcher.matches()) {
            throw new IllegalStateException(name);
        }
        String tag = matcher.group(1);
        return tag.startsWith("v") ? tag.substring(1) : tag;
    }

    private static String packageVersion(String pinned) {
        return pinned.substring(pinned.indexOf("==") + 2);
    }

    private static String pinnedImage(EnvFile pins, String name) {
        String value = pins.require(name);
        if (!PINNED_IMAGE.matcher(value)
                .matches()) {
            throw DevToolException.fail(pins.path() + "의 " + name + "가 버전과 다이제스트로 고정되지 않았습니다: " + value);
        }
        return value;
    }

    /** Semgrep. 이미지에 진입점이 없어 이름을 붙여 부른다. PyPI에도 같은 버전이 있다(CI가 uvx로 받는다). */
    public static PinnedTool semgrep(EnvFile pins) {
        String version = imageVersion(pins, "IMAGE_SEMGREP");
        return new PinnedTool("semgrep", "semgrep", List.of("--version"), version, image(pins, "IMAGE_SEMGREP"),
                List.of("semgrep"), "semgrep==" + version, pypiExcludeNewer(pins), null);
    }

    /** hadolint(이미지에 진입점이 없다). */
    public static PinnedTool hadolint(EnvFile pins) {
        return new PinnedTool("hadolint", "hadolint", List.of("--version"), imageVersion(pins, "IMAGE_HADOLINT"),
                image(pins, "IMAGE_HADOLINT"), List.of("hadolint"), null, null, binary(pins, "HADOLINT"));
    }

    /** actionlint(이미지의 진입점이 actionlint다). */
    public static PinnedTool actionlint(EnvFile pins) {
        return new PinnedTool("actionlint", "actionlint", List.of("--version"), imageVersion(pins, "IMAGE_ACTIONLINT"),
                image(pins, "IMAGE_ACTIONLINT"), List.of(), null, null, binary(pins, "ACTIONLINT"));
    }

    /** shellcheck(이미지의 진입점이 shellcheck다). */
    public static PinnedTool shellcheck(EnvFile pins) {
        return new PinnedTool("shellcheck", "shellcheck", List.of("--version"), imageVersion(pins, "IMAGE_SHELLCHECK"),
                image(pins, "IMAGE_SHELLCHECK"), List.of(), null, null, binary(pins, "SHELLCHECK"));
    }

    /** gitleaks(이미지의 진입점이 gitleaks다). */
    public static PinnedTool gitleaks(EnvFile pins) {
        return new PinnedTool("gitleaks", "gitleaks", List.of("version"), imageVersion(pins, "IMAGE_GITLEAKS"),
                image(pins, "IMAGE_GITLEAKS"), List.of(), null, null, binary(pins, "GITLEAKS"));
    }

    /** zizmor(PyPI로만 받는다). */
    public static PinnedTool zizmor(EnvFile pins) {
        String pinned = pypiPackage(pins, "PYPI_ZIZMOR");
        return new PinnedTool("zizmor", "zizmor", List.of("--version"), packageVersion(pinned), null, List.of(),
                pinned, pypiExcludeNewer(pins), null);
    }

    /** squawk(PyPI의 squawk-cli로만 받는다). */
    public static PinnedTool squawk(EnvFile pins) {
        String pinned = pypiPackage(pins, "PYPI_SQUAWK");
        return new PinnedTool("squawk", "squawk", List.of("--version"), packageVersion(pinned), null, List.of(),
                pinned, pypiExcludeNewer(pins), null);
    }
}
