package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.ImageProcessingException.Reason;
import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageTransform;
import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * imgproxy를 부르는 이미지 처리기 ({@code docs/environment/roles/imaging.md}).
 *
 * <pre>
 * 앱 ── GET {imaging}/_/{변환}/plain/{앱의 전용 포트}/src/{일회용 토큰}@{형식} ──▶ imgproxy
 * 앱 ◀── GET /src/{일회용 토큰} (원본을 한 번 가져간다) ────────────────── imgproxy
 * 앱 ◀── 200 + 결과 ─────────────────────────────────────────────── imgproxy
 * </pre>
 *
 * <ul>
 * <li><b>한 번에 한 건</b>: {@link ImagingGate}로 순서를 지킨다.
 * <li><b>시간 제한</b>: 접속부터 결과를 다 받을 때까지를 앱이 잰다. imgproxy의 처리 시간 제한은 실제로 끊지 않는다.
 * <li><b>다시 보내지 않는다</b>: 400·415·422(처리할 수 없는 이미지)는 거부, 429는 바쁨, 접속 실패는 쓸 수 없음으로 끝낸다. 504 등 그 밖의 오류 응답, 시간 초과, 연결
 * 끊김(메모리 초과로 컨테이너가 죽었을 수 있다)은 실패다. 어느 경우에도 같은 원본을 자동으로 다시 보내지 않는다.
 * <li><b>결과 확인</b>: 출력 형식을 주소에 항상 적고, 받은 결과의 매직 바이트와 머리의 크기를 다시 읽는다. 형식이 다르거나 요청한 상자보다 크면 버린다.
 * <li>리다이렉트를 따라가지 않는다. 주소(토큰)를 로그에 남기지 않는다.
 * </ul>
 *
 * <p>
 * <b>HTTP 클라이언트를 쓰지 않고 소켓으로 요청 하나를 직접 보낸다</b>. JDK의 {@code HttpClient}는 응답 전에 연결이 끊긴 GET을 스스로 한 번 더 보내고, 이를 요청 단위로 끌
 * 방법이 없다. imaging을 죽인 원본을 다시 보내면 또 죽으므로, 연결 하나에 요청 하나만 보내고 끊는 작은 구현을 둔다({@code Connection: close}). 응답 본문은
 * {@code Content-Length}, chunked, 연결이 닫힐 때까지의 세 가지 방식만 읽는다. imaging은 앱만 닿는 내부 네트워크에 있어 평문 HTTP이고 서명 없는
 * 주소({@code /_/})를 쓴다.
 *
 * <p>
 * 변환 주소: 보관본과 사본은 {@code rs:fit:<가로>:<세로>:0}(확대 안 함), {@code og}는
 * {@code rs:fill-down:1200:630:0/g:fp:<x>:<y>/bg:255:255:255}(흰 바탕)다. 둘 다 뒤에 품질({@code q:82})과 메타데이터 제거({@code sm:1})를
 * 붙인다.
 */
public final class ImgproxyImageProcessor implements ImageProcessor, AutoCloseable {

    /** JPEG의 품질. */
    static final int QUALITY = 82;

    /** 결과 하나의 최대 크기. 보관본(최대 1,600만 화소)이 이를 넘을 일은 없다. 넘으면 imaging이 이상한 것으로 본다. */
    private static final long MAX_RESULT_BYTES = 64L * 1024 * 1024;

    /** 응답 머리의 최대 크기. */
    private static final int MAX_HEAD_BYTES = 16 * 1024;

    private static final Duration MAX_CONNECT_TIMEOUT = Duration.ofSeconds(5);

    private static final Logger log = LoggerFactory.getLogger(ImgproxyImageProcessor.class);

    private final String host;

    private final int port;

    private final String basePath;

    private final ImagingSourceServer sources;

    private final ImagingGate gate;

    private final Duration timeout;

