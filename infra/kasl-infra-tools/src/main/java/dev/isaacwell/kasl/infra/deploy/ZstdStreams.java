package dev.isaacwell.kasl.infra.deploy;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.github.luben.zstd.ZstdOutputStream;
import com.github.luben.zstd.util.Native;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * zstd-jni를 쓰는 유일한 곳. 다른 클래스는 zstd-jni를 쓰지 않는다({@code InfraCommandsTest}의 경계 테스트가 막는다).
 *
 * <p>
 * zstd-jni는 처음 쓰일 때 네이티브 라이브러리를 {@code File.createTempFile("libzstd-jni-<버전>", <확장자>, 폴더)}로 풀어 {@code System.load}하고
 * 곧바로 지우려 하며 {@code deleteOnExit}도 건다. 폴더를 주지 않으면 {@code java.io.tmpdir}다. Windows는 불러온 DLL을 JVM이 끝날 때까지 지우지 못하고
 * {@code deleteOnExit}도 실패해, 운영자 PC에서 {@code ops deploy}를 돌릴 때마다 OS의 임시 폴더에 1MB씩 쌓인다. 그래서 처음 쓰기 전에 {@link #folder}에 풀게
 * 하고({@link Native#load(java.io.File)}), 그 전에 그 폴더에서 앞선 실행이 남긴 {@code libzstd-jni-*}를 지운다. 지우지 못하면(Windows에서 다른 명령이 아직
 * 불러 쓰는 중) 그대로 둔다. 리눅스·macOS는 zstd-jni가 불러온 뒤 곧바로 지워 남는 것이 없다.
 */
final class ZstdStreams {

    /** zstd-jni가 푼 라이브러리 파일 이름의 앞부분. */
    static final String LIBRARY_PREFIX = "libzstd-jni-";

    /** zstd-jni의 폴더 지정 시스템 속성. 주어져 있으면 그 폴더를 쓴다(테스트 JVM은 공통 Gradle 플러그인이 작업의 임시 폴더로 준다). */
    static final String FOLDER_PROPERTY = "ZstdTempFolder";

    /**
     * 이보다 오래된 것만 지운다. 다른 JVM이 막 풀어 아직 {@code System.load}하지 않은 파일을 지우지 않게 한다(리눅스는 열린 파일도 지워지고, Windows도 쓰기를 마치고 불러오기
     * 전에는 잠기지 않는다).
     */
    static final Duration STALE_AFTER = Duration.ofMinutes(10);

    private static boolean loaded;

    private ZstdStreams() {
    }

    /**
     * 수준 {@code level}, 작업 스레드 {@code workers}로 압축해 {@code target}에 쓰는 스트림. 처음 부르면 네이티브 라이브러리를 {@link #folder}에서 불러온다.
     */
    static OutputStream compressing(OutputStream target, int level, int workers) throws IOException {
        load();
        ZstdOutputStream zstd = new ZstdOutputStream(new BufferedOutputStream(target, 1 << 16), level);
        zstd.setWorkers(workers);
        return new BufferedOutputStream(zstd, 1 << 16);
    }

    /** 앞선 실행이 남긴 라이브러리를 치우고 {@link #folder}에서 불러온다. 두 번째부터는 아무것도 하지 않는다. */
    static synchronized void load() {
        if (loaded) {
            return;
        }
        Path folder = folder(System.getProperty(FOLDER_PROPERTY), System.getProperty("user.home"));
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            throw DevToolException.fail("압축 라이브러리를 풀 폴더를 만들지 못했습니다: " + folder + " (" + e.getMessage() + ")");
        }
        sweep(folder, Instant.now()
                .minus(STALE_AFTER), Files::delete);
        Native.load(folder.toFile());
        loaded = true;
    }

    /**
     * 라이브러리를 풀 폴더. {@code ZstdTempFolder}가 주어져 있으면 그것, 아니면 {@code ~/.cache/kasl-dev/native}(개발 도구의 사용자 폴더,
     * {@code HostLocks}와 같은 곳). 사이트의 빌드 폴더가 아니다: {@code gradlew clean}과 {@code installKaslDev}(Sync)가 지우는 곳에 두면 실행 중인
     * 명령의 파일과 엇갈린다. 사용자 폴더({@code user.home})가 비었거나 절대 경로가 아니면 지금 폴더 아래 {@code .cache}에 풀지 않고 멈춘다.
     */
    static Path folder(@Nullable String property, @Nullable String userHome) {
        if (property != null && !property.isBlank()) {
            return Path.of(property);
        }
        if (userHome == null || userHome.isBlank() || !isAbsolutePath(userHome)) {
            throw DevToolException.fail("압축 라이브러리를 풀 사용자 폴더를 알 수 없습니다(user.home: "
                    + (userHome == null ? "없음" : "\"" + userHome + "\"")
                    + "). HOME(Windows는 USERPROFILE) 환경 변수를 확인하거나 -D" + FOLDER_PROPERTY + "=<폴더>로 폴더를 주세요.");
        }
        return Path.of(userHome, ".cache", "kasl-dev", "native");
    }

    /** 절대 경로인가. 이 OS에서 경로로 읽을 수 없는 값(Windows의 {@code ?} 등)도 절대 경로가 아니다. */
    private static boolean isAbsolutePath(String value) {
        try {
            return Path.of(value)
                    .isAbsolute();
        } catch (InvalidPathException e) {
            return false;
        }
    }

    /** 파일 하나를 지운다. 테스트가 Windows의 잠긴 파일을 흉내 낸다. */
    @FunctionalInterface
    interface Deleter {
        void delete(Path path) throws IOException;
    }

    /**
     * {@code folder} 바로 아래에서 {@code cutoff}보다 먼저 고친 {@code libzstd-jni-*} 파일을 지운다. 지우지 못한 것(다른 명령이 불러 쓰는 중)은 그대로 둔다.
     *
     * @return 지운 파일 수
     */
    static int sweep(Path folder, Instant cutoff, Deleter deleter) {
        int removed = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder, LIBRARY_PREFIX + "*")) {
            for (Path entry : entries) {
                try {
                    if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS) || !Files.getLastModifiedTime(entry,
                            LinkOption.NOFOLLOW_LINKS)
                            .toInstant()
                            .isBefore(cutoff)) {
                        continue;
                    }
                    deleter.delete(entry);
                    removed++;
                } catch (IOException e) {
                    // 다른 명령이 불러 쓰는 중이다(Windows). 그 명령이 끝난 뒤의 실행이 지운다
                }
            }
        } catch (IOException e) {
            // 폴더를 읽지 못하면 치우지 않는다. 불러오기는 zstd-jni가 따로 실패를 알린다
        }
        return removed;
    }
}
