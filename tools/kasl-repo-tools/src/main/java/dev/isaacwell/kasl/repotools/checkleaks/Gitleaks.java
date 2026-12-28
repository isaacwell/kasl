package dev.isaacwell.kasl.repotools.checkleaks;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;

/**
 * gitleaks로 하는 비밀 값 유출 검사(설정 {@code .gitleaks.toml}). {@code ./kasl-repo check leaks}의 앞부분이고, 뒷부분은 규칙
 * 검사({@link CheckLeaksCommand})다. <b>지금 트리</b>(추적하는 파일과 무시하지 않는 새 파일)를 본다. 커밋 범위를 주면({@code --commits <범위>}) 그 범위의 커밋도
 * 본다: 공개 저장소에서는 push한 커밋이 이력째 공개되므로 지금 트리에서 지운 값도 범위 안의 커밋에 남아 있으면 샌다.
 *
 * <ol>
 * <li>설정의 자기 검사: 심어 둔 가짜 토큰을 잡는지, 허용한 파일에 심은 다른 토큰도 잡는지(허용이 파일 전체로 번지지 않았는지), 허용한 줄은 지나가는지, 빈 폴더는 통과하는지. 하나라도 어긋나면 트리를
 * 보기 전에 실패한다.
 * <li>지금 트리: 작업 폴더의 {@code gitleaks-tree} 아래 새 폴더에 복사해 그 폴더를 검사한다(저장소를 그대로 주면 {@code build/}·{@code node_modules}까지
 * 본다). 찾은 값은 찍지 않는다({@code --redact}). 심볼릭 링크는 복사하지 않는다. 복사하지 못한 파일은 검사받지 않은 파일이므로, 목록을 얻지 못하거나 하나라도 복사하지 못하거나 복사한 수가
 * 목록과 다르면 실패한다. 추적하지만 지금 없는 파일(지우고 아직 커밋하지 않은 것)은 지금 트리가 아니므로 세지 않는다.
 * <li>커밋 범위(주었을 때): 범위를 이 PC의 git으로 커밋 해시로 풀고({@link CommitRange}), 저장소의 git 폴더를 읽기 전용으로 마운트한 컨테이너에서
 * {@code gitleaks git --log-opts "<해시…> --"}로 커밋을 읽는다. 작업 사본이 git worktree여도 공통 git 폴더를 마운트하고 {@code GIT_DIR}로 그
 * worktree를 가리킨다. gitleaks가 알린 커밋 수가 범위에서 글자 차이가 있는 커밋 수({@link CommitRange#expectedCommits})와 다르면 실패한다: git 폴더를 잘못
 * 마운트하거나 범위를 다르게 읽으면 gitleaks는 커밋 0개를 보고 "no leaks found"로 통과한다.
 * </ol>
 *
 * <p>
 * gitleaks는 이 PC에 깔린 것을 쓰지 않고 고정 이미지({@code check-images.env}의 {@code IMAGE_GITLEAKS})를 스스로 받아 네트워크 없는 컨테이너로 돌린다:
 * OS·PC마다 버전이 다르면 결과도 다르다. 이미지를 받지 못하면 건너뛴다(77). {@code --require-gitleaks}(전체 검사는 {@code --strict}도)면 실패.
 *
 * <p>
 * 설정 파일과 검사할 폴더는 읽기 전용으로 마운트한다. 폴더는 실행마다 새 이름이다: macOS의 공유 폴더(virtiofs)에서는 컨테이너가 이미 본 경로를 이 PC가 지우고 다시 쓰면 컨테이너가 옛 상태를 볼
 * 수 있다.
 */
public final class Gitleaks {

    /** 검사가 명령을 띄우고 기록에 쓰는 곳. {@code check leaks}는 이 PC의 화면이다. */
    public interface Io {

        /** 저장소 루트. 명령은 여기서 돈다. */
        Path root();

        /** 검사가 찍는 줄. */
        PrintStream log();

        /** 명령을 돌린다. 출력은 {@link #log()}로 간다. */
        int exec(List<String> command);

        /** 명령을 돌린다. 출력(표준 출력과 표준 오류)은 {@code output} 끝에 붙인다. */
        int exec(List<String> command, Path output);

        /** 중단 신호를 받았는가. */
        boolean terminated();
    }

    /** 지어낸 값이다. 이 파일이 검사에 걸리지 않게 나눠 적는다. */
    private static final String FAKE_TOKEN = "ghp_" + "aB3dE5fG7hJ9kL1mN3" + "pQ5rS7tU9vW1xY3zA5";

