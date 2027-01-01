package dev.isaacwell.kasl.popupzone;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.Reorder;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemEntity;
import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemRepository;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 팝업존 공지의 업무 규칙 ({@code docs/recipes/public-screen.md} "팝업존 자리").
 *
 * <p>
 * 관리자가 공지마다 게시 기간·순서·위치를 정한다. 방문자에게는 <b>게시 기간 안의 공지만</b> 나가고, 기간이 끝나면 따로 내리지 않아도 사라진다. 공지가 없으면 화면은 영역 자체를 그리지 않는다.
 *
 * <p>
 * 사이트의 첫 화면처럼 팝업존을 그리는 페이지의 {@code PublicPageProvider}는 {@link #addTo}로 공지를 초기 데이터에 추가한다(공개 API와 같은 응답이다).
 */
public class PopupZone {

    /**
     * 게시 중인 공지를 내주는 공개 API의 주소. 팝업존이 든 화면(첫 화면 등)의 {@code PublicPageProvider}는 {@link #addTo}를 쓴다: 이 주소와 데이터, 공지가 있다는
     * 표시를 함께 넣는다.
     */
    public static final String PUBLIC_API = "/api/public/popup-zone";

    /** 콘텐츠 종류, 파일 소유자 종류, 관리자 메뉴의 이름. */
    public static final String TYPE = "popup-zone";

    /** 공지의 이미지가 연결되는 자리. */
    public static final String IMAGE_ROLE = "image";

    private static final int MAX_HREF_LENGTH = 500;

    private final PopupZoneItemRepository repository;

    private final Trash trash;

    private final StoredFiles files;

    private final LinkedImages images;

    private final AuditLog auditLog;

    private final KaslLocales locales;

    private final List<PopupZonePlacement> placements;

    private final Clock clock;

    /**
     * @param repository
     *            공지 저장소
     * @param trash
     *            휴지통
     * @param files
     *            파일 서비스
     * @param images
     *            이미지 자리와 설명
     * @param auditLog
     *            감사 로그
     * @param locales
     *            켠 언어
     * @param placements
     *            사이트 화면이 그리는 위치({@code kasl.popup-zone.placements})
     * @param clock
     *            현재 시각의 출처
     */
    public PopupZone(PopupZoneItemRepository repository, Trash trash, StoredFiles files, LinkedImages images,
            AuditLog auditLog, KaslLocales locales, List<PopupZonePlacement> placements, Clock clock) {
        this.repository = repository;
        this.trash = trash;
        this.files = files;
        this.images = images;
        this.auditLog = auditLog;
        this.locales = locales;
        this.placements = placements.stream()
                .distinct()
                .sorted()
                .toList();
        this.clock = clock;
    }

    // ---- 공개용 ----

    /**
     * 그 언어에서 지금 게시 중인 공지(관리자가 정한 순서대로).
     *
     * @param placement
     *            위치. {@code null}이면 사이트 화면이 그리는 모든 위치
     * @throws InvalidInputException
     *             사이트 화면이 그리지 않는 위치일 때(설정에 적지 않고 화면에만 자리를 둔 실수가 드러난다)
     */
    @Transactional(readOnly = true)
    public List<PopupZoneCard> active(Locale locale, @Nullable PopupZonePlacement placement) {
        if (placement != null) {
            requirePlacement(placement);
        }
        Instant now = clock.instant();
        String tag = locale.toLanguageTag();
        List<PopupZoneItemEntity> items = placement == null
                ? repository.findActive(tag, now)
                : repository.findActive(tag, placement, now);
        return items.stream()
                .filter(item -> placements.contains(item.getPlacement()))
                .map(this::card)
                .toList();
    }

    /**
     * 팝업존이 있는 페이지의 첫 HTML에 그 자리의 공지를 초기 데이터로 추가한다. 게시 중인 공지가 있으면 {@code popup-zone-<위치>} 표시(예:
     * {@code popup-zone-content})도 추가한다: 프리렌더한 화면의 스타일이 공지가 들어올 자리를 미리 확보할 수 있다({@link PublicPage#withFlag}). 데이터와 표시가
     * 같은 조회에서 나온다.
     *
     * @param page
     *            추가할 페이지
     * @param request
     *            {@code PublicPageProvider}가 받은 요청
     * @param placement
     *            위치
     * @throws InvalidInputException
     *             사이트 화면이 그리지 않는 위치일 때
     */
    @Transactional(readOnly = true)
    public PublicPage addTo(PublicPage page, PublicPageRequest request, PopupZonePlacement placement) {
        List<PopupZoneCard> notices = active(request.locale(), placement);
        PublicPage added = page.withData(request.apiUrl(PUBLIC_API, "placement", placement.name()), notices);
        return notices.isEmpty()
                ? added
                : added.withFlag("popup-zone-" + placement.name()
                        .toLowerCase(Locale.ROOT));
    }

    // ---- 관리용 ----

    /** 사이트 화면이 그리는 위치. 관리자는 이 가운데서 고른다. */
    public List<PopupZonePlacement> placements() {
        return placements;
    }

    /**
     * 관리자 목록: 휴지통에 없는 공지 전부(예정, 게시 중, 종료), 순서대로.
     */
    @Transactional(readOnly = true)
    public List<PopupZoneItemView> findAll() {
        return repository.findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .map(this::view)
                .toList();
    }

    /**
     * 공지 하나.
     *
     * @throws NotFoundException
     *             없는 공지
     */
    @Transactional(readOnly = true)
    public PopupZoneItemView get(long id) {
        return view(require(id));
    }

    /**
     * 등록. 새 공지는 목록의 맨 끝에 둔다.
     */
    @Transactional
    public PopupZoneItemView create(AdminPrincipal admin, PopupZoneItemRequest request) {
        requirePlacement(request.placement());
        requirePeriod(request);
        String href = normalizeHref(request.href());
        int last = repository.findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .mapToInt(PopupZoneItemEntity::getSortOrder)
                .max()
                .orElse(-1);
        PopupZoneItemEntity item = new PopupZoneItemEntity(localeOf(request.locale()).toLanguageTag(), request.title()
                .strip(), request.placement(), request.startsAt(), last + 1);
        item.change(request.title()
                .strip(), blankToNull(request.text()), href, request.newWindow(),
                request.placement(), request.startsAt(), request.endsAt());
        item = repository.save(item);
        Owner owner = owner(idOf(item));
        // 공개 상태가 없는 기능: 있으면 공개다. 이미지를 붙이기 전에 알려야 설명 요청 상태의 이미지가 거부된다.
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        saveImage(admin, owner, request.image());
        auditLog.record(AuditEntry.builder(PopupZoneAuditAction.CREATE)
                .target(TYPE, item.getId(), item.getTitle())
                .build());
        repository.flush();
        return view(item);
    }

    /**
     * 수정.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     */
    @Transactional
    public PopupZoneItemView update(AdminPrincipal admin, long id, PopupZoneItemRequest request) {
        PopupZoneItemEntity item = require(id);
        item.beginEdit(request.version());
        requirePlacement(request.placement());
        requirePeriod(request);
        item.change(request.title()
                .strip(), blankToNull(request.text()), normalizeHref(request.href()),
                request.newWindow(), request.placement(), request.startsAt(), request.endsAt());
        saveImage(admin, owner(id), request.image());
        auditLog.record(AuditEntry.builder(PopupZoneAuditAction.UPDATE)
                .target(TYPE, id, item.getTitle())
                .build());
        repository.flush();
        return view(item);
    }

    /**
     * 순서 바꾸기. 목록이 지금의 공지와 맞지 않으면(그사이 누가 더하거나 지웠으면) 거부된다.
     */
    @Transactional
    public List<PopupZoneItemView> reorder(List<Long> ids) {
        Reorder.apply(repository.findAll(), ids);
        auditLog.record(AuditEntry.builder(PopupZoneAuditAction.REORDER)
                .target(TYPE, null)
                .detail("ids", ids)
                .build());
        repository.flush();
        return findAll();
    }

    /**
     * 삭제: 휴지통으로 옮긴다. 복구와 영구 삭제는 코어의 휴지통 화면이 한다.
     */
    @Transactional
    public void delete(long id) {
        trash.moveToTrash(require(id));
    }

    private void saveImage(AdminPrincipal admin, Owner owner, @Nullable ImageDescriptionRequest image) {
        images.save(admin, owner, IMAGE_ROLE, "image", image == null ? List.of() : List.of(image));
    }

    private PopupZoneCard card(PopupZoneItemEntity item) {
        long id = idOf(item);
        List<PublicImage> linked = files.publicImages(owner(id), IMAGE_ROLE);
        PublicImage image = linked.isEmpty() ? null : linked.get(0);
        return new PopupZoneCard(id, item.getTitle(), image, item.getBodyText(),
                item.getLinkUrl(), item.isNewWindow(), item.getPlacement());
    }

    private PopupZoneItemView view(PopupZoneItemEntity item) {
        long id = idOf(item);
        List<ImageDescriptionView> linked = images.forEdit(owner(id), IMAGE_ROLE);
        return new PopupZoneItemView(id, item.getTitle(), item.getBodyText(), linked.isEmpty() ? null : linked.get(0),
                item.getLinkUrl(), item.isNewWindow(), item.getPlacement(), item.getLocale(),
                item.getStartsAt(),
                item.getEndsAt(), item.stateAt(clock.instant()), placements.contains(item.getPlacement()),
                item.getSortOrder(),
                item.getVersion());
    }

    private PopupZoneItemEntity require(long id) {
        return repository.findById(id)
                .orElseThrow(NotFoundException::new);
    }

    private Locale localeOf(@Nullable String tag) {
        if (tag == null || tag.isBlank()) {
            return locales.defaultLocale();
        }
        return locales.find(tag)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.error.unknown-locale"));
    }

    private void requirePlacement(PopupZonePlacement placement) {
        if (!placements.contains(placement)) {
            throw InvalidInputException.of("placement", "kasl.popupzone.error.placement");
        }
    }

    private static void requirePeriod(PopupZoneItemRequest request) {
        Instant endsAt = request.endsAt();
        if (endsAt != null && !endsAt.isAfter(request.startsAt())) {
            throw InvalidInputException.of("endsAt", "kasl.popupzone.error.period");
        }
    }

    /**
     * 누르면 갈 주소를 검사한다. 사이트 안의 경로나 {@code https://} 주소만 받는다. {@code javascript:} 같은 주소가 공개 화면의 링크로 나가지 않게 한다.
     */
    static @Nullable String normalizeHref(@Nullable String href) {
        String value = blankToNull(href);
        if (value == null) {
            return null;
        }
        boolean hasForbiddenCharacter = value.chars()
                .anyMatch(character -> character <= ' ' || character == '\\' || character == '"' || character == '<'
                        || character == '>');
        if (value.length() > MAX_HREF_LENGTH || hasForbiddenCharacter) {
            throw InvalidInputException.of("href", "kasl.popupzone.error.href");
        }
        if (value.startsWith("/") && !value.startsWith("//")) {
            return value;
        }
        try {
            URI uri = new URI(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null) {
                return value;
            }
        } catch (URISyntaxException e) {
            // 아래에서 거부한다.
        }
        throw InvalidInputException.of("href", "kasl.popupzone.error.href");
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private static long idOf(PopupZoneItemEntity item) {
        Long id = item.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 공지입니다");
        }
        return id;
    }

    private static Owner owner(long id) {
        return Owner.of(TYPE, id);
    }
}
