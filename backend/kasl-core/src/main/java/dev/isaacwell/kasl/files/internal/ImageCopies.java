package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileCopyGuard;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.ImageDescription;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.ScanResult;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 다른 글의 이미지를 이 글에 쓰려고 서버가 사본을 만든다 (ATAG B.1.2.2).
 *
 * <p>
 * 에디터는 이 글에서 확인되지 않은 파일 id를 본문에 넣지 않는다. 다른 글에서 복사한 이미지는 화면이 그 파일 id(media 주소나 {@code data-kasl-file}에서 읽은 힌트)를 여기로 보내고,
 * 받은 <b>새</b> 파일 id만 본문에 넣는다. 사본은 원본과 독립인 보통의 임시 파일이다(올린 사람은 요청한 관리자, 비공개, 연결 없음): 글에 붙지 않으면 24시간 뒤에 지워지고, 원본의
 * 삭제·수정·보류는 사본에 번지지 않는다. 예외는 불법촬영물등으로 확인한 신고의 글을 지울 때의 함께 격리({@link StoredFileOperations#quarantineSameImages})다.
 *
 * <p>
 * 원본의 조건. 모두 원본 행을 잠근 트랜잭션에서 보고, 하나라도 어긋나면 없는 파일과 똑같이 거부한다(어느 조건인지 알리지 않는다):
 * <ul>
 * <li>이미지, 공개({@code visibility = PUBLIC}), 격리되지 않음.
 * <li>관리자가 올린 파일(회원이 올린 이미지는 회원의 삭제·탈퇴 뒤에 근거 없이 남지 않게 복사하지 않는다).
 * <li>요청한 관리자가 볼 수 있는 파일({@link FileAccess#canView}).
 * <li>본문 슬롯({@link ImageSlots#CONTENT})으로 올린 이미지(다른 규격의 보관본을 본문에 넣지 않는다).
 * <li>{@link FileCopyGuard}가 막지 않음(처리 중인 신고, 불법촬영물등 표시).
 * </ul>
 *
 * <p>
 * 보관본은 악성프로그램 검사를 다시 거친다(올릴 때의 통과는 옛 서명 기준이다). 보관본과 폭 사본을 바이트 그대로 복사하고 이미지 처리를 다시 돌리지 않는다(이미 다시 인코딩하고 메타데이터를 뺀 결과다). 공유
 * 이미지({@code og}) 사본은 복사하지 않는다. 디스크 복사가 끝난 뒤 새 행을 넣기 직전에 원본 행을 다시 잠그고 조건을 다시 본다: 그 사이에 격리·신고가 생겼으면 복사한 파일을 지우고 거부한다.
 *
 * <p>
 * 남용 방지: 관리자별 횟수 제한({@link #PER_MINUTE}, {@link #PER_DAY}, 거부된 항목도 센다)과 한 요청의 상한({@link #MAX_PER_REQUEST}). 만든 사본마다 감사
 * 기록 {@code file.copy}(원본 id, 새 id, SHA-256. 설명 내용은 남기지 않는다)를 남긴다. 거부는 감사에 남기지 않는다.
 */
public class ImageCopies {

    /** 한 요청(한 번의 붙여넣기)에서 복사할 수 있는 이미지의 수. */
    public static final int MAX_PER_REQUEST = 20;

    /** 관리자 한 명이 1분에 복사를 요청할 수 있는 이미지 수. */
    public static final int PER_MINUTE = 60;

    /** 관리자 한 명이 하루에 복사를 요청할 수 있는 이미지 수. */
    public static final int PER_DAY = 1000;

    private static final Logger log = LoggerFactory.getLogger(ImageCopies.class);

    private static final List<RateLimitPolicy> POLICIES = List.of(
            RateLimitPolicy.of("admin-image-copy", PER_MINUTE, Duration.ofMinutes(1)),
            RateLimitPolicy.of("admin-image-copy-day", PER_DAY, Duration.ofDays(1)));

    private final FileRepository repository;

    private final FileStore store;

    private final MalwareScanner scanner;

    private final FileAccess access;

    private final AuditLog auditLog;

    private final RateLimiter rateLimiter;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final Supplier<List<FileCopyGuard>> guards;

    /**
     * @param repository
     *            파일 테이블
     * @param store
     *            저장소
     * @param scanner
     *            악성프로그램 검사기
     * @param access
     *            관리자가 볼 수 있는 파일인지의 판단
     * @param auditLog
     *            감사 로그
     * @param rateLimiter
     *            횟수 제한기
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param clock
     *            현재 시각의 출처
     * @param guards
     *            사본 만들기를 함께 판단하는 확장점(신고 모듈). 없으면 빈 목록
     */
    public ImageCopies(FileRepository repository, FileStore store, MalwareScanner scanner, FileAccess access,
            AuditLog auditLog, RateLimiter rateLimiter, PlatformTransactionManager transactionManager, Clock clock,
            Supplier<List<FileCopyGuard>> guards) {
        this.repository = repository;
        this.store = store;
        this.scanner = scanner;
        this.access = access;
        this.auditLog = auditLog;
        this.rateLimiter = rateLimiter;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.guards = guards;
    }

    /**
     * 복사할 이미지 하나.
     *
     * @param fileId
     *            원본의 파일 id(화면이 media 주소나 {@code data-kasl-file}에서 읽은 힌트)
     * @param alt
     *            복사해 온 내용에 있던 대체 텍스트. 없으면 {@code null}
     * @param longDescription
     *            복사해 온 내용에 있던 이미지 내용을 옮긴 글. 없으면 {@code null}
     */
    public record Request(String fileId, @Nullable String alt, @Nullable String longDescription) {
    }

    /**
     * 만든 사본.
     *
     * @param file
     *            새 파일(임시 상태)
     * @param description
     *            새 연결에 미리 채울 설명. 정하지 못했으면 {@code null}(작성자가 고른다)
     */
    public record CopiedImage(StoredFile file, @Nullable ImageDescription description) {
    }

    /**
     * 항목 하나의 결과.
     *
     * @param sourceFileId
     *            요청한 원본 파일 id
     * @param copy
     *            만든 사본. 복사할 수 없으면 {@code null}(사유는 가리지 않는다)
     */
    public record Result(String sourceFileId, @Nullable CopiedImage copy) {
    }

    /**
     * 이미지들의 사본을 만든다. 항목마다 따로 판단하고, 하나가 거부돼도 나머지는 만든다.
     *
     * @throws IllegalArgumentException
     *             항목이 없거나 {@link #MAX_PER_REQUEST}를 넘을 때(요청 검증이 먼저 막는다)
     * @throws RateLimitExceededException
     *             관리자별 횟수 제한을 넘었을 때. 이때는 아무 사본도 만들지 않는다
     */
    public List<Result> copy(AdminPrincipal admin, List<Request> items) {
        if (items.isEmpty() || items.size() > MAX_PER_REQUEST) {
            throw new IllegalArgumentException("복사할 이미지는 1~" + MAX_PER_REQUEST + "개입니다: " + items.size());
        }
        requireWithinRate(admin, items.size());
        List<Result> results = new ArrayList<>();
        for (Request item : items) {
            results.add(new Result(item.fileId(), copyOne(admin, item).orElse(null)));
        }
        return results;
    }

    /** 항목 수만큼 센다. 검사·복사 전에 세므로 거부될 항목도 잡힌다. */
    private void requireWithinRate(AdminPrincipal admin, int count) {
        RateLimitResult exceeded = null;
        for (RateLimitPolicy policy : POLICIES) {
            for (int i = 0; i < count; i++) {
                RateLimitResult result = rateLimiter.hit(policy, Long.toString(admin.id()));
                if (!result.allowed() && (exceeded == null || result.retryAfter()
                        .compareTo(exceeded.retryAfter()) > 0)) {
                    exceeded = result;
                }
            }
        }
        if (exceeded != null) {
            throw new RateLimitExceededException(exceeded);
        }
    }

    /** 원본의 행과 복사할 사본. */
    private record Source(FileRow row, String slot, List<FileVariant> variants) {
    }

    private Optional<CopiedImage> copyOne(AdminPrincipal admin, Request item) {
        Optional<Source> checked = Objects
                .requireNonNull(transaction.execute(status -> eligible(admin, item.fileId())));
        if (checked.isEmpty()) {
            return Optional.empty();
        }
        Source source = checked.get();
        StoredFile original = source.row()
                .file();
        if (!scanClean(original)) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        String fileId = StorageKeys.newFileId();
        String directory = StorageKeys.directory(now, fileId);
        List<String> storedKeys = new ArrayList<>();
        boolean saved = false;
        try {
            String archiveKey = StorageKeys.key(directory, "image." + extensionOf(original.storageKey()));
            String sha256 = copyObject(original.storageKey(), archiveKey);
            storedKeys.add(archiveKey);
            if (!sha256.equals(original.sha256())) {
                // 디스크의 보관본이 DB에 적힌 내용과 다르다. 출처(같은 sha256)를 지킬 수 없으므로 복사하지 않는다
                log.warn("원본 보관본의 내용이 기록과 달라 사본을 만들지 않았습니다: 파일 {}", original.id());
                return Optional.empty();
            }
            List<FileVariant> variants = new ArrayList<>();
            for (FileVariant variant : source.variants()) {
                String key = StorageKeys.key(directory, variant.name() + "." + extensionOf(variant.storageKey()));
                copyObject(variant.storageKey(), key);
                storedKeys.add(key);
                variants.add(new FileVariant(variant.name(), key, variant.width(), variant.height(),
                        variant.sizeBytes()));
            }
            StoredFile copy = new StoredFile(fileId, FileKind.IMAGE, archiveKey, original.originalName(),
                    original.contentType(), original.sizeBytes(), original.sha256(), original.width(),
                    original.height(), null, FileVisibility.PRIVATE, null, admin.id(), now);
            Optional<CopiedImage> inserted = Objects.requireNonNull(
                    transaction.execute(status -> insert(admin, item, original.id(), copy, source.slot(), variants)));
            saved = inserted.isPresent();
            return inserted;
        } catch (IOException | UncheckedIOException e) {
            log.warn("이미지 사본을 만들지 못했습니다: {}", e.getClass()
                    .getSimpleName());
            return Optional.empty();
        } finally {
            if (!saved) {
                deleteStored(storedKeys);
            }
        }
    }

    /** 원본 행을 잠그고 조건을 본다. 조건에 맞지 않으면 빈 값이다. */
    private Optional<Source> eligible(AdminPrincipal admin, String fileId) {
        Optional<FileRow> locked = repository.lock(List.of(fileId))
                .stream()
                .findFirst();
        if (locked.isEmpty()) {
            return Optional.empty();
        }
        FileRow row = locked.get();
        StoredFile file = row.file();
        if (file.kind() != FileKind.IMAGE || file.visibility() != FileVisibility.PUBLIC || file.quarantined()
                || file.uploadedBy() == null || repository.permanentlyQuarantined(row.dbId())) {
            return Optional.empty();
        }
        String slot = repository.slotOf(row.dbId());
        if (!ImageSlots.CONTENT.equals(slot) || !access.canView(admin, file)) {
            return Optional.empty();
        }
        Set<Owner> owners = new LinkedHashSet<>();
        for (FileLink link : repository.linksOf(row.dbId())) {
            owners.add(link.owner());
        }
        for (FileCopyGuard guard : guards.get()) {
            if (guard.blocksCopy(owners)) {
                return Optional.empty();
            }
        }
        List<FileVariant> variants = repository.variants(row.dbId())
                .stream()
                .filter(variant -> widthVariant(variant.name()))
                .toList();
        return Optional.of(new Source(row, ImageSlots.CONTENT, variants));
    }

    /** 원본 행을 다시 잠그고 조건을 다시 본 뒤 새 파일 행과 감사 기록을 넣는다. */
    private Optional<CopiedImage> insert(AdminPrincipal admin, Request item, String sourceId, StoredFile copy,
            String slot, List<FileVariant> variants) {
        Optional<Source> recheck = eligible(admin, sourceId);
        if (recheck.isEmpty() || !recheck.get()
                .row()
                .file()
                .sha256()
                .equals(copy.sha256())) {
            return Optional.empty();
        }
        ImageDescription description = describe(repository.linksOf(recheck.get()
                .row()
                .dbId()), item);
        long dbId = repository.insertFile(copy, slot);
        for (FileVariant variant : variants) {
            repository.insertVariant(dbId, variant);
        }
        auditLog.record(AuditEntry.builder(FileAuditAction.COPY)
                .target(StoredFileOperations.TARGET_FILE, copy.id(), copy.originalName())
                .detail("source_file_id", sourceId)
                .detail("sha256", copy.sha256())
                .build());
        return Optional.of(new CopiedImage(copy, description));
    }

    /**
     * 사본에 미리 채울 설명. 복사해 온 내용의 대체 텍스트가 먼저다. 없으면 원본의 공개 연결의 설명이 하나로 정해질 때만 그것을 쓴다. 비공개·회원 공개 글의 설명은 쓰지 않는다(볼 수 없는 글의 내용이
     * 새지 않게). 그 밖에는 정하지 않는다. 어느 경우든 저장할 때 연결의 설명 검사(파일 이름, "사진")를 그대로 지난다.
     */
    static @Nullable ImageDescription describe(List<FileLink> links, Request item) {
        String alt = clip(item.alt(), ImageDescriptionRequest.MAX_ALT);
        if (alt != null) {
            return new ImageDescription(AltState.DESCRIBED, alt,
                    clip(item.longDescription(), ImageDescriptionRequest.MAX_LONG_DESCRIPTION));
        }
        Set<ImageDescription> found = new LinkedHashSet<>();
        for (FileLink link : links) {
            AltState state = link.altState();
            if (link.ownerVisibility() != OwnerVisibility.PUBLIC
                    || (state != AltState.DESCRIBED && state != AltState.DECORATIVE)) {
                continue;
            }
            String text = state == AltState.DESCRIBED ? link.altText() : null;
            if (state == AltState.DESCRIBED && (text == null || text.isBlank())) {
                continue;
            }
            found.add(new ImageDescription(state, text, blankToNull(link.longDescription())));
        }
        return found.size() == 1
                ? found.iterator()
                        .next()
                : null;
    }

    private static @Nullable String clip(@Nullable String value, int max) {
        String stripped = blankToNull(value);
        if (stripped == null) {
            return null;
        }
        return stripped.length() > max ? stripped.substring(0, max) : stripped;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    /** 보관본을 다시 검사한다. 깨끗하지 않거나 검사할 수 없으면 복사하지 않는다. */
    private boolean scanClean(StoredFile original) {
        ScanResult result;
        try (InputStream input = store.open(original.storageKey())) {
            result = scanner.scan(input);
        } catch (IOException e) {
            log.warn("사본을 만들 원본을 읽지 못했습니다: {}", e.getClass()
                    .getSimpleName());
            return false;
        }
        if (result.status() != ScanResult.Status.CLEAN) {
            log.warn("사본을 만들 원본이 다시 검사에서 통과하지 못해 복사하지 않았습니다: 파일 {}, 결과 {}", original.id(), result.status());
            return false;
        }
        return true;
    }

    /** 저장된 파일 하나를 새 키로 바이트 그대로 복사하고 내용의 SHA-256을 돌려준다. */
    private String copyObject(String sourceKey, String targetKey) throws IOException {
        Path temp = store.createTempFile();
        try {
            MessageDigest digest = sha256();
            try (InputStream input = new DigestInputStream(store.open(sourceKey), digest);
                    OutputStream output = Files.newOutputStream(temp)) {
                input.transferTo(output);
            }
            store.store(targetKey, temp);
            return HexFormat.of()
                    .formatHex(digest.digest());
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void deleteStored(List<String> keys) {
        for (String key : keys) {
            try {
                store.delete(key);
            } catch (IOException | RuntimeException e) {
                // 남은 파일은 일관성 점검이 찾는다.
                log.warn("중간에 실패한 이미지 사본의 파일을 지우지 못했습니다: {}", e.getClass()
                        .getSimpleName());
            }
        }
    }

    private static String extensionOf(String storageKey) {
        int dot = storageKey.lastIndexOf('.');
        return storageKey.substring(dot + 1);
    }

    private static boolean widthVariant(String name) {
        return !name.isEmpty() && name.chars()
                .allMatch(Character::isDigit);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }
}