    /** {@code .gitleaks.toml}이 허용한 파일(데모 화면 E2E의 가짜 패스키 id). */
    private static final String ALLOWED_FILE = "examples/demo-site/frontend/e2e/public/member.spec.ts";

    /** 이미지를 준비한다. 준비했으면 null, 못 했으면 그 이유({@link CheckImages#prepare}). 테스트는 가짜를 끼운다. */
    @FunctionalInterface
    interface ImagePreparer {

        @Nullable
        String prepare(String image, Consumer<String> say);
    }

    private final boolean requireGitleaks;
    private final String image;
    private final ImagePreparer preparer;
    private int runs;

    /**
     * @param image
     *            gitleaks 이미지(다이제스트, {@link CheckImages#image})
     */
    public Gitleaks(boolean requireGitleaks, String image) {
        this(requireGitleaks, image, CheckImages::prepare);
    }

    Gitleaks(boolean requireGitleaks, String image, ImagePreparer preparer) {
        this.requireGitleaks = requireGitleaks;
        this.image = image;
        this.preparer = preparer;
    }

    /**
     * 자기 검사 뒤에 지금 트리를 검사한다.
     *
     * @param work
     *            자기 검사와 지금 트리의 복사본을 둘 폴더({@code gitleaks-selftest}, {@code gitleaks-tree}. 끝나면 지운다)
     * @return 통과 0, 실패 1, 이미지를 준비하지 못해 건너뛰었으면 77({@code SKIPPED:} 줄을 낸다)
     */
    public int run(Io io, Path work) throws IOException {
        return run(io, work, null);
    }

    /**
     * 자기 검사 뒤에 지금 트리를 검사하고, 범위를 주면 그 커밋도 검사한다. 지금 트리가 실패해도 범위는 검사한다(둘 다 기록에 남게).
     *
     * @param range
     *            커밋 범위({@code origin/main..HEAD} 등). null이면 지금 트리만
     * @return 통과 0, 실패 1, 이미지를 준비하지 못해 건너뛰었으면 77
     */
    public int run(Io io, Path work, @Nullable String range) throws IOException {
        String missing = preparer.prepare(image, io.log()::println);
        if (missing != null) {
            if (requireGitleaks) {
                io.log()
                        .println("실패: gitleaks 이미지를 준비하지 못했습니다(--require-gitleaks): " + missing);
                return Exit.FAIL;
            }
            Skips.report(io.log(), "비밀 값 유출 검사(gitleaks)", missing + "(비밀 값은 규칙 검사로만 봅니다)");
            return Exit.SKIPPED;
        }
        Path dir = work.toAbsolutePath();
        if (!selfTest(io, dir.resolve("gitleaks-selftest"))) {
            return Exit.FAIL;
        }
        int tree = scanTree(io, dir);
        if (range == null || tree >= Exit.signal(0)) {
            return tree;
        }
        int commits = scanCommits(io, dir, range);
        if (commits >= Exit.signal(0)) {
            return commits;
        }
        return tree == Exit.OK && commits == Exit.OK ? Exit.OK : Exit.FAIL;
    }

    /** gitleaks가 알리는, 검사한 커밋 수. */
    private static final Pattern COMMITS_SCANNED = Pattern.compile("(\\d+) commits scanned");

    /** 색을 바꾸는 제어 문자(ANSI). */
    private static final Pattern ANSI = Pattern.compile("\\x1B\\[[0-9;]*m");

