package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.FileVault.VaultedFile;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.UploadRejectedException;
import dev.isaacwell.kasl.mail.MailOutbox;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 기관 요청에 받은 서류 ({@code kasl.legal_request_file}): 요청서·명령서, 재개 요청서, 소명·본인 확인 자료.
 *
 * <ul>
 * <li>받는 형식은 PDF, JPEG, PNG다(스캔본과 사진). 형식은 이름이 아니라 내용의 앞 바이트로 본다. 다른 업로드와 같은 악성프로그램 검사를
 * 거친다({@link FileUploads#requireCleanDocument}).
 * <li>파일 하나와, 메일로 보내는 종류(요청서, 재개 요청서) 각각의 합계는 메일 한 통의 첨부 상한({@link MailOutbox#MAX_ATTACHMENT_BYTES}) 안이어야 한다: 사본을 늘 메일에
 * 붙일 수 있게 하기 위해서다. 요청 하나에 {@value #MAX_FILES}개까지 받는다.
 * <li>내용은 코어의 암호화 보관({@link FileVault#storeDocument})에 둔다. 공개 주소가 없고, 관리 화면에서 열면(재인증) 암호화 보관의 감사 로그
 * {@code file.vault.view}에 남는다.
 * <li>한 번에 접수되어 게시자마다 나뉜 요청은 보관본 하나를 함께 가리킨다(본인 확인 자료의 사본을 늘리지 않는다). 암호화 보관의 주인은 요청이 아니라 접수다({@link #OWNER_TYPE}).
 * <li>보관 기간이 지나면 {@link LegalRequests}의 매시 작업이 그 요청의 행을 지우고, 가리키는 요청이 더 없는 보관본의 암호를 파기한다.
 * </ul>
 */
public class LegalRequestFiles {

    /** 요청 하나에 받는 파일의 수. */
    public static final int MAX_FILES = 10;

    /** 암호화 보관의 주인 종류: 접수(주인 번호는 {@code legal_request.intake_no}). 나뉜 요청들이 보관본을 함께 쓰므로 요청 번호를 주인으로 두지 않는다. */
    static final String OWNER_TYPE = "legal-request-intake";

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-'};

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private final Supplier<@Nullable FileVault> vault;

    private final Supplier<@Nullable FileUploads> uploads;

    private final AuditLog auditLog;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param vault
     *            암호화 보관. 없으면 서류를 받지 않는다
     * @param uploads
     *            악성프로그램 검사
     * @param auditLog
     *            감사 로그
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public LegalRequestFiles(Supplier<@Nullable FileVault> vault, Supplier<@Nullable FileUploads> uploads,
            AuditLog auditLog, JdbcClient jdbcClient, TransactionTemplate transaction, Clock clock) {
        this.vault = vault;
        this.uploads = uploads;
        this.auditLog = auditLog;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 서류의 종류. */
    public enum Kind {
        /** 요청서·명령서. 저작권 게시중단이면 작성자에게 보내는 통보에 사본으로 붙인다(시행령 제41조). */
        REQUEST,
        /** 재개 요청서. 재개를 인정하면 권리주장자에게 사본으로 붙인다(시행령 제43조 ②). */
        RESUME_REQUEST,
        /** 소명·본인 확인 자료 등. 메일로 보내지 않는다. */
        ATTACHMENT;

        /** 메일에 붙여 보내는 종류인지. */
        public boolean mailed() {
            return this != ATTACHMENT;
        }
    }

    /** 올린 파일 하나. 내용은 검사할 때 코어가 읽는다({@link FileUploads#requireCleanDocument}). */
    public static final class Upload {

        private final Kind kind;

        private final FileUploads.Upload file;

        /**
         * @param kind
         *            종류
         * @param file
         *            올린 파일. 받은 요청이면 {@code FileUploads.Upload.of(part, 관리자 id)}처럼 파트째 넘긴다
         */
        public Upload(Kind kind, FileUploads.Upload file) {
            this.kind = kind;
            this.file = file;
        }

        Kind kind() {
            return kind;
        }

        FileUploads.Upload file() {
            return file;
        }

        long size() {
            return file.sizeBytes();
        }
    }

    /** 확인을 마친 파일. */
    static final class Checked {

        private final Kind kind;

        private final String name;

        private final String contentType;

        private final byte[] content;

        Checked(Kind kind, String name, String contentType, byte[] content) {
            this.kind = kind;
            this.name = name;
            this.contentType = contentType;
            this.content = content.clone();
        }
    }

    /**
     * 서류 하나의 정보(내용 없음).
     *
     * @param id
     *            서류 번호
     * @param size
     *            크기(바이트)
     */
    public record LegalRequestFileView(long id, Kind kind, String name, String contentType, long size,
            String createdByName,
            Instant createdAt) {
    }

    /**
     * 연 서류. 내용은 base64다.
     */
    public record FileContent(long requestId, long id, String name, String contentType, String content)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return LegalRequests.SUBJECT_TYPE + ":" + requestId;
        }
    }

    /**
     * 올린 파일을 확인한다(트랜잭션 밖에서: 검사기를 부른다).
     *
     * @param requestId
     *            이미 있는 요청에 더하면 그 번호(이미 받은 것과 합쳐 센다). 새 요청이면 {@code null}
     * @throws UploadRejectedException
     *             받지 않는 형식(415), 너무 큼(413), 악성프로그램(422), 검사할 수 없음
     * @throws InvalidInputException
     *             파일이 너무 많거나 비었을 때
     */
    List<Checked> check(@Nullable Long requestId, List<Upload> files, AdminPrincipal admin) {
        if (files.isEmpty()) {
            return List.of();
        }
        FileUploads scanner = uploads.get();
        if (vault.get() == null || scanner == null) {
            throw new ConflictException("kasl.legal-request.error.files-unavailable");
        }
        List<LegalRequestFileView> existing = requestId == null ? List.of() : list(requestId);
        if (existing.size() + files.size() > MAX_FILES) {
            throw InvalidInputException.of("files", "kasl.legal-request.error.files-count", MAX_FILES);
        }
        Map<Kind, Long> totals = new EnumMap<>(Kind.class);
        for (LegalRequestFileView file : existing) {
            totals.merge(file.kind(), file.size(), Long::sum);
        }
        List<Checked> checked = new ArrayList<>();
        for (Upload file : files) {
            long total = totals.merge(file.kind(), file.size(), Long::sum);
            if (file.size() > MailOutbox.MAX_ATTACHMENT_BYTES || (file.kind()
                    .mailed() && total > MailOutbox.MAX_ATTACHMENT_BYTES)) {
                throw new UploadRejectedException(Reason.TOO_LARGE, "kasl.legal-request.error.files-size",
                        MailOutbox.MAX_ATTACHMENT_BYTES / (1024 * 1024));
            }
            // 검사한 뒤 형식을 본다(다른 업로드와 같은 순서). 내용은 메모리에만 둔다.
            FileUploads.CleanDocument clean = scanner.requireCleanDocument(file.file(),
                    MailOutbox.MAX_ATTACHMENT_BYTES);
            byte[] content = clean.content();
            // 빈 파일은 읽은 길이로 본다: 컨테이너가 알린 크기는 서버 백신이 지운 파트에서도 0이라, 먼저 보면 차단이 "빈 파일"이 된다.
            if (content.length == 0) {
                throw InvalidInputException.of("files", "kasl.legal-request.error.file-empty");
            }
            String type = detect(content);
            if (type == null) {
                throw new UploadRejectedException(Reason.UNSUPPORTED, "kasl.legal-request.error.file-type");
            }
            checked.add(new Checked(file.kind(), withExtension(clean.name(), type), type, content));
        }
        return checked;
    }

    /**
     * 확인한 형식의 확장자로 바꾼 이름. 저장·다운로드·메일 첨부에 이 이름을 쓴다: 원래 이름의 확장자(예: {@code .exe}, {@code .html})는 내보내지 않는다. 확장자가 이미 맞으면
     * 그대로 둔다(예: {@code 요청서.PDF}). 예: {@code 요청서.pdf.exe} → {@code 요청서.pdf.pdf}가 아니라 {@code 요청서.pdf}.
     */
    static String withExtension(String name, String type) {
        String extension = switch (type) {
            case "application/pdf" -> ".pdf";
            case "image/jpeg" -> ".jpg";
            default -> ".png";
        };
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(extension) || (extension.equals(".jpg") && lower.endsWith(".jpeg"))) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        if (base.toLowerCase(Locale.ROOT)
                .endsWith(extension)) {
            return base;
        }
        return (base.isBlank() ? "document" : base) + extension;
    }

    /** 내용의 앞 바이트로 본 형식. 받지 않는 형식이면 {@code null}. */
    static @Nullable String detect(byte[] content) {
        if (startsWith(content, PDF)) {
            return "application/pdf";
        }
        if (startsWith(content, JPEG)) {
            return "image/jpeg";
        }
        if (startsWith(content, PNG)) {
            return "image/png";
        }
        return null;
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        return content.length >= prefix.length && Arrays.equals(content, 0, prefix.length, prefix, 0,
                prefix.length);
    }

    /**
     * 확인한 파일을 파일마다 한 번 암호화해 보관하고 요청마다 잇는다. 부른 쪽의 트랜잭션에서 쓴다.
     *
     * @param intakeNo
     *            접수 번호(암호화 보관의 주인)
     * @param requestIds
     *            서류를 붙일 요청. 모두 그 접수의 요청이다
     */
    void store(long intakeNo, List<Long> requestIds, List<Checked> files, AdminPrincipal admin) {
        if (files.isEmpty()) {
            return;
        }
        FileVault target = requireVault();
        Instant now = clock.instant();
        for (Checked file : files) {
            VaultedFile stored = target.storeDocument(Owner.of(OWNER_TYPE, intakeNo), file.name, file.contentType,
                    file.content);
            for (long requestId : requestIds) {
                jdbcClient.sql("""
                        INSERT INTO kasl.legal_request_file (request_id, vault_id, kind, created_by, created_by_name,
                                                             created_at)
                        VALUES (:requestId, :vaultId, :kind, :adminId, :adminName, :now)
                        """)
                        .param("requestId", requestId)
                        .param("vaultId", stored.id())
                        .param("kind", file.kind.name())
                        .param("adminId", admin.id())
                        .param("adminName", admin.displayName())
                        .param("now", Timestamp.from(now))
                        .update();
                auditLog.record(AuditEntry.builder(LegalRequestAuditAction.FILE_ADD)
                        .target(LegalRequests.SUBJECT_TYPE, requestId)
                        .detail("kind", file.kind.name())
                        .detail("vault_id", stored.id())
                        .detail("size", file.content.length)
                        .build());
            }
        }
    }

    /**
     * 요청의 서류를 다른 요청도 가리키게 한다(글을 나눌 때). 보관본은 복사하지 않는다. 부른 쪽의 트랜잭션에서 쓴다.
     *
     * @param withResumeRequests
     *            재개 요청서도 함께 가리킬지. 재개를 요구하지 않은 글을 떼어 낼 때는 거짓이다: 그 글의 서류가 아니고, 나중에 그 글의 재개를 인정하면 권리주장자에게 붙여 보내게 된다
     */
    void share(long from, long to, boolean withResumeRequests) {
        jdbcClient.sql("""
                INSERT INTO kasl.legal_request_file (request_id, vault_id, kind, created_by, created_by_name,
                                                     created_at)
                SELECT :to, vault_id, kind, created_by, created_by_name, created_at
                  FROM kasl.legal_request_file
                 WHERE request_id = :from AND (:withResumeRequests OR kind <> :resumeRequest)
                 ORDER BY id
                """)
                .param("to", to)
                .param("from", from)
                .param("withResumeRequests", withResumeRequests)
                .param("resumeRequest", Kind.RESUME_REQUEST.name())
                .update();
    }

    /** 요청에 붙은 서류(올린 순). */
    public List<LegalRequestFileView> list(long requestId) {
        return jdbcClient.sql("""
                SELECT f.id, f.kind, v.original_name, v.content_type, v.size_bytes, f.created_by_name, f.created_at
                  FROM kasl.legal_request_file f
                  JOIN kasl.file_vault v ON v.id = f.vault_id
                 WHERE f.request_id = :requestId AND v.destroyed_at IS NULL
                 ORDER BY f.id
                """)
                .param("requestId", requestId)
                .query((result, rowNumber) -> new LegalRequestFileView(result.getLong("id"),
                        Kind.valueOf(result.getString(
                                "kind")),
                        result.getString("original_name"), result.getString("content_type"), result
                                .getLong("size_bytes"),
                        result.getString("created_by_name"), result.getTimestamp("created_at")
                                .toInstant()))
                .list();
    }

    /** 그 종류의 서류의 암호화 보관 번호(메일에 붙인다). */
    List<Long> vaultIds(long requestId, Kind kind) {
        return vaultIds(requestId, kind, null);
    }

    /**
     * 그 종류의 서류 가운데 그 시각 뒤에 받은 것의 암호화 보관 번호.
     *
     * @param after
     *            이 시각 뒤에 받은 것만. {@code null}이면 모두
     */
    List<Long> vaultIds(long requestId, Kind kind, @Nullable Instant after) {
        return jdbcClient.sql("""
                SELECT f.vault_id FROM kasl.legal_request_file f
                  JOIN kasl.file_vault v ON v.id = f.vault_id
                 WHERE f.request_id = :requestId AND f.kind = :kind AND v.destroyed_at IS NULL
                   AND (CAST(:after AS timestamptz) IS NULL OR f.created_at > CAST(:after AS timestamptz))
                 ORDER BY f.id
                """)
                .param("requestId", requestId)
                .param("kind", kind.name())
                .param("after", after == null ? null : Timestamp.from(after), Types.TIMESTAMP)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 서류가 하나라도 있는지. */
    boolean any() {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM kasl.legal_request_file)")
                .query(Boolean.class)
                .single();
    }

    /**
     * 서류 하나를 풀어 연다. 암호화 보관의 감사 로그 {@code file.vault.view}에 요청 번호와 함께 남는다.
     *
     * @throws NotFoundException
     *             없거나 파기한 서류일 때
     */
    public FileContent open(long requestId, long fileId) {
        Long vaultId = jdbcClient
                .sql("SELECT vault_id FROM kasl.legal_request_file WHERE id = :id AND request_id = :requestId")
                .param("id", fileId)
                .param("requestId", requestId)
                .query(Long.class)
                .optional()
                .orElseThrow(NotFoundException::new);
        FileVault files = requireVault();
        Map<String, @Nullable Object> details = new LinkedHashMap<>();
        details.put("legal_request_id", requestId);
        FileVault.Opened opened = transaction.execute(status -> files.open(vaultId, details));
        if (opened == null) {
            throw new NotFoundException();
        }
        return new FileContent(requestId, fileId, opened.file()
                .originalName(),
                opened.file()
                        .contentType(),
                Base64.getEncoder()
                        .encodeToString(opened.content()));
    }

    /**
     * 요청의 서류를 모두 뗀다(행을 지운다). 함께 접수된 다른 요청이 가리키지 않는 보관본은 암호를 파기한다. 부른 쪽의 트랜잭션에서 쓴다.
     *
     * @return 파기한 보관본의 수
     */
    int destroyAll(long requestId) {
        // 보관본을 먼저 잠근다: 함께 가리키는 두 요청의 서류를 동시에 지울 때 서로 상대의 행이 남았다고 보고 아무도 파기하지 않는 일을 막는다
        List<Long> vaultIds = jdbcClient.sql("""
                SELECT v.id FROM kasl.file_vault v
                 WHERE v.id IN (SELECT f.vault_id FROM kasl.legal_request_file f WHERE f.request_id = :requestId)
                 ORDER BY v.id
                   FOR UPDATE
                """)
                .param("requestId", requestId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
        jdbcClient.sql("DELETE FROM kasl.legal_request_file WHERE request_id = :requestId")
                .param("requestId", requestId)
                .update();
        FileVault files = vault.get();
        int destroyed = 0;
        for (long vaultId : vaultIds) {
            boolean shared = jdbcClient.sql("""
                    SELECT EXISTS (SELECT 1 FROM kasl.legal_request_file WHERE vault_id = :vaultId)
                    """)
                    .param("vaultId", vaultId)
                    .query(Boolean.class)
                    .single();
            if (!shared && files != null && files.destroy(vaultId, FileVault.DestroyCause.EXPIRED)) {
                destroyed++;
            }
        }
        return destroyed;
    }

    private FileVault requireVault() {
        FileVault files = vault.get();
        if (files == null) {
            throw new ConflictException("kasl.legal-request.error.files-unavailable");
        }
        return files;
    }
}
