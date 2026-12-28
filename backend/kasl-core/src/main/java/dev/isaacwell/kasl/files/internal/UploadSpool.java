package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import dev.isaacwell.kasl.files.UploadRejectedException;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 올리는 중인 파일 하나를 둔 업로드 폴더의 임시 파일({@code .tmp/upload-….part}).
 *
 * <p>
 * 받은 내용을 끝까지 쓰고 디스크에 내린(fsync) 뒤 크기와 SHA-256을 기억해 둔다. 그 뒤 이 파일에만 이상(없어짐, 읽을 수 없음, 내용이 바뀜)이 생기면 서버의 실시간 백신이 막은 것으로
 * 판별한다({@link #interference()}). 예외의 종류나 OS 오류 번호가 아니라 파일의 상태를 보고 판별한다: 백신마다, OS마다 예외가 다르다(리눅스 fanotify 차단은
 * {@code EPERM}이라 일반 {@link java.nio.file.FileSystemException}이고, Windows의 백신 오류 번호는 공개 API로 얻을 수 없다).
 *
 * <ul>
 * <li>쓰기·fsync·닫기가 실패하면 판별하지 않는다(쓰기 자체의 실패는 {@code failed}).
 * <li>판별 전에 같은 폴더에 무작위 16바이트의 확인 파일을 써 보고 다시 읽는다. 이것이 실패하면 저장소 전체의 문제(가득 참, 권한, 마운트 풀림)라 차단이 아니다.
 * <li>저장 자리로 옮긴 뒤({@link #moveTo})에는 임시 파일이 없는 것이 정상이므로 판별하지 않는다.
 * </ul>
 *
 * <p>
 * 받은 업로드를 디스크에 두는 일은 {@code FileUploads}만 이 부품으로 한다. 쓰고 나면 {@link #close()}로 지운다.
 */
public final class UploadSpool implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(UploadSpool.class);

    /** 읽기가 실패했을 때 다시 해 보는 횟수. 백신이 잠깐 잠근 것을 "읽을 수 없음"으로 보지 않게 한다. */
    static final int READ_RETRIES = 3;

    /** 다시 해 보기 전의 대기(밀리초). 이상한 경우에만 기다린다. */
    static final long RETRY_INTERVAL_MILLIS = 100;

    private static final int PROBE_BYTES = 16;

    private static final int BUFFER_BYTES = 64 * 1024;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** 운영의 파일 열기. */
    private static final Opener FILES = file -> Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS);

    private final FileStore store;

    private final Path path;

    private final Opener opener;

    private long size = -1;

    private @Nullable String sha256;

    private boolean moved;

    /** 검사 때 이미 본 이상. 판별이 파일에서 다른 이상을 찾지 못하면 이것으로 답한다. */
    private @Nullable Diagnosis observed;

    private UploadSpool(FileStore store, Path path, Opener opener) {
        this.store = store;
        this.path = path;
        this.opener = opener;
    }

    /** 임시 파일을 읽으려고 여는 곳. 테스트가 잠깐의 잠금을 흉내 낼 때 바꾼다. */
    @FunctionalInterface
    interface Opener {

        InputStream open(Path file) throws IOException;
    }

    /**
     * 판별 결과.
     */
    public enum Diagnosis {

        /** 이 파일에는 이상이 없다. 원래의 거부 이유를 그대로 쓴다. */
        NONE(null),

        /** 확인 파일까지 실패했다: 저장소 전체의 문제다. 차단이 아니라 {@code failed}다. */
        STORAGE_FAULT(null),

        /** 쓴 뒤 임시 파일이 없어졌다. */
        REMOVED("removed"),

        /** 임시 파일을 다시 해 봐도 열거나 읽을 수 없다. */
        UNREADABLE("unreadable"),

        /** 임시 파일의 크기나 내용이 쓴 것과 다르다. */
        MODIFIED("modified"),

        /** 서블릿 컨테이너가 받아 둔 멀티파트 파트 파일을 읽을 수 없다(같은 폴더의 확인 파일은 됐다). */
        RECEIVED_UNREADABLE("received-unreadable");

        private final @Nullable String cause;

        Diagnosis(@Nullable String cause) {
            this.cause = cause;
        }

        /** 서버의 백신이 막은 것으로 보고 차단으로 답할지. */
        public boolean blocked() {
            return cause != null;
        }

        /**
         * 감사 로그 {@code cause}의 값. 차단이 아니면 {@code null}.
         */
        public @Nullable String cause() {
            return cause;
        }
    }

    /**
     * 업로드 폴더에 빈 임시 파일을 만든다.
     *
     * @throws IOException
     *             만들지 못했을 때(저장소의 문제)
     */
    public static UploadSpool create(FileStore store) throws IOException {
        return create(store, FILES);
    }

    /** 임시 파일을 읽는 곳을 바꿔 만든다(테스트). */
    static UploadSpool create(FileStore store, Opener opener) throws IOException {
        return new UploadSpool(store, store.createTempFile(), opener);
    }

    /**
     * 원본을 끝까지 읽어 임시 파일에 쓰고 디스크에 내린다. 크기와 SHA-256을 센다. 한도를 넘는 순간 그만 읽는다.
     *
     * @param maxBytes
     *            받을 크기의 한도
     * @param tooLarge
     *            한도를 넘었을 때의 거부 이유
     * @throws ReceivedPart.SourceReadException
     *             원본을 읽지 못했을 때(쓰기의 실패와 구분한다)
     * @throws IOException
     *             임시 파일에 쓰지 못했을 때
     * @throws UploadRejectedException
     *             한도를 넘었거나({@code tooLarge}) 비었을 때({@code unsupported})
     */
    public void receive(ReceivedPart source, long maxBytes, Reason tooLarge) throws IOException {
        if (size >= 0) {
            throw new IllegalStateException("이미 업로드 내용을 받았습니다. receive는 한 번만 호출하세요");
        }
        MessageDigest digest = sha256Digest();
        long total;
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
            total = source.copy((buffer, offset, length) -> {
                digest.update(buffer, offset, length);
                ByteBuffer chunk = ByteBuffer.wrap(buffer, offset, length);
                while (chunk.hasRemaining()) {
                    channel.write(chunk);
                }
            }, maxBytes, tooLarge);
            channel.force(true);
        }
        if (total == 0) {
            throw new UploadRejectedException(Reason.UNSUPPORTED);
        }
        this.size = total;
        this.sha256 = HexFormat.of()
                .formatHex(digest.digest());
    }

    /**
     * 검사기에 임시 파일을 보낸다. 열기가 실패하면 {@value #READ_RETRIES}번까지 {@value #RETRY_INTERVAL_MILLIS}ms 간격으로 다시 연다(백신이 잠깐 잠근 것은 풀리면
     * 그대로 진행한다). 검사기가 깨끗하다고 하면 검사기가 본 내용이 쓴 내용과 같은지(SHA-256), 검사 뒤에도 파일이 그 자리에 같은 크기로 있는지 본다(리눅스는 열린 파일을 지워도 읽기가 끝까지
     * 된다). 깨끗함이 아닌 답(탐지, 검사 불가, 검사할 수 없음)은 그대로 돌려준다: 거부로 끝나는 길이라 판별({@link #interference()})이 파일을 다시 본다.
     *
     * @return 검사 결과
     * @throws IOException
     *             다시 해 봐도 열지 못했거나, 깨끗하다는 답 뒤에 내용·크기가 다르거나 파일이 없어졌을 때. 부른 쪽은 {@link #interference()}로 판별한다
     */
    public ScanResult scan(MalwareScanner scanner) throws IOException {
        requireReceived();
        ScanResult result;
        VerifyingInputStream input;
        try (InputStream raw = openWithRetry()) {
            input = new VerifyingInputStream(raw);
            result = scanner.scan(input);
        }
        if (result.status() != ScanResult.Status.CLEAN) {
            return result;
        }
        // 검사기가 끝까지 읽었으면 검사기가 본 내용의 해시를, 아니면(끝까지 읽지 않고 깨끗하다고 함) 파일을 새로 읽은 해시를 맞춘다.
        String seen = input.completedDigest();
        if (seen == null) {
            seen = digest();
        }
        if (!seen.equals(sha256)) {
            observed = Diagnosis.MODIFIED;
            throw new IOException("검사한 내용이 받은 내용과 다릅니다");
        }
        long now;
        try {
            now = attributes(path).size();
        } catch (NoSuchFileException e) {
            observed = Diagnosis.REMOVED;
            throw e;
        }
        if (now != size) {
            observed = Diagnosis.MODIFIED;
            throw new IOException("검사 뒤 크기가 바뀌었습니다");
        }
        return result;
    }

    /** 임시 파일을 연다. 없으면 바로, 그 밖의 실패는 다시 해 보고 던진다. */
    private InputStream openWithRetry() throws IOException {
        for (int attempt = 0;; attempt++) {
            try {
                return opener.open(path);
            } catch (NoSuchFileException e) {
                throw e;
            } catch (IOException e) {
                if (attempt >= READ_RETRIES) {
                    throw e;
                }
                if (!pause()) {
                    throw e;
                }
            }
        }
    }

    /** 다시 해 보기 전에 기다린다. 끝내는 중(인터럽트)이면 {@code false}. */
    private static boolean pause() {
        try {
            Thread.sleep(RETRY_INTERVAL_MILLIS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            return false;
        }
    }

    /**
     * 임시 파일을 그 키의 자리로 옮긴다. 옮긴 뒤에는 {@link #interference()}가 이상 없음으로 답한다(임시 파일이 없는 것이 정상).
     */
    public void moveTo(String key) throws IOException {
        requireReceived();
        store.store(key, path);
        moved = true;
    }

    /**
     * 받은 뒤 이 임시 파일에만 이상이 생겼는지 판별한다. 업로드가 실패로 끝나는 길에서 한 번 부른다. 먼저 같은 폴더에 확인 파일을 써 보고(실패하면
     * {@link Diagnosis#STORAGE_FAULT}), 그다음 임시 파일이 있는지, 읽히는지({@value #READ_RETRIES}번까지
     * {@value #RETRY_INTERVAL_MILLIS}ms 간격으로 다시 해 본다), 크기와 내용이 같은지 본다.
     */
    public Diagnosis interference() {
        if (moved || size < 0) {
            return Diagnosis.NONE;
        }
        if (!storageWorks(store::createTempFile)) {
            return Diagnosis.STORAGE_FAULT;
        }
        Diagnosis found = inspect();
        if (found != Diagnosis.NONE) {
            return found;
        }
        Diagnosis seen = observed;
        return seen == null ? Diagnosis.NONE : seen;
    }

    private Diagnosis inspect() {
        for (int attempt = 0;; attempt++) {
            try {
                if (attributes(path).size() != size) {
                    return Diagnosis.MODIFIED;
                }
                return digest().equals(sha256) ? Diagnosis.NONE : Diagnosis.MODIFIED;
            } catch (NoSuchFileException e) {
                return Diagnosis.REMOVED;
            } catch (IOException | UncheckedIOException e) {
                if (attempt >= READ_RETRIES) {
                    return Diagnosis.UNREADABLE;
                }
            }
            if (!pause()) {
                // 끝내는 중이다: 판별하지 못했으므로 차단으로 알리지 않는다.
                return Diagnosis.NONE;
            }
        }
    }

    /** 임시 파일의 경로. */
    public Path path() {
        return path;
    }

    /** 임시 파일의 이름({@code upload-….part}). 서버 백신의 기록과 맞춰 보는 값이다(무작위 이름). */
    public String tempName() {
        return String.valueOf(path.getFileName());
    }

    /** 받은 크기. */
    public long size() {
        requireReceived();
        return size;
    }

    /** 받은 내용의 SHA-256(16진수). */
    public String sha256() {
        String value = sha256;
        if (value == null) {
            throw new IllegalStateException("아직 업로드 내용을 받지 않았습니다. 먼저 receive를 호출하세요");
        }
        return value;
    }

    /** 임시 파일을 지운다(옮겼으면 할 일이 없다). 지우지 못해도 던지지 않는다: 남은 것은 하루 뒤 예약 작업이 지운다. */
    @Override
    public void close() {
        if (moved) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException | UncheckedIOException e) {
            log.warn("임시 파일을 지우지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }

    private void requireReceived() {
        if (size < 0) {
            throw new IllegalStateException("아직 업로드 내용을 받지 않았습니다. 먼저 receive를 호출하세요");
        }
    }

    /**
     * 확인 파일을 만들어 무작위 16바이트를 쓰고 디스크에 내린 뒤 다시 읽어 맞춰 보고 지운다. 저장소 전체가 쓸 수 있는 상태인지 본다.
     *
     * @param create
     *            확인 파일을 만든다(같은 폴더)
     * @return 됐으면 {@code true}
     */
    static boolean storageWorks(TempFileFactory create) {
        byte[] expected = new byte[PROBE_BYTES];
        RANDOM.nextBytes(expected);
        Path probe = null;
        try {
            probe = create.create();
            try (FileChannel channel = FileChannel.open(probe, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
                ByteBuffer buffer = ByteBuffer.wrap(expected);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            return Arrays.equals(Files.readAllBytes(probe), expected);
        } catch (IOException | RuntimeException e) {
            log.warn("업로드 실패의 원인을 판별할 확인 파일을 쓰지 못했습니다(저장소의 문제로 판단합니다): {}", e.getClass()
                    .getSimpleName());
            return false;
        } finally {
            if (probe != null) {
                try {
                    Files.deleteIfExists(probe);
                } catch (IOException | UncheckedIOException e) {
                    log.warn("확인 파일을 지우지 못했습니다(폴더 {}에 kasl-probe-*·upload-* 파일이 남을 수 있습니다): {}", probe.getParent(),
                            e.getClass()
                                    .getSimpleName());
                }
            }
        }
    }

    /** 확인 파일을 만드는 곳. */
    @FunctionalInterface
    interface TempFileFactory {

        Path create() throws IOException;
    }

    private static BasicFileAttributes attributes(Path file) throws IOException {
        return Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private String digest() throws IOException {
        MessageDigest digest = sha256Digest();
        byte[] buffer = new byte[BUFFER_BYTES];
        try (InputStream input = opener.open(path)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of()
                .formatHex(digest.digest());
    }

    static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    /**
     * 검사기가 읽는 내용의 SHA-256을 센다. 끝(-1)까지 실패 없이 읽었을 때만 값을 준다.
     */
    private static final class VerifyingInputStream extends FilterInputStream {

        private final MessageDigest digest = sha256Digest();

        private volatile boolean failed;

        private volatile boolean ended;

        VerifyingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int value;
            try {
                value = super.read();
            } catch (IOException e) {
                failed = true;
                throw e;
            }
            synchronized (digest) {
                if (value == -1) {
                    ended = true;
                } else {
                    digest.update((byte) value);
                }
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read;
            try {
                read = in.read(buffer, offset, length);
            } catch (IOException e) {
                failed = true;
                throw e;
            }
            synchronized (digest) {
                if (read == -1) {
                    ended = true;
                } else {
                    digest.update(buffer, offset, read);
                }
            }
            return read;
        }

        @Override
        public long skip(long n) throws IOException {
            // 건너뛴 부분은 해시에 들어가지 않으므로 끝까지 읽은 것으로 보지 않는다.
            failed = true;
            return super.skip(n);
        }

        @Override
        public boolean markSupported() {
            return false;
        }

        /** 끝까지 실패 없이 읽었으면 그 SHA-256, 아니면 {@code null}. */
        @Nullable
        String completedDigest() {
            synchronized (digest) {
                if (failed || !ended) {
                    return null;
                }
                return HexFormat.of()
                        .formatHex(digest.digest());
            }
        }
    }
}
