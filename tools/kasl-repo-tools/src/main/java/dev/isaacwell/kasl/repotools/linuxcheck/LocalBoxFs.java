package dev.isaacwell.kasl.repotools.linuxcheck;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;

/**
 * 이 PC의 폴더로 흉내 낸 컨테이너 안의 파일: {@code /a/b}를 {@code <base>/a/b}로 둔다. 리눅스 검사 컨테이너가 없을 때(그때는 서버 스크립트를 돌리지 않고 규칙 검사만 한다)와 단위
 * 테스트에서 쓴다. Windows에서는 권한을 다루지 않는다.
 */
public final class LocalBoxFs implements BoxFs {

    private final Path base;

    public LocalBoxFs(Path base) {
        this.base = base.toAbsolutePath()
                .normalize();
    }

    /** 이 경로가 놓인 이 PC의 파일. */
    public Path host(BoxPath path) {
        Path host = base;
        for (String part : path.parts()) {
            host = host.resolve(part);
        }
        return host;
    }

    @Override
    public byte[] readBytes(BoxPath file) {
        try {
            return Files.readAllBytes(host(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void writeBytes(BoxPath file, byte[] bytes, boolean append) {
        Path host = host(file);
        try {
            Files.createDirectories(host.getParent());
            if (append) {
                Files.write(host, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } else {
                Files.write(host, bytes);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void put(BoxPath file, byte[] bytes, String mode) {
        delete(file);
        writeBytes(file, bytes, false);
        chmod(file, mode);
    }

    @Override
    public Kind kind(BoxPath path, boolean follow) {
        Path host = host(path);
        LinkOption[] options = follow ? new LinkOption[0] : new LinkOption[]{LinkOption.NOFOLLOW_LINKS};
        if (!follow && Files.isSymbolicLink(host)) {
            return Kind.LINK;
        }
        if (Files.isRegularFile(host, options)) {
            return Kind.FILE;
        }
        if (Files.isDirectory(host, options)) {
            return Kind.DIRECTORY;
        }
        return Files.exists(host, options) ? Kind.OTHER : Kind.NONE;
    }

    @Override
    public List<String> list(BoxPath directory) {
        Path host = host(directory);
        if (!Files.isDirectory(host)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(host)) {
            return entries.map(p -> p.getFileName()
                    .toString())
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<String> walk(BoxPath directory) {
        Path host = host(directory);
        if (!Files.isDirectory(host)) {
            return List.of();
        }
        List<String> found = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(host)) {
            for (Path path : walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .toList()) {
                found.add(LinuxBox.slashed(host.relativize(path)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        found.sort(null);
        return found;
    }

    @Override
    public void mkdirs(BoxPath directory) {
        try {
            Files.createDirectories(host(directory));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(BoxPath path) {
        Path host = host(path);
        if (Files.isDirectory(host, LinkOption.NOFOLLOW_LINKS) && Os.isPosix()) {
            try (Stream<Path> walk = Files.walk(host)) {
                for (Path dir : walk.filter(p -> Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS))
                        .toList()) {
                    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwxr-x---"));
                }
            } catch (IOException | UncheckedIOException e) {
                // 지우기에서 드러난다
            }
        }
        FileOps.deleteRecursively(host);
    }

    @Override
    public void touch(BoxPath file) {
        Path host = host(file);
        try {
            Files.createDirectories(host.getParent());
            if (Files.exists(host)) {
                Files.setLastModifiedTime(host, FileTime.fromMillis(System.currentTimeMillis()));
            } else {
                Files.createFile(host);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void chmod(BoxPath path, String mode) {
        if (!Os.isPosix()) {
            return;
        }
        try {
            Files.setPosixFilePermissions(host(path), permissions(mode));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 8진수 권한의 끝 세 자리({@code 750})를 권한 집합으로. */
    static Set<PosixFilePermission> permissions(String octal) {
        StringBuilder text = new StringBuilder();
        for (char digit : octal.substring(octal.length() - 3)
                .toCharArray()) {
            int bits = digit - '0';
            text.append((bits & 4) != 0 ? 'r' : '-')
                    .append((bits & 2) != 0 ? 'w' : '-')
                    .append((bits & 1) != 0 ? 'x' : '-');
        }
        return PosixFilePermissions.fromString(text.toString());
    }

    @Override
    public String mode(BoxPath path) {
        Path host = host(path);
        if (!Files.exists(host) || !Os.isPosix()) {
            return "";
        }
        try {
            return LinuxBox.octal(Files.getPosixFilePermissions(host));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public long size(BoxPath file) {
        Path host = host(file);
        try {
            return Files.isRegularFile(host) ? Files.size(host) : -1;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void copy(BoxPath from, BoxPath to, boolean attributes) {
        Path target = host(to);
        try {
            Files.createDirectories(target.getParent());
            if (attributes) {
                Files.copy(host(from), target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES,
                        LinkOption.NOFOLLOW_LINKS);
            } else {
                Files.copy(host(from), target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void copyTree(BoxPath from, BoxPath to) {
        Path source = host(from);
        Path target = host(to);
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : walk.toList()) {
                Path destination = target.resolve(source.relativize(path)
                        .toString());
                if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(destination);
                } else {
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void move(BoxPath from, BoxPath to) {
        Path target = host(to);
        try {
            Files.createDirectories(target.getParent());
            Files.move(host(from), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void symlink(BoxPath link, String target) {
        Path host = host(link);
        try {
            Files.createDirectories(host.getParent());
            Files.createSymbolicLink(host, Path.of(target));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
