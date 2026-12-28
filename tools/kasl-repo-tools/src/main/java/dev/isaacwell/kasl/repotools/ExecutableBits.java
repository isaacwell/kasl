package dev.isaacwell.kasl.repotools;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * POSIX 권한이 없는 파일 시스템(Windows)에서 파일의 실행 비트를 정하는 규칙. 첫 두 바이트가 {@code #!}이고 {@link #NOT_EXECUTABLE}에 없으면 실행 파일(755)이고, 그
 * 밖은 644다. git의 기록은 읽지 않는다: zip으로 받아 {@code git init; git add -A}한 저장소는 모두 100644라 믿을 수 없다.
 *
 * <p>
 * 서버 도구 번들({@code build server-tools})과 {@code check deploy}가 컨테이너에 넣는 파일이 이 규칙을 쓴다. 리눅스·macOS는 파일의 실제 권한을 쓴다. 저장소
 * 테스트({@code ExecutableBitsRepositoryTest})가 git의 권한과 이 규칙이 같은지 본다.
 */
public final class ExecutableBits {

    /**
     * 첫 줄이 {@code #!}이지만 실행 파일이 아닌 저장소 파일(저장소 루트에 대한 경로) → 이유. 쓰이지 않는 항목(없는 파일, {@code #!}이 아닌 파일, git에서 100755인 파일)은
     * 저장소 테스트가 실패시킨다.
     */
    public static final Map<String, String> NOT_EXECUTABLE = Map.of("infra/server/host/etc/nftables.conf.in",
            "nft -f로 읽는 설정 템플릿(서버 설정 스크립트가 값을 채워 /etc/nftables.conf로 씀, 직접 실행하지 않음)");

    private ExecutableBits() {
    }

    /**
     * 이 파일이 실행 파일인가. POSIX 권한이 있는 파일 시스템이면 파일의 실행 권한, 아니면 {@link #byContent}.
     *
     * @param root
     *            저장소 루트({@link #NOT_EXECUTABLE}의 경로를 맞춘다)
     */
    public static boolean executable(Path root, Path file) {
        return posix(file) ? Files.isExecutable(file) : byContent(root, file);
    }

    /** 이 파일 시스템에 POSIX 권한이 있는가. */
    public static boolean posix(Path path) {
        return path.getFileSystem()
                .supportedFileAttributeViews()
                .contains("posix");
    }

    /**
     * 내용으로 판단한다: 첫 두 바이트가 {@code #!}이고 {@link #NOT_EXECUTABLE}에 없는가.
     *
     * @param root
     *            저장소 루트. 이 아래가 아닌 파일(빌드가 만든 파일 등)은 예외 목록과 맞추지 않는다
     */
    public static boolean byContent(Path root, Path file) {
        String relative = relative(root, file);
        return (relative == null || !NOT_EXECUTABLE.containsKey(relative)) && startsWithShebang(file);
    }

    /** 첫 두 바이트가 {@code #!}인가. */
    public static boolean startsWithShebang(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return in.read() == '#' && in.read() == '!';
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 저장소 루트에 대한 경로({@code /}로 나눈다). 루트 밖이면 null. */
    private static @Nullable String relative(Path root, Path file) {
        Path absoluteRoot = root.toAbsolutePath()
                .normalize();
        Path absoluteFile = file.toAbsolutePath()
                .normalize();
        if (!absoluteFile.startsWith(absoluteRoot)) {
            return null;
        }
        return absoluteRoot.relativize(absoluteFile)
                .toString()
                .replace('\\', '/');
    }
}