    /**
     * @param baseUrl
     *            imgproxy의 주소(예: {@code http://imaging:8080}). 평문 HTTP여야 한다
     * @param sources
     *            원본을 내주는 전용 포트
     * @param gate
     *            한 번에 한 건만 들여보내는 게이트
     * @param timeout
     *            호출 한 번의 시간 제한
     * @throws IllegalArgumentException
     *             주소가 {@code http://호스트[:포트]} 모양이 아닐 때
     */
    public ImgproxyImageProcessor(URI baseUrl, ImagingSourceServer sources, ImagingGate gate, Duration timeout) {
        String configuredHost = baseUrl.getHost();
        if (!"http".equalsIgnoreCase(baseUrl.getScheme()) || configuredHost == null || baseUrl.getRawQuery() != null) {
            throw new IllegalArgumentException(
                    "imaging의 주소는 http://호스트[:포트] 형식이어야 합니다(내부 네트워크의 평문 HTTP): " + baseUrl);
        }
        this.host = configuredHost;
        this.port = baseUrl.getPort() == -1 ? 80 : baseUrl.getPort();
        String path = baseUrl.getRawPath() == null ? "" : baseUrl.getRawPath();
        this.basePath = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        this.sources = sources;
        this.gate = gate;
        this.timeout = timeout;
    }

    @Override
    public boolean available() {
        return true;
    }

    /**
     * 원본 전용 포트를 미리 연다. 웹 앱이 시작할 때 불러 포트 충돌을 일찍 드러낸다.
     */
    @Override
    public void start() {
        sources.start();
    }

    @Override
    public Rendered render(Source source, ImageTransform transform, Path target) {
        return gate.run(() -> renderOnce(source, transform, target));
    }

    private Rendered renderOnce(Source source, ImageTransform transform, Path target) {
        String sourceUrl = sources.offer(source.content(), source.format());
        try {
            int status = call(sourceUrl, transform, target);
            if (status != 200) {
                throw failure(status);
            }
            return verify(transform, target);
        } finally {
            // imgproxy가 가져가지 않았어도 주소를 남겨 두지 않는다.
            sources.revoke(sourceUrl);
        }
    }

