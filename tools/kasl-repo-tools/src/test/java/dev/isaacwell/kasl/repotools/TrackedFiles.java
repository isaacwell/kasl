package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/**
 * 저장소 검사 테스트가 함께 쓰는 {@code git ls-files}. git이 실패하면 원인을 알 수 있게 종료 코드와 git의 오류 출력을 단언 메시지에 넣는다.
 */
public final class TrackedFiles {

    private TrackedFiles() {
    }

    /**
     * git이 추적하는 파일(저장소 루트에 대한 경로).
     *
     * @param pathspec
     *            git의 경로 조건({@code *.md} 등). 비우면 모두
     */
    public static List<String> list(Path root, String... pathspec) throws IOException, InterruptedException {
        return run(root, List.of("ls-files", "-z"), pathspec);
    }

    /** git이 추적하는 파일(저장소 루트에 대한 경로) → 기록한 권한({@code 100644}, {@code 100755}, 링크는 {@code 120000} 등). */
    static Map<String, String> modes(Path root) throws IOException, InterruptedException {
        Map<String, String> modes = new TreeMap<>();
        for (String entry : run(root, List.of("ls-files", "-s", "-z"))) {
            // <권한> <해시> <단계>\t<경로>
            int tab = entry.indexOf('\t');
            modes.put(entry.substring(tab + 1), entry.substring(0, entry.indexOf(' ')));
        }
        return modes;
    }

    private static List<String> run(Path root, List<String> gitArgs, String... pathspec)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString()));
        command.addAll(gitArgs);
        if (pathspec.length > 0) {
            command.add("--");
            command.addAll(List.of(pathspec));
        }
        Process process = new ProcessBuilder(command).directory(root.toFile())
                .redirectInput(ProcessBuilder.Redirect.PIPE)
                .start();
        process.getOutputStream()
                .close();
        // 오류 출력은 따로 읽는다: 한쪽 파이프가 차서 git이 멈추지 않게
        CompletableFuture<String> errors = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
        String out = read(process.getInputStream());
        int code = process.waitFor();
        assertThat(code).as("git %s가 실패했습니다(종료 코드 %d, 폴더 %s): %s", String.join(" ", command.subList(1,
                command.size())), code, root, errors.join()
                        .strip())
                .isZero();
        List<String> entries = new ArrayList<>();
        for (String file : out.split("\0", -1)) {
            if (!file.isEmpty()) {
                entries.add(file);
            }
        }
        return entries;
    }

    private static String read(InputStream in) {
        try (in) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            in.transferTo(bytes);
            return bytes.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
