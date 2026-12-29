package dev.isaacwell.kasl.repotools.newsite;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import dev.isaacwell.kasl.devtools.core.FileOps;

/**
 * 릴리스 첨부 파일을 만든다: {@code build packages}가 {@link LocalPackages}로 폴더 저장소와 npm 패키지 파일을 만든 뒤 {@value #DIR}에
 * <ul>
 * <li>{@code kasl-maven-repo-<버전>.zip}: 폴더 저장소({@value LocalPackages#REPO})에서 이 버전의 폴더({@code …/<버전>/})에 든 파일만 묶은 Maven
 * 저장소 구조의 zip. {@code maven-metadata*}는 넣지 않는다(버전을 지정해 받는 쪽은 쓰지 않고, 다른 버전의 기록이 섞인다). {@code .sha256}과 {@code .sha512}도
 * 넣지 않는다(Maven Central은 {@code .md5}와 {@code .sha1}만 요구하고, 조직이 한 달에 올리는 파일 수를 체크섬까지 세어 제한한다). Central Publisher Portal이
 * Maven 저장소 구조의 zip을 받으므로 이 zip을 그대로 Maven Central에 올린다(서명 {@code .asc}는 키가 있을 때 빌드가 붙인다). 받은 사람은 풀어서 새 사이트 생성기의
 * {@code --kasl-repo}로 준다.
 * <li>npm 패키지 파일 둘({@code isaacwell-kasl-<버전>.tgz}, {@code isaacwell-kasl-config-<버전>.tgz}): 생성기의 {@code --npm-dir}로
 * 준다.
 * <li>새 사이트 생성기 {@code kasl-new-site-<버전>.jar}(실행 의존성이 없는 실행 jar).
 * <li>{@value #SUMS}: 위 파일의 sha256({@code sha256sum -c}가 읽는 형식, 이름 순).
 * </ul>
 * zip의 항목은 이름 순, 시각은 고정이라 같은 폴더 저장소면 같은 바이트가 나온다. Maven 버전(저장소 루트 {@code gradle.properties})과 npm 버전이 다르면 만들지 않는다.
 */
public final class ReleaseAttachments {

    /** 첨부 파일 폴더(저장소 루트 기준). */
    public static final String DIR = "build/release";

    /** 체크섬 파일 이름. */
    public static final String SUMS = "SHA256SUMS";

    /** zip 항목의 고정 시각. 시간대를 타지 않게 현지 시각으로 준다({@link ZipEntry#setTime}에 준 순간은 만드는 PC의 시간대로 바뀌어 적힌다). */
    private static final LocalDateTime FIXED_TIME = LocalDateTime.of(1980, 2, 1, 0, 0);

    private ReleaseAttachments() {
    }

    /** Maven 저장소 zip의 이름. */
    public static String repoZipName(String version) {
        return "kasl-maven-repo-" + version + ".zip";
    }

    /** 생성기 jar의 이름. */
    public static String generatorJarName(String version) {
        return "kasl-new-site-" + version + ".jar";
    }

    /** npm 패키지 파일 이름 둘. */
    public static List<String> npmFileNames(String version) {
        return List.of("isaacwell-kasl-" + version + ".tgz", "isaacwell-kasl-config-" + version + ".tgz");
    }

