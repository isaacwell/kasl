package dev.isaacwell.kasl.infra.deploy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 이미지 전송 테스트의 하위 프로세스(같은 JVM). {@code podman save}와 {@code ssh}를 흉내 낸다.
 *
 * <pre>
 *   emit &lt;바이트 수&gt; &lt;종료 코드&gt;       정해진 바이트를 표준 출력으로 내고 끝난다
 *   receive &lt;파일&gt; &lt;종료 코드&gt;         표준 입력을 파일에 쓰고 끝난다
 *   reject &lt;종료 코드&gt;                  표준 입력을 읽지 않고 바로 끝난다(연결 실패한 ssh)
 * </pre>
 */
public final class TransferHelper {

    private TransferHelper() {
    }

    static List<String> command(String... args) {
        List<String> command = new ArrayList<>();
        command.add(ProcessHandle.current()
                .info()
                .command()
                .orElse("java"));
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(TransferHelper.class.getName());
        command.addAll(List.of(args));
        return command;
    }

    /** {@code emit}이 내는 바이트: 압축이 되면서도 같은 값만 이어지지 않게. */
    static byte[] payload(int size) {
        byte[] bytes = new byte[size];
        for (int i = 0; i < size; i++) {
            bytes[i] = (byte) ((i * 31 + i / 1000) % 251);
        }
        return bytes;
    }

    public static void main(String[] args) throws IOException {
        switch (args[0]) {
            case "emit" -> {
                OutputStream out = System.out;
                out.write(payload(Integer.parseInt(args[1])));
                out.flush();
                System.exit(Integer.parseInt(args[2]));
            }
            case "receive" -> {
                try (InputStream in = System.in) {
                    Files.write(Path.of(args[1]), in.readAllBytes());
                }
                System.exit(Integer.parseInt(args[2]));
            }
            case "reject" -> System.exit(Integer.parseInt(args[1]));
            default -> throw new IllegalArgumentException(args[0]);
        }
    }
}
