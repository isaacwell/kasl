package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.DocumentType;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.UploadRejectedException;
import dev.isaacwell.kasl.member.internal.MemberAuditAction;
import dev.isaacwell.kasl.member.internal.MemberProperties;
import dev.isaacwell.kasl.member.internal.MemberUploadRepository;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 업로드: 회원이 이미지와 문서를 올리고, 회원이나 단체의 총 용량을 센다.
 *
 * <ul>
 * <li>문서는 따로 켠 사이트에서만 받는다({@code kasl.member.upload.documents}). 이미지는 관리자의 올리기와 같은 경로({@link FileUploads#uploadImage})를
 * 지나므로 악성프로그램 검사, 원본 한도, imaging 변환이 그대로 적용된다.
 * <li>파일 하나의 한도({@code kasl.member.upload.image-max-size})와 회원당 총 용량({@code quota})을 넘으면 받지 않는다.
 * <li>용량은 회원 본인에게 집계한다. 단체의 용량으로 집계하려면 {@link MemberUploadScope}를 지정하고, 올려도 되는지와 한도는 사이트의 {@link MemberUploadQuotas}가
 * 정한다.
 * <li>회원별·IP별 횟수 제한({@code rate})을 넘거나 같은 회원의 올리기가 처리 중이면 429다. 거부된 올리기도 센다.
 * <li>올린 파일은 임시 상태다. 기능이 글에 붙이지 않으면 24시간 뒤에 지워지고 사용량에서 빠진다.
 * <li>본문 밖의 이미지 자리(대표 사진 등)는 {@link MemberImages#save}로 저장한다: 이 회원이 올린 파일인지 확인하고, 글에 붙이고, 이미지 설명을 반영한다.
 * <li>그 밖에 회원이 글에 붙이려는 파일은 {@link #requireLinkable}로 "이 회원이 올린 파일인지" 확인한 뒤 {@link StoredFiles#link}에 넘긴다.
 * </ul>
 *
 * <p>
 * 회원 업로드를 켜지 않은 사이트({@code kasl.member.upload.enabled=false})에서는 올리기가 404다.
 */
public class MemberUploads {

    private final FileUploads uploads;

    private final StoredFileOperations files;

    private final ImageSlots slots;

    private final MemberUploadRepository repository;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final MemberProperties.Upload settings;

    private final RateLimiter rateLimiter;

    private final List<RateLimitPolicy> memberPolicies;

    private final List<RateLimitPolicy> ipPolicies;

    private final @Nullable MemberUploadQuotas quotas;

    /** 올리기를 처리 중인 회원 id. 앱 하나 안에서 회원 한 명의 동시 처리를 1건으로 묶는다. */
    private final Set<Long> running = ConcurrentHashMap.newKeySet();

    MemberUploads(FileUploads uploads, StoredFileOperations files, ImageSlots slots, JdbcClient jdbcClient,
            AuditLog auditLog,
            TransactionTemplate transaction, Clock clock, MemberProperties.Upload settings, RateLimiter rateLimiter,
            @Nullable MemberUploadQuotas quotas) {
        this.quotas = quotas;
        this.uploads = uploads;
        this.files = files;
        this.slots = slots;
        this.repository = new MemberUploadRepository(jdbcClient);
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
        this.settings = settings;
        this.rateLimiter = rateLimiter;
        MemberProperties.UploadRate rate = settings.rate();
        this.memberPolicies = List.of(
                RateLimitPolicy.of("member-upload", rate.memberPerMinute(), Duration.ofMinutes(1)),
                RateLimitPolicy.of("member-upload-day", rate.memberPerDay(), Duration.ofDays(1)));
        this.ipPolicies = List.of(RateLimitPolicy.of("member-upload-ip", rate.ipPerMinute(), Duration.ofMinutes(1)),
                RateLimitPolicy.of("member-upload-ip-day", rate.ipPerDay(), Duration.ofDays(1)));
    }

    /**
     * 이 사이트가 회원 업로드를 켰는지.
     */
    public boolean enabled() {
        return settings.enabled();
    }

    /**
     * 회원의 사용량과 한도.
     */
    public MemberUploadUsage usage(long memberId) {
        return usage(usedBytes(memberId), settings.quota()
                .toBytes());
    }

    /**
     * 그 범위의 사용량과 한도.
     *
     * @throws ForbiddenException
     *             이 회원이 올릴 수 없는 범위일 때
     */
    public MemberUploadUsage usage(MemberPrincipal member, MemberUploadScope scope) {
        Account account = account(member, scope);
        return usage(account.usedBytes(), account.quotaBytes());
    }

    private MemberUploadUsage usage(long usedBytes, long quotaBytes) {
        return new MemberUploadUsage(settings.enabled(), usedBytes, quotaBytes, settings.imageMaxSize()
                .toBytes(), settings.slots(),
                settings.slots()
                        .stream()
                        .flatMap(name -> slots.find(name)
                                .stream())
                        .map(MemberImageSlot::of)
                        .toList(),
                documentLimits().orElse(null));
    }

    /** 이 사이트가 받는 회원 문서의 형식과 크기. 회원의 문서 올리기를 켜지 않았으면 빈 값이다. */
    private Optional<DocumentLimits> documentLimits() {
        MemberProperties.UploadDocuments documents = settings.documents();
        return settings.enabled() && documents.enabled()
                ? Optional.of(new DocumentLimits(documents.maxSize()
                        .toBytes(),
                        documents.types()
                                .stream()
                                .map(DocumentType::extension)
                                .toList()))
                : Optional.empty();
    }

    /**
     * 이미지를 올린다.
     *
     * @param member
     *            올리는 회원
     * @param client
     *            요청을 보낸 방문자의 주소(IP별 횟수 제한)
     * @param upload
     *            올린 파일. 받은 요청이면 {@code FileUploads.Upload.of(part, null)}처럼 파트째 넘긴다(파트를 읽는 일은 코어가 한다). 회원의 올리기라 올린 관리자는
     *            비어 있어야 한다
     * @param slot
     *            이미지 슬롯. 회원에게 허용한 슬롯({@code kasl.member.upload.slots})이어야 한다
     * @param defaultAlt
     *            이미지 설명(선택). 회원에게는 강제하지 않는다
     * @return 저장한 파일(임시 상태)
     * @throws NotFoundException
     *             회원 업로드를 켜지 않은 사이트일 때
     * @throws UploadRejectedException
     *             파일 하나의 한도를 넘었거나 코어의 검사가 거부했을 때
     * @throws MemberUploadQuotaException
     *             회원당 총 용량을 넘을 때
     * @throws RateLimitExceededException
     *             회원별·IP별 횟수 제한을 넘었거나 같은 회원의 올리기가 처리 중일 때
     */
    public StoredFile uploadImage(MemberPrincipal member, ClientAddress client, FileUploads.Upload upload, String slot,
            @Nullable String defaultAlt) {
        return uploadImage(member, client, upload, slot, defaultAlt, MemberUploadScope.own());
    }

    /**
     * 이미지를 올리고 용량을 그 범위에 집계한다. 나머지는
     * {@link #uploadImage(MemberPrincipal, ClientAddress, FileUploads.Upload, String, String)}와 같다.
     *
     * @param scope
     *            용량을 집계할 범위
     * @throws ForbiddenException
     *             이 회원이 올릴 수 없는 범위일 때
     */
    public StoredFile uploadImage(MemberPrincipal member, ClientAddress client, FileUploads.Upload upload, String slot,
            @Nullable String defaultAlt, MemberUploadScope scope) {
        requireMemberUpload(upload);
        long sizeBytes = upload.sizeBytes();
        if (!settings.enabled()) {
            throw new NotFoundException();
        }
        if (!settings.slots()
                .contains(slot)
                || slots.find(slot)
                        .isEmpty()) {
            throw InvalidInputException.of("slot", "kasl.member.error.upload-slot");
        }
        if (sizeBytes > settings.imageMaxSize()
                .toBytes()) {
            throw new UploadRejectedException(Reason.OVER_LIMIT);
        }
        return store(member, client, scope, sizeBytes, slot, () -> uploads.uploadImage(upload, slot, defaultAlt));
    }

    /**
     * 문서를 올린다. 받는 형식과 크기는 {@code kasl.member.upload.documents}가 정하고, 악성프로그램 검사와 형식 판정은 관리자의 첨부와 같다. 올린 문서는 임시 상태이고
     * 비공개다: 공개하는 글에 연결한 뒤에만 공개된다.
     *
     * @param member
     *            올리는 회원
     * @param client
     *            요청을 보낸 방문자의 주소(IP별 횟수 제한)
     * @param upload
     *            올린 파일. 올린 관리자는 비어 있어야 한다
     * @param scope
     *            용량을 집계할 범위. 회원 본인이면 {@link MemberUploadScope#own()}
     * @return 저장한 파일(임시 상태)
     * @throws NotFoundException
     *             회원의 문서 올리기를 켜지 않은 사이트일 때
     * @throws ForbiddenException
     *             이 회원이 올릴 수 없는 범위일 때
     * @throws UploadRejectedException
     *             형식이나 크기가 맞지 않거나 검사가 거부했을 때
     * @throws MemberUploadQuotaException
     *             총 용량을 넘을 때
     * @throws RateLimitExceededException
     *             횟수 제한을 넘었거나 같은 회원의 올리기가 처리 중일 때
     */
    public StoredFile uploadDocument(MemberPrincipal member, ClientAddress client, FileUploads.Upload upload,
            MemberUploadScope scope) {
        requireMemberUpload(upload);
        if (documentLimits().isEmpty()) {
            throw new NotFoundException();
        }
        MemberProperties.UploadDocuments documents = settings.documents();
        return store(member, client, scope, Math.min(upload.sizeBytes(), documents.maxSize()
                .toBytes()), null, () -> uploads.uploadDocument(upload, documents.types(), documents.maxSize()));
    }

    private static void requireMemberUpload(FileUploads.Upload upload) {
        if (upload.uploadedBy() != null) {
            throw new IllegalArgumentException("회원의 업로드에는 올린 관리자(uploadedBy)를 지정할 수 없습니다");
        }
    }

    /**
     * 회원별·IP별 횟수를 센다. 검사·변환 전에 세므로 거부된 올리기도 잡힌다.
     */
    private void requireWithinRate(MemberPrincipal member, ClientAddress client) {
        RateLimitResult exceeded = null;
        for (RateLimitPolicy policy : memberPolicies) {
            exceeded = worse(exceeded, rateLimiter.hit(policy, Long.toString(member.id())));
        }
        for (RateLimitPolicy policy : ipPolicies) {
            exceeded = worse(exceeded, rateLimiter.hit(policy, client.rateLimitKey()));
        }
        if (exceeded != null) {
            throw new RateLimitExceededException(exceeded);
        }
    }

    /** 넘은 결과 가운데 다시 시도할 때까지 가장 오래 기다려야 하는 것. */
    private static @Nullable RateLimitResult worse(@Nullable RateLimitResult current, RateLimitResult result) {
        if (result.allowed()) {
            return current;
        }
        if (current == null || result.retryAfter()
                .compareTo(current.retryAfter()) > 0) {
            return result;
        }
        return current;
    }

    private StoredFile store(MemberPrincipal member, ClientAddress client, MemberUploadScope scope, long sizeBytes,
            @Nullable String slot, Supplier<StoredFile> storing) {
        requireWithinRate(member, client);
        Account account = account(member, scope);
        if (!running.add(member.id())) {
            // 같은 회원의 올리기가 아직 처리 중이다. 한 계정이 imaging의 줄을 채우지 못하게 한다.
            throw new RateLimitExceededException(new RateLimitResult(false, 1, 1, Duration.ofSeconds(5)));
        }
        try {
            return store(member, account, sizeBytes, slot, storing);
        } finally {
            running.remove(member.id());
        }
    }

    private StoredFile store(MemberPrincipal member, Account account, long sizeBytes, @Nullable String slot,
            Supplier<StoredFile> storing) {
        long quota = account.quotaBytes();
        // 이미 한도에 닿았으면 검사와 변환을 돌리기 전에 거절한다.
        if (account.usedBytes() + sizeBytes > quota) {
            throw new MemberUploadQuotaException(account.usedBytes(), quota);
        }
        StoredFile stored = storing.get();
        long storedBytes = stored.sizeBytes() + files.variants(stored.id())
                .stream()
                .mapToLong(FileVariant::sizeBytes)
                .sum();
        Long exceededAt = transaction.execute(status -> {
            // 같은 회원이나 단체의 올리기를 한 줄로 세운다: 동시에 올려 한도를 넘기지 못한다.
            if (account.key() == null) {
                repository.lockMember(member.id());
            } else {
                repository.lockAccount(account.key());
            }
            long used = usedBytes(member.id(), account.key());
            if (used + storedBytes > quota) {
                return used;
            }
            repository.insert(member.id(), account.key(), stored.kind(), stored.id(), storedBytes, clock.instant());
            AuditEntry.Builder entry = AuditEntry.builder(MemberAuditAction.UPLOAD)
                    .target("file", stored.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .detail("sizeBytes", storedBytes);
            if (slot != null) {
                entry.detail("slot", slot);
            } else {
                entry.detail("contentType", stored.contentType());
            }
            if (account.key() != null) {
                entry.detail("account", account.key());
            }
            auditLog.record(entry.build());
            return null;
        });
        if (exceededAt != null) {
            transaction.executeWithoutResult(status -> files.deleteTemporary(stored.id()));
            throw new MemberUploadQuotaException(exceededAt, quota);
        }
        return stored;
    }

    /** 이 요청의 용량을 집계할 대상. 올릴 수 없는 범위면 거부한다. */
    private Account account(MemberPrincipal member, MemberUploadScope scope) {
        if (scope.isOwn()) {
            return new Account(null, usedBytes(member.id()), settings.quota()
                    .toBytes());
        }
        MemberUploadAllowance allowance = quotas == null
                ? null
                : quotas.allowance(member, scope)
                        .orElse(null);
        if (allowance == null) {
            throw new ForbiddenException();
        }
        String key = allowance.account()
                .value();
        return new Account(key, repository.usedBytes(key), allowance.quota()
                .toBytes());
    }

    private long usedBytes(long memberId, @Nullable String account) {
        return account == null ? usedBytes(memberId) : repository.usedBytes(account);
    }

    /**
     * 용량의 집계 대상.
     *
     * @param key
     *            범위의 값. 회원 본인이면 {@code null}
     * @param usedBytes
     *            지금 사용량
     * @param quotaBytes
     *            한도
     */
    private record Account(@Nullable String key, long usedBytes, long quotaBytes) {
    }

    /**
     * 회원이 올릴 수 있는 문서.
     *
     * @param maxFileBytes
     *            문서 하나의 한도
     * @param types
     *            받는 형식의 확장자(소문자, 점 없음)
     */
    public record DocumentLimits(long maxFileBytes, List<String> types) {

        /**
         * 목록을 바꿀 수 없게 복사한다.
         */
        public DocumentLimits {
            types = List.copyOf(types);
        }
    }

    /**
     * 그 파일들이 모두 이 회원이 올린 파일인지 확인한다. 글을 저장하는 트랜잭션에서 {@link StoredFiles#link} 앞에 부른다. 남이 올린 파일의 id를 알아내 자기 글에 붙이지 못하게 한다.
     *
     * @throws InvalidInputException
     *             이 회원이 올린 파일이 아닌 것이 있을 때(필드 {@code fileIds})
     */
    public void requireLinkable(MemberPrincipal member, Collection<String> fileIds) {
        Set<String> wanted = new LinkedHashSet<>(fileIds);
        if (wanted.isEmpty()) {
            return;
        }
        List<String> owned = repository.ownedFileIds(member.id(), wanted);
        if (owned.size() != wanted.size()) {
            throw InvalidInputException.of("fileIds", "kasl.member.error.upload-not-owned");
        }
    }

    /**
     * 이 회원이 글에 새로 붙여도 되는 파일이면 돌려준다: 이 회원이 올렸고 격리되지 않은 파일. 남의 파일, 없는 파일, 회원 업로드를 켜지 않은 사이트는 똑같이 빈 값이다.
     */
    public Optional<StoredFile> findLinkable(MemberPrincipal member, String fileId) {
        if (!settings.enabled() || repository.ownedFileIds(member.id(), List.of(fileId))
                .isEmpty()) {
            return Optional.empty();
        }
        return files.find(fileId)
                .filter(file -> !file.quarantined());
    }

    /**
     * 이 회원이 올린, 격리되지 않은 이미지. 편집기가 자기 글에 든 이미지를 다시 보일 때 쓴다: 회원 업로드를 끈 뒤에도 이미 넣은 이미지는 보인다.
     *
     * @throws NotFoundException
     *             남의 파일이거나 없는 파일이거나 격리된 파일일 때
     */
    public StoredFile requireOwn(MemberPrincipal member, String fileId) {
        if (repository.ownedFileIds(member.id(), List.of(fileId))
                .isEmpty()) {
            throw new NotFoundException();
        }
        return files.find(fileId)
                .filter(file -> !file.quarantined() && file.kind() == FileKind.IMAGE)
                .orElseThrow(NotFoundException::new);
    }

    private long usedBytes(long memberId) {
        return repository.usedBytes(memberId);
    }

    /**
     * 회원 업로드의 사용량과 한도.
     *
     * @param enabled
     *            이 사이트가 회원 업로드를 켰는지
     * @param usedBytes
     *            지금까지 쓴 용량(보관본과 사본의 합)
     * @param quotaBytes
     *            회원 한 명 또는 요청한 범위의 한도
     * @param maxFileBytes
     *            이미지 하나의 한도
     * @param slots
     *            회원이 쓸 수 있는 이미지 슬롯의 이름
     * @param imageSlots
     *            그 슬롯의 크기 규칙. 올리는 화면이 권장 크기를 안내한다
     * @param documents
     *            받는 문서의 형식과 크기. 회원의 문서 올리기를 켜지 않은 사이트는 {@code null}
     */
    public record MemberUploadUsage(boolean enabled, long usedBytes, long quotaBytes, long maxFileBytes,
            List<String> slots, List<MemberImageSlot> imageSlots, @Nullable DocumentLimits documents) {
    }

    /**
     * 회원이 쓸 수 있는 이미지 슬롯의 크기 규칙({@link ImageSlot}의 같은 이름의 값).
     *
     * @param name
     *            슬롯 이름
     * @param displayWidth
     *            최대 표시 폭(px)
     * @param storeWidth
     *            보관 최대 폭(px)
     * @param maxHeight
     *            세로 상한(px). 없으면 {@code null}
     * @param aspect
     *            고정 비율({@code 3:4}). 없으면 {@code null}
     */
    public record MemberImageSlot(String name, int displayWidth, int storeWidth, @Nullable Integer maxHeight,
            @Nullable String aspect) {

        static MemberImageSlot of(ImageSlot slot) {
            return new MemberImageSlot(slot.name(), slot.displayWidth(), slot.storeWidth(), slot.maxHeight(), slot
                    .aspect());
        }
    }
}
