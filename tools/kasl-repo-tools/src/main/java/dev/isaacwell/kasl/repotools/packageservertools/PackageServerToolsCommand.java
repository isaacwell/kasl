package dev.isaacwell.kasl.repotools.packageservertools;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipParameters;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.ExecutableBits;

/**
 * 서버에 올릴 서버 도구 번들을 만든다 ({@code ./kasl-repo build server-tools}. KASL 저장소에서 실행). 원본은 권장 인프라의 {@code infra/server/}이고(통째로
 * 넣는다: 서버 스크립트, 배포 템플릿 {@code deploy/}, {@code restore}, README), 서버에서는 {@code /opt/kasl}에 설치된다({@code server-setup}).
 * 앱의 두 파일을 함께 넣는다. 사이트 설치와 스크립트 검증이 같은 파일을 쓴다:
 *
 * <pre>
 *   share/bootstrap.sql                 DB 역할·스키마·권한
 *   share/host-job-status.schema.json   작업 결과 파일의 형식 정의
 *   share/VERSION                       KASL_VERSION=&lt;KASL 버전&gt;, COMMIT=&lt;묶은 커밋(git rev-parse HEAD, 없으면 unknown)&gt; 두 줄
 *
 *   ./kasl-repo build server-tools [결과 파일(기본 build/kasl-infra-server.tar.gz)]
 * </pre>
 *
 * 서버에서: {@code tar -xzf kasl-infra-server.tar.gz && sudo kasl-infra-server/server/server-setup …}. 사이트 저장소에서는 운영자가
 * {@code ./kasl ops install server-tools <별칭>}으로 같은 일을 한다. 번들은 릴리스 때 같은 버전의 Maven
 * 산출물({@code dev.isaacwell.kasl:kasl-infra-server}, {@code infra/kasl-infra-server})로도 내보낸다. KASL 버전은 이 도구의
 * 버전({@link KaslVersion})이다: 저장소의 {@code gradle.properties}와 같다.
 *
 * <p>
 * 같은 입력이면 같은 바이트가 나온다: 항목은 이름 순(폴더가 그 안의 것보다 먼저), 권한은 폴더 755·실행 파일 755·나머지 644, 시각은 묶은 커밋의 시각(git이 없으면 0), gzip 헤더의 시각은
 * 0, 소유자는 0:0이고 이름은 비운다.
 *
 * <p>
 * 실행 파일인지는 파일 시스템이 POSIX 권한을 가지면(리눅스·macOS) 그 권한으로 본다. 가지지 않으면(Windows. {@link Files#isExecutable}이 거의 모든 파일에 참이다) 내용으로
 * 본다: 첫 줄이 {@code #!}이고 예외 목록에 없으면 실행 파일이다({@link ExecutableBits}). git의 기록은 읽지 않는다 ({@link #executableBit}).
 */
public final class PackageServerToolsCommand implements Command {

    static final String TOP = "kasl-infra-server";

    /** 번들의 원본 폴더(저장소 루트에 대해). 서버의 {@code /opt/kasl}과 같은 구조다. */
    static final String SOURCE = "infra/server";

    /** 앱의 두 파일이 있는 폴더(저장소 루트에 대해). */
    static final String RESOURCES = "backend/kasl-core/src/main/resources";

    @Override
    public String name() {
        return "build server-tools";
    }

    @Override
    public String summary() {
        return "서버에 올릴 서버 도구 번들을 만듭니다";
    }

    @Override
    public String usage() {
        return "사용법: ./kasl-repo build server-tools [결과 파일(기본 build/kasl-infra-server.tar.gz)]";
    }

    @Override
    public Section section() {
        return Section.REPO;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        Path root = context.root();
        String given = args.isEmpty() ? "" : args.getFirst();
        Path output = given.isEmpty()
                ? root.resolve("build/kasl-infra-server.tar.gz")
                : context.cwd()
                        .resolve(given);
        long mtime = commitTime(root);
        List<Item> items = items(root, versionText(KaslVersion.current(), gitHead(root)), executableBit(root));
        write(output, items, mtime);
        context.out()
                .println("서버 도구 번들을 만들었습니다: " + (given.isEmpty() ? output.toString() : given));
        return Exit.OK;
    }

    /**
     * 번들에 넣을 것.
     *
     * @param name
     *            번들 안의 경로({@code kasl-infra-server/…}, 폴더는 {@code /}로 끝난다)
     * @param source
     *            파일의 원본. 폴더와 {@code VERSION}은 null
     * @param text
     *            원본 대신 넣을 글({@code VERSION})
     * @param mode
     *            권한
     */
    record Item(String name, @Nullable Path source,
            @Nullable String text, int mode) {

        boolean directory() {
            return name.endsWith("/");
        }
    }

    /**
     * {@code share/VERSION}의 내용. 서버의 {@code kasl-deploy info}가 읽고 운영자 PC의 {@code deploy}가 KASL 버전을 비교한다.
     */
    static String versionText(String kaslVersion, String commit) {
        return "KASL_VERSION=" + kaslVersion + "\nCOMMIT=" + commit + "\n";
    }

    /** 파일이 실행 파일인가(번들에서 755). */
    @FunctionalInterface
    interface ExecutableBit {

        boolean of(Path file);
    }