    /** KASL의 Maven 버전(저장소 루트 {@code gradle.properties}의 {@code version}). */
    public static String mavenVersion(Path root) {
        Path file = root.resolve("gradle.properties");
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("읽지 못했습니다: " + file, e);
        }
        String version = properties.getProperty("version", "")
                .strip();
        if (version.isEmpty()) {
            throw new IllegalStateException(file + "에 version이 없습니다");
        }
        return version;
    }

    /**
     * 첨부 파일을 만든다. 폴더를 비우고 다시 쓴다.
     *
     * @param root
     *            KASL 저장소 루트(폴더 저장소와 npm 패키지 파일을 이미 만든 상태)
     * @param out
     *            진행
     * @return 만든 파일(이름 순, {@value #SUMS} 포함).
     * @throws IllegalStateException
     *             버전이 서로 다르거나 넣을 파일이 없다
     */
    public static List<Path> create(Path root, PrintStream out) throws IOException {
        String version = mavenVersion(root);
        String npmVersion = LocalPackages.npmVersion(root);
        if (!version.equals(npmVersion)) {
            throw new IllegalStateException(
                    "Maven 버전(gradle.properties " + version + ")과 npm 버전(frontend/packages/kasl/package.json "
                            + npmVersion + ")이 다릅니다");
        }
        Path dir = root.resolve(DIR);
        FileOps.deleteRecursively(dir);
        Files.createDirectories(dir);
        Path repo = root.resolve(LocalPackages.REPO);

        SortedMap<String, Path> entries = repoEntries(repo, version);
        if (entries.isEmpty()) {
            throw new IllegalStateException(LocalPackages.REPO + "에 " + version + " 버전의 파일이 없습니다");
        }
        Path zip = dir.resolve(repoZipName(version));
        writeZip(zip, entries);
        out.println("Maven 저장소 묶음: " + DIR + "/" + zip.getFileName() + " (파일 " + entries.size() + "개)");

        for (String name : npmFileNames(version)) {
            Path source = root.resolve(LocalPackages.NPM)
                    .resolve(name);
            if (!Files.isRegularFile(source)) {
                throw new IllegalStateException("npm 패키지 파일이 없습니다: " + LocalPackages.NPM + "/" + name);
            }
            Files.copy(source, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }
        String jar = generatorJarName(version);
        Path jarSource = repo.resolve("dev/isaacwell/kasl/kasl-new-site")
                .resolve(version)
                .resolve(jar);
        if (!Files.isRegularFile(jarSource)) {
            throw new IllegalStateException("새 사이트 생성기 jar가 없습니다: " + root.relativize(jarSource));
        }
        Files.copy(jarSource, dir.resolve(jar), StandardCopyOption.REPLACE_EXISTING);

        List<Path> files = new ArrayList<>();
        try (Stream<Path> list = Files.list(dir)) {
            list.filter(Files::isRegularFile)
                    .sorted()
                    .forEach(files::add);
        }
        StringBuilder sums = new StringBuilder();
        for (Path file : files) {
            sums.append(sha256(file))
                    .append("  ")
                    .append(file.getFileName())
                    .append('\n');
        }
        Path sumsFile = dir.resolve(SUMS);
        Files.writeString(sumsFile, sums.toString(), StandardCharsets.UTF_8);
        files.add(sumsFile);
        return List.copyOf(files);
    }

    /** 폴더 저장소에서 묶을 파일(zip 안의 이름 → 파일): 바로 위 폴더가 이 버전인 파일, {@code maven-metadata*}와 선택 체크섬 제외. */
    static SortedMap<String, Path> repoEntries(Path repo, String version) throws IOException {
        TreeMap<String, Path> entries = new TreeMap<>();
        if (!Files.isDirectory(repo)) {
            return entries;
        }
        try (Stream<Path> walk = Files.walk(repo)) {
            walk.filter(Files::isRegularFile)
                    .filter(file -> file.getParent() != null && file.getParent()
                            .getFileName()
                            .toString()
                            .equals(version))
                    .filter(file -> isBundled(file.getFileName()
                            .toString()))
                    .forEach(file -> entries.put(repo.relativize(file)
                            .toString()
                            .replace('\\', '/'), file));
        }
        return entries;
    }

    private static boolean isBundled(String name) {
        return !name.startsWith("maven-metadata") && !name.endsWith(".sha256") && !name.endsWith(".sha512");
    }

    private static void writeZip(Path zip, SortedMap<String, Path> entries) throws IOException {
        try (OutputStream file = Files.newOutputStream(zip); ZipOutputStream out = new ZipOutputStream(file)) {
            for (Map.Entry<String, Path> entry : entries.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTimeLocal(FIXED_TIME);
                out.putNextEntry(zipEntry);
                Files.copy(entry.getValue(), out);
                out.closeEntry();
            }
        }
    }

    /** 파일의 sha256(소문자 16진수). */
    static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of()
                .formatHex(digest.digest());
    }
}
