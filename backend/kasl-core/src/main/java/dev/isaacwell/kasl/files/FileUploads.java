package dev.isaacwell.kasl.files;

import org.springframework.util.unit.DataSize;
import java.util.Set;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.ImageIngest.IngestedImage;
import dev.isaacwell.kasl.files.ImageIngest.Rendition;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.internal.DocumentRules;
import dev.isaacwell.kasl.files.internal.DocumentTypes;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.ReceivedPart;
import dev.isaacwell.kasl.files.internal.StorageKeys;
import dev.isaacwell.kasl.files.internal.UploadBlockAlerts;
import dev.isaacwell.kasl.files.internal.UploadSpool;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * 파일 올리기.
 *
 * <pre>
 * 받기(용량) ─▶ 악성프로그램 검사(받은 내용과 같은지) ─▶ 형식 검사(확장자와 매직 바이트) ─▶ 저장 ─▶ file 행(임시 상태: 연결 없음, 비공개)
 * </pre>
 *
 * <ul>
 * <li><b>모든 업로드는 저장 전에 검사한다</b>. 받은 내용은 업로드 폴더의 임시 파일에만 두고, 검사를 통과해야 저장 경로로 옮긴다.
 * <li>탐지되면 저장하지 않고 감사 로그를 남기고 운영 알림의 대기열에 넣는다(메일은 5분마다 묶어 보낸다, {@link UploadBlockAlerts}). 다만 {@code clamd}가 매크로가 든 옛
 * 형식 문서로 알린 것은 {@code macro}로만 거부한다. 검사기가 응답하지 않으면 받지 않는다("잠시 후 다시 시도해 주세요"). 검사 없이 저장하는 길은 없다.
 * <li><b>서버의 실시간 백신이 받은 파일을 막으면 차단이다</b>. 받은 뒤 임시 파일이나 받아 둔 멀티파트 파트 파일이 없어졌거나 읽을 수 없거나 내용이 바뀌어 실패로 끝나면 {@code blocked}로
 * 답하고 감사 로그({@code detected_by=host-antivirus})와 운영 알림을 남긴다. 쓰기의 실패와 저장소 전체의 문제(확인 파일까지 실패)는 {@code failed}다. 받은 업로드를
 * 디스크에 두고 읽는 일은 이 서비스만 한다(멀티파트 파트를 읽는 것과 {@link MalwareScanner#scan}을 부르는 것은 {@code files} 영역만, 아키텍처 규칙).
 * <li>저장 경로에는 원래 파일명을 쓰지 않는다. 내용 형식은 올린 쪽이 보낸 값이 아니라 형식 검사로 정한다.
 * <li>올린 파일은 임시 상태다. 글에 연결({@link StoredFiles#link})하지 않으면 24시간 뒤에 지워진다.
 * </ul>
 *
 * <p>
 * 이미지는 imaging을 거친 결과만 저장한다. 그 단계는 {@link ImageIngest} 빈이 맡고, imaging 설정이 없으면 이미지 업로드를 받지 않는다. 올릴 때의 슬롯 이름은 파일에 적어
 * 둔다(사본 다시 만들기가 대상을 고르는 값).
 */
public class FileUploads {

    private static final Logger log = LoggerFactory.getLogger(FileUploads.class);

    private static final int MAX_NAME_LENGTH = 200;

    /**
     * {@code clamd}의 {@code AlertOLE2Macros}가 VBA 매크로가 든 옛 형식(OLE2) 문서에 붙이는 탐지 이름의 앞부분. 이 탐지는 차단(감사 로그·운영 알림)이 아니라
     * {@code macro} 거부로 답한다.
     */
    static final String OLE2_MACRO_SIGNATURE = "Heuristics.OLE2.ContainsMacros";

    private static final int MAX_ALT_LENGTH = 500;

    /** 감사 로그 {@code detected_by}: 악성프로그램 검사기가 탐지했다. */
    static final String DETECTED_BY_SCANNER = UploadBlockAlerts.DETECTED_BY_SCANNER;

    /** 감사 로그 {@code detected_by}: 서버의 실시간 백신이 받은 파일을 막았다. */
    static final String DETECTED_BY_HOST = UploadBlockAlerts.DETECTED_BY_HOST;

    private final FileStore store;

    private final MalwareScanner scanner;

    private final ImageIngest imageIngest;

    private final FileRepository repository;

    private final AuditLog auditLog;

    private final UploadBlockAlerts blockAlerts;

    private final Clock clock;

    private final TransactionTemplate transaction;

    private final DocumentRules documentRules;

    private final long imageMaxBytes;

    private final Supplier<@Nullable Path> partDirectory;

    /**
     * @param store
     *            저장소
     * @param scanner
     *            악성프로그램 검사기
     * @param imageIngest
     *            이미지 처리 단계
     * @param repository
     *            파일 테이블
     * @param auditLog
     *            감사 로그
     * @param blockAlerts
     *            업로드 차단의 운영 알림(묶어 보낸다)
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param clock
     *            현재 시각의 출처
     * @param documentRules
     *            문서 첨부가 받을 형식과 용량 한도
     * @param imageMaxBytes
     *            이미지 원본의 용량 한도
     * @param partDirectory
     *            서블릿 컨테이너가 멀티파트 파트 파일을 두는 폴더({@code ReceivedPart.partDirectory}). 모르면 {@code null}을 돌려준다(그러면 파트를 읽지 못한
     *            실패는 {@code failed}다)
     */
    public FileUploads(FileStore store, MalwareScanner scanner, ImageIngest imageIngest, FileRepository repository,
            AuditLog auditLog, UploadBlockAlerts blockAlerts, PlatformTransactionManager transactionManager,
            Clock clock,
            DocumentRules documentRules, long imageMaxBytes, Supplier<@Nullable Path> partDirectory) {
        this.store = store;
        this.scanner = scanner;
        this.imageIngest = imageIngest;
        this.repository = repository;
        this.auditLog = auditLog;
        this.blockAlerts = blockAlerts;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.documentRules = documentRules;
        this.imageMaxBytes = imageMaxBytes;
        this.partDirectory = partDirectory;
    }

    /**
     * 올리는 파일 하나. 받은 요청의 파일은 {@link #of(MultipartFile, Long)}로 파트째 넘긴다: 파트를 읽는 일과 그 실패의 판별(서버 백신이 막은 파트 파일)은 이 서비스가 한다.
     * 컨트롤러가 파트의 스트림을 열지 않는다(아키텍처 규칙 {@code KaslArchitectureRules.multipartContentIsReadByFilesOnly}).
     */
    public static final class Upload {

        private final String originalName;

        private final @Nullable MultipartFile part;

        private final @Nullable InputStream content;

        private final long sizeBytes;

        private final @Nullable Long uploadedBy;

        private Upload(String originalName, @Nullable MultipartFile part, @Nullable InputStream content,
                long sizeBytes, @Nullable Long uploadedBy) {
            this.originalName = originalName;
            this.part = part;
            this.content = content;
            this.sizeBytes = sizeBytes;
            this.uploadedBy = uploadedBy;
        }

        /**
         * 받은 요청의 멀티파트 파트.
         *
         * @param uploadedBy
         *            올리는 관리자의 id. 회원이 올리면 {@code null}
         */
        public static Upload of(MultipartFile part, @Nullable Long uploadedBy) {
            String name = part.getOriginalFilename();
            return new Upload(name == null ? "" : name, part, null, part.getSize(), uploadedBy);
        }

        /**
         * 메모리에 있는 내용(테스트, 앱이 만든 파일).
         *
         * @param originalName
         *            올릴 때의 파일 이름. 경로가 붙어 있으면 뗀다
         */
        public static Upload of(String originalName, byte[] content, @Nullable Long uploadedBy) {
            return new Upload(originalName, null, new ByteArrayInputStream(content.clone()), content.length,
                    uploadedBy);
        }

        /**
         * 스트림으로 읽는 내용. 이 서비스가 닫지 않는다. 스트림의 읽기 실패는 서버 백신이 막은 것으로 판별하지 않는다({@code failed}).
         *
         * @param sizeBytes
         *            부른 쪽이 아는 크기. 한도의 사전 확인에만 쓴다
         */
        public static Upload of(String originalName, InputStream content, long sizeBytes,
                @Nullable Long uploadedBy) {
            return new Upload(originalName, null, content, sizeBytes, uploadedBy);
        }

        /** 올릴 때의 파일 이름(경로를 떼지 않은 원래 값). */
        public String originalName() {
            return originalName;
        }

        /** 보낸 쪽이 알린 크기. */
        public long sizeBytes() {
            return sizeBytes;
        }

        /** 올리는 관리자의 id. 회원이 올리면 {@code null}. */
        public @Nullable Long uploadedBy() {
            return uploadedBy;
        }

        ReceivedPart source(Supplier<@Nullable Path> partDirectory) {
            if (part != null) {
                return ReceivedPart.of(part, partDirectory);
            }
            InputStream stream = content;
            if (stream == null) {
                throw new IllegalStateException("내용이 없습니다");
            }
            return ReceivedPart.of(stream);
        }
    }

    /**
     * 검사를 통과한 서류({@link #requireCleanDocument}).
     */
    public static final class CleanDocument {

        private final String name;

        private final byte[] content;

        CleanDocument(String name, byte[] content) {
            this.name = name;
            this.content = content;
        }

        /** 경로를 뗀 파일 이름. */
        public String name() {
            return name;
        }

        /** 검사한 내용. */
        public byte[] content() {
            return content.clone();
        }
    }

    /**
     * 문서 첨부를 올린다. 받는 형식은 PDF, HWP, HWPX, DOC(X), XLS(X), PPT(X), TXT와, 사이트가 켰을 때의 ZIP이다. 검사를 먼저 하고 형식을 본다: 서버 백신이 바꾼
     * 내용을 형식 판정에 쓰지 않는다.
     *
     * @return 저장한 파일(임시 상태)
     * @throws UploadRejectedException
     *             받지 않을 때. 이유는 {@link UploadRejectedException#reason()}
     */
    public StoredFile uploadDocument(Upload upload) {
        return uploadDocument(upload, documentRules.defaults());
    }

    /**
     * 정한 자리에 붙일 문서를 그 자리의 규칙({@link DocumentRule})으로 올린다. 올리는 사람이 그 자리를 다루는 관리자인지는 부르는 쪽이 먼저 확인한다
     * ({@link FileAccess#canUploadTo}).
     *
     * @param ownerType
     *            글의 종류
     * @param role
     *            글 안에서의 자리
     * @throws UploadRejectedException
     *             받지 않을 때
     * @throws InvalidInputException
     *             규칙을 등록하지 않은 자리일 때. 이름을 잘못 적은 화면이 사이트 전체의 설정으로 조용히 올리지 않게 한다
     */
    public StoredFile uploadDocument(Upload upload, String ownerType, String role) {
        return uploadDocument(upload, documentRules.find(ownerType, role)
                .orElseThrow(() -> InvalidInputException.of("role", "kasl.files.error.unknown-document-rule")));
    }

    /**
     * 받을 형식과 크기를 직접 정해 문서를 올린다. 관리자의 자리({@link DocumentRule})가 아니라 자기 설정으로 한도를 정하는 모듈이 사용한다. 악성프로그램 검사와 형식 판정은 같다.
     *
     * @param types
     *            받을 형식
     * @param maxSize
     *            크기 한도. 사이트 전체의 한도({@code kasl.files.document-max-size})보다 크면 그 한도를 적용한다
     * @throws UploadRejectedException
     *             받지 않을 때
     */
    @ModuleApi
    public StoredFile uploadDocument(Upload upload, Set<DocumentType> types, DataSize maxSize) {
        return uploadDocument(upload, new DocumentRules.Limits(types, Math.min(maxSize.toBytes(), documentRules
                .defaults()
                .maxBytes()), true));
    }

    private StoredFile uploadDocument(Upload upload, DocumentRules.Limits limits) {
        String name = cleanName(upload.originalName());
        try {
            return storeDocument(upload, name, limits);
        } catch (UploadRejectedException e) {
            // 기본 문구는 사이트 전체의 형식을 안내한다. 규칙이 있는 자리는 그 자리의 형식과 크기를 알린다
            if (limits.ruled() && e.reason() == Reason.UNSUPPORTED) {
                throw new UploadRejectedException(e.reason(), "kasl.files.upload.error.unsupported.types",
                        limits.typeNames());
            }
            if (limits.ruled() && e.reason() == Reason.TOO_LARGE) {
                throw new UploadRejectedException(e.reason(), "kasl.files.upload.error.tooLarge.size",
                        limits.maxSize());
            }
            throw e;
        }
    }

    private StoredFile storeDocument(Upload upload, String name, DocumentRules.Limits limits) {
        return withSpool(upload, name, FileKind.DOCUMENT, limits.maxBytes(), Reason.TOO_LARGE, spool -> {
            requireClean(spool.scan(scanner), name, FileKind.DOCUMENT);
            DocumentTypes.Detected type = DocumentTypes.detect(name, spool.path(), limits.types());

            Instant now = clock.instant();
            String fileId = StorageKeys.newFileId();
            String key = StorageKeys.key(StorageKeys.directory(now, fileId), "file." + type.extension());
            StoredFile file = new StoredFile(fileId, FileKind.DOCUMENT, key, name, type.contentType(), spool.size(),
                    spool.sha256(), null, null, null, FileVisibility.PRIVATE, null, upload.uploadedBy(), now);
            spool.moveTo(key);
            save(file, null, List.of(), List.of(key));
            return file;
        });
    }

    /**
     * 이미지를 올린다. 검사를 통과한 원본을 {@link ImageIngest}에 넘겨 보관본과 사본을 받고, 그 결과만 저장한다(원본은 저장하지 않는다).
     *
     * @param slot
     *            이미지 슬롯의 이름
     * @param defaultAlt
     *            올릴 때 적은 기본 설명. 새 연결의 초깃값이 된다. 없으면 {@code null}
     * @return 저장한 보관본(임시 상태)
     * @throws UploadRejectedException
     *             받지 않을 때
     */
    public StoredFile uploadImage(Upload upload, String slot, @Nullable String defaultAlt) {
        if (!imageIngest.accepts()) {
            throw new UploadRejectedException(Reason.UNSUPPORTED, "kasl.files.upload.error.image-not-available");
        }
        String name = cleanName(upload.originalName());
        return withSpool(upload, name, FileKind.IMAGE, imageMaxBytes, Reason.OVER_LIMIT,
                spool -> storeImage(spool, upload, name, slot, defaultAlt));
    }

    private StoredFile storeImage(UploadSpool spool, Upload upload, String name, String slot,
            @Nullable String defaultAlt) throws IOException {
        List<Path> produced = new ArrayList<>();
        List<String> storedKeys = new ArrayList<>();
        boolean saved = false;
        try {
            // imaging에 넘기기 전에 검사한다.
            requireClean(spool.scan(scanner), name, FileKind.IMAGE);
            IngestedImage image = imageIngest
                    .ingest(new ImageIngest.Request(spool.path(), name, spool.size(), slot, store));
            produced.add(image.archive()
                    .content());
            for (Rendition variant : image.variants()) {
                produced.add(variant.content());
            }

            Instant now = clock.instant();
            String fileId = StorageKeys.newFileId();
            String directory = StorageKeys.directory(now, fileId);
            Rendition archive = image.archive();
            String archiveKey = StorageKeys.key(directory, "image." + imageExtension(archive.contentType()));
            Spooled archiveDigest = digest(archive.content());
            store.store(archiveKey, archive.content());
            storedKeys.add(archiveKey);
            List<FileVariant> variants = new ArrayList<>();
            for (Rendition variant : image.variants()) {
                String variantName = variant.name();
                if (variantName == null) {
                    throw new IllegalStateException("사본에는 이름이 있어야 합니다");
                }
                String key = StorageKeys.key(directory, variantName + "." + imageExtension(variant.contentType()));
                long size = Files.size(variant.content());
                store.store(key, variant.content());
                storedKeys.add(key);
                variants.add(new FileVariant(variantName, key, variant.width(), variant.height(), size));
            }
            StoredFile file = new StoredFile(fileId, FileKind.IMAGE, archiveKey, name, archive.contentType(),
                    archiveDigest.size(), archiveDigest.sha256(), archive.width(), archive.height(),
                    cleanAlt(defaultAlt), FileVisibility.PRIVATE, null, upload.uploadedBy(), now);
            save(file, slot, variants, storedKeys);
            saved = true;
            return file;
        } finally {
            for (Path path : produced) {
                deleteQuietly(path);
            }
            if (!saved) {
                deleteStored(storedKeys);
            }
        }
    }

    /** 임시 파일을 받은 뒤 하는 일. */
    @FunctionalInterface
    private interface SpoolWork {

        StoredFile run(UploadSpool spool) throws IOException;
    }

    /**
     * 업로드의 공통 절차. 원본을 임시 파일에 받고 {@code work}를 실행한다. 실패로 끝나면 서버의 백신이 막았는지 판별한다: 받은 뒤 이 파일에만 이상(없어짐, 읽을 수 없음, 내용이 바뀜)이
     * 생겼으면 감사 로그와 운영 알림을 남기고 {@code blocked}로, 아니면 원래 이유로 거부한다. 검사기의 탐지({@code blocked})와 받는 중에 정해지는 거부(용량, 빈 파일)는 판별하지
     * 않는다.
     */
    private StoredFile withSpool(Upload upload, String name, FileKind kind, long maxBytes, Reason tooLarge,
            SpoolWork work) {
        ReceivedPart source = upload.source(partDirectory);
        UploadSpool created;
        try {
            created = UploadSpool.create(store);
        } catch (IOException e) {
            log.error("업로드 임시 파일을 만들지 못했습니다: {}", e.getClass()
                    .getSimpleName());
            throw new UploadRejectedException(Reason.FAILED);
        }
        try (UploadSpool spool = created) {
            try {
                spool.receive(source, maxBytes, tooLarge);
            } catch (ReceivedPart.SourceReadException e) {
                throw unreadablePart(source, e, name, kind);
            } catch (IOException e) {
                // 쓰기 자체의 실패는 판별하지 않는다.
                log.error("올린 내용을 임시 파일에 쓰지 못했습니다: {}", e.getClass()
                        .getSimpleName());
                throw new UploadRejectedException(Reason.FAILED);
            }
            try {
                return work.run(spool);
            } catch (UploadRejectedException e) {
                if (e.reason() == Reason.BLOCKED) {
                    throw e;
                }
                throw diagnosed(spool, e, e, name, kind);
            } catch (IOException e) {
                throw diagnosed(spool, new UploadRejectedException(Reason.FAILED), e, name, kind);
            }
        }
    }

    /** 실패로 끝난 업로드를 판별해 던질 예외를 고른다. */
    private UploadRejectedException diagnosed(UploadSpool spool, UploadRejectedException original, Exception failure,
            String name, FileKind kind) {
        UploadSpool.Diagnosis diagnosis = spool.interference();
        String cause = diagnosis.cause();
        if (cause != null) {
            log.warn("서버의 백신이 업로드 임시 파일을 막은 것으로 보고 차단했습니다: 원인 {}, 임시 파일 {}, 예외 {}", cause, spool.tempName(),
                    failure.getClass()
                            .getSimpleName());
            recordHostBlocked(name, kind, cause, spool.tempName());
            return new UploadRejectedException(Reason.BLOCKED);
        }
        if (original.reason() == Reason.FAILED) {
            log.error("{}을 저장하지 못했습니다: {}", kind == FileKind.IMAGE ? "이미지" : "문서", failure.getClass()
                    .getSimpleName());
        }
        return original;
    }

    /** 원본(멀티파트 파트)을 읽지 못한 업로드를 판별해 던질 예외를 고른다. */
    private UploadRejectedException unreadablePart(ReceivedPart source, IOException failure, String name,
            FileKind kind) {
        UploadSpool.Diagnosis diagnosis = source.diagnoseReadFailure();
        String cause = diagnosis.cause();
        if (cause != null) {
            log.warn("서버의 백신이 받은 파트 파일을 막은 것으로 보고 차단했습니다: 원인 {}, 예외 {}", cause, failure.getClass()
                    .getSimpleName());
            recordHostBlocked(name, kind, cause, null);
            return new UploadRejectedException(Reason.BLOCKED);
        }
        log.error("올린 내용을 읽지 못했습니다: {}", failure.getClass()
                .getSimpleName());
        return new UploadRejectedException(Reason.FAILED);
    }

    /** 파일 행과 감사 기록을 한 트랜잭션으로 남긴다. 실패하면 방금 저장한 내용을 지운다. */
    private void save(StoredFile file, @Nullable String slot, List<FileVariant> variants, List<String> storedKeys) {
        try {
            transaction.executeWithoutResult(status -> {
                long dbId = repository.insertFile(file, slot);
                for (FileVariant variant : variants) {
                    repository.insertVariant(dbId, variant);
                }
                auditLog.record(AuditEntry.builder(FileAuditAction.UPLOAD)
                        .target(StoredFileOperations.TARGET_FILE, file.id(), file.originalName())
                        .detail("kind", file.kind()
                                .name())
                        .detail("content_type", file.contentType())
                        .detail("size_bytes", file.sizeBytes())
                        .detail("sha256", file.sha256())
                        .build());
            });
        } catch (RuntimeException e) {
            deleteStored(storedKeys);
            throw e;
        }
    }

    /**
     * 공개 파일로 두지 않는 서류(기관 요청서 등, {@link FileVault#storeDocument})를 저장하기 전에 악성프로그램 검사를 한다.
     *
     * <p>
     * 거부하는 규칙은 다른 업로드와 같다. 탐지하면 감사 로그 {@code file.upload.blocked}와 운영 알림을 남긴다. 끝까지 검사할 수 없거나 검사기에 닿지 못해도 거부한다. 받은 파트
     * 파일을 서버의 백신이 막았으면 {@code blocked}다.
     *
     * <p>
     * 내용은 메모리에서 검사하고 평문 임시 파일을 만들지 않는다: 수사기관 서류의 평문 사본을 늘리지 않기 위해서다.
     *
     * @param upload
     *            올린 파일
     * @param maxBytes
     *            받을 크기의 한도. 넘으면 {@code tooLarge}
     * @return 경로를 뗀 파일 이름과 검사한 내용. 읽은 내용이 비었으면 검사하지 않고 빈 내용을 돌려준다. 빈 파일은 부른 쪽이 이 내용의 길이를 보고 거부한다: 컨테이너가 알린 크기는 서버 백신이
     *         지운 파트에서도 0이라 쓸 수 없다
     * @throws UploadRejectedException
     *             검사를 통과하지 못했을 때
     */
    public CleanDocument requireCleanDocument(Upload upload, long maxBytes) {
        String name = cleanName(upload.originalName());
        ReceivedPart source = upload.source(partDirectory);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            source.copy(buffer::write, maxBytes, Reason.TOO_LARGE);
        } catch (ReceivedPart.SourceReadException e) {
            throw unreadablePart(source, e, name, FileKind.DOCUMENT);
        } catch (IOException e) {
            log.error("올린 서류를 읽지 못했습니다: {}", e.getClass()
                    .getSimpleName());
            throw new UploadRejectedException(Reason.FAILED);
        }
        byte[] content = buffer.toByteArray();
        if (content.length == 0) {
            // 빈 내용은 검사할 것이 없다. 빈 파일을 어떻게 알릴지는 부른 쪽이 정한다.
            return new CleanDocument(name, content);
        }
        requireClean(scanner.scan(new ByteArrayInputStream(content)), name, FileKind.DOCUMENT);
        return new CleanDocument(name, content);
    }

    private void requireClean(ScanResult result, String name, FileKind kind) {
        switch (result.status()) {
            case CLEAN -> {
                return;
            }
            case INFECTED -> {
                String signature = result.signature() == null ? "" : result.signature();
                if (signature.startsWith(OLE2_MACRO_SIGNATURE)) {
                    // 악성프로그램이 아니라 매크로가 든 옛 형식 문서다: 새 형식의 매크로 거부(DocumentTypes)와 같이 사유만 알린다
                    throw new UploadRejectedException(Reason.MACRO);
                }
                recordBlocked(name, kind, signature);
                throw new UploadRejectedException(Reason.BLOCKED);
            }
            case UNSCANNABLE -> throw new UploadRejectedException(Reason.UNSCANNABLE);
            case UNAVAILABLE -> {
                log.warn("악성프로그램 검사를 할 수 없어 업로드를 받지 않았습니다: {}", result.reason());
                throw new UploadRejectedException(Reason.SCAN_UNAVAILABLE);
            }
        }
    }

    /**
     * 검사기의 탐지를 감사 로그에 남기고 운영 알림의 대기열에 넣는다. 업로드는 실패로 끝나므로 따로 커밋한다. 올린 사람은 감사 기록의 행위자로만 남고 알림에는 넣지 않는다. 메일은 예약 작업이 묶어
     * 보낸다.
     */
    private void recordBlocked(String name, FileKind kind, String signature) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            auditLog.record(AuditEntry.builder(FileAuditAction.UPLOAD_BLOCKED)
                    .target(StoredFileOperations.TARGET_FILE, null, name)
                    .detail("kind", kind.name())
                    .detail("detected_by", DETECTED_BY_SCANNER)
                    .detail("signature", signature)
                    .build());
            blockAlerts.recordScanner(now, signature);
        });
    }

    /**
     * 서버의 백신이 막은 업로드를 감사 로그에 남기고 운영 알림의 대기열에 넣는다. 탐지 이름은 앱이 모르므로 남기지 않고, 서버 백신의 기록과 맞춰 볼 시각과 임시 파일 이름을 남긴다. 내용·해시·크기는
     * 남기지 않는다.
     */
    private void recordHostBlocked(String name, FileKind kind, String cause, @Nullable String tempName) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            AuditEntry.Builder entry = AuditEntry.builder(FileAuditAction.UPLOAD_BLOCKED)
                    .target(StoredFileOperations.TARGET_FILE, null, name)
                    .detail("kind", kind.name())
                    .detail("detected_by", DETECTED_BY_HOST)
                    .detail("cause", cause);
            if (tempName != null) {
                entry.detail("temp_name", tempName);
            }
            auditLog.record(entry.build());
            blockAlerts.recordHost(now, cause, tempName);
        });
    }

    private static Spooled digest(Path file) throws IOException {
        MessageDigest digest = sha256();
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        try (InputStream input = Files.newInputStream(file)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                digest.update(buffer, 0, read);
            }
        }
        return new Spooled(total, HexFormat.of()
                .formatHex(digest.digest()));
    }

    private record Spooled(long size, String sha256) {
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private static String imageExtension(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> throw new IllegalStateException("저장 형식은 JPEG와 PNG뿐입니다: " + contentType);
        };
    }

    /** 경로와 제어 문자를 떼고 길이를 줄인 파일 이름. 내려받을 때의 이름으로만 쓴다. */
    static String cleanName(String originalName) {
        String name = originalName;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        StringBuilder cleaned = new StringBuilder();
        name.codePoints()
                .filter(codePoint -> !Character.isISOControl(codePoint))
                .forEach(cleaned::appendCodePoint);
        name = cleaned.toString()
                .strip();
        if (name.length() > MAX_NAME_LENGTH) {
            // 확장자는 남긴다.
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, MAX_NAME_LENGTH - extension.length()) + extension;
        }
        return name.isEmpty() ? "file" : name;
    }

    private static @Nullable String cleanAlt(@Nullable String alt) {
        if (alt == null || alt.isBlank()) {
            return null;
        }
        String trimmed = alt.strip();
        return trimmed.length() > MAX_ALT_LENGTH ? trimmed.substring(0, MAX_ALT_LENGTH) : trimmed;
    }

    private void deleteStored(List<String> keys) {
        for (String key : keys) {
            try {
                store.delete(key);
            } catch (IOException | RuntimeException e) {
                // 남은 파일은 일관성 점검이 찾는다.
                log.warn("저장에 실패한 업로드의 파일을 지우지 못했습니다: {}", e.getClass()
                        .getSimpleName());
            }
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException | UncheckedIOException e) {
            log.warn("임시 파일을 지우지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }
}
