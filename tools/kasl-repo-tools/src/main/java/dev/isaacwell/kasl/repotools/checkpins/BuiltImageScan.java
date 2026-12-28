package dev.isaacwell.kasl.repotools.checkpins;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.release.Containers;
import dev.isaacwell.kasl.devtools.release.ForeignPlatform;
import dev.isaacwell.kasl.devtools.release.Trivy;

/**
 * KASL이 기반 이미지를 고쳐 만드는 이미지의 취약점 검사(목록의 {@code scan=built}). 기반 이미지가 아니라 Containerfile로 실제로 만든 {@code linux/amd64} 이미지를
 * 본다. 만들거나 검사하지 못하면 {@link Http.Unreachable}. 테스트는 가짜를 넣는다.
 */
@FunctionalInterface
public interface BuiltImageScan {

    /** 운영 서버의 CPU 종류. */
    String PLATFORM = "linux/amd64";

    /**
     * Containerfile로 이미지를 만들어 검사하고, 만든 이미지는 지운다.
     *
     * @param containerfile
     *            앱 이미지의 Containerfile
     * @param workDir
     *            임시 폴더를 둘 곳
     * @return 고칠 수 있는 HIGH 이상 취약점. 없으면 빈 목록
     */
    List<ImageScan.Finding> scan(Path containerfile, Path workDir);

    /**
     * 실제 podman과 고정 버전의 trivy로 만든다. 실행 jar 자리에는 빈 파일을 둔다: 여기서 보는 것은 기반 이미지와 Containerfile의 실행 단계이고, jar의 라이브러리는
     * Dependabot이 본다.
     */
    static BuiltImageScan podman(Containers containers) {
        return (containerfile, workDir) -> {
            if (!containers.available()) {
                throw new Http.Unreachable("podman이 없어 만든 이미지의 취약점을 검사하지 못했습니다");
            }
            String tag = "localhost/kasl-dev-check-pins:" + ProcessHandle.current()
                    .pid();
            Path temp = FileOps.tempDir(workDir, "built-");
            try {
                Path context = Files.createDirectories(temp.resolve("context"));
                Files.createFile(context.resolve("app.jar"));
                Path archive = temp.resolve("image.tar");
                try {
                    containers.build(PLATFORM, false, "app.jar", tag, containerfile, context);
                } catch (DevToolException e) {
                    String hint = ForeignPlatform.hint(PLATFORM, Os.containerArch());
                    throw new Http.Unreachable("이미지를 만들지 못해 취약점을 검사하지 못했습니다(종료 코드 " + e.exitCode() + ")"
                            + (hint == null ? "" : ". x86_64 PC에서 돌리거나 이 PC에 x86_64 에뮬레이션을 갖추세요"));
                }
                containers.save(tag, archive);
                Path result = temp.resolve("trivy.json");
                int code = containers.run(Trivy.scanJsonArgs(archive), result);
                if (code != 0) {
                    throw new Http.Unreachable("trivy가 실패했습니다(종료 코드 " + code + ")");
                }
                return ImageScan.parse(Files.readString(result, StandardCharsets.UTF_8));
            } catch (DevToolException e) {
                throw new Http.Unreachable("만든 이미지를 파일로 저장하지 못했습니다(종료 코드 " + e.exitCode() + ")");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                containers.run(List.of("image", "rm", "--force", "--ignore", tag), temp.resolve("removed.txt"));
                FileOps.deleteRecursively(temp);
            }
        };
    }
}
