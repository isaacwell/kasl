package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.Owner;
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
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 업로드: 회원이 이미지를 올리고, 회원당 총 용량을 센다.
 *
 * <ul>
 * <li>이미지만 받는다. 관리자의 올리기와 같은 경로({@link FileUploads#uploadImage})를 지나므로 악성프로그램 검사, 원본 한도, imaging 변환이 그대로 적용된다.
 * <li>파일 하나의 한도({@code kasl.member.upload.image-max-size})와 회원당 총 용량({@code quota})을 넘으면 받지 않는다.
 * <li>회원별·IP별 횟수 제한({@code rate})을 넘거나 같은 회원의 올리기가 처리 중이면 429다. 거부된 올리기도 센다.
 * <li>올린 파일은 임시 상태다. 기능이 글에 붙이지 않으면 24시간 뒤에 지워지고 사용량에서 빠진다.
 * <li>본문 밖의 이미지 자리(대표 사진 등)는 {@link #saveImages}로 저장한다: 이 회원이 올린 파일인지 확인하고, 글에 붙이고, 이미지 설명을 반영한다.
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

    private final LinkedImages images;

    private final MemberUploadRepository repository;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final MemberProperties.Upload settings;

    private final RateLimiter rateLimiter;

    private final List<RateLimitPolicy> memberPolicies;

    private final List<RateLimitPolicy> ipPolicies;

    /** 올리기를 처리 중인 회원 id. 앱 하나 안에서 회원 한 명의 동시 처리를 1건으로 묶는다. */
    private final Set<Long> running = ConcurrentHashMap.newKeySet();

    MemberUploads(FileUploads uploads, StoredFileOperations files, ImageSlots slots, LinkedImages images,
            JdbcClient jdbcClient, AuditLog auditLog,
            TransactionTemplate transaction, Clock clock, MemberProperties.Upload settings, RateLimiter rateLimiter) {
        this.uploads = uploads;
        this.files = files;
        this.slots = slots;
        this.images = images;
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
        return new MemberUploadUsage(settings.enabled(), usedBytes(memberId), settings.quota()
                .toBytes(),
                settings.imageMaxSize()
                        .toBytes(),
                settings.slots(), settings.slots()
                        .stream()
                        .flatMap(name -> slots.find(name)
                                .stream())
                        .map(MemberImageSlot::of)
                        .toList());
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
        if (upload.uploadedBy() != null) {
            throw new IllegalArgumentException("회원의 업로드에는 올린 관리자(uploadedBy)를 지정할 수 없습니다");
        }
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
        requireWithinRate(member, client);
        if (!running.add(member.id())) {
            // 같은 회원의 올리기가 아직 처리 중이다. 한 계정이 imaging의 줄을 채우지 못하게 한다.
            throw new RateLimitExceededException(new RateLimitResult(false, 1, 1, Duration.ofSeconds(5)));
        }
        try {
            return store(member, upload, sizeBytes, slot, defaultAlt);
        } finally {
            running.remove(member.id());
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

    private StoredFile store(MemberPrincipal member, FileUploads.Upload upload, long sizeBytes, String slot,
            @Nullable String defaultAlt) {
        long quota = settings.quota()
                .toBytes();
        long usedBefore = usedBytes(member.id());
        // 이미 한도에 닿았으면 검사와 변환을 돌리기 전에 거절한다.
        if (usedBefore + sizeBytes > quota) {
            throw new MemberUploadQuotaException(usedBefore, quota);
        }
        StoredFile stored = uploads.uploadImage(upload, slot, defaultAlt);
        long storedBytes = stored.sizeBytes() + files.variants(stored.id())
                .stream()
                .mapToLong(FileVariant::sizeBytes)
                .sum();
        Long exceededAt = transaction.execute(status -> {
            // 같은 회원의 올리기를 한 줄로 세운다: 동시에 올려 한도를 넘기지 못한다.
            repository.lockMember(member.id());
            long used = usedBytes(member.id());
            if (used + storedBytes > quota) {
                return used;
            }
            repository.insert(member.id(), stored.id(), storedBytes, clock.instant());
            auditLog.record(AuditEntry.builder(MemberAuditAction.UPLOAD)
                    .target("file", stored.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .detail("sizeBytes", storedBytes)
                    .detail("slot", slot)
                    .build());
            return null;
        });
        if (exceededAt != null) {
            transaction.executeWithoutResult(status -> files.deleteTemporary(stored.id()));
            throw new MemberUploadQuotaException(exceededAt, quota);
        }
        return stored;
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
     * 회원이 쓴 글의 본문 밖 이미지 자리를 이 목록으로 맞추고 이미지 설명을 반영한다. 화면의 {@code MemberImageField}가 만든 값을 그대로 받는다. 글을 저장하는 트랜잭션 안에서, 이
     * 회원이 이 글을 고쳐도 되는지 확인한 뒤에 부른다. 이미 붙어 있는 이미지는 그대로 두고, 새로 붙이는 이미지는 이 회원이 올린 것만 받는다.
     *
     * @param member
     *            글쓴이
     * @param owner
     *            글
     * @param role
     *            글 안에서의 자리(예: {@code cover})
     * @param field
     *            요청에서 이 자리의 필드 이름(오류 응답의 {@code errors[].field})
     * @param images
     *            그 자리에 둘 이미지와 설명(순서대로). 빈 목록이면 자리를 비운다
     * @throws InvalidInputException
     *             이 회원이 올린 이미지가 아니거나, 격리됐거나, 대체 텍스트와 장식용 가운데 고르지 않은 이미지가 있을 때
     */
    public void saveImages(MemberPrincipal member, Owner owner, String role, String field,
            List<ImageDescriptionRequest> images) {
        this.images.saveByMember(fileId -> findLinkable(member, fileId), owner, role, field, images);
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
     *            회원 한 명의 한도
     * @param maxFileBytes
     *            파일 하나의 한도
     * @param slots
     *            회원이 쓸 수 있는 이미지 슬롯의 이름
     * @param imageSlots
     *            그 슬롯의 크기 규칙. 올리는 화면이 권장 크기를 안내한다
     */
    public record MemberUploadUsage(boolean enabled, long usedBytes, long quotaBytes, long maxFileBytes,
            List<String> slots, List<MemberImageSlot> imageSlots) {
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
