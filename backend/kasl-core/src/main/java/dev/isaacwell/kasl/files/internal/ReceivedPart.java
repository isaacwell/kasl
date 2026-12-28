package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.UploadRejectedException;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import jakarta.servlet.ServletContext;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.multipart.MultipartFile;

/**
 * 올린 내용의 원본: 서블릿 컨테이너가 받아 둔 멀티파트 파트나, 부른 쪽이 준 스트림.
 *
 * <p>
 * Tomcat은 멀티파트 본문의 파일 파트를 모두 디스크(서블릿 임시 폴더나 {@code spring.servlet.multipart.location})에 받아 둔다. 서버의 실시간 백신은 앱의 임시 파일보다
 * 먼저 이 파트 파일을 막을 수 있다. 본문을 다 받은 뒤라 클라이언트가 끊긴 경우가 아니므로, 파트를 읽지 못했거나 읽은 크기가 컨테이너가 알린 크기와 다르면 같은 폴더에 확인 파일을 써 보고, 확인 파일이
 * 되면 백신이 막은 것으로 본다({@link UploadSpool.Diagnosis#RECEIVED_UNREADABLE}).
 *
 * <p>
 * 한계: Tomcat이 알리는 크기({@code getSize()})는 그 순간의 파일 길이라서, 크기 비교는 읽는 도중의 변화만 잡는다. 읽기 전에 0바이트로 잘린 파트는 빈 파일로 읽혀 원래 거부
 * 이유({@code unsupported}, 기관 요청 서류는 "빈 파일")가 된다. 파트 파일은 해시가 없어 크기가 같은 내용 변경도 잡지 못한다. 지워진 파트는 열기가 실패하므로 차단이 된다.
 *
 * <p>
 * 멀티파트가 아닌 원본(테스트의 바이트, 사이트가 준 스트림)의 읽기 실패는 판별하지 않는다({@code failed}).
 */
public final class ReceivedPart {

    private static final int BUFFER_BYTES = 64 * 1024;

    private final @Nullable MultipartFile part;

    private final @Nullable InputStream stream;

    private final Supplier<@Nullable Path> partDirectory;

    private ReceivedPart(@Nullable MultipartFile part, @Nullable InputStream stream,
            Supplier<@Nullable Path> partDirectory) {
        this.part = part;
        this.stream = stream;
        this.partDirectory = partDirectory;
    }

    /**
     * 멀티파트 파트.
     *
     * @param partDirectory
     *            컨테이너가 파트 파일을 두는 폴더({@link #partDirectory}). 모르면 {@code null}을 주고, 그러면 읽기 실패를 판별하지 못해 {@code failed}다
     */
    public static ReceivedPart of(MultipartFile part, Supplier<@Nullable Path> partDirectory) {
        return new ReceivedPart(part, null, partDirectory);
    }

    /**
     * 부른 쪽이 준 스트림. 닫지 않는다.
     */
    public static ReceivedPart of(InputStream stream) {
        return new ReceivedPart(null, stream, () -> null);
    }

    /**
     * 내용을 조각마다 받는 곳.
     */
    @FunctionalInterface
    public interface ChunkSink {

        /** 조각 하나를 쓴다. */
        void write(byte[] buffer, int offset, int length) throws IOException;
    }

