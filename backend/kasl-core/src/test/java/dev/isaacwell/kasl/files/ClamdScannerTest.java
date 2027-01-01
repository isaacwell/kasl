package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.ScanResult.Status;
import dev.isaacwell.kasl.files.internal.ClamdScanner;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@code clamd} 응답의 해석과 접속 실패의 처리. 실제 {@code clamd}와의 통신은 {@code ClamdScannerContainerTest}가 테스트한다.
 */
class ClamdScannerTest {

    private static InputStream createContent() {
        return new ByteArrayInputStream("내용".getBytes(StandardCharsets.UTF_8));
    }

    /** 요청을 다 읽지 않고 정해 둔 응답만 돌려주는 가짜 서버를 띄우고 포트를 돌려준다. */
    private static ServerSocket createServer(String reply, boolean answer) throws IOException {
        ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        Thread thread = new Thread(() -> {
            try (Socket socket = server.accept(); OutputStream output = socket.getOutputStream()) {
                if (answer) {
                    socket.getInputStream()
                            .readNBytes("zINSTREAM\0".length());
                    output.write((reply + "\0").getBytes(StandardCharsets.US_ASCII));
                    output.flush();
                } else {
                    Thread.sleep(5_000);
                }
            } catch (IOException e) {
                // 테스트가 먼저 닫았다.
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
            }
        });
        thread.setDaemon(true);
        thread.start();
        return server;
    }

    @Nested
    @DisplayName("interpret 테스트")
    class InterpretTest {

        @Test
        @DisplayName("stream: OK는 깨끗함이다")
        void interpret_ok_returnsClean() {
            // Given
            String reply = "stream: OK";

            // When
            ScanResult result = ClamdScanner.interpret(reply);

            // Then
            assertThat(result.status()).isEqualTo(Status.CLEAN);
        }

        @Test
        @DisplayName("FOUND로 끝나는 응답은 탐지이고 탐지 이름을 함께 돌려준다")
        void interpret_found_returnsInfectedWithSignature() {
            // Given
            String reply = "stream: Win.Test.EICAR_HDB-1 FOUND";

            // When
            ScanResult result = ClamdScanner.interpret(reply);

            // Then
            assertThat(result).isEqualTo(ScanResult.infected("Win.Test.EICAR_HDB-1"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"stream: Heuristics.Encrypted.PDF FOUND", "stream: Heuristics.Encrypted.Zip FOUND",
                "stream: Heuristics.Limits.Exceeded.MaxFileSize FOUND", "stream: Heuristics.Limits.Exceeded FOUND"})
        @DisplayName("암호 걸린 문서와 검사 한도 초과의 탐지 이름은 검사할 수 없는 파일이다")
        void interpret_encryptedOrLimitExceeded_returnsUnscannable(String reply) {
            // Given & When
            ScanResult result = ClamdScanner.interpret(reply);

            // Then
            assertThat(result.status()).isEqualTo(Status.UNSCANNABLE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"INSTREAM size limit exceeded. ERROR", "stream: Can't allocate memory ERROR", "",
                "UNKNOWN COMMAND", "stream:  FOUND"})
        @DisplayName("스트림 한도 초과와 그 밖의 알 수 없는 응답은 깨끗함이 아니라 검사 불가다")
        void interpret_errorReply_returnsUnavailable(String reply) {
            // Given & When
            ScanResult result = ClamdScanner.interpret(reply);

            // Then
            assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        @Test
        @DisplayName("clamd에 접속할 수 없으면 검사 불가다")
        void scan_connectionRefused_returnsUnavailable() throws IOException {
            // Given
            // 열었다 닫은 포트는 함께 도는 다른 프로세스가 가져가 접속이 될 수 있다. bind만 하고 listen하지 않은 소켓으로 잡아 두면 늘 거부된다.
            try (Socket refusing = new Socket()) {
                refusing.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
                ClamdScanner scanner = new ClamdScanner(
                        ClamdScanner.Endpoint.tcp("127.0.0.1", refusing.getLocalPort()), Duration.ofSeconds(5));

                // When
                ScanResult result = scanner.scan(createContent());

                // Then
                assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
            }
        }

        @Test
        @DisplayName("clamd가 시간 안에 답하지 않으면 기다리지 않고 검사 불가로 끝낸다")
        void scan_noReplyWithinTimeout_returnsUnavailable() throws IOException {
            // Given
            try (ServerSocket server = createServer("", false)) {
                ClamdScanner scanner = new ClamdScanner(
                        ClamdScanner.Endpoint.tcp("127.0.0.1", server.getLocalPort()), Duration.ofMillis(300));

                // When
                ScanResult result = scanner.scan(createContent());

                // Then
                assertThat(result.status()).isEqualTo(Status.UNAVAILABLE);
            }
        }

        @Test
        @DisplayName("INSTREAM으로 보내고 받은 응답 한 줄을 결과로 돌려준다")
        void scan_serverRepliesFound_returnsInfected() throws IOException {
            // Given
            try (ServerSocket server = createServer("stream: Eicar-Test-Signature FOUND", true)) {
                ClamdScanner scanner = new ClamdScanner(
                        ClamdScanner.Endpoint.tcp("127.0.0.1", server.getLocalPort()), Duration.ofSeconds(5));

                // When
                ScanResult result = scanner.scan(createContent());

                // Then
                assertThat(result).isEqualTo(ScanResult.infected("Eicar-Test-Signature"));
            }
        }
    }
}
