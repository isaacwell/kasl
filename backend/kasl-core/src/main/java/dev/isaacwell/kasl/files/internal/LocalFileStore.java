package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileStore;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import java.util.function.Consumer;

/**
 * 로컬 디스크 저장소({@code kasl.files.dir}, 운영 {@code /data/uploads}).
 *
 * <p>
 * 키는 모양 검사({@link StorageKeys})를 통과해야 하고, 풀어 낸 경로가 업로드 폴더 아래인지 한 번 더 본다. 심볼릭 링크는 따라가지 않는다. 임시 파일은 같은 폴더의 {@code .tmp/}에
 * 두어 이름 바꾸기 한 번으로 자리에 놓는다.
 */
public final class LocalFileStore implements FileStore {

    /** 임시 파일 폴더의 이름. 일관성 점검과 백업에서 뺀다. */
    public static final String TEMP_DIRECTORY = ".tmp";

    /**
     * 암호화 보관(관리자가 받은 서류, 보류 시점 사본의 파일)의 암호문 폴더 이름. 저장 경로의 모양({@link StorageKeys})이 아니어서 어떤 제공 경로로도 닿지 않는다. 백업에는
     * 들어간다(암호문이다).
     */
    public static final String VAULT_DIRECTORY = ".vault";

    private final Path root;

    private final Path tempDirectory;

    /**
     * @param root
     *            업로드 폴더. 있어야 한다
     * @throws UncheckedIOException
     *             임시 폴더를 만들 수 없을 때
     */
    public LocalFileStore(Path root) {
        try {
            this.root = root.toRealPath();
            this.tempDirectory = Files.createDirectories(this.root.resolve(TEMP_DIRECTORY));
        } catch (IOException e) {
            throw new UncheckedIOException("업로드 폴더를 쓸 수 없습니다: " + root, e);
        }
    }

    /**
     * 업로드 폴더.
     */
    public Path root() {
        return root;
    }

    @Override
    public Path createTempFile() throws IOException {
        return Files.createTempFile(tempDirectory, "upload-", ".part");
    }

    @Override
    public void store(String key, Path source) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(key);
        }
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            // 임시 파일이 다른 파일시스템에 있을 때: 자리 옆에 복사한 뒤 이름을 바꾼다.
            Path staged = target.resolveSibling(target.getFileName() + ".part");
            Files.copy(source, staged, StandardCopyOption.REPLACE_EXISTING);
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE);
            Files.deleteIfExists(source);
        }
    }

    @Override
    public InputStream open(String key) throws IOException {
        Path file = resolve(key);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new NoSuchFileException(key);
        }
        return Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS);
    }

    @Override
    public boolean exists(String key) {
        return StorageKeys.isValid(key) && Files.isRegularFile(resolve(key), LinkOption.NOFOLLOW_LINKS);
    }

    @Override
    public boolean delete(String key) throws IOException {
        Path file = resolve(key);
        boolean deleted = Files.deleteIfExists(file);
        // 비게 된 파일 폴더(yyyy/mm/{uuid})만 치운다. 연·월 폴더는 둔다.
        try {
            Files.deleteIfExists(file.getParent());
        } catch (DirectoryNotEmptyException e) {
            // 사본이 남아 있다.
        }
        return deleted;
    }

    /**
     * 임시 폴더 바로 아래의 일반 파일 가운데 마지막으로 쓴 시각이 그보다 이른 것을 지운다. 링크는 따라가지도 지우지도 않는다(앱이 만들지 않는다). 훑는 사이에 없어진 파일은 건너뛴다.
     */
    @Override
    public int purgeStaleTempFiles(Instant olderThan) throws IOException {
        List<Path> candidates;
        try (Stream<Path> entries = Files.list(tempDirectory)) {
            candidates = entries.toList();
        }
        int deleted = 0;
        for (Path file : candidates) {
            try {
                BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (attributes.isRegularFile() && attributes.lastModifiedTime()
                        .toInstant()
                        .isBefore(olderThan) && Files.deleteIfExists(file)) {
                    deleted++;
                }
            } catch (NoSuchFileException e) {
                // 그사이 올리기가 끝나 자리로 옮겨졌다.
            }
        }
        return deleted;
    }

    @Override
    public void forEach(Consumer<StoredObject> consumer) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {

            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                // 암호화 보관 폴더(.vault)에는 저장 경로로 된 파일이 없으므로 일관성 점검에서도 뺀다
                return dir.equals(tempDirectory) || dir.equals(root.resolve(VAULT_DIRECTORY))
                        ? FileVisitResult.SKIP_SUBTREE
                        : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                String key = root.relativize(file)
                        .toString()
                        .replace('\\', '/');
                consumer.accept(new StoredObject(key, attributes.size(), attributes.lastModifiedTime()
                        .toInstant()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exception) {
                // 훑는 사이에 지워진 파일은 건너뛴다.
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * 키를 업로드 폴더 아래의 경로로 푼다.
     *
     * @throws IllegalArgumentException
     *             키의 모양이 틀렸거나 업로드 폴더 밖을 가리킬 때
     */
    Path resolve(String key) {
        StorageKeys.require(key);
        Path resolved = root.resolve(key)
                .normalize();
        if (!resolved.startsWith(root) || resolved.equals(root)) {
            throw new IllegalArgumentException("저장 경로가 업로드 폴더 밖을 가리킵니다");
        }
        return resolved;
    }
}
