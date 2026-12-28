package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.FileVaultRepository.VaultRow;
import dev.isaacwell.kasl.files.internal.FileVaultRepository;
import dev.isaacwell.kasl.files.internal.VaultCipher;
import dev.isaacwell.kasl.mail.MailAttachment;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 파일의 암호화 보관. 공개 파일을 거치지 않고 업로드 폴더의 암호화 보관 폴더({@code .vault/})에 암호문으로 둔다.
 *
 * <ul>
 * <li>파일마다 무작위 데이터 키로 AES-256-GCM 암호화해 보관 폴더에 둔다. 이 폴더는 저장 경로의 모양이 아니어서 공개 주소, 서명된 임시 주소, 이미지 사본, 관리자 미리보기 어디로도 닿지 않는다.
 * <li>데이터 키는 서버 키에서 파생한 키({@link #SEAL_PURPOSE})로 감싼다.
 * <li>관리자가 받은 서류(기관 요청서, 저작권 게시중단 요청서·재개 요청서)는 {@link #storeDocument}로 두고 감싼 키를 {@code kasl.file_vault}에 둔다. 보관 기간이 지나면
 * {@link #destroy}가 감싼 키를 지우고(암호 파기) 암호문을 지운다. 여는 것({@link #open})은 부르는 쪽(기관 요청 모듈)이 권한과 재인증을 확인하고, 여기서 감사 로그를 남긴다.
 * <li>보류 시점 사본의 파일은 {@link #preserve}가 같은 방식으로 암호화해 보관 폴더에 복사한다. 원본 파일과 그 행은 건드리지 않는다. 감싼 키는 사본의 행
 * ({@code kasl_retained.hold_snapshot_file})에 두고, 보류가 끝나면 그 행을 지운 뒤 {@link #discardPreserved}로 암호문을 지운다.
 * </ul>
 */
@Transactional
public class FileVault {

    /** 데이터 키를 감싸는 키의 용도(서버 키에서 파생). */
    public static final String SEAL_PURPOSE = "kasl.files.vault";

    private static final String DOCUMENT_KEY_COLUMN = "kasl.file_vault.wrapped_key";

    private static final String PRESERVED_FILE_KEY_COLUMN = "kasl_retained.hold_snapshot_file.wrapped_key";

    private static final String PRESERVED_TEXT_KEY_COLUMN = "kasl_retained.hold_snapshot.text_wrapped_key";

    /** 보관의 까닭: 기관 요청의 요청서·명령서·재개 요청서 보관. */
    public static final String REASON_LEGAL_REQUEST = "LEGAL_REQUEST";

    /** 관리자가 받은 서류({@link #storeDocument})의 공개 id 앞머리. */
    public static final String DOCUMENT_PREFIX = "doc-";

    /** 파기 결과: 암호문과 키를 지웠다. */
    public static final String DESTROYED = "DESTROYED";

    /** 파기 결과: 암호문이 이미 없어 키만 지웠다. */
    public static final String MISSING = "MISSING";

    /**
     * 파기의 까닭. 감사 기록 {@code file.vault.destroy}의 {@code reason}에 남는다. 점검 기록의 "파기 기록"에는 담지 않는다: 기관 요청 서류의 보관 기간 만료는 기관 요청
     * 모듈의 자동 삭제 기록이 이미 담는다.
     */
    public enum DestroyCause {
        /** 보관 기간이 지나 자동으로 지운다. */
        EXPIRED("expired");

        private final String code;

        DestroyCause(String code) {
            this.code = code;
        }

        /** 감사 기록에 남는 이름. */
        public String code() {
            return code;
        }
    }

    private static final Pattern VAULT_NAME = Pattern.compile("[0-9a-f]{32}\\.kv");

    private final FileRepository repository;

    private final FileStore store;

    private final Path directory;

    private final Sealer sealer;

    private final VaultCipher cipher = new VaultCipher();

    private final FileVaultRepository vaults;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param repository
     *            파일 테이블
     * @param store
     *            파일 저장소
     * @param directory
     *            암호화 보관 폴더(업로드 폴더의 {@code .vault/})
     * @param sealer
     *            데이터 키를 감싸는 것({@link #sealer})
     * @param jdbcClient
     *            DB
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     */
    public FileVault(FileRepository repository, FileStore store, Path directory, Sealer sealer, JdbcClient jdbcClient,
            AuditLog auditLog, Clock clock) {
        this.repository = repository;
        this.store = store;
        this.directory = directory;
        this.sealer = sealer;
        this.vaults = new FileVaultRepository(jdbcClient);
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * 데이터 키를 감싸는 것. 감싼 키는 받은 서류의 보관 기록과 보류 시점 사본의 두 테이블에 둔다.
     */
    public static Sealer sealer(ServerKeys keys) {
        return new Sealer(keys, SEAL_PURPOSE, DOCUMENT_KEY_COLUMN, PRESERVED_FILE_KEY_COLUMN,
                PRESERVED_TEXT_KEY_COLUMN);
    }

    /**
     * 암호화해 보관한 파일 하나.
     *
     * @param id
     *            보관 기록의 id
     * @param filePublicId
     *            파일의 공개 id
     * @param originalName
     *            원래 파일 이름
     * @param contentType
     *            형식
     * @param sizeBytes
     *            크기
     * @param sha256
     *            원본의 SHA-256(16진수)
     * @param owner
     *            서류를 둔 곳(예: {@code legal-request-intake:12})
     * @param vaultedAt
     *            보관한 시각
     * @param destroyedAt
     *            파기한 시각. 아직이면 {@code null}
     * @param destroyResult
     *            파기 결과({@link #DESTROYED}, {@link #MISSING}). 아직이면 {@code null}
     */
    public record VaultedFile(long id, String filePublicId, String originalName, String contentType, long sizeBytes,
            String sha256, Owner owner, Instant vaultedAt, @Nullable Instant destroyedAt,
            @Nullable String destroyResult) {

        /**
         * 파기했는지.
         */
        public boolean destroyed() {
            return destroyedAt != null;
        }
    }

    /**
     * 연 파일.
     */
    public static final class Opened {

        private final VaultedFile file;

        private final byte[] content;

        Opened(VaultedFile file, byte[] content) {
            this.file = file;
            this.content = content.clone();
        }

        /**
         * 보관 기록.
         */
        public VaultedFile file() {
            return file;
        }

        /**
         * 원본.
         */
        public byte[] content() {
            return content.clone();
        }
    }

    /**
     * 보류 시점 사본으로 복사한 파일 하나. 키와 파일 정보의 행은 부르는 쪽(보류)이 보존 스키마에 둔다: {@code kasl.file_vault}에 두지 않는다(원래 파일 이름과 감싼 키가 운영자 직접
     * 접속에 보이지 않게).
     *
     * @param fileId
     *            원본 파일의 공개 id
     * @param originalName
     *            원래 파일 이름
     * @param contentType
     *            형식
     * @param sizeBytes
     *            크기
     * @param sha256
     *            원본의 SHA-256(16진수)
     * @param vaultName
     *            보관 폴더의 암호문 이름
     * @param wrappedKey
     *            서버 키에서 파생한 키({@link #SEAL_PURPOSE})로 감싼 데이터 키
     */
    public record Preserved(String fileId, String originalName, String contentType, long sizeBytes, String sha256,
            String vaultName, String wrappedKey) {
    }

    /**
     * 파일의 원본을 암호화해 보관 폴더에 복사한다 (보류 시점 사본). <b>원본 파일 행과 제공 경로는 건드리지 않는다</b>: 공개 중인 글이 그대로 보여야 하고, 달라지면 보류가 드러난다. 이미지의
     * 크기별 사본은 뜨지 않는다(다시 만들 수 있다). 부른 쪽의 트랜잭션에서 쓴다: 되돌리면 암호문을 지운다. 감사 로그는 부르는 쪽이 건수로 남긴다.
     *
     * @param fileIds
     *            파일의 공개 id. 같은 id는 한 번만 뜬다. 관리자가 받은 서류({@link #storeDocument}, 공개 id {@value #DOCUMENT_PREFIX}…)도 받는다:
     *            보관한 암호문을 풀어 새 키로 다시 암호화해 복사한다(원본 서류는 그대로)
     * @return 복사한 파일. 순서는 받은 순서. 평문을 지운 격리 파일(불법촬영물등의 같은 이미지 격리)과 이미 파기한 서류는 뜨지 않는다
     * @throws IllegalStateException
     *             없는 파일이 있을 때(사본이 빠진 보류를 만들지 않는다)
     * @throws UncheckedIOException
     *             원본을 읽거나 암호문을 쓰지 못했을 때
     */
    public List<Preserved> preserve(List<String> fileIds) {
        List<Preserved> preserved = new ArrayList<>();
        for (String fileId : fileIds.stream()
                .distinct()
                .toList()) {
            if (fileId.startsWith(DOCUMENT_PREFIX)) {
                preserveDocument(fileId).ifPresent(preserved::add);
                continue;
            }
            FileRow row = repository.findByPublicId(fileId)
                    .orElseThrow(() -> new IllegalStateException("보류 시점 사본에 넣을 파일이 없습니다: " + fileId));
            if (repository.permanentlyQuarantined(row.dbId())) {
                // 평문을 이미 지운 격리(불법촬영물등의 같은 이미지 격리)다. 뜰 내용이 없고 다시 늘리지 않는다
                continue;
            }
            StoredFile file = row.file();
            byte[] plain = readPlain(file.storageKey());
            byte[] key = cipher.newKey();
            String name = UUID.randomUUID()
                    .toString()
                    .replace("-", "") + ".kv";
            writeSealed(name, cipher.seal(key, name, plain));
            String wrapped = sealer.seal(PRESERVED_FILE_KEY_COLUMN, name, Base64.getEncoder()
                    .encodeToString(key));
            preserved.add(new Preserved(file.id(), file.originalName(), file.contentType(), plain.length,
                    sha256(plain), name, wrapped));
        }
        return List.copyOf(preserved);
    }

    /**
     * {@link #preserve}가 복사할 파일의 수와 크기의 합을 센다 (보류 등록 화면의 미리 보기). 내용을 읽거나 쓰지 않는다. {@link #preserve}처럼 평문을 지운 격리 파일과 이미
     * 파기한 서류, 그리고 없는 파일은 세지 않는다(없는 파일이 있으면 등록이 실패한다).
     *
     * @param fileIds
     *            파일의 공개 id. 같은 id는 한 번만 센다
     */
    @Transactional(readOnly = true)
    public Measured measure(List<String> fileIds) {
        int files = 0;
        long bytes = 0;
        for (String fileId : fileIds.stream()
                .distinct()
                .toList()) {
            if (fileId.startsWith(DOCUMENT_PREFIX)) {
                Optional<VaultRow> document = vaults.findDocument(fileId);
                if (document.isPresent() && document.get()
                        .wrappedKey() != null) {
                    files++;
                    bytes += document.get()
                            .file()
                            .sizeBytes();
                }
                continue;
            }
            Optional<FileRow> row = repository.findByPublicId(fileId);
            if (row.isEmpty() || repository.permanentlyQuarantined(row.get()
                    .dbId())) {
                continue;
            }
            files++;
            bytes += row.get()
                    .file()
                    .sizeBytes();
        }
        return new Measured(files, bytes);
    }

    /**
     * {@link #measure}의 결과.
     *
     * @param files
     *            파일 수
     * @param bytes
     *            크기의 합
     */
    public record Measured(int files, long bytes) {
    }

    /** 관리자가 받은 서류를 풀어 새 키로 다시 암호화해 복사한다. 이미 파기했으면 빈 값. */
    private Optional<Preserved> preserveDocument(String publicId) {
        VaultRow row = vaults.findDocument(publicId)
                .orElseThrow(() -> new IllegalStateException("보류 시점 사본에 넣을 서류가 없습니다: " + publicId));
        String wrappedKey = row.wrappedKey();
        if (wrappedKey == null) {
            return Optional.empty();
        }
        byte[] oldKey = sealer.open(row.vaultName(), wrappedKey)
                .map(encoded -> Base64.getDecoder()
                        .decode(encoded))
                .orElseThrow(() -> new IllegalStateException("서류의 데이터 키를 복호화하지 못했습니다: " + publicId));
        byte[] sealed;
        try {
            sealed = Files.readAllBytes(resolve(row.vaultName()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        byte[] plain = cipher.open(oldKey, row.vaultName(), sealed)
                .orElseThrow(() -> new IllegalStateException("서류를 복호화하지 못했습니다: " + publicId));
        byte[] key = cipher.newKey();
        String name = UUID.randomUUID()
                .toString()
                .replace("-", "") + ".kv";
        writeSealed(name, cipher.seal(key, name, plain));
        String wrapped = sealer.seal(PRESERVED_FILE_KEY_COLUMN, name, Base64.getEncoder()
                .encodeToString(key));
        VaultedFile file = row.file();
        return Optional.of(new Preserved(publicId, file.originalName(), file.contentType(), plain.length, sha256(
                plain), name, wrapped));
    }

    /**
     * 보류 시점 사본의 글자 값(신고인 연락처 등)을 사본의 파일과 같은 방식으로 잠근다: 새 데이터 키로 값마다 암호화하고 데이터 키는 서버 키에서 파생한 키({@link #SEAL_PURPOSE})로
     * 감싼다. 감싼 키는 부르는 쪽이 사본의 행에 두고, 보류가 끝나 그 행을 지우면 다시 풀 수 없다(암호 파기).
     *
     * @param plains
     *            잠글 값. 비어 있으면 안 된다
     * @return 감싼 키의 이름(AAD), 감싼 키, 값마다의 암호문(받은 순서)
     */
    public SealedTexts sealTexts(List<String> plains) {
        if (plains.isEmpty()) {
            throw new IllegalArgumentException("암호화할 값이 없습니다");
        }
        byte[] key = cipher.newKey();
        String name = UUID.randomUUID()
                .toString()
                .replace("-", "");
        List<String> sealed = plains.stream()
                .map(plain -> Base64.getEncoder()
                        .encodeToString(cipher.seal(key, name, plain.getBytes(StandardCharsets.UTF_8))))
                .toList();
        String wrapped = sealer.seal(PRESERVED_TEXT_KEY_COLUMN, name, Base64.getEncoder()
                .encodeToString(key));
        return new SealedTexts(name, wrapped, sealed);
    }

    /**
     * {@link #sealTexts}로 잠근 값을 푼다. 권한·감사는 부르는 쪽이 맡는다.
     *
     * @return 푼 값(받은 순서). 키를 풀지 못하거나(감싼 마스터 키가 설정에 없다) 값 하나라도 맞지 않으면 빈 값
     */
    @Transactional(readOnly = true)
    public Optional<List<String>> openTexts(String keyName, String wrappedKey, List<String> sealed) {
        Optional<byte[]> key = sealer.open(keyName, wrappedKey)
                .map(encoded -> Base64.getDecoder()
                        .decode(encoded));
        if (key.isEmpty()) {
            return Optional.empty();
        }
        List<String> plains = new ArrayList<>();
        for (String value : sealed) {
            Optional<byte[]> plain;
            try {
                plain = cipher.open(key.get(), keyName, Base64.getDecoder()
                        .decode(value));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
            if (plain.isEmpty()) {
                return Optional.empty();
            }
            plains.add(new String(plain.get(), StandardCharsets.UTF_8));
        }
        return Optional.of(List.copyOf(plains));
    }

    /**
     * {@link #sealTexts}의 결과.
     *
     * @param keyName
     *            감싼 키의 이름(데이터 키를 감쌀 때와 값을 잠글 때의 AAD)
     * @param wrappedKey
     *            서버 키에서 파생한 키로 감싼 데이터 키
     * @param sealed
     *            값마다의 암호문(base64)
     */
    public record SealedTexts(String keyName, String wrappedKey, List<String> sealed) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public SealedTexts {
            sealed = List.copyOf(sealed);
        }
    }

    /**
     * {@link #preserve}로 복사한 파일을 푼다. 권한·재인증·감사는 부르는 쪽이 맡는다.
     *
     * @return 원본. 암호문이 없거나 열리지 않으면 빈 값
     */
    @Transactional(readOnly = true)
    public Optional<byte[]> openPreserved(String vaultName, String wrappedKey) {
        Optional<byte[]> key = sealer.open(vaultName, wrappedKey)
                .map(encoded -> Base64.getDecoder()
                        .decode(encoded));
        if (key.isEmpty()) {
            return Optional.empty();
        }
        byte[] sealed;
        try {
            sealed = Files.readAllBytes(resolve(vaultName));
        } catch (IOException e) {
            return Optional.empty();
        }
        return cipher.open(key.get(), vaultName, sealed);
    }

    /**
     * {@link #preserve}로 복사한 암호문이 보관 폴더에 있는지.
     */
    @Transactional(readOnly = true)
    public boolean preservedExists(String vaultName) {
        return Files.isRegularFile(resolve(vaultName));
    }

    /**
     * {@link #preserve}로 복사한 암호문을 커밋 뒤에 지운다. 감싼 키는 부르는 쪽이 같은 트랜잭션에서 행과 함께 지운다(암호 파기). 트랜잭션 밖이면 바로 지운다.
     */
    public void discardPreserved(List<String> vaultNames) {
        List<Path> paths = vaultNames.stream()
                .map(this::resolve)
                .toList();
        if (paths.isEmpty()) {
            return;
        }
        Runnable delete = () -> {
            for (Path path : paths) {
                deleteQuietly(path);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            afterCommit(delete);
        } else {
            delete.run();
        }
    }

    /**
     * 관리자가 받은 서류(기관 요청서, 저작권 게시중단 요청서·재개 요청서)를 암호화해 보관한다. 공개 파일을 거치지 않으므로 어떤 공개 주소로도 닿지 않는다. 형식·크기 확인과 악성프로그램 검사는 부르는
     * 쪽이 먼저 한다. 부른 쪽의 트랜잭션에서 쓴다: 되돌리면 암호문을 지운다.
     *
     * @param owner
     *            서류를 둔 곳(예: {@code legal-request-intake:12})
     * @param originalName
     *            원래 파일 이름
     * @param contentType
     *            형식
     * @param content
     *            내용
     * @return 보관 기록
     */
    public VaultedFile storeDocument(Owner owner, String originalName, String contentType, byte[] content) {
        Instant now = clock.instant();
        byte[] key = cipher.newKey();
        String name = UUID.randomUUID()
                .toString()
                .replace("-", "") + ".kv";
        writeSealed(name, cipher.seal(key, name, content));
        String wrapped = sealer.seal(DOCUMENT_KEY_COLUMN, name, Base64.getEncoder()
                .encodeToString(key));
        String publicId = DOCUMENT_PREFIX + UUID.randomUUID()
                .toString()
                .replace("-", "");
        String sha256 = sha256(content);
        long id = vaults.insert(null, publicId, originalName, contentType, content.length, sha256, owner,
                REASON_LEGAL_REQUEST, name, wrapped, now);
        // 내용과 키는 남기지 않는다
        auditLog.record(AuditEntry.builder(FileAuditAction.VAULT_SEAL)
                .target(StoredFileOperations.TARGET_FILE, publicId, originalName)
                .detail("owner", owner.toString())
                .detail("reason", REASON_LEGAL_REQUEST)
                .detail("sha256", sha256)
                .build());
        return find(id).orElseThrow();
    }

    /**
     * 관리자가 받은 서류를 메일에 붙이려고 푼다 ({@code MailAttachmentLoader}). 풀 때마다 감사 로그 {@code file.vault.view}에 메일 종류와 함께 남는다.
     * {@code kasl.file_vault}에는 관리자가 받은 서류만 있다(사유 {@code LEGAL_REQUEST}, DB 제약).
     *
     * @return 붙일 파일. 없거나 파기했거나 풀 수 없으면 빈 값
     * @throws UncheckedIOException
     *             파기하지 않은 서류의 암호문을 읽지 못했을 때. 디스크 오류나 아직 되돌리지 않은 업로드 폴더처럼 나중에 읽힐 수 있어 파기와 나눈다
     */
    public Optional<MailAttachment> attachment(long id, String mailKind) {
        try {
            Map<String, @Nullable Object> details = new LinkedHashMap<>();
            details.put("purpose", "mail");
            details.put("mail_kind", mailKind);
            Opened opened = read(id, details);
            return Optional.of(new MailAttachment(opened.file()
                    .originalName(),
                    opened.file()
                            .contentType(),
                    opened.content()));
        } catch (NotFoundException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException("보관한 서류의 암호문을 읽지 못했습니다", e);
        }
    }

    /**
     * 보관 기록 하나.
     */
    @Transactional(readOnly = true)
    public Optional<VaultedFile> find(long id) {
        return vaults.find(id)
                .map(VaultRow::file);
    }

    /**
     * 보관한 서류를 풀어 연다. 열 때마다 감사 로그 {@code file.vault.view}에 남는다. 권한·재인증·사유는 부르는 쪽이 확인한다.
     *
     * @param details
     *            감사 로그에 더할 값(사유, 요청 번호 등)
     * @throws NotFoundException
     *             없거나 파기한 파일, 암호문이 없거나 열리지 않을 때
     */
    public Opened open(long id, Map<String, @Nullable Object> details) {
        try {
            return read(id, details);
        } catch (IOException e) {
            throw new NotFoundException();
        }
    }

    /** {@link #open}과 같지만 암호문을 읽지 못한 것을 파기한 것과 나눠 알린다. */
    private Opened read(long id, Map<String, @Nullable Object> details) throws IOException {
        VaultRow row = vaults.find(id)
                .orElseThrow(NotFoundException::new);
        String wrapped = row.wrappedKey();
        if (wrapped == null) {
            throw new NotFoundException();
        }
        byte[] key = sealer.open(row.vaultName(), wrapped)
                .map(encoded -> Base64.getDecoder()
                        .decode(encoded))
                .orElseThrow(NotFoundException::new);
        byte[] sealed = Files.readAllBytes(resolve(row.vaultName()));
        byte[] plain = cipher.open(key, row.vaultName(), sealed)
                .orElseThrow(NotFoundException::new);
        AuditEntry.Builder entry = AuditEntry.builder(FileAuditAction.VAULT_VIEW)
                .target(StoredFileOperations.TARGET_FILE, row.file()
                        .filePublicId(),
                        row.file()
                                .originalName())
                .detail("vault_id", id);
        for (Map.Entry<String, @Nullable Object> detail : details.entrySet()) {
            entry.detail(detail.getKey(), detail.getValue());
        }
        auditLog.record(entry.build());
        return new Opened(row.file(), plain);
    }

    /**
     * 그곳에 보관한 서류를 파기한다: 감싼 키를 지우고(암호 파기) 커밋 뒤에 암호문을 지운다. 보관 기간이 지났을 때 기관 요청 모듈이 부른다. 이미 파기한 것은 건너뛴다. 파기마다 감사 로그
     * {@code file.vault.destroy}에 까닭과 함께 남는다.
     *
     * @param cause
     *            파기의 까닭
     * @return 이번에 파기한 수
     */
    public int destroy(Owner owner, DestroyCause cause) {
        List<VaultRow> rows = vaults.lockLive(owner);
        rows.forEach(row -> destroy(row, cause));
        return rows.size();
    }

    /**
     * 보관한 서류 하나를 파기한다. 여러 곳이 한 보관본을 함께 가리켜 주인만으로는 파기할 때를 정할 수 없을 때 쓴다: 더 가리키는 곳이 없는지는 부르는 쪽이 확인한다. 하는 일과 감사 로그는
     * {@link #destroy(Owner, DestroyCause)}와 같다.
     *
     * @param id
     *            보관 기록의 id
     * @param cause
     *            파기의 까닭
     * @return 이번에 파기했으면 참. 없거나 이미 파기했으면 거짓
     */
    public boolean destroy(long id, DestroyCause cause) {
        Optional<VaultRow> row = vaults.lockLive(id);
        row.ifPresent(live -> destroy(live, cause));
        return row.isPresent();
    }

    private void destroy(VaultRow row, DestroyCause cause) {
        VaultedFile file = row.file();
        Path path = resolve(row.vaultName());
        String result = Files.isRegularFile(path) ? DESTROYED : MISSING;
        vaults.markDestroyed(file.id(), result, clock.instant());
        auditLog.record(AuditEntry.builder(FileAuditAction.VAULT_DESTROY)
                .target(StoredFileOperations.TARGET_FILE, file.filePublicId(), file.originalName())
                .detail("vault_id", file.id())
                .detail("owner", file.owner()
                        .toString())
                .detail("result", result)
                .detail("reason", cause.code())
                .build());
        afterCommit(() -> deleteQuietly(path));
    }

    private byte[] readPlain(String storageKey) {
        try (InputStream content = store.open(storageKey)) {
            return content.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("보관할 파일을 읽지 못했습니다", e);
        }
    }

    private void writeSealed(String name, byte[] sealed) {
        Path target = resolve(name);
        try {
            Files.createDirectories(directory);
            Path staged = Files.createTempFile(directory, "seal-", ".part");
            Files.write(staged, sealed);
            try {
                Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(staged, target);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("보관 폴더에 쓰지 못했습니다", e);
        }
        // 트랜잭션이 되돌려지면 키도 남지 않으므로 암호문을 치운다
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteQuietly(target);
                }
            }
        });
    }

    private Path resolve(String name) {
        if (!VAULT_NAME.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("보관 파일 이름이 잘못됐습니다");
        }
        return directory.resolve(name);
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            // 키를 지웠으므로 남은 암호문은 열 수 없다. 다음 파기나 운영자가 치운다
        }
    }

    /**
     * 원본의 SHA-256(16진수).
     */
    public static String sha256(byte[] content) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
