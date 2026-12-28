package dev.isaacwell.kasl.infra.deploy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Pipeline;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.WindowsCommandLine;

/**
 * 이미지 전송: {@code podman save <이미지> | (압축) | ssh … kasl-deploy load <사이트>}. 압축은 zstd 명령 대신 이 프로세스 안에서 zstd-jni로 한다(zstd
 * 명령이 없는 Windows에서도 같게 돈다. 네이티브 라이브러리를 푸는 곳은 {@link ZstdStreams}). 작업 스레드는 CPU 수만큼 쓴다. 결과는 서버의
 * {@code zstd --decompress}가 받는 표준 zstd 프레임이다.
 *
 * <p>
 * 이미지 데이터는 비밀 값이 아니라 이 프로세스를 지나가도 된다. 첫 단계의 표준 입력, 모든 단계의 표준 오류와 마지막 단계의 표준 출력은 터미널을 그대로 쓴다(ssh의 보안 키 터치 알림).
 */
final class ImageTransfer {

    static final int LEVEL = 3;

    private ImageTransfer() {
    }

    /**
     * {@code source}의 표준 출력을 압축해 {@code sink}의 표준 입력으로 보낸다.
     *
     * @return 단계별 종료 코드(보내는 쪽, 압축, 받는 쪽). 압축은 쓰기에 실패하면 1
     */
    static Pipeline.Result send(List<String> source, List<String> sink) {
        WindowsCommandLine.requirePortable(source);
        WindowsCommandLine.requirePortable(sink);
        ProcessBuilder sourceBuilder = new ProcessBuilder(Tools.resolveCommand(source))
                .redirectInput(ProcessBuilder.Redirect.INHERIT)
                .redirectError(ProcessBuilder.Redirect.INHERIT);
        ProcessBuilder sinkBuilder = new ProcessBuilder(Tools.resolveCommand(sink))
                .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                .redirectError(ProcessBuilder.Redirect.INHERIT);
        String display = String.join(" ", source) + " | zstd -T0 -" + LEVEL + " | " + String.join(" ", sink);
        Process receiver = start(sinkBuilder, display);
        Cleanups.Registration receiverTracked = Cleanups.global()
                .track(receiver.toHandle());
        Process sender;
        try {
            sender = start(sourceBuilder, display);
        } catch (DevToolException e) {
            receiver.destroy();
            receiverTracked.close();
            throw e;
        }
        Cleanups.Registration senderTracked = Cleanups.global()
                .track(sender.toHandle());
        int compressCode = Exit.OK;
        try (InputStream in = sender.getInputStream();
                OutputStream out = compressing(receiver.getOutputStream())) {
            in.transferTo(out);
        } catch (IOException e) {
            // 받는 쪽이 먼저 끝났다(ssh 실패 등). 보내는 쪽은 파이프가 닫혀 멈춘다. 결과는 종료 코드로 본다
            compressCode = Exit.FAIL;
        }
        try {
            int sourceCode = sender.waitFor();
            int sinkCode = receiver.waitFor();
            return new Pipeline.Result(display, List.of(sourceCode, compressCode, sinkCode));
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw new DevToolException(Exit.FAIL, "기다리는 중에 중단되었습니다: " + display);
        } finally {
            senderTracked.close();
            receiverTracked.close();
        }
    }

    private static OutputStream compressing(OutputStream target) throws IOException {
        return ZstdStreams.compressing(target, LEVEL, Runtime.getRuntime()
                .availableProcessors());
    }

    private static Process start(ProcessBuilder builder, String display) {
        try {
            return builder.start();
        } catch (IOException e) {
            throw new DevToolException(127, "명령을 실행하지 못했습니다: " + display + " (" + e.getMessage() + ")");
        }
    }
}