    /** 커밋 범위를 gitleaks의 git 방식으로 검사한다. */
    int scanCommits(Io io, Path dir, String range) throws IOException {
        io.log()
                .println("커밋 범위 " + range + "의 비밀 값(gitleaks git)");
        List<String> revs;
        long expected;
        Path commonDir;
        Path gitDir;
        try {
            revs = CommitRange.resolve(io.root(), range);
            expected = CommitRange.expectedCommits(io.root(), revs);
            commonDir = gitPath(io, dir, "--git-common-dir");
            gitDir = gitPath(io, dir, "--absolute-git-dir");
        } catch (DevToolException e) {
            io.log()
                    .println("실패: " + e.getMessage());
            return Exit.FAIL;
        }
        if (!gitDir.startsWith(commonDir)) {
            io.log()
                    .println("실패: git 폴더(" + gitDir + ")가 공통 git 폴더(" + commonDir + ") 아래에 있지 않습니다");
            return Exit.FAIL;
        }
        StringBuilder inside = new StringBuilder("/kasl/git");
        for (Path part : commonDir.relativize(gitDir)) {
            if (!part.toString()
                    .isEmpty()) {
                inside.append('/')
                        .append(part);
            }
        }
        runs++;
        List<String> command = List.of("podman", "run", "--rm", "--name",
                "kasl-dev-gitleaks-" + RunId.current() + "-" + runs, "--network", "none", "--security-opt",
                "label=disable", "--volume", io.root()
                        .resolve(".gitleaks.toml")
                        .toAbsolutePath() + ":/kasl/gitleaks.toml:ro",
                "--volume", commonDir + ":/kasl/git:ro", "--workdir", "/", "--env", "GIT_DIR=" + inside, "--env",
                "GIT_CONFIG_COUNT=1", "--env", "GIT_CONFIG_KEY_0=safe.directory", "--env", "GIT_CONFIG_VALUE_0=*",
                image, "git", "--no-banner", "--no-color", "--redact", "--config", "/kasl/gitleaks.toml",
                "--log-opts=" + String.join(" ", revs) + " --", "/");
        Path out = dir.resolve("gitleaks-commits.txt");
        Files.deleteIfExists(out);
        try {
            int status = io.exec(command, out);
            String text = Files.exists(out)
                    ? ANSI.matcher(Files.readString(out, StandardCharsets.UTF_8))
                            .replaceAll("")
                    : "";
            io.log()
                    .print(text);
            if (status >= Exit.signal(0)) {
                return status;
            }
            Matcher scanned = COMMITS_SCANNED.matcher(text);
            long found = scanned.find() ? Long.parseLong(scanned.group(1)) : -1;
            if (found != expected) {
                io.log()
                        .println(GuideText.fold(String.format(
                                "실패: gitleaks가 훑은 커밋 수(%d)가 범위에서 글자 차이가 있는 커밋 수(%d)와 다릅니다(훑지 못한 커밋이 있습니다)", found,
                                expected)));
                return Exit.FAIL;
            }
            if (status != Exit.OK) {
                io.log()
                        .println(GuideText.fold("실패: 커밋 범위에서 비밀 값을 찾았습니다(값은 찍지 않습니다). 공개 저장소면 push하지 말고 그 커밋을 고치세요"));
                return Exit.FAIL;
            }
            io.log()
                    .printf("커밋 범위의 커밋 %d개(글자 차이가 있는 커밋 수와 같음)%n", found);
            return Exit.OK;
        } finally {
            Files.deleteIfExists(out);
        }
    }

    /** 저장소의 git 폴더 경로({@code git rev-parse --path-format=absolute <옵션>}). */
    private static Path gitPath(Io io, Path dir, String option) throws IOException {
        Path out = dir.resolve("gitleaks-git-dir.txt");
        Files.createDirectories(dir);
        Files.deleteIfExists(out);
        try {
            if (io.exec(List.of("git", "rev-parse", "--path-format=absolute", option), out) != 0) {
                throw DevToolException.fail("git 폴더를 찾지 못했습니다(git rev-parse " + option + ")");
            }
            return Path.of(Files.readString(out, StandardCharsets.UTF_8)
                    .strip())
                    .toAbsolutePath()
                    .normalize();
        } finally {
            Files.deleteIfExists(out);
        }
    }

    /** 고정 이미지의 gitleaks로 폴더 하나를 검사하는 명령: 네트워크 없이, 설정 파일과 폴더를 읽기 전용으로 마운트한다. */
    private List<String> scan(Io io, Path dir) {
        runs++;
        return List.of("podman", "run", "--rm", "--name", "kasl-dev-gitleaks-" + RunId.current() + "-" + runs,
                "--network", "none", "--security-opt", "label=disable", "--volume", io.root()
                        .resolve(".gitleaks.toml")
                        .toAbsolutePath() + ":/kasl/gitleaks.toml:ro",
                "--volume", dir.toAbsolutePath() + ":/scan:ro", image, "dir", "--no-banner", "--redact", "--config",
                "/kasl/gitleaks.toml", "/scan");
    }

