package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.internal.DocumentRules;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.ImageCopies;
import dev.isaacwell.kasl.files.internal.OgImageJobs;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link StoredFiles}의 구현이자 파일의 전체 기능. 사이트 코드는 {@link StoredFiles}를 주입받는다. 여기에만 있는 것은 관리자 화면(설명·기준점·사용 중인 글), 신고 처리의 같은
 * 이미지 격리, 임시 파일 정리, 복원 뒤 다시 적용이 쓰는 기능이다.
 */
@ModuleApi
@Transactional
public class StoredFileOperations implements StoredFiles {

    /** 다시 적용 기록의 종류: 파일 삭제. */
    public static final String REPLAY_FILE_DELETE = "file.delete";

    /** 감사 기록과 다시 적용 기록의 대상 종류. */
    public static final String TARGET_FILE = "file";

    private static final Pattern ROLE = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    private static final int CLEANUP_BATCH = 200;

    private final FileRepository repository;

    private final FilePurgeJobs purgeJobs;

    private final FileOwnerTypes ownerTypes;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final Clock clock;

    private final Duration temporaryRetention;

    private final Predicate<String> privateOnlyOwnerTypes;

    private final DocumentRules documentRules;

    private final OgImageJobs ogJobs;

    private final MediaUrls mediaUrls;

    /**
     * @param repository
     *            파일 테이블
     * @param purgeJobs
     *            삭제·퍼지 대기열
     * @param ogJobs
     *            공유 이미지 사본 만들기의 대기열
     * @param mediaUrls
     *            저장 경로를 주소로 바꾸는 도우미
     * @param ownerTypes
     *            등록된 소유자 종류
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param clock
     *            현재 시각의 출처
     * @param temporaryRetention
     *            연결되지 않은 임시 파일을 두는 시간(24시간)
     * @param privateOnlyOwnerTypes
     *            파일을 공개하지 않는 소유자 종류인지(회원만 보는 콘텐츠 종류와 신고 대상)
     * @param documentRules
     *            자리마다 받을 문서의 형식과 크기
     */
    public StoredFileOperations(FileRepository repository, FilePurgeJobs purgeJobs, OgImageJobs ogJobs,
            MediaUrls mediaUrls,
            FileOwnerTypes ownerTypes, AuditLog auditLog, ReplayLog replayLog, Clock clock,
            Duration temporaryRetention, Predicate<String> privateOnlyOwnerTypes,
            DocumentRules documentRules) {
        this.repository = repository;
        this.purgeJobs = purgeJobs;
        this.ogJobs = ogJobs;
        this.mediaUrls = mediaUrls;
        this.ownerTypes = ownerTypes;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.clock = clock;
        this.temporaryRetention = temporaryRetention;
        this.privateOnlyOwnerTypes = privateOnlyOwnerTypes;
        this.documentRules = documentRules;
    }

    // ---- 조회 ----

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredFile> find(String fileId) {
        return repository.findByPublicId(fileId)
                .map(FileRow::file);
    }