    /** imgproxy를 <b>한 번</b> 부르고 상태 코드를 돌려준다. 200이면 결과가 target에 있다. */
    private int call(String sourceUrl, ImageTransform transform, Path target) {
        String path = basePath + "/_/" + options(transform) + "/plain/" + sourceUrl + "@" + transform.format()
                .extension();
        long deadline = System.nanoTime() + timeout.toNanos();
        Socket socket = new Socket();
        try {
            Duration connectTimeout = timeout.compareTo(MAX_CONNECT_TIMEOUT) < 0 ? timeout : MAX_CONNECT_TIMEOUT;
            socket.connect(new InetSocketAddress(host, port), (int) Math.max(1, connectTimeout.toMillis()));
        } catch (IOException | RuntimeException e) {
            closeQuietly(socket);
            log.warn("imaging에 접속할 수 없습니다: {}", e.getClass()
                    .getSimpleName());
            throw new ImageProcessingException(Reason.UNAVAILABLE, "imaging에 접속할 수 없습니다");
        }
        try (socket) {
            OutputStream output = socket.getOutputStream();
            output.write(("GET " + path + " HTTP/1.1\r\nHost: " + host + ":" + port
                    + "\r\nAccept: */*\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            output.flush();
            InputStream input = new BufferedInputStream(new DeadlineInputStream(socket, deadline));
            String statusLine = readLine(input, MAX_HEAD_BYTES);
            int status = parseStatus(statusLine);
            long contentLength = -1;
            boolean chunked = false;
            int headBytes = statusLine.length();
            while (true) {
                String line = readLine(input, MAX_HEAD_BYTES - headBytes);
                headBytes += line.length() + 2;
                if (line.isEmpty()) {
                    break;
                }
                String lower = line.toLowerCase(Locale.ROOT);
                if (lower.startsWith("content-length:")) {
                    contentLength = Long.parseLong(line.substring("content-length:".length())
                            .strip());
                } else if (lower.startsWith("transfer-encoding:") && lower.contains("chunked")) {
                    chunked = true;
                }
            }
            if (status == 200) {
                try (OutputStream file = Files.newOutputStream(target)) {
                    if (chunked) {
                        copyChunked(input, file);
                    } else {
                        copy(input, file, contentLength);
                    }
                }
            }
            return status;
        } catch (SocketTimeoutException e) {
            log.warn("imaging이 시간 제한({}) 안에 답하지 않았습니다", timeout);
            throw new ImageProcessingException(Reason.FAILED, "imaging 시간 초과");
        } catch (IOException | NumberFormatException e) {
            // 응답 없이 연결이 끊긴 경우: 메모리 초과로 컨테이너가 죽었을 수 있다. 같은 원본을 다시 보내지 않는다.
            log.warn("imaging과의 연결이 끊겼거나 응답을 읽을 수 없습니다: {}", e.getClass()
                    .getSimpleName());
            throw new ImageProcessingException(Reason.FAILED, "imaging과의 연결이 끊겼습니다");
        }
    }

    /** 읽을 때마다 남은 시간을 소켓의 읽기 제한으로 건다. 접속부터 끝까지의 시간 제한이 된다. */
    private static final class DeadlineInputStream extends InputStream {

        private final Socket socket;

        private final InputStream delegate;

        private final long deadline;

        DeadlineInputStream(Socket socket, long deadline) throws IOException {
            this.socket = socket;
            this.delegate = socket.getInputStream();
            this.deadline = deadline;
        }

        private void arm() throws IOException {
            long remaining = (deadline - System.nanoTime()) / 1_000_000;
            if (remaining <= 0) {
                throw new SocketTimeoutException("imaging 시간 초과");
            }
            socket.setSoTimeout((int) Math.min(remaining, Integer.MAX_VALUE));
        }

        @Override
        public int read() throws IOException {
            arm();
            return delegate.read();
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            arm();
            return delegate.read(buffer, offset, length);
        }
    }

    private static String readLine(InputStream input, int maxBytes) throws IOException {
        StringBuilder line = new StringBuilder();
        while (true) {
            int value = input.read();
            if (value < 0) {
                throw new EOFException("응답이 끝나기 전에 연결이 닫혔습니다");
            }
            if (value == '\n') {
                int length = line.length();
                if (length > 0 && line.charAt(length - 1) == '\r') {
                    line.setLength(length - 1);
                }
                return line.toString();
            }
            if (line.length() >= maxBytes) {
                throw new IOException("응답 머리가 너무 깁니다");
            }
            line.append((char) value);
        }
    }

    private static int parseStatus(String statusLine) throws IOException {
        String[] parts = statusLine.split(" ", 3);
        if (parts.length < 2 || !parts[0].startsWith("HTTP/1.")) {
            throw new IOException("HTTP 응답이 아닙니다");
        }
        return Integer.parseInt(parts[1]);
    }

    /** 길이가 정해진 본문(길이를 모르면 연결이 닫힐 때까지)을 옮긴다. */
    private static void copy(InputStream input, OutputStream output, long contentLength) throws IOException {
        if (contentLength > MAX_RESULT_BYTES) {
            throw new IOException("결과가 너무 큽니다");
        }
        byte[] buffer = new byte[64 * 1024];
        long total = 0;
        while (contentLength < 0 || total < contentLength) {
            int wanted = contentLength < 0 ? buffer.length : (int) Math.min(buffer.length, contentLength - total);
            int read = input.read(buffer, 0, wanted);
            if (read < 0) {
                if (contentLength >= 0) {
                    throw new EOFException("본문이 끝나기 전에 연결이 닫혔습니다");
                }
                return;
            }
            total += read;
            if (total > MAX_RESULT_BYTES) {
                throw new IOException("결과가 너무 큽니다");
            }
            output.write(buffer, 0, read);
        }
    }

    private static void copyChunked(InputStream input, OutputStream output) throws IOException {
        long total = 0;
        while (true) {
            String sizeLine = readLine(input, 64);
            int semicolon = sizeLine.indexOf(';');
            long size = Long.parseLong((semicolon < 0 ? sizeLine : sizeLine.substring(0, semicolon)).strip(), 16);
            if (size < 0) {
                throw new IOException("chunked 응답의 조각 길이가 잘못됐습니다");
            }
            if (size == 0) {
                return;
            }
            total += size;
            if (total > MAX_RESULT_BYTES) {
                throw new IOException("결과가 너무 큽니다");
            }
            copy(input, output, size);
            readLine(input, 2);
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException e) {
            // 닫는 중의 오류는 결과를 바꾸지 않는다.
        }
    }

    private static ImageProcessingException failure(int status) {
        if (status == 422 || status == 400 || status == 415) {
            log.info("imaging이 이미지를 처리할 수 없다고 답했습니다: {}", status);
            return new ImageProcessingException(Reason.REJECTED, "imaging이 처리할 수 없는 이미지입니다: " + status);
        }
        if (status == 429) {
            log.warn("imaging이 요청이 많다고 답했습니다: 429");
            return new ImageProcessingException(Reason.BUSY, "imaging에 요청이 몰려 처리하지 못했습니다");
        }
        log.warn("imaging이 오류로 답했습니다: {}", status);
        return new ImageProcessingException(Reason.FAILED, "imaging 오류 응답: " + status);
    }

    /** 받은 결과의 매직 바이트와 크기를 다시 확인한다. */
    private static Rendered verify(ImageTransform transform, Path target) {
        Optional<ImageHeader> read;
        try {
            read = ImageHeader.read(target);
        } catch (IOException e) {
            throw new ImageProcessingException(Reason.FAILED, "imaging의 결과를 읽을 수 없습니다");
        }
        if (read.isEmpty()) {
            log.warn("imaging의 결과가 JPEG·PNG가 아닙니다");
            throw new ImageProcessingException(Reason.FAILED, "imaging의 결과가 JPEG·PNG가 아닙니다");
        }
        ImageHeader header = read.get();
        boolean tooWide = header.displayWidth() > transform.width();
        boolean tooTall = transform.height() > 0 && header.displayHeight() > transform.height();
        if (header.format() != transform.format() || tooWide || tooTall) {
            log.warn("imaging의 결과가 요청과 다릅니다: {} {}x{}", header.format(), header.displayWidth(),
                    header.displayHeight());
            throw new ImageProcessingException(Reason.FAILED, "imaging의 결과가 요청과 다릅니다");
        }
        return new Rendered(header.displayWidth(), header.displayHeight());
    }

    /** imgproxy 주소의 변환 부분. */
    static String options(ImageTransform transform) {
        StringBuilder options = new StringBuilder();
        if (transform.mode() == ImageTransform.Mode.FIT) {
            options.append("rs:fit:")
                    .append(transform.width())
                    .append(':')
                    .append(transform.height())
                    .append(":0");
        } else {
            options.append("rs:fill-down:")
                    .append(transform.width())
                    .append(':')
                    .append(transform.height())
                    .append(":0/g:fp:")
                    .append(String.format(Locale.ROOT, "%.3f", transform.focalX()))
                    .append(':')
                    .append(String.format(Locale.ROOT, "%.3f", transform.focalY()))
                    // 투명한 PNG를 JPEG로 낼 때 검은 바탕이 되지 않게 한다.
                    .append("/bg:255:255:255");
        }
        options.append("/q:")
                .append(QUALITY)
                .append("/sm:1");
        return options.toString();
    }

    /**
     * 원본 전용 포트를 닫는다.
     */
    @Override
    public void close() {
        sources.close();
    }
}