    /**
     * 원본을 끝까지 읽어 넘긴다. 원본의 읽기 실패는 {@link SourceReadException}으로, 받는 곳의 실패는 그대로 던진다.
     *
     * @return 읽은 크기
     * @throws SourceReadException
     *             원본을 열거나 읽지 못했을 때, 멀티파트 파트를 읽은 크기가 컨테이너가 알린 크기와 다를 때
     * @throws UploadRejectedException
     *             한도를 넘었을 때({@code tooLarge})
     */
    public long copy(ChunkSink sink, long maxBytes, Reason tooLarge) throws IOException {
        InputStream input = open();
        try {
            byte[] buffer = new byte[BUFFER_BYTES];
            long total = 0;
            while (true) {
                int read;
                try {
                    read = input.read(buffer);
                } catch (IOException e) {
                    throw new SourceReadException(e);
                }
                if (read == -1) {
                    break;
                }
                total += read;
                if (total > maxBytes) {
                    if (part != null && part.getSize() <= maxBytes) {
                        // 컨테이너가 알린 크기보다 많이 읽혔다: 파트 파일이 바뀌었다.
                        throw new SourceReadException(null);
                    }
                    throw new UploadRejectedException(tooLarge);
                }
                sink.write(buffer, 0, read);
            }
            if (part != null && total != part.getSize()) {
                throw new SourceReadException(null);
            }
            return total;
        } finally {
            if (part != null) {
                // 파트의 스트림은 여기서 열었으므로 여기서 닫는다. 부른 쪽이 준 스트림은 닫지 않는다.
                try {
                    input.close();
                } catch (IOException e) {
                    // 다 읽은 뒤의 닫기 실패는 내용에 영향이 없다.
                }
            }
        }
    }

    private InputStream open() throws SourceReadException {
        if (part != null) {
            try {
                return part.getInputStream();
            } catch (IOException e) {
                throw new SourceReadException(e);
            }
        }
        if (stream == null) {
            throw new IllegalStateException("업로드 원본이 없습니다");
        }
        return stream;
    }

    /**
     * 원본을 읽지 못했을 때 서버의 백신이 막은 것인지 판별한다. 멀티파트 파트면 컨테이너의 파트 폴더에 확인 파일을 써 보고 되면
     * {@link UploadSpool.Diagnosis#RECEIVED_UNREADABLE}, 안 되면(폴더를 모름 포함) {@link UploadSpool.Diagnosis#STORAGE_FAULT}다.
     * 부른 쪽이 준 스트림이면 {@link UploadSpool.Diagnosis#NONE}이다.
     */
    public UploadSpool.Diagnosis diagnoseReadFailure() {
        if (part == null) {
            return UploadSpool.Diagnosis.NONE;
        }
        Path directory = partDirectory.get();
        if (directory == null) {
            return UploadSpool.Diagnosis.STORAGE_FAULT;
        }
        return UploadSpool.storageWorks(() -> Files.createTempFile(directory, "kasl-probe-", ".tmp"))
                ? UploadSpool.Diagnosis.RECEIVED_UNREADABLE
                : UploadSpool.Diagnosis.STORAGE_FAULT;
    }

    /**
     * 컨테이너가 멀티파트 파트 파일을 두는 폴더. Tomcat과 같은 규칙이다: 설정({@code spring.servlet.multipart.location})이 없으면 서블릿 임시
     * 폴더({@link ServletContext#TEMPDIR}), 상대 경로면 그 아래, 절대 경로면 그대로다.
     *
     * @param servletContext
     *            서블릿 컨텍스트. 없으면 {@code null}
     * @param location
     *            {@code spring.servlet.multipart.location}의 값. 없으면 {@code null}
     * @return 폴더. 알 수 없으면 {@code null}
     */
    public static @Nullable Path partDirectory(@Nullable ServletContext servletContext, @Nullable String location) {
        Path tempDirectory = null;
        if (servletContext != null && servletContext.getAttribute(ServletContext.TEMPDIR) instanceof File file) {
            tempDirectory = file.toPath();
        }
        if (location == null || location.isBlank()) {
            return tempDirectory;
        }
        Path configured = Path.of(location);
        if (configured.isAbsolute()) {
            return configured;
        }
        return tempDirectory == null
                ? null
                : tempDirectory.resolve(configured)
                        .toAbsolutePath();
    }

    /**
     * 원본을 읽지 못했다(쓰기의 실패와 구분한다).
     */
    public static final class SourceReadException extends IOException {

        private static final long serialVersionUID = 1L;

        SourceReadException(@Nullable IOException cause) {
            super(cause == null ? "읽은 크기가 알린 크기와 다릅니다" : "원본을 읽지 못했습니다", cause);
        }
    }
}