    /** 설정의 자기 검사. 통과하면 {@code true}. */
    boolean selfTest(Io io, Path parent) throws IOException {
        // 실행마다 새 폴더(컨테이너가 본 경로를 다시 쓰지 않는다)
        Path work = FileOps.tempDir(parent, "run-");
        try {
            Path plain = work.resolve("plain");
            Path allowed = work.resolve("allowed");
            Path allowedLine = work.resolve("allowed-line");
            Path clean = work.resolve("clean");
            write(plain.resolve("config.ts"), "const token = \"" + FAKE_TOKEN + "\";\n");
            boolean ok = expect(io, work, "심어 둔 토큰을 잡습니다", plain, 1, "leaks found: 1");
            write(allowed.resolve(ALLOWED_FILE), "const token = \"" + FAKE_TOKEN + "\";\n");
            ok &= expect(io, work, "허용한 파일에 심은 다른 토큰도 잡습니다(허용이 파일 전체가 아닙니다)", allowed, 1, "leaks found: 1");
            write(allowedLine.resolve(ALLOWED_FILE),
                    "    await openLoggedIn(page, { memberPasskey: '" + "c2VlZC1w" + "YXNza2V5" + "' });\n");
            ok &= expect(io, work, "허용한 줄(가짜 패스키 id)은 지나갑니다", allowedLine, 0, "no leaks found");
            write(clean.resolve("a.ts"), "const name = \"example\";\n");
            ok &= expect(io, work, "아무것도 없는 폴더는 통과", clean, 0, "no leaks found");
            return ok;
        } finally {
            FileOps.deleteRecursively(parent);
        }
    }

    private boolean expect(Io io, Path work, String label, Path dir, int code, String present)
            throws IOException {
        Path out = work.resolve("out.txt");
        Files.deleteIfExists(out);
        int status = io.exec(scan(io, dir), out);
        String text = Files.exists(out) ? Files.readString(out, StandardCharsets.UTF_8) : "";
        String problem = null;
        if (status != code) {
            problem = "종료 코드 " + status + " (기대 " + code + ")";
        } else if (!text.contains(present)) {
            problem = "출력에 '" + present + "'가 없습니다";
        } else if (text.contains(FAKE_TOKEN)) {
            problem = "찾은 값이 출력에 찍혔습니다(--redact)";
        }
        if (problem != null) {
            io.log()
                    .println("실패: gitleaks 설정의 자기 검사: " + label + ": " + problem);
            return false;
        }
        io.log()
                .println("확인: gitleaks 설정의 자기 검사: " + label);
        return true;
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private int scanTree(Io io, Path dir) throws IOException {
        Path trees = dir.resolve("gitleaks-tree");
        Path list = dir.resolve("gitleaks-files.list");
        FileOps.deleteRecursively(trees);
        Files.deleteIfExists(list);
        // 실행마다 새 폴더(컨테이너가 본 경로를 다시 쓰지 않는다)
        Path tree = FileOps.tempDir(trees, "run-");
        try {
            if (io.exec(List.of("git", "ls-files", "-co", "--exclude-standard", "-z"), list) != 0) {
                io.log()
                        .println("실패: 지금 트리의 파일 목록을 얻지 못했습니다(git ls-files)");
                return Exit.FAIL;
            }
            List<String> files = new ArrayList<>();
            for (String name : Files.readString(list, StandardCharsets.UTF_8)
                    .split("\0", -1)) {
                if (!name.isEmpty()) {
                    files.add(name);
                }
            }
            Files.delete(list);
            int expected = 0;
            for (String name : files) {
                if (io.terminated()) {
                    return Exit.signal(15);
                }
                Path source = io.root()
                        .resolve(name);
                if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                expected++;
                try {
                    Path target = tree.resolve(name);
                    Files.createDirectories(target.getParent());
                    Files.copy(source, target);
                } catch (IOException e) {
                    io.log()
                            .println("실패: 검사할 폴더로 옮기지 못한 파일이 있습니다: " + name);
                    return Exit.FAIL;
                }
            }
            long copied;
            try (Stream<Path> walk = Files.walk(tree)) {
                copied = walk.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .count();
            }
            if (expected == 0 || copied != expected) {
                io.log()
                        .println(GuideText.fold(String.format("실패: 옮긴 파일 수(%d)가 지금 트리의 파일 수(%d)와 다릅니다(또는 파일이 하나도 없습니다)",
                                copied, expected)));
                return Exit.FAIL;
            }
            io.log()
                    .printf("지금 트리의 파일 %d개(목록과 같음)%n", copied);
            return io.exec(scan(io, tree));
        } finally {
            FileOps.deleteRecursively(trees);
            Files.deleteIfExists(list);
        }
    }
}
