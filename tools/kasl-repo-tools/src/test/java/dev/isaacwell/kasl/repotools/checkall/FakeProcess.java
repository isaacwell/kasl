package dev.isaacwell.kasl.repotools.checkall;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 테스트의 가짜 단계가 띄우는 하위 프로세스. sh 대신 같은 JVM으로 띄워 OS와 상관없이 돈다.
 *
 * <pre>
 *   trap &lt;폴더&gt;   TERM을 받으면 1초 걸려 정리하고(&lt;폴더&gt;/cleaned를 쓴다) 끝난다. 시작하면 &lt;폴더&gt;/started를 쓰고 30초 잔다
 *   env &lt;이름&gt;    환경 변수의 값을 찍는다(없으면 "(none)". 영문 Windows의 기본 문자셋은 한글을 담지 못해 ASCII로 쓴다)
 * </pre>
 */
public final class FakeProcess {

    private FakeProcess() {
    }

    static List<String> command(String... args) {
        List<String> command = new ArrayList<>();
        command.add(ProcessHandle.current()
                .info()
                .command()
                .orElse("java"));
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(FakeProcess.class.getName());
        command.addAll(List.of(args));
        return command;
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        switch (args[0]) {
            case "trap" -> {
                Path dir = Path.of(args[1]);
                Runtime.getRuntime()
                        .addShutdownHook(new Thread(() -> {
                            try {
                                Thread.sleep(1000);
                                Files.writeString(dir.resolve("cleaned"), "정리했다", StandardCharsets.UTF_8);
                            } catch (IOException | InterruptedException e) {
                                // 테스트가 cleaned가 없는 것으로 알아챈다
                            }
                        }));
                Files.writeString(dir.resolve("started"), "", StandardCharsets.UTF_8);
                Thread.sleep(30_000);
            }
            case "env" -> {
                String value = System.getenv(args[1]);
                System.out.println(args[1] + "=" + (value == null ? "(none)" : value));
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
