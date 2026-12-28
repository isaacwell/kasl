package dev.isaacwell.kasl.repotools.manual;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * 설명서의 PDF({@code build manual operator})를 만드는 브라우저 이미지. 화면 E2E의 브라우저 이미지({@code IMAGE_BROWSERS})에 한글 글꼴(Noto CJK)과 한국어
 * UI 언어를 더한 파생 이미지다. 정의는 {@value #DIR}에 있다.
 *
 * <ul>
 * <li>이 PC에서 빌드한다(자기 아키텍처. 레지스트리에 올리지 않는다). 이름은 {@value #IMAGE_NAME}{@code :<정의 폴더 파일들의 내용 해시 16자>}라 파일이 그대로면 다시 쓰고 고치면
 * 새로 빌드한다. 빌드는 PC 전체 잠금 안에서 한 번에 하나만 한다. 기반 이미지가 없으면 먼저 받는다.
 * <li>브라우저 컨테이너({@link BrowserContainer})는 환경 변수 {@value #IMAGE_ENV}로 이 이미지를 띄운다({@link #using}). 화면 E2E는 이 이미지를 쓰지
 * 않는다.
 * </ul>
 */
public final class ManualBrowser {

    /** 이미지 정의 폴더(저장소 루트에 대한 상대 경로). */
    static final String DIR = "tools/kasl-repo-tools/src/main/manual-browser";
    /** 이미지 이름(태그는 정의 폴더의 내용 해시). */
    public static final String IMAGE_NAME = "localhost/kasl-dev-manual-browsers";
    /** {@link BrowserContainer}가 띄울 이미지를 읽는 환경 변수. */
    static final String IMAGE_ENV = "KASL_BROWSERS_IMAGE";
    /** 이미지 빌드를 한 번에 하나만 하는 PC 전체 잠금의 이름. */
    static final String BUILD_LOCK = "manual-browser-image";

    private ManualBrowser() {
    }

    /**
     * 이미지를 준비하고(없으면 기반 이미지를 받은 뒤 빌드한다) 그 이름을 돌려준다. 만들지 못하면 멈춘다.
     *
     * @param work
     *            빌드 기록을 둘 폴더
     */
    static String ensure(Context context, Path work) {
        Path dir = context.root()
                .resolve(DIR);
        String image = IMAGE_NAME + ":" + tag(read(dir));
        Podman podman = Podman.using(context.env("KASL_CONTAINER", "podman"));
        if (!podman.imageExists(image)) {
            BrowserContainer.ensureImage(context);
            HostLocks.run(BUILD_LOCK, () -> build(context, podman, image, dir, work));
        }
        return image;
    }

    /** 브라우저 컨테이너({@link BrowserContainer})가 이 이미지를 띄우게 한 {@link Context}. */
    static Context using(Context context, String image) {
        Map<String, String> env = new LinkedHashMap<>(context.env());
        env.put(IMAGE_ENV, image);
        return new Context(context.workspace(), context.cwd(), Map.copyOf(env), context.out(), context.err(),
                context.cleanups());
    }

    private static void build(Context context, Podman podman, String image, Path dir, Path work) {
        if (podman.imageExists(image)) {
            return;
        }
        context.out()
                .println("설명서용 브라우저 이미지에 한글 글꼴을 더합니다(처음 한 번): " + image);
        context.out()
                .flush();
        Path log = work.resolve("manual-browser-image.log");
        try {
            Files.createDirectories(work);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        boolean built = podman.command("build", "--tag", image, "--file", dir.resolve("Containerfile")
                .toString(), dir.toString())
                .stdout(Sink.file(log))
                .mergeStderr()
                .run()
                .ok();
        if (!built) {
            throw DevToolException.fail("설명서용 브라우저 이미지를 만들지 못했습니다(기록: " + log + "). 인터넷 연결을 확인하고 다시 실행하세요");
        }
    }

    /** 정의 폴더의 파일(이름 순, 줄 끝을 LF로 맞춘 내용). */
    static Map<String, String> read(Path dir) {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> list = Files.list(dir)) {
            for (Path file : list.filter(Files::isRegularFile)
                    .toList()) {
                files.put(file.getFileName()
                        .toString(),
                        Files.readString(file, StandardCharsets.UTF_8)
                                .replace("\r\n", "\n"));
            }
        } catch (IOException e) {
            throw DevToolException.fail("설명서용 브라우저 이미지의 정의가 없습니다: " + DIR);
        }
        if (!files.containsKey("Containerfile")) {
            throw DevToolException.fail("설명서용 브라우저 이미지의 정의가 없습니다: " + DIR + "/Containerfile");
        }
        return files;
    }

    /** 이미지 태그: 파일 이름과 내용을 이름 순으로 이은 것의 sha256 앞 16자. Windows에서 CRLF로 받아도 같은 태그다. */
    static String tag(Map<String, String> files) {
        StringBuilder text = new StringBuilder();
        new TreeMap<>(files).forEach((name, content) -> text.append(name)
                .append('\0')
                .append(content.replace("\r\n", "\n"))
                .append('\0'));
        return FileOps.sha256(text.toString())
                .substring(0, 16);
    }
}
