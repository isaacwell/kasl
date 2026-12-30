package dev.isaacwell.kasl.devtools.site.sync;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.newsite.ManagedFiles;
import dev.isaacwell.kasl.newsite.SiteCi;
import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.newsite.SiteTemplate;
import dev.isaacwell.kasl.newsite.TextFiles;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * KASL이 관리하는 파일과 KASL이 관리하는 npm 버전을 그 버전의 원본과 비교하고({@link #plan}) 덮어쓴다({@link #apply}). 비교할 때 글 파일의 CR은 뗀다(Windows에서
 * CRLF로 받은 사본도 같게 본다). POSIX 파일 시스템에서는 실행해야 하는 KASL이 관리하는 파일({@code gradlew}, {@code kasl})의 실행 비트가 빠진 것도 다름으로 본다:
 * Windows에서 만든 사이트가 리눅스 CI에서 {@code ./kasl: Permission denied}로 멈추는 실수를 {@code upgrade --check}가 먼저 잡는다.
 *
 * <p>
 * 덮어쓰기는 같은 폴더의 임시 파일에 쓰고 원자적으로 바꾼다: 쓰다가 멈춰도 반쯤 쓰인 실행 스크립트가 남지 않는다. 실행 중인 실행 스크립트({@code kasl}, {@code kasl.cmd})도 바꿀 수
 * 있다(마지막 줄을 {@code exec}·{@code call … & call exit /b %%ERRORLEVEL%%} 한 줄로 둔다).
 */
final class SiteSync {

    static final String PACKAGE_JSON = "frontend/package.json";

    private static final ObjectMapper JSON = JsonMapper.builder()
            .build();

    private SiteSync() {
    }

    /**
     * 할 일.
     *
     * @param version
     *            맞출 버전
     * @param files
     *            덮어쓸 KASL이 관리하는 파일
     * @param packageJson
     *            고친 {@code frontend/package.json}의 글. 고칠 것이 없으면 null
     * @param npmChanges
     *            바꾼 npm 항목
     * @param removed
     *            지울 파일: KASL이 통째로 가진 폴더({@link ManagedFiles#OWNED_DIRECTORIES}, KASL 문서의 사본)에서 이 버전의 원본에 없는 파일(사이트 루트에
     *            대한 경로)
     * @param ci
     *            사이트가 고른 CI({@code kaslCi})
     * @param otherCi
     *            지울 파일: 고르지 않은 CI의 KASL 파일(첫 줄에 표시가 있는 것만. 표시가 없으면 사이트가 직접 쓴 파일이라 두고, KASL이 관리하는 파일이 아니므로 비교하지도 않는다)
     */
    record Plan(String version, List<SiteFile> files, @Nullable String packageJson, List<String> npmChanges,
            List<String> removed, SiteCi ci, List<String> otherCi) {

        Plan {
            files = List.copyOf(files);
            npmChanges = List.copyOf(npmChanges);
            removed = List.copyOf(removed);
            otherCi = List.copyOf(otherCi);
        }

        boolean clean() {
            return files.isEmpty() && packageJson == null && removed.isEmpty() && otherCi.isEmpty();
        }
    }

    static Plan plan(Path root, String version, SiteTemplate template, SiteCi ci) throws IOException {
        List<SiteFile> differing = new ArrayList<>();
        List<SiteFile> all = ManagedFiles.expected(template, version, ci);
        Set<String> expectedPaths = new HashSet<>();
        for (SiteFile expected : all) {
            expectedPaths.add(expected.path());
        }
        for (SiteFile expected : all) {
            Path path = root.resolve(expected.path());
            if (!Files.isRegularFile(path) || !Arrays.equals(TextFiles.comparable(Files.readAllBytes(path)),
                    TextFiles.comparable(expected.content())) || missingExecutable(path, expected)) {
                differing.add(expected);
            }
        }
        Path packageJson = root.resolve(PACKAGE_JSON);
        String newPackageJson = null;
        List<String> changes = List.of();
        if (Files.isRegularFile(packageJson)) {
            String text = Files.readString(packageJson, StandardCharsets.UTF_8);
            JsonNode site;
            try {
                site = JSON.readTree(text);
            } catch (JacksonException e) {
                throw new IOException(PACKAGE_JSON + "을 JSON으로 읽지 못했습니다: " + e.getOriginalMessage(), e);
            }
            if (site instanceof ObjectNode object) {
                changes = ManagedNpmVersions.apply(object, ManagedNpmVersions.template(version), version);
                if (!changes.isEmpty()) {
                    newPackageJson = JsonText.write(object);
                }
            }
        }
        return new Plan(version, differing, newPackageJson, changes, stale(root, expectedPaths), ci,
                otherCi(root, ci));
    }

    /** 고르지 않은 CI의 KASL 파일(표시가 있는 것, 경로 순). */
    static List<String> otherCi(Path root, SiteCi ci) throws IOException {
        List<String> found = new ArrayList<>();
        for (String path : SiteCi.allManagedPaths()) {
            Path file = root.resolve(path);
            if (ci.otherCiPath(path) && Files.isRegularFile(file)
                    && ManagedFiles.hasMarker(path, Files.readAllBytes(file))) {
                found.add(path);
            }
        }
        found.sort(null);
        return found;
    }

    /** KASL이 통째로 가진 폴더에서 원본에 없는 파일(이름 순). */
    static List<String> stale(Path root, Set<String> expectedPaths) throws IOException {
        List<String> found = new ArrayList<>();
        for (String owned : ManagedFiles.OWNED_DIRECTORIES) {
            Path dir = root.resolve(owned);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path path : walk.filter(Files::isRegularFile)
                        .toList()) {
                    String relative = root.relativize(path)
                            .toString()
                            .replace('\\', '/');
                    if (!expectedPaths.contains(relative)) {
                        found.add(relative);
                    }
                }
            }
        }
        found.sort(null);
        return found;
    }

    /** POSIX 파일 시스템에서 실행해야 하는 KASL이 관리하는 파일의 실행 비트(소유자)가 빠졌는가. Windows처럼 실행 비트가 없는 파일 시스템에서는 늘 false다. */
    static boolean missingExecutable(Path path, SiteFile expected) {
        if (!expected.executable() || !posix(path)) {
            return false;
        }
        try {
            return !Files.getPosixFilePermissions(path)
                    .contains(PosixFilePermission.OWNER_EXECUTE);
        } catch (IOException e) {
            return true;
        }
    }

    private static boolean posix(Path path) {
        return path.getFileSystem()
                .supportedFileAttributeViews()
                .contains("posix");
    }

    static void apply(Path root, Plan plan) throws IOException {
        for (SiteFile file : plan.files()) {
            replace(root.resolve(file.path()), file.content(), file.executable());
        }
        String packageJson = plan.packageJson();
        if (packageJson != null) {
            replace(root.resolve(PACKAGE_JSON), packageJson.getBytes(StandardCharsets.UTF_8), false);
        }
        for (String path : plan.removed()) {
            Files.deleteIfExists(root.resolve(path));
        }
        if (!plan.removed()
                .isEmpty()) {
            removeEmptyDirectories(root);
        }
        for (String path : plan.otherCi()) {
            Path file = root.resolve(path);
            Files.deleteIfExists(file);
            removeEmptyParents(root, file);
        }
    }

    /** 지운 파일의 부모 폴더가 비었으면 지우고, 사이트 루트 앞까지 위로 올라가며 되풀이한다. */
    static void removeEmptyParents(Path root, Path file) throws IOException {
        Path top = root.toAbsolutePath()
                .normalize();
        Path dir = file.toAbsolutePath()
                .normalize()
                .getParent();
        while (dir != null && !dir.equals(top) && dir.startsWith(top) && Files.isDirectory(dir)) {
            try (Stream<Path> children = Files.list(dir)) {
                if (children.findAny()
                        .isPresent()) {
                    return;
                }
            }
            Files.delete(dir);
            dir = dir.getParent();
        }
    }

    /** KASL이 통째로 가진 폴더 아래에서 비게 된 폴더를 깊은 것부터 지운다(그 폴더 자체는 둔다). */
    static void removeEmptyDirectories(Path root) throws IOException {
        for (String owned : ManagedFiles.OWNED_DIRECTORIES) {
            Path dir = root.resolve(owned);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            List<Path> directories;
            try (Stream<Path> walk = Files.walk(dir)) {
                directories = walk.filter(Files::isDirectory)
                        .filter(path -> !path.equals(dir))
                        .sorted(Comparator.comparingInt(Path::getNameCount)
                                .reversed())
                        .toList();
            }
            for (Path directory : directories) {
                try (Stream<Path> children = Files.list(directory)) {
                    if (children.findAny()
                            .isEmpty()) {
                        Files.delete(directory);
                    }
                }
            }
        }
    }

    /** 같은 폴더의 임시 파일에 쓰고(실행 비트도 먼저 준다) 원자적으로 바꾼다. 파일 시스템이 원자적 이동을 못 하면 그냥 바꾼다. */
    static void replace(Path path, byte[] content, boolean executable) throws IOException {
        Path parent = path.toAbsolutePath()
                .getParent();
        Files.createDirectories(parent);
        Path temp = Files.createTempFile(parent, "." + path.getFileName() + ".", ".tmp");
        try {
            Files.write(temp, content);
            if (posix(path)) {
                // 임시 파일은 600으로 만들어진다. 바꿀 파일의 권한(없으면 644)을 그대로 이어 준다
                Files.setPosixFilePermissions(temp, Files.exists(path)
                        ? Files.getPosixFilePermissions(path)
                        : PosixFilePermissions.fromString("rw-r--r--"));
            }
            if (executable) {
                FileOps.makeExecutable(temp);
            }
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
