package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 테스트가 띄우는 하위 프로세스. sh 대신 같은 JVM으로 띄워 OS와 상관없이 돈다.
 *
 * <pre>
 *   tree &lt;pid 파일&gt; &lt;초&gt;   자식(sleep)을 하나 띄우고 그 pid를 파일에 적은 뒤 잔다
 *   sleep &lt;초&gt;
 *   exit &lt;코드&gt;
 *   cat                 표준 입력을 표준 출력으로
 *   err &lt;글&gt;           표준 오류에 찍고 표준 출력에도 찍는다
 *   print-exit &lt;코드&gt; &lt;파일&gt;   파일의 내용을 표준 출력에 찍고 그 코드로 끝난다
 *   slow-exit &lt;시작 파일&gt; &lt;정리 파일&gt;  시작 파일을 쓰고 잔다. TERM을 받으면 1초 걸려 정리하고 정리 파일을 쓴다
 *   hold-lock &lt;잠금 폴더&gt; &lt;이름&gt;  HostLocks.holdUntilExit로 잡아 held 또는 busy를, 이어 자기에게 본 heldElsewhere를 self true|false로
 *                       찍고 표준 입력이 닫힐 때까지 쥔다
 * </pre>
 */
public final class Helper {

    private Helper() {
    }

    /** 이 도우미를 띄우는 명령. */
    static List<String> command(String... args) {
        List<String> command = new ArrayList<>();
        command.add(ProcessHandle.current()
                .info()
                .command()
                .orElse("java"));
        // 실제로 띄우는 앱과 같이 UTF-8로 찍는다. 없으면 Windows에서 한글이 물음표가 된다
        command.addAll(Proc.UTF8_OUTPUT);
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Helper.class.getName());
        command.addAll(List.of(args));
        return command;
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        switch (args[0]) {
            case "tree" -> {
                Process child = new ProcessBuilder(command("sleep", args[2])).inheritIO()
                        .start();
                Path pidFile = Path.of(args[1]);
                Path tmp = pidFile.resolveSibling(pidFile.getFileName() + ".tmp");
                Files.writeString(tmp, Long.toString(child.pid()), StandardCharsets.UTF_8);
                Files.move(tmp, pidFile);
                Thread.sleep(Long.parseLong(args[2]) * 1000);
            }
            case "sleep" -> Thread.sleep(Long.parseLong(args[1]) * 1000);
            case "slow-exit" -> {
                Path cleaned = Path.of(args[2]);
                Runtime.getRuntime()
                        .addShutdownHook(new Thread(() -> {
                            try {
                                Thread.sleep(1000);
                                Files.writeString(cleaned, "정리했다", StandardCharsets.UTF_8);
                            } catch (IOException | InterruptedException e) {
                                // 테스트가 정리 파일이 없는 것으로 알아챈다
                            }
                        }));
                Files.writeString(Path.of(args[1]), "", StandardCharsets.UTF_8);
                Thread.sleep(60_000);
            }
            case "hold-lock" -> {
                Path dir = Path.of(args[1]);
                boolean held = HostLocks.holdUntilExit(dir, args[2]);
                System.out.println(held ? "held" : "busy");
                System.out.println("self " + HostLocks.heldElsewhere(dir, args[2]));
                System.out.flush();
                System.in.transferTo(OutputStream.nullOutputStream());
            }
            case "exit" -> System.exit(Integer.parseInt(args[1]));
            case "print-exit" -> {
                System.out.print(Files.readString(Path.of(args[2]), StandardCharsets.UTF_8));
                System.out.flush();
                System.exit(Integer.parseInt(args[1]));
            }
            case "cat" -> System.in.transferTo(System.out);
            case "env" -> System.out.println(String.valueOf(System.getenv(args[1])));
            case "err" -> {
                System.err.println(args[1]);
                System.out.println("out:" + args[1]);
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
