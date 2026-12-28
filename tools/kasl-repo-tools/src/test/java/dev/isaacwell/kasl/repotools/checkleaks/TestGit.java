package dev.isaacwell.kasl.repotools.checkleaks;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * 테스트의 임시 git 저장소. 이 PC의 git 설정(사용자 이름, 서명 키 등)에 기대지 않게 전역·시스템 설정을 읽지 않는 git으로 한다: 커밋은 테스트가 만든 임시 저장소에만 생긴다.
 */
final class TestGit {

    private TestGit() {
    }

    /** 빈 저장소를 만든다. git이 없으면 테스트를 건너뛴다. */
    static Path init(Path root) throws IOException {
        assumeTrue(Tools.has("git"), "git이 없습니다");
        Files.createDirectories(root);
        Proc.of("git", "init", "--quiet", "--initial-branch=main", root.toString())
                .quiet()
                .check();
        return root;
    }

    /** 작업 폴더의 모든 변경을 커밋한다. */
    static void commitAll(Path root, String message) throws IOException {
        git(root, "-C", root.toString(), "add", "-A");
        git(root, "-C", root.toString(), "-c", "user.name=test", "-c", "user.email=test@example.com", "commit",
                "--quiet", "--allow-empty", "-m", message);
    }

    /** {@code root} 저장소에서 git을 돌려 표준 출력을 돌려준다. 실패하면 예외다. 빈 설정 파일은 저장소의 {@code .git} 안에 둔다(임시 폴더 밖에 남기지 않는다). */
    static String git(Path root, String... args) throws IOException {
        Path emptyConfig = root.resolve(".git/test-empty-gitconfig");
        Files.writeString(emptyConfig, "");
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        return Proc.of(command)
                .env("GIT_CONFIG_GLOBAL", emptyConfig.toString())
                .env("GIT_CONFIG_NOSYSTEM", "1")
                .stdout(Sink.capture())
                .stderr(Sink.capture())
                .check()
                .stdout();
    }
}
