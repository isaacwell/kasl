package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ClamAV 상주 프로그램({@code clamd})으로 검사한다 ({@code docs/environment/roles/malware-scan.md}).
 *
 * <p>
 * 파일 내용을 {@code INSTREAM} 명령으로 흘려보내고 결과 한 줄을 받는다. 운영은 호스트의 {@code clamd}에 유닉스 소켓으로, 테스트의 컨테이너에는 TCP로 붙는다. 검사마다 연결을 새로
 * 연다({@code clamd}는 명령 하나를 처리하고 연결을 닫는다).
 *
 * <ul>
 * <li>{@code stream: OK} → 깨끗함.
 * <li>{@code stream: <이름> FOUND} → 탐지. 이름이 {@code Heuristics.Encrypted.}나 {@code Heuristics.Limits.Exceeded}로 시작하면 검사할
 * 수 없는 파일이다({@code AlertEncrypted}, {@code AlertExceedsMax}). {@code Heuristics.OLE2.ContainsMacros}로 시작하면(매크로가 든 옛 형식
 * 문서, {@code AlertOLE2Macros}) 탐지로 돌려주고, 업로드({@link FileUploads})가 {@code macro} 거부로 답한다.
 * <li>{@code INSTREAM size limit exceeded. ERROR}와 그 밖의 오류, 접속 실패, 시간 초과 → 검사 불가. "깨끗함"으로 보지 않는다.
 * </ul>
 *
 * <p>
 * 로그에는 결과의 종류와 오류의 종류만 남기고 파일 내용은 남기지 않는다.
 */
public final class ClamdScanner implements MalwareScanner {

    private static final Logger log = LoggerFactory.getLogger(ClamdScanner.class);

    private static final byte[] INSTREAM = "zINSTREAM\0".getBytes(StandardCharsets.US_ASCII);

    private static final int CHUNK_SIZE = 64 * 1024;

    private static final int MAX_REPLY_LENGTH = 4096;

    private static final String FOUND_SUFFIX = " FOUND";

    private final Endpoint endpoint;

    private final Duration timeout;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * @param endpoint
     *            {@code clamd}의 주소
     * @param timeout
     *            검사 한 번의 시간 제한(접속부터 결과까지)
     */
    public ClamdScanner(Endpoint endpoint, Duration timeout) {
        this.endpoint = endpoint;
        this.timeout = timeout;
    }

    /**
     * {@code clamd}의 주소. 전송 계층(유닉스 소켓, TCP)을 가린다.
     */
    public sealed interface Endpoint {

        /**
         * 소켓 주소.
         */
        SocketAddress address();

        /**
         * 로그와 오류 문장에 쓰는 표시.
         */
        String describe();

        /**
         * 유닉스 소켓(운영). 앱 컨테이너에는 소켓 폴더만 연결한다.
         */
        static Endpoint unix(Path socket) {
            return new UnixEndpoint(socket);
        }

        /**
         * TCP(테스트의 컨테이너).
         */
        static Endpoint tcp(String host, int port) {
            return new TcpEndpoint(host, port);
        }
    }

    private record UnixEndpoint(Path socket) implements Endpoint {

        @Override
        public SocketAddress address() {
            return UnixDomainSocketAddress.of(socket);
        }

        @Override
        public String describe() {
            return "unix:" + socket;
        }
    }

    private record TcpEndpoint(String host, int port) implements Endpoint {

        @Override
        public SocketAddress address() {
            return new InetSocketAddress(host, port);
        }

        @Override
        public String describe() {
            return "tcp:" + host + ":" + port;
        }
    }