    /**
     * 이 저장소에서 실행 파일을 가리는 방법({@link ExecutableBits#executable}). POSIX 권한이 있는 파일 시스템이면 그 권한, 아니면 (Windows) 내용(첫 줄의
     * {@code #!}).
     */
    static ExecutableBit executableBit(Path root) {
        return file -> ExecutableBits.executable(root, file);
    }

    /** POSIX 권한이 없는 파일 시스템(Windows)의 방법({@link ExecutableBits#byContent}). */
    static ExecutableBit byContent(Path root) {
        return file -> ExecutableBits.byContent(root, file);
    }

    /** 넣을 것들(번들 안의 순서). */
    static List<Item> items(Path root, String versionText, ExecutableBit executable) {
        Path resources = root.resolve(RESOURCES);
        List<Item> items = new ArrayList<>();
        addTree(items, root.resolve(SOURCE), TOP, executable);
        items.add(new Item(TOP + "/share/", null, null, 0755));
        items.add(file(TOP + "/share/bootstrap.sql", require(resources.resolve("db/bootstrap/bootstrap.sql")),
                executable));
        items.add(file(TOP + "/share/host-job-status.schema.json",
                require(resources.resolve("kasl/schema/host-job-status.schema.json")), executable));
        items.add(new Item(TOP + "/share/VERSION", null, versionText, 0644));
        return sorted(items);
    }

    /** 이름 순, 폴더가 그 안의 것보다 먼저({@code /}를 가장 앞의 글자로 본다). */
    private static List<Item> sorted(List<Item> items) {
        return items.stream()
                .sorted((a, b) -> sortKey(a.name()).compareTo(sortKey(b.name())))
                .toList();
    }

    private static String sortKey(String name) {
        return name.replace('/', '\u0000');
    }

    private static void addTree(List<Item> items, Path dir, String name, ExecutableBit executable) {
        if (!Files.isDirectory(dir)) {
            throw DevToolException.fail("폴더가 없습니다: " + dir);
        }
        items.add(new Item(name + "/", null, null, 0755));
        try (Stream<Path> children = Files.list(dir)) {
            for (Path child : children.sorted()
                    .toList()) {
                String childName = name + "/" + child.getFileName();
                if (Files.isDirectory(child)) {
                    addTree(items, child, childName, executable);
                } else {
                    items.add(file(childName, child, executable));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Item file(String name, Path source, ExecutableBit executable) {
        if (!Files.isRegularFile(source)) {
            throw DevToolException.fail("파일이 없습니다: " + source);
        }
        return new Item(name, source, null, executable.of(source) ? 0755 : 0644);
    }

    private static Path require(Path source) {
        if (!Files.isRegularFile(source)) {
            throw DevToolException.fail("파일이 없습니다: " + source);
        }
        return source;
    }

    /** gzip으로 묶은 tar를 같은 폴더의 임시 파일에 쓰고 옮긴다. */
    static void write(Path output, List<Item> items, long mtimeSeconds) {
        try {
            Path parent = output.toAbsolutePath()
                    .getParent();
            Files.createDirectories(parent);
            Path tmp = Files.createTempFile(parent, ".kasl-infra-server", ".tmp");
            try {
                GzipParameters gzip = new GzipParameters();
                gzip.setModificationTime(0);
                try (OutputStream file = new BufferedOutputStream(Files.newOutputStream(tmp));
                        GzipCompressorOutputStream gz = new GzipCompressorOutputStream(file, gzip);
                        TarArchiveOutputStream tar = new TarArchiveOutputStream(gz, StandardCharsets.UTF_8.name())) {
                    tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
                    tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX);
                    for (Item item : items) {
                        putEntry(tar, item, mtimeSeconds);
                    }
                }
                Files.move(tmp, output, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void putEntry(TarArchiveOutputStream tar, Item item, long mtimeSeconds) throws IOException {
        TarArchiveEntry entry = new TarArchiveEntry(item.name());
        // 040000 폴더, 0100000 일반 파일
        entry.setMode((item.directory() ? 040000 : 0100000) | item.mode());
        entry.setIds(0, 0);
        entry.setNames("", "");
        entry.setModTime(mtimeSeconds * 1000);
        byte[] text = item.text() == null
                ? null
                : item.text()
                        .getBytes(StandardCharsets.UTF_8);
        Path source = item.source();
        if (!item.directory()) {
            entry.setSize(text != null ? text.length : Files.size(Objects.requireNonNull(source)));
        }
        tar.putArchiveEntry(entry);
        if (text != null) {
            tar.write(text);
        } else if (source != null) {
            Files.copy(source, tar);
        }
        tar.closeArchiveEntry();
    }

    /** {@code git rev-parse HEAD}. git이 없거나 저장소가 아니면 {@code unknown}. */
    static String gitHead(Path root) {
        return git(root, "rev-parse", "HEAD").orElse("unknown");
    }

    /** 묶은 커밋의 시각(초). 알 수 없으면 0. */
    static long commitTime(Path root) {
        return git(root, "log", "-1", "--format=%ct").map(Long::parseLong)
                .orElse(0L);
    }

    private static Optional<String> git(Path root, String... args) {
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString()));
        command.addAll(List.of(args));
        try {
            ProcResult result = Proc.of(command)
                    .capture()
                    .stderr(Sink.discard())
                    .run();
            String out = result.out()
                    .strip();
            return result.ok() && !out.isEmpty() ? Optional.of(out) : Optional.empty();
        } catch (DevToolException e) {
            // git이 없다(명령을 실행하지 못했다)
            return Optional.empty();
        }
    }
}
