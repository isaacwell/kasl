package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;

/**
 * 앱 이미지 만들기. {@code build image}와 {@code release build}가 함께 쓴다.
 *
 * <p>
 * 빌드 문맥은 실행 jar 하나만 복사한 임시 폴더라 {@code .containerignore}가 필요 없다. Containerfile은 사이트 루트의 것이 있으면 그것, 없으면 KASL 기본값(리소스)이다.
 */
final class AppImage {

    /** 실행 jar가 있는 폴더(사이트 루트에 대해). */
    static final String LIBS = "backend/build/libs";

    /** 실행 jar에 꼭 있어야 하는 프론트 산출물(앞부분). 없으면 운영 환경의 앱이 시작하지 않는다. */
    static final List<String> FRONTEND_ENTRIES = List.of("BOOT-INF/classes/kasl-frontend/kasl-manifest.json",
            "BOOT-INF/classes/kasl-frontend/client/");

    private AppImage() {
    }

    /**
     * {@link #LIBS} 바로 아래의 실행 jar들. {@code -plain.jar}는 라이브러리가 들지 않은 jar라 뺀다. 사이트 루트에 대한
     * 경로({@code backend/build/libs/<이름>})를 이름 순으로 돌려준다.
     */
    static List<String> executableJars(Path root) {
        Path libs = root.resolve(LIBS);
        List<String> jars = new ArrayList<>();
        if (!Files.isDirectory(libs)) {
            return jars;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(libs, "*.jar")) {
            for (Path file : files) {
                String name = file.getFileName()
                        .toString();
                if (!name.endsWith("-plain.jar")) {
                    jars.add(LIBS + "/" + name);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Collections.sort(jars);
        return jars;
    }

    /** 알림에 쓰는 jar 목록. 빈칸으로 잇고, 비었으면 "없음"이다. */
    static String describe(List<String> jars) {
        return jars.isEmpty() ? "없음" : String.join(" ", jars);
    }

    /** 실행 jar에 없는 프론트 산출물의 첫 항목. 모두 있으면 null. */
    static @Nullable String missingFrontendEntry(Path jar) {
        List<String> names = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                names.add(entry.getName());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String wanted : FRONTEND_ENTRIES) {
            if (names.stream()
                    .noneMatch(name -> name.startsWith(wanted))) {
                return wanted;
            }
        }
        return null;
    }

    /**
     * 앱 이미지를 빌드한다. 빌드 문맥(jar 하나)과 꺼낸 Containerfile은 {@code tempDir} 아래에 둔다(지우는 것은 부른 쪽).
     *
     * @param jar
     *            사이트 루트에 대한 실행 jar의 경로
     * @return 쓴 Containerfile
     */
    static ReleaseResources.Choice build(Containers containers, Path root, String jar, String platform, String tag,
            Path tempDir, PrintStream err) {
        ReleaseResources.Choice containerfile = ReleaseResources.choose(root, "Containerfile",
                ReleaseResources.APP_CONTAINERFILE, tempDir.resolve("containerfile"), err);
        Path context = tempDir.resolve("context");
        Path source = root.resolve(jar);
        String name = source.getFileName()
                .toString();
        try {
            Files.createDirectories(context);
            Files.copy(source, context.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try {
            containers.build(platform, false, name, tag, containerfile.path(), context);
        } catch (DevToolException e) {
            String hint = ForeignPlatform.hint(platform, Os.containerArch());
            throw hint == null ? e : new DevToolException(e.exitCode(), hint);
        }
        return containerfile;
    }

    /** 파일을 지운다. 없으면 넘어간다. */
    static void deleteIfExists(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 빌드용 임시 폴더({@code build/kasl-image/} 아래). */
    static Path tempDir(Path root, String prefix) {
        return FileOps.tempDir(root.resolve("build/kasl-image"), prefix);
    }
}