    /**
     * 이미지의 크기별 사본(폭 순서). 문서이거나 없는 파일이면 빈 목록이다.
     */
    @Transactional(readOnly = true)
    public List<FileVariant> variants(String fileId) {
        return repository.findByPublicId(fileId)
                .map(row -> repository.variants(row.dbId()))
                .orElse(List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FileLink> links(Owner owner) {
        return repository.links(owner, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FileLink> links(Owner owner, String role) {
        return repository.links(owner, role);
    }

    /**
     * 이 파일을 쓰는 연결 전부. 관리자 화면의 "다른 글에서도 사용 중"과 격리 알림의 "어느 글에 쓰였는지"에 쓴다.
     */
    @Transactional(readOnly = true)
    public List<FileLink> usages(String fileId) {
        return repository.findByPublicId(fileId)
                .map(row -> repository.linksOf(row.dbId()))
                .orElse(List.of());
    }

    /**
     * 글에 연결된 이미지 가운데 설명이 끝나지 않은 것의 수. 공개 전 검사({@code publishing.change})가 쓴다.
     */
    @Transactional(readOnly = true)
    public DescriptionGaps descriptionGaps(Owner owner) {
        int[] counts = repository.descriptionGaps(owner);
        return new DescriptionGaps(counts[0], counts[1]);
    }

    /**
     * 설명 요청 상태({@link AltState#REQUESTED})의 이미지가 연결된 글들과 그 이미지의 수. 대시보드의 알림과 "설명을 기다리는 이미지" 화면이 쓴다. 휴지통의 글도 들어 있다.
     */
    @Transactional(readOnly = true)
    public List<RequestedDescriptions> findRequestedDescriptions() {
        return repository.requestedDescriptions();
    }

    // ---- 공개 응답에 넣을 이미지 ----

    @Override
    @Transactional(readOnly = true)
    public List<PublicImage> publicImages(Owner owner, String role) {
        return List.copyOf(images(owner, role, false).values());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, PublicImage> publicImagesByFile(Owner owner, String role) {
        return Collections.unmodifiableMap(images(owner, role, false));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Owner, List<PublicImage>> publicImages(Collection<Owner> owners, String role) {
        Map<Owner, List<FileLink>> links = new LinkedHashMap<>();
        for (Owner owner : owners) {
            links.put(owner, new ArrayList<>());
        }
        for (FileLink link : repository.links(links.keySet(), role)) {
            links.computeIfAbsent(link.owner(), key -> new ArrayList<>())
                    .add(link);
        }
        Map<Owner, List<PublicImage>> images = new LinkedHashMap<>();
        images(links, false).forEach((owner, found) -> images.put(owner, List.copyOf(found.values())));
        return images;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicImage> previewImages(Owner owner, String role) {
        return List.copyOf(images(owner, role, true).values());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicDocument> publicDocuments(Owner owner, String role) {
        return documents(owner, role, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicDocument> previewDocuments(Owner owner, String role) {
        return documents(owner, role, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicImage> signedImages(Owner owner, String role) {
        return List.copyOf(images(owner, role, true).values());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicDocument> signedDocuments(Owner owner, String role) {
        return documents(owner, role, true);
    }

    private List<PublicDocument> documents(Owner owner, String role, boolean preview) {
        List<PublicDocument> documents = new ArrayList<>();
        for (FileLink link : repository.links(owner, role)) {
            StoredFile file = link.file();
            if (file.kind() != FileKind.DOCUMENT || file.quarantined()
                    || (!preview && file.visibility() != FileVisibility.PUBLIC)) {
                continue;
            }
            documents.add(new PublicDocument(file.originalName(), address(file.storageKey(), preview),
                    file.sizeBytes(), file.contentType()));
        }
        return documents;
    }

    private String address(String storageKey, boolean preview) {
        return preview
                ? mediaUrls.signedUrl(storageKey)
                        .url()
                : mediaUrls.url(storageKey);
    }

    private Map<String, PublicImage> images(Owner owner, String role, boolean preview) {
        return images(Map.of(owner, repository.links(owner, role)), preview)
                .getOrDefault(owner, Map.of());
    }

    /** 글마다의 연결을 공개 응답의 이미지로 바꾼다. 사본은 모든 글의 것을 한 번에 읽는다. 글마다 파일 id로 찾을 수 있고 연결의 순서를 유지한다. */
    private Map<Owner, Map<String, PublicImage>> images(Map<Owner, List<FileLink>> linksByOwner, boolean preview) {
        List<FileLink> links = linksByOwner.values()
                .stream()
                .flatMap(List::stream)
                .filter(link -> link.file()
                        .kind() == FileKind.IMAGE
                        && !link.file()
                                .quarantined())
                .filter(link -> preview || link.altState() == AltState.DESCRIBED
                        || link.altState() == AltState.DECORATIVE)
                .toList();
        Map<String, List<FileVariant>> variants = repository.variantsByPublicIds(links.stream()
                .map(link -> link.file()
                        .id())
                .toList());
        Map<Owner, Map<String, PublicImage>> images = new LinkedHashMap<>();
        for (Owner owner : linksByOwner.keySet()) {
            images.put(owner, new LinkedHashMap<>());
        }
        for (FileLink link : links) {
            StoredFile file = link.file();
            Integer width = file.width();
            Integer height = file.height();
            if (width == null || height == null) {
                continue;
            }
            List<PublicImage.Variant> sized = variants.getOrDefault(file.id(), List.of())
                    .stream()
                    .filter(variant -> widthVariant(variant.name()))
                    .map(variant -> new PublicImage.Variant(variant.width(), address(variant.storageKey(), preview)))
                    .toList();
            String alt = alt(link);
            BigDecimal focalX = link.focalX();
            BigDecimal focalY = link.focalY();
            PublicImage.FocalPoint focalPoint = focalX == null || focalY == null
                    ? null
                    : new PublicImage.FocalPoint(focalX.doubleValue(), focalY.doubleValue());
            images.computeIfAbsent(link.owner(), key -> new LinkedHashMap<>())
                    .put(file.id(), new PublicImage(address(file.storageKey(), preview), width, height, sized, alt,
                            link.longDescription(), focalPoint));
        }
        return images;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OgImage> ogImage(Owner owner) {
        String role = ownerTypes.find(owner.type())
                .map(FileOwnerType::representativeRole)
                .orElse(null);
        if (role == null) {
            return Optional.empty();
        }
        Optional<FileLink> first = repository.links(owner, role)
                .stream()
                .filter(link -> link.file()
                        .kind() == FileKind.IMAGE
                        && !link.file()
                                .quarantined())
                .findFirst();
        if (first.isEmpty()) {
            return Optional.empty();
        }
        FileLink link = first.get();
        StoredFile file = link.file();
        Integer width = file.width();
        Integer height = file.height();
        if (width == null || height == null) {
            return Optional.empty();
        }
        List<FileVariant> variants = variants(file.id());
        String name = OgImageJobs.variantName(link.focalX(), link.focalY());
        String alt = alt(link);
        OgImage nearest = new OgImage(mediaUrls.url(file.storageKey()), width, height, false, alt);
        for (FileVariant variant : variants) {
            if (variant.name()
                    .equals(name)) {
                return Optional
                        .of(new OgImage(mediaUrls.url(variant.storageKey()), variant.width(), variant.height(), true,
                                alt));
            }
            // 차이가 같으면 넓은 쪽을 쓴다(사본은 폭 오름차순이다).
            if (widthVariant(variant.name()) && Math.abs(variant.width() - ImageTransform.OG_WIDTH) <= Math
                    .abs(nearest.width() - ImageTransform.OG_WIDTH)) {
                nearest = new OgImage(mediaUrls.url(variant.storageKey()), variant.width(), variant.height(), false,
                        alt);
            }
        }
        return Optional.of(nearest);
    }

    /** 대체 텍스트. 장식용이거나 아직 적지 않았으면 빈 글자다. */
    private static String alt(FileLink link) {
        String text = link.altText();
        return link.altState() == AltState.DESCRIBED && text != null ? text : "";
    }

    private static boolean widthVariant(String name) {
        return !name.isEmpty() && name.chars()
                .allMatch(Character::isDigit);
    }

    // ---- 같은 이미지 ----

    /**
     * 그 글에 연결된 이미지와 내용(SHA-256)이 같은 이미지를 쓰는 다른 글. 신고 처리 화면의 "같은 이미지가 다른 글 N곳에 있습니다"에 쓴다. 다른 글에서 복사해 만든
     * 사본({@link ImageCopies})은 원본과 같은 SHA-256이다. 평문을 지운 격리 파일은 넣지 않는다.
     */
    @Transactional(readOnly = true)
    public List<Owner> ownersOfSameImages(Owner owner) {
        return repository.ownersOfSameImagesAs(owner);
    }

    /**
     * 불법촬영물등으로 확인한 신고의 글을 지울 때, 그 글의 이미지와 내용(SHA-256)이 같은 다른 이미지를 함께 격리한다. 보통은 원본을 지워도 사본은 남지만, 불법촬영물등은 유통을 멈출 의무가 앞선다.
     *
     * <p>
     * 까닭은 {@code ILLEGAL_COPY}로 적는다. 평문 보관본과 사본은 커밋 뒤에 지우고 캐시도 퍼지한다. 연결은 그대로 둔다: 그 이미지를 쓰던 글의 관리자가 화면에서 격리된 것을 보고 뺀다.
     * 파일마다 감사 기록 {@code file.quarantine.same-image}를 남긴다.
     *
     * <p>
     * 글의 파일을 지우기 <b>전에</b> 같은 트랜잭션에서 부른다.
     *
     * @param owner
     *            불법촬영물등으로 확인한 글의 파일 소유자
     * @param reportId
     *            삭제를 정한 신고. 다시 적용으로 지운 것이면 {@code null}
     * @return 이번에 격리한 파일
     */
    public List<StoredFile> quarantineSameImages(Owner owner, @Nullable Long reportId) {
        Instant now = clock.instant();
        List<StoredFile> quarantined = new ArrayList<>();
        for (FileRow row : repository.lockSameImagesAs(owner)) {
            StoredFile file = row.file();
            List<String> usedBy = repository.linksOf(row.dbId())
                    .stream()
                    .map(link -> link.owner()
                            .toString())
                    .distinct()
                    .toList();
            List<String> keys = repository.storageKeys(row.dbId());
            repository.quarantineIllegalCopy(row.dbId(), now);
            purgeJobs.enqueue(keys, true, true);
            auditLog.record(AuditEntry.builder(FileAuditAction.QUARANTINE_SAME_IMAGE)
                    .target(TARGET_FILE, file.id(), file.originalName())
                    .detail("owner", owner.toString())
                    .detail("report_id", reportId)
                    .detail("sha256", file.sha256())
                    .detail("used_by", usedBy)
                    .build());
            quarantined.add(file);
        }
        return quarantined;
    }

    // ---- 연결 ----

    @Override
    public void link(Owner owner, String role, List<String> fileIds) {
        requireRole(role);
        ownerTypes.require(owner.type());
        List<String> wanted = List.copyOf(new LinkedHashSet<>(fileIds));
        List<String> current = repository.links(owner, role)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList();
        Set<String> involved = new LinkedHashSet<>(current);
        involved.addAll(wanted);
        Map<String, FileRow> rows = new HashMap<>();
        for (FileRow row : repository.lock(involved)) {
            rows.put(row.file()
                    .id(), row);
        }

        List<FileRow> added = new ArrayList<>();
        for (String fileId : wanted) {
            FileRow row = rows.get(fileId);
            if (row == null) {
                throw InvalidInputException.of("fileIds", "kasl.files.error.unknown-file");
            }
            if (!current.contains(fileId)) {
                if (row.file()
                        .quarantined()) {
                    throw InvalidInputException.of("fileIds", "kasl.files.error.quarantined");
                }
                // 번역 글처럼 같은 종류의 다른 글이 같은 자리에 쓰고 있는 파일은 다시 보지 않는다: 그 사이 설정을 좁혔어도 원문의 첨부를 복사할 수 있다
                if (!repository.linkedAt(row.dbId(), owner.type(), role)) {
                    documentRules.requireLinkable(owner.type(), role, row.file());
                }
                added.add(row);
            }
        }
        List<FileRow> removed = new ArrayList<>();
        for (String fileId : current) {
            FileRow row = rows.get(fileId);
            if (row != null && !wanted.contains(fileId)) {
                removed.add(row);
            }
        }

        OwnerVisibility ownerVisibility = repository.ownerVisibility(owner);
        Instant now = clock.instant();
        for (FileRow row : removed) {
            repository.deleteLink(row.dbId(), owner, role);
        }
        for (int index = 0; index < wanted.size(); index++) {
            FileRow row = rows.get(wanted.get(index));
            if (row == null) {
                continue;
            }
            if (added.contains(row)) {
                String defaultAlt = row.file()
                        .defaultAlt();
                boolean described = row.file()
                        .kind() == FileKind.IMAGE && defaultAlt != null && !defaultAlt.isBlank();
                repository.insertLink(row.dbId(), owner, role, index, described ? AltState.DESCRIBED : null,
                        described ? defaultAlt : null, ownerVisibility, now);
                if (row.file()
                        .kind() == FileKind.IMAGE && ogJobs.representative(owner.type(), role)) {
                    // 대표 이미지가 되면 공유 이미지 사본을 커밋 뒤에 만든다.
                    ogJobs.enqueue(row.dbId(), null, null);
                }
            } else {
                repository.updateSortOrder(row.dbId(), owner, role, index);
            }
        }
        List<FileRow> touched = new ArrayList<>(removed);
        touched.addAll(added);
        settle(touched, "unlinked");
    }

    @Override
    public void unlinkAll(Owner owner) {
        List<FileRow> rows = repository.lockLinkedTo(owner);
        repository.deleteLinks(owner);
        repository.deleteOwner(owner);
        settle(rows, "unlinked");
    }

    /**
     * 연결된 이미지의 설명을 정하거나 바꾼다. 누가 설명을 썼는지 감사 로그에 남는다.
     *
     * @throws NotFoundException
     *             그 글의 그 자리에 연결된 이미지가 아닐 때
     * @throws DescriptionRequiredException
     *             이미 공개된 글의 이미지를 설명 요청 상태로 바꾸려 할 때(409 {@code description-required}). 글을 임시로 돌린 뒤 요청한다
     */
    public void describe(Owner owner, String role, String fileId, ImageDescription description) {
        describe(owner, role, fileId, description, true);
    }

    /**
     * {@link #describe(Owner, String, String, ImageDescription)}과 같되 감사 로그에 남길지 정한다. 회원이 자기 글의 이미지에 쓴 설명은 남기지 않는다: 글의
     * 다른 내용을 고친 것과 같고, 감사 로그에 남기면 회원의 파일 이름이 회원을 파기한 뒤에도 남는다.
     */
    void describe(Owner owner, String role, String fileId, ImageDescription description, boolean audited) {
        FileRow row = repository.lock(List.of(fileId))
                .stream()
                .findFirst()
                .orElseThrow(NotFoundException::new);
        if (row.file()
                .kind() != FileKind.IMAGE) {
            throw new NotFoundException();
        }
        if (description.altState() == AltState.REQUESTED
                && repository.ownerVisibility(owner) != OwnerVisibility.PRIVATE) {
            throw DescriptionRequiredException.requestedOnPublished(1);
        }
        if (repository.updateDescription(row.dbId(), owner, role, description) == 0) {
            throw new NotFoundException();
        }
        if (!audited) {
            return;
        }
        auditLog.record(AuditEntry.builder(FileAuditAction.DESCRIPTION_CHANGE)
                .target(TARGET_FILE, fileId, row.file()
                        .originalName())
                .detail("owner_type", owner.type())
                .detail("owner_id", owner.id())
                .detail("role", role)
                .detail("alt_state", description.altState()
                        .name())
                .detail("has_long_description", description.longDescription() != null)
                .build());
    }

    /**
     * 연결된 이미지를 잘라 보여 줄 기준점을 정한다. 둘 다 {@code null}이면 기준점을 지운다(가운데).
     *
     * @param x
     *            가로 위치(0~1)
     * @param y
     *            세로 위치(0~1)
     * @throws NotFoundException
     *             그 글의 그 자리에 연결된 파일이 아닐 때
     * @throws IllegalArgumentException
     *             값이 0~1 밖이거나 하나만 줬을 때
     */
    public void setFocalPoint(Owner owner, String role, String fileId, @Nullable BigDecimal x, @Nullable BigDecimal y) {
        if ((x == null) != (y == null) || !inUnitRange(x) || !inUnitRange(y)) {
            throw new IllegalArgumentException("기준점은 가로·세로 모두 0~1 사이여야 합니다");
        }
        FileRow row = repository.findByPublicId(fileId)
                .orElseThrow(NotFoundException::new);
        if (repository.updateFocalPoint(row.dbId(), owner, role, x, y) == 0) {
            throw new NotFoundException();
        }
        if (row.file()
                .kind() == FileKind.IMAGE && ogJobs.representative(owner.type(), role)) {
            // 기준점이 바뀌면 그 기준점의 공유 이미지 사본을 커밋 뒤에 만든다.
            ogJobs.enqueue(row.dbId(), x, y);
        }
    }

    // ---- 공개 상태 ----

    @Override
    public void setOwnerVisibility(Owner owner, OwnerVisibility visibility) {
        ownerTypes.require(owner.type());
        OwnerVisibility applied = privateOnlyOwnerTypes.test(owner.type()) ? OwnerVisibility.PRIVATE : visibility;
        List<FileRow> rows = repository.lockLinkedTo(owner);
        repository.saveOwnerVisibility(owner, applied);
        settle(rows, "unlinked");
    }

    /**
     * 모든 파일의 공개 상태를 연결에서 다시 계산한다. 백업을 복원하고 기록을 다시 적용한 뒤의 마무리 작업이 부른다. 캐시는 그 뒤의 전체 퍼지가 지운다.
     *
     * @return 값이 바뀐 파일 수
     */
    public int recalculateAllVisibility() {
        return repository.recalculateAllVisibility();
    }

    // ---- 삭제 ----

    /**
     * 아직 어디에도 연결하지 않은 임시 파일을 지운다(관리자가 올린 것을 취소할 때).
     *
     * @throws NotFoundException
     *             없는 파일일 때
     * @throws ConflictException
     *             글에 연결된 파일일 때. 연결된 파일은 글에서 빼면 지워진다
     */
    public void deleteTemporary(String fileId) {
        FileRow row = repository.lock(List.of(fileId))
                .stream()
                .findFirst()
                .orElseThrow(NotFoundException::new);
        if (repository.linkCount(row.dbId()) > 0) {
            throw new ConflictException("kasl.files.error.in-use");
        }
        remove(row, "temporary-deleted");
    }

    /**
     * 임시 상태로 24시간이 지난 파일을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 파일 수
     */
    public int purgeExpiredTemporary() {
        Instant cutoff = clock.instant()
                .minus(temporaryRetention);
        int total = 0;
        List<FileRow> rows;
        do {
            rows = repository.lockUnlinkedOlderThan(cutoff, CLEANUP_BATCH);
            for (FileRow row : rows) {
                remove(row, "temporary-expired");
            }
            total += rows.size();
        } while (rows.size() == CLEANUP_BATCH);
        return total;
    }

    /**
     * 파일을 연결째 지운다. 복원 뒤 다시 적용에서만 쓴다: 백업 뒤에 지워진 파일이 복원된 DB에 다시 살아 있을 때, 연결이 남아 있어도 지운다.
     *
     * @return 함께 지운 연결의 수. 없는 파일이면 빈 값
     */
    public Optional<Integer> deleteWithLinks(String fileId, String reason) {
        Optional<FileRow> found = repository.lock(List.of(fileId))
                .stream()
                .findFirst();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        FileRow row = found.get();
        int links = repository.deleteLinksOf(row.dbId());
        remove(row, reason);
        return Optional.of(links);
    }

    /**
     * 연결이 바뀐 파일들을 정리한다: 연결이 하나도 없으면 지우고, 남아 있으면 공개 상태를 다시 계산해 공개에서 비공개가 된 것의 캐시를 지운다.
     */
    private void settle(Collection<FileRow> touched, String deleteReason) {
        List<FileRow> remaining = new ArrayList<>();
        for (FileRow row : touched) {
            if (repository.linkCount(row.dbId()) == 0) {
                remove(row, deleteReason);
            } else {
                remaining.add(row);
            }
        }
        List<Long> ids = remaining.stream()
                .map(FileRow::dbId)
                .toList();
        repository.recalculateVisibility(ids);
        Set<Long> nowPublic = new HashSet<>(repository.publicIdsAmong(ids));
        for (FileRow row : remaining) {
            if (row.file()
                    .visibility() == FileVisibility.PUBLIC && !nowPublic.contains(row.dbId())) {
                purgeJobs.enqueue(repository.storageKeys(row.dbId()), false, true);
            }
        }
    }

    /** 파일 행을 지우고, 디스크 삭제와 캐시 퍼지는 커밋 뒤에 하도록 대기열에 넣는다. 감사 로그와 다시 적용 기록을 남긴다. */
    void remove(FileRow row, String reason) {
        StoredFile file = row.file();
        List<String> keys = repository.storageKeys(row.dbId());
        repository.deleteFile(row.dbId());
        purgeJobs.enqueue(keys, true, file.visibility() == FileVisibility.PUBLIC);
        replayLog.record(REPLAY_FILE_DELETE, new ReplayTarget(TARGET_FILE, file.id()), Map.of("storageKeys", keys));
        auditLog.record(AuditEntry.builder(FileAuditAction.DELETE)
                .target(TARGET_FILE, file.id(), file.originalName())
                .detail("kind", file.kind()
                        .name())
                .detail("size_bytes", file.sizeBytes())
                .detail("reason", reason)
                .build());
    }

    private static void requireRole(String role) {
        if (!ROLE.matcher(role)
                .matches()) {
            throw new IllegalArgumentException("자리 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 쓸 수 있습니다: " + role);
        }
    }

    private static boolean inUnitRange(@Nullable BigDecimal value) {
        return value == null || (value.compareTo(BigDecimal.ZERO) >= 0 && value.compareTo(BigDecimal.ONE) <= 0);
    }
}
