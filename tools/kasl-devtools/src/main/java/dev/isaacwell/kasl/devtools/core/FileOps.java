package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * 파일 작업: 권한 600으로 쓰기, 실행 비트, 통째로 지우기, 임시 폴더, sha256, 잠금 파일.
 */
public final class FileOps {

    private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

    private FileOps() {
    }

    /** 권한 600으로 쓴다({@code umask 077; printf … >file}). 폴더가 없으면 만든다. */
    public static void writePrivate(Path path, String text) {
        try {
            createParent(path);
            Files.deleteIfExists(path);
            createPrivate(path);
            Files.writeString(path, text, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 같은 폴더의 {@code <이름>.tmp}에 권한 600으로 쓰고 옮긴다({@code >"$f.tmp"; mv "$f.tmp" "$f"}). */
    public static void writePrivateAtomically(Path path, String text) {
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        writePrivate(tmp, text);
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void createPrivate(Path path) throws IOException {
        if (Os.isPosix()) {
            Files.createFile(path, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
        } else {
            Files.createFile(path);
        }
    }

    private static void createParent(Path path) throws IOException {
        Path parent = path.toAbsolutePath()
                .getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    /** 실행 비트를 켠다({@code chmod +x}). Windows에서는 아무것도 하지 않는다. */
    public static void makeExecutable(Path path) {
        if (!Os.isPosix()) {
            return;
        }
        try {
            Set<PosixFilePermission> permissions = EnumSet.copyOf(Files.getPosixFilePermissions(path));
            permissions.add(PosixFilePermission.OWNER_EXECUTE);
            permissions.add(PosixFilePermission.GROUP_EXECUTE);
            permissions.add(PosixFilePermission.OTHERS_EXECUTE);
            Files.setPosixFilePermissions(path, permissions);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 폴더를 통째로 지운다({@code rm -rf}). 없으면 아무것도 하지 않는다. 심볼릭 링크는 따라가지 않고 링크만 지운다. */
    public static void deleteRecursively(Path path) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            Files.walkFileTree(path, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    deleteForce(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, @Nullable IOException exc)
                        throws IOException {
                    if (exc != null) {
                        throw exc;
                    }
                    deleteForce(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteForce(Path path) throws IOException {
        try {
            Files.delete(path);
        } catch (NoSuchFileException e) {
            // 이미 없다
        } catch (IOException e) {
            // Windows의 읽기 전용 파일(git 객체 등)은 속성을 풀어야 지워진다
            if (!Os.isWindows()) {
                throw e;
            }
            Files.setAttribute(path, "dos:readonly", false, LinkOption.NOFOLLOW_LINKS);
            Files.delete(path);
        }
    }

    /**
     * 빌드 폴더 아래에 새 임시 폴더를 만든다({@code mktemp -d}). {@code /tmp}가 아니라 저장소의 {@code build/} 아래에 둔다(RAM 기반일 수 있고 다른 OS에는 없다).
     * 지우는 것은 부른 쪽이 {@link Cleanups}에 등록한다.
     */
    public static Path tempDir(Path parent, String prefix) {
        try {
            Files.createDirectories(parent);
            return Files.createTempDirectory(parent, prefix);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 파일의 sha256(소문자 16진수, {@code sha256sum}의 앞 칸). */
    public static String sha256(Path file) {
        MessageDigest digest = sha256Digest();
        byte[] buffer = new byte[65536];
        try (InputStream in = Files.newInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return HexFormat.of()
                .formatHex(digest.digest());
    }

    /** 글의 sha256(UTF-8). */
    public static String sha256(String text) {
        return HexFormat.of()
                .formatHex(sha256Digest().digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 잠금 파일을 잡는다({@code flock}). 다른 kasl-dev 프로세스가 잡고 있으면 풀릴 때까지 기다린다. 닫으면 풀린다. 같은 JVM 안에서 두 번 잡는 데는 쓰지
     * 않는다({@code OverlappingFileLockException}. 스레드끼리는 {@link HostLocks}가 먼저 줄을 세운다).
     */
    public static AutoCloseable lock(Path lockFile) {
        try {
            createParent(lockFile);
            FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = channel.lock();
            return () -> {
                lock.release();
                channel.close();
            };
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
