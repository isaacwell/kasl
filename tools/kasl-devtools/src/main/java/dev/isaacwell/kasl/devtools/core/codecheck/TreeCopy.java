package dev.isaacwell.kasl.devtools.core.codecheck;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;

/**
 * 지금 트리(추적하는 파일과 무시하지 않는 새 파일)의 복사본. 검사 도구가 {@code build/}·{@code node_modules}와 git이 무시하는 파일을 보지 않게 하고, git 폴더가 작업 폴더
 * 밖에 있는 경우(git worktree)에도 컨테이너가 같은 파일을 보게 한다. 심볼릭 링크는 복사하지 않는다. 추적하지만 지금 없는 파일(지우고 아직 커밋하지 않은 것)은 지금 트리가 아니므로 뺀다.
 */
public final class TreeCopy {

    private TreeCopy() {
    }

    /** 지금 트리의 파일({@code /}로 나눈 상대 경로). */
    public static List<String> files(Path root) {
        ProcResult result = Proc.of("git", "ls-files", "-co", "--exclude-standard", "-z")
                .dir(root)
                .capture()
                .run();
        if (!result.ok()) {
            throw DevToolException.fail("지금 트리의 파일 목록을 얻지 못했습니다(git ls-files): " + result.stderr()
                    .strip());
        }
        List<String> files = new ArrayList<>();
        for (String name : result.stdout()
                .split("\0", -1)) {
            if (!name.isEmpty() && Files.isRegularFile(root.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
                files.add(name);
            }
        }
        return files;
    }

    /**
     * 지금 트리를 빈 폴더에 복사한다.
     *
     * @return 복사한 파일({@code /}로 나눈 상대 경로)
     */
    public static List<String> copy(Path root, Path target) {
        List<String> files = files(root);
        try {
            Files.createDirectories(target);
            for (String name : files) {
                Path to = target.resolve(name);
                Files.createDirectories(to.getParent());
                Files.copy(root.resolve(name), to);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("검사할 폴더로 복사하지 못했습니다: " + target, e);
        }
        return files;
    }

    /** 도구에 줄 파일 인자: 앞에 {@code ./}를 붙여 {@code -}로 시작하는 파일 이름이 옵션으로 읽히지 않게 한다. */
    public static List<String> fileArgs(List<String> files) {
        List<String> args = new ArrayList<>();
        for (String file : files) {
            args.add("./" + file);
        }
        return args;
    }

    /** 파일의 줄(UTF-8, 읽을 수 없으면 비어 있다). */
    static List<String> lines(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines()
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
