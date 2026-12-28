package dev.isaacwell.kasl.repotools;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * 저장소 검사 테스트가 함께 쓰는 폴더 걷기. 내려가지 않을 폴더를 들어가기 전에 건너뛰고, 걷는 사이 사라진 파일·폴더는 없는 것으로 보고 넘어간다. 같은 빌드에서 동시에 도는 다른 모듈의 테스트가 생성물 폴더
 * 안에 임시 폴더({@code build/tmp/test-tmp/junit-…})를 만들고 지우므로, {@code Files.walk}로 다 걷고 나서 거르면 그 사이 사라진 폴더를 만나 가끔 실패한다.
 *
 * <p>
 * 테스트 소스에서 {@code Files.walk}·{@code Files.find}·{@code Files.walkFileTree}를 직접 쓰려면 그 줄이나 바로 윗줄에
 * {@value #ALLOW_COMMENT}와 이유(테스트의 임시 폴더, 생성물이 생기지 않는 폴더 등)를 적는다({@link RepoTreeUsageTest}).
 */
public final class RepoTree {

    /** 직접 걷기를 허용하는 표시. 뒤에 이유를 적는다. */
    public static final String ALLOW_COMMENT = "repo-walk-allowed:";

    /** 늘 내려가지 않는 폴더: 빌드 결과와 내려받은 의존성, 도구의 캐시. 다른 테스트·빌드가 걷는 사이 고친다. */
    public static final Set<String> GENERATED_DIRS = Set.of("build", "node_modules", ".gradle", ".git", ".kotlin");

    private RepoTree() {
    }

    /** {@code base} 아래의 일반 파일(정렬). {@link #GENERATED_DIRS}에는 내려가지 않는다. {@code base}가 폴더가 아니면 빈 목록. */
    public static List<Path> files(Path base) throws IOException {
        return files(base, Set.of());
    }

    /**
     * {@code base} 아래의 일반 파일(정렬). {@link #GENERATED_DIRS}와 {@code skippedDirs}의 이름을 가진 폴더({@code base} 자신은 빼고)에는 내려가지
     * 않는다. {@code base}가 폴더가 아니면 빈 목록. 파일은 {@link Files#isRegularFile}처럼 링크를 따라가 본다.
     */
    public static List<Path> files(Path base, Set<String> skippedDirs) throws IOException {
        if (!Files.isDirectory(base)) {
            return List.of();
        }
        Set<String> skipped = new HashSet<>(GENERATED_DIRS);
        skipped.addAll(skippedDirs);
        List<Path> found = new ArrayList<>();
        Files.walkFileTree(base, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                Path name = dir.getFileName();
                if (!dir.equals(base) && name != null && skipped.contains(name.toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (Files.isRegularFile(file)) {
                    found.add(file);
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) throws IOException {
                if (e instanceof NoSuchFileException) {
                    return FileVisitResult.CONTINUE;
                }
                throw e;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, @Nullable IOException e) throws IOException {
                if (e != null && !(e instanceof NoSuchFileException)) {
                    throw e;
                }
                return FileVisitResult.CONTINUE;
            }
        });
        found.sort(Comparator.naturalOrder());
        return found;
    }

    /**
     * {@link #files}로 찾은 파일의 내용. 찾은 뒤 읽기 전에 사라진 파일(같은 빌드의 JVM이 만들고 지우는 {@code .attach_pid…} 등)만 {@code null}이다. 있는데 읽지
     * 못하는 파일(권한, 입출력 오류)은 넘기지 않고 예외를 던진다: 검사가 보지 않은 파일이 조용히 남지 않게 한다.
     */
    public static byte @Nullable [] readUnlessVanished(Path file) throws IOException {
        try {
            return Files.readAllBytes(file);
        } catch (NoSuchFileException e) {
            return null;
        }
    }
}