    @Override
    public ScanResult scan(InputStream content) {
        AtomicReference<@Nullable SocketChannel> opened = new AtomicReference<>();
        Future<ScanResult> future = executor.submit(() -> exchange(content, opened));
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            closeQuietly(opened.get());
            log.warn("clamd 검사가 시간 제한({})을 넘었습니다: {}", timeout, endpoint.describe());
            return ScanResult.unavailable("시간 초과");
        } catch (InterruptedException e) {
            future.cancel(true);
            closeQuietly(opened.get());
            Thread.currentThread()
                    .interrupt();
            return ScanResult.unavailable("중단됨");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            log.warn("clamd 검사 실패: {} ({})", endpoint.describe(), cause == null
                    ? "알 수 없음"
                    : cause.getClass()
                            .getSimpleName());
            return ScanResult.unavailable("접속 또는 전송 실패");
        }
    }

    private ScanResult exchange(InputStream content, AtomicReference<@Nullable SocketChannel> opened)
            throws IOException {
        SocketAddress address = endpoint.address();
        try (SocketChannel channel = address instanceof UnixDomainSocketAddress
                ? SocketChannel.open(StandardProtocolFamily.UNIX)
                : SocketChannel.open()) {
            opened.set(channel);
            channel.connect(address);
            String reply;
            try {
                send(channel, content);
                reply = readReply(channel);
            } catch (IOException e) {
                // 스트림 한도를 넘으면 clamd가 오류 한 줄을 보내고 연결을 끊어 쓰기가 실패할 수 있다. 남은 응답이 있으면 읽는다.
                reply = readReplyQuietly(channel);
                if (reply.isEmpty()) {
                    throw e;
                }
            }
            return interpret(reply);
        }
    }

    private static void send(SocketChannel channel, InputStream content) throws IOException {
        writeFully(channel, ByteBuffer.wrap(INSTREAM));
        byte[] chunk = new byte[CHUNK_SIZE];
        ByteBuffer length = ByteBuffer.allocate(Integer.BYTES);
        int read;
        while ((read = content.read(chunk)) != -1) {
            if (read == 0) {
                continue;
            }
            length.clear();
            length.putInt(read);
            length.flip();
            writeFully(channel, length);
            writeFully(channel, ByteBuffer.wrap(chunk, 0, read));
        }
        length.clear();
        length.putInt(0);
        length.flip();
        writeFully(channel, length);
    }

    private static void writeFully(SocketChannel channel, ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            channel.write(buffer);
        }
    }

    private static String readReply(SocketChannel channel) throws IOException {
        ByteArrayOutputStream reply = new ByteArrayOutputStream();
        ByteBuffer buffer = ByteBuffer.allocate(512);
        while (reply.size() < MAX_REPLY_LENGTH) {
            buffer.clear();
            int read = channel.read(buffer);
            if (read == -1) {
                break;
            }
            buffer.flip();
            while (buffer.hasRemaining()) {
                byte value = buffer.get();
                if (value == 0) {
                    return reply.toString(StandardCharsets.UTF_8)
                            .strip();
                }
                reply.write(value);
            }
        }
        return reply.toString(StandardCharsets.UTF_8)
                .strip();
    }

    private static String readReplyQuietly(SocketChannel channel) {
        try {
            return readReply(channel);
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * {@code clamd}의 응답 한 줄을 결과로 바꾼다.
     */
    public static ScanResult interpret(String reply) {
        if (reply.equals("stream: OK")) {
            return ScanResult.clean();
        }
        if (reply.startsWith("stream: ") && reply.endsWith(FOUND_SUFFIX)) {
            String signature = reply.substring("stream: ".length(), reply.length() - FOUND_SUFFIX.length())
                    .strip();
            if (signature.isEmpty()) {
                return ScanResult.unavailable("탐지 이름 없는 응답");
            }
            if (signature.startsWith("Heuristics.Encrypted.") || signature.startsWith("Heuristics.Limits.Exceeded")) {
                return ScanResult.unscannable(signature);
            }
            return ScanResult.infected(signature);
        }
        if (reply.contains("size limit exceeded")) {
            return ScanResult.unavailable("스트림 한도 초과(StreamMaxLength)");
        }
        return ScanResult.unavailable(reply.isEmpty() ? "응답 없음" : "알 수 없는 응답");
    }

    private static void closeQuietly(@Nullable SocketChannel channel) {
        if (channel == null) {
            return;
        }
        try {
            channel.close();
        } catch (IOException e) {
            // 이미 닫혔다.
        }
    }
}
