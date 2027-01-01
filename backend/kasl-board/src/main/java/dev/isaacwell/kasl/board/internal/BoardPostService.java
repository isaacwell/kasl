package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostAdminDetail;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostAdminItem;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostAttachment;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostDetail;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostRequest;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSitemapItem;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSummary;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostTranslation;
import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.board.BoardPosts;
import dev.isaacwell.kasl.board.DeclaredBoards;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicDocument;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.publishing.AiAssistMarks;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.PublishStatusRequest;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.publishing.TranslationText;
import dev.isaacwell.kasl.trash.Trash;
import dev.isaacwell.kasl.web.Redirects;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시글의 업무 규칙. 공개용 메소드와 관리용 메소드를 함께 둔다. 게시물형 기능의 표준 모양({@code docs/recipes/post.md})에 게시판·분류·상단 고정을 더한 것이다.
 *
 * <p>
 * 공개용 메소드는 사이트 설정에 있는 게시판({@link DeclaredBoards})의, 공개 상태({@code PUBLISHED})이고 요청한 언어인 글만 돌려준다. 임시·예약·숨김·휴지통 글과 설정에서 빠진
 * 게시판의 글은 "없음"이다. 첫 HTML과 sitemap도 이 메소드를 쓴다.
 */
public class BoardPostService implements BoardPosts {

    /** 공개 목록의 순서: 상단 고정 먼저, 그다음 게시 시각의 내림차순. */
    private static final Sort PUBLIC_ORDER = Sort.by(Sort.Order.desc("pinned"), Sort.Order.desc("publishedAt"),
            Sort.Order.desc("id"));

    /** sitemap 한 파일에 넣을 수 있는 주소의 상한. */
    private static final Limit SITEMAP_LIMIT = Limit.of(50_000);

    private static final Sort ADMIN_ORDER = Sort.by(Sort.Order.desc("id"));

    private final BoardPostRepository repository;

    private final BoardRepository boards;

    private final Publishing publishing;

    private final Trash trash;

    private final HtmlBodies bodies;

    private final StoredFiles files;

    private final FileAccess fileAccess;

    private final AuditLog auditLog;

    private final KaslLocales locales;

    private final Redirects redirects;

    private final ObjectProvider<AiAssistMarks> aiMarks;

    private final DeclaredBoards declared;

    public BoardPostService(BoardPostRepository repository, BoardRepository boards, Publishing publishing, Trash trash,
            HtmlBodies bodies, StoredFiles files, FileAccess fileAccess, AuditLog auditLog, KaslLocales locales,
            Redirects redirects, ObjectProvider<AiAssistMarks> aiMarks, DeclaredBoards declared) {
        this.declared = declared;
        this.redirects = redirects;
        this.aiMarks = aiMarks;
        this.repository = repository;
        this.boards = boards;
        this.publishing = publishing;
        this.trash = trash;
        this.bodies = bodies;
        this.files = files;
        this.fileAccess = fileAccess;
        this.auditLog = auditLog;
        this.locales = locales;
    }

    // ---- 공개용 ----

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BoardPostSummary> findPublished(String slug, Locale locale, PageRequestParams page) {
        return findPublished(locale, slug, null, null, page);
    }

    /**
     * 공개 목록: 그 언어의 공개 글을 상단 고정 먼저, 그다음 게시 시각의 내림차순으로. 검색은 제목과 본문의 글자를 본다.
     *
     * @param boardSlug
     *            게시판의 주소 이름. {@code null}이면 모든 게시판(사이트 설정에 있는 것)의 글
     * @param categoryId
     *            분류. {@code null}이면 가리지 않는다
     * @throws NotFoundException
     *             사이트 설정에 그 주소 이름의 게시판이 없을 때
     */
    @Transactional(readOnly = true)
    public PageResponse<BoardPostSummary> findPublished(Locale locale, @Nullable String boardSlug,
            @Nullable Long categoryId, @Nullable String query, PageRequestParams page) {
        if (boardSlug != null && !declared.contains(boardSlug)) {
            throw new NotFoundException();
        }
        List<String> slugs = boardSlug == null ? declared.slugs() : List.of(boardSlug);
        Page<BoardPost> found = repository.findAll(
                BoardPostSpecifications.published(locale.toLanguageTag(), boards.findIdsBySlugIn(slugs), categoryId,
                        SearchPattern.contains(query)
                                .orElse(null)),
                page.toPageable(PUBLIC_ORDER));
        String defaultLocale = defaultLocaleTag();
        return PageResponse.of(found)
                .map(post -> BoardViews.summary(post, defaultLocale));
    }

    /**
     * 공개 상세.
     *
     * @throws NotFoundException
     *             없는 글, 공개가 아닌 글, 다른 언어의 글, 사이트 설정에 없는 게시판의 글
     */
    @Transactional(readOnly = true)
    public BoardPostDetail getPublished(long id, Locale locale) {
        BoardPost post = repository
                .findByIdAndStatusAndLocaleAndBoardSlugIn(id, PublishStatus.PUBLISHED, locale.toLanguageTag(),
                        declared.slugs())
                .orElseThrow(NotFoundException::new);
        Owner owner = owner(id);
        return detail(post, bodies.render(owner, post.getBody(), locale),
                files.publicDocuments(owner, BoardFeature.ATTACHMENT_ROLE));
    }

    /**
     * sitemap에 넣을 그 언어의 공개 글.
     */
    @Transactional(readOnly = true)
    public List<BoardPostSitemapItem> findPublishedForSitemap(Locale locale) {
        return repository.findSitemapItems(PublishStatus.PUBLISHED, locale.toLanguageTag(), declared.slugs(),
                SITEMAP_LIMIT);
    }

    /**
     * 그 글의 공개된 언어판들(자기 자신 포함). 첫 HTML의 {@code hreflang}에 쓴다. 번역 묶음이 없으면 비어 있다.
     */
    @Transactional(readOnly = true)
    public List<BoardPostTranslation> findPublishedTranslations(long id) {
        UUID group = repository.findById(id)
                .map(BoardPost::getTranslationGroupId)
                .orElse(null);
        if (group == null) {
            return List.of();
        }
        return repository
                .findByTranslationGroupIdAndStatusAndBoardSlugIn(group, PublishStatus.PUBLISHED, declared.slugs())
                .stream()
                .map(post -> new BoardPostTranslation(post.getLocale(), post.getBoard()
                        .getSlug(), BoardViews.idOf(post)))
                .toList();
    }

    /**
     * 공개 상태인 글이 방문자에게 보이는지: 글의 게시판이 사이트 설정에 있어야 한다. 콘텐츠 종류의 공개 조건이 부른다.
     */
    @Transactional(readOnly = true)
    public boolean isOpen(long id) {
        return repository.findById(id)
                .map(post -> isOpen(post.getBoard()))
                .orElse(false);
    }

    // ---- 관리용 ----

    /**
     * 관리자 목록: 휴지통에 없는 글 전부(상태와 언어를 가리지 않는다), 최근에 만든 것부터. 검색은 제목을 본다.
     *
     * @param boardId
     *            게시판. {@code null}이면 모든 게시판의 글
     */
    @Transactional(readOnly = true)
    public PageResponse<BoardPostAdminItem> find(@Nullable Long boardId, @Nullable String query,
            PageRequestParams page) {
        return find(boardId, null, query, page);
    }

    /**
     * 관리자 목록을 언어로도 거른다.
     *
     * @param boardId
     *            게시판. {@code null}이면 모든 게시판의 글
     * @param locale
     *            언어(BCP 47). {@code null}이나 빈 값이면 모든 언어. 사이트 언어에서 꺼진 언어도 받는다
     */
    @Transactional(readOnly = true)
    public PageResponse<BoardPostAdminItem> find(@Nullable Long boardId, @Nullable String locale,
            @Nullable String query, PageRequestParams page) {
        Page<BoardPost> found = repository.findAll(BoardPostSpecifications.admin(boardId, KaslLocales.filterTag(
                locale),
                SearchPattern.contains(query)
                        .orElse(null)),
                page.toPageable(ADMIN_ORDER));
        AiAssistMarks marks = aiMarks.getIfAvailable();
        Map<Long, AiAssistKind> assists = marks == null
                ? Map.of()
                : marks.findAll(BoardFeature.POST_TYPE, found.getContent()
                        .stream()
                        .map(BoardViews::idOf)
                        .toList());
        return PageResponse.of(found)
                .map(post -> BoardViews.adminItem(post, declared, assists.get(BoardViews.idOf(post)),
                        defaultLocaleTag()));
    }

    /**
     * 관리자 상세(편집 화면에 넣을 값).
     */
    @Transactional(readOnly = true)
    public BoardPostAdminDetail get(long id) {
        return adminDetail(require(id));
    }

    /**
     * 미리보기: 공개 상세와 같은 모양이되 공개가 아닌 글도 보여 주고, 파일 주소가 서명된 임시 주소다.
     */
    @Transactional(readOnly = true)
    public BoardPostDetail preview(long id) {
        BoardPost post = require(id);
        Owner owner = owner(id);
        Locale locale = Locale.forLanguageTag(post.getLocale());
        return detail(post, bodies.renderPreview(owner, post.getBody(), locale),
                files.previewDocuments(owner, BoardFeature.ATTACHMENT_ROLE));
    }

    /**
     * 등록. 새 글은 임시 상태다. 공개는 {@link #changeStatus}로 한다.
     *
     * @throws InvalidInputException
     *             없는 게시판이거나 사이트 설정에서 빠진 게시판일 때, 분류가 그 게시판의 것이 아닐 때
     */
    @Transactional
    public BoardPostAdminDetail create(AdminPrincipal admin, BoardPostRequest request) {
        Board board = boardOf(request, null);
        BoardPost post = new BoardPost(localeOf(request.locale()), board, request.title());
        post.place(board, categoryOf(board, request.categoryId()));
        post.changePinned(Boolean.TRUE.equals(request.pinned()));
        repository.save(post);
        applyContent(admin, post, request);
        aiMarks.ifAvailable(marks -> marks.claim(owner(BoardViews.idOf(post)), request.aiAssist()));
        auditLog.record(AuditEntry.builder(BoardAction.POST_CREATE)
                .target(BoardFeature.POST_TYPE, post.getId(), post.getTitle())
                .detail("board", board.getSlug())
                .build());
        repository.flush();
        return adminDetail(post);
    }

    /**
     * 수정. 요청의 게시판이 지금과 다르면 글을 그 게시판으로 옮기고, 옛 주소({@code /boards/<옛 게시판>/<id>})를 새 주소로 보내는 리다이렉트 규칙을 같은 트랜잭션에서 남긴다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws InvalidInputException
     *             없는 게시판이거나 사이트 설정에서 빠진 게시판으로 옮길 때, 분류가 그 게시판의 것이 아닐 때
     */
    @Transactional
    public BoardPostAdminDetail update(AdminPrincipal admin, long id, BoardPostRequest request) {
        BoardPost post = require(id);
        post.beginEdit(request.version());
        Board board = boardOf(request, post.getBoard());
        String oldSlug = post.getBoard()
                .getSlug();
        boolean opened = !isOpen(post.getBoard()) && isOpen(board);
        post.place(board, categoryOf(board, request.categoryId()));
        if (!oldSlug.equals(board.getSlug())) {
            redirects.moved(BoardPublicPages.detailPath(oldSlug, id), BoardPublicPages.detailPath(board.getSlug(), id),
                    false, BoardFeature.REDIRECT_SOURCE);
        }
        post.changeTitle(request.title());
        post.changePinned(Boolean.TRUE.equals(request.pinned()));
        applyContent(admin, post, request);
        aiMarks.ifAvailable(marks -> marks.claim(owner(id), request.aiAssist()));
        // 공개 중인 글을 고치면서 설명 없는 이미지가 생기지 않았는지 본다.
        publishing.verify(post);
        if (opened && post.getStatus() == PublishStatus.PUBLISHED) {
            // 설정에서 빠진 게시판에 있던 공개 글이 다시 보인다: 비공개로 두었던 파일도 공개한다
            files.setOwnerVisibility(owner(id), OwnerVisibility.PUBLIC);
        }
        auditLog.record(AuditEntry.builder(BoardAction.POST_UPDATE)
                .target(BoardFeature.POST_TYPE, id, post.getTitle())
                .detail("board", board.getSlug())
                .build());
        repository.flush();
        return adminDetail(post);
    }

    /**
     * 공개 상태 변경(공개, 예약, 숨김, 임시). 설명 없는 이미지 검사, 파일 공개 범위, 감사 기록은 {@code Publishing}이 한다.
     *
     * @throws InvalidInputException
     *             사이트 설정에서 빠진 게시판의 글을 공개하거나 예약할 때
     */
    @Transactional
    public BoardPostAdminDetail changeStatus(long id, PublishStatusRequest request) {
        BoardPost post = require(id);
        if (request.status() == PublishStatus.PUBLISHED || request.status() == PublishStatus.SCHEDULED) {
            requireOpen("status", post.getBoard());
        }
        publishing.apply(post, request);
        repository.flush();
        return adminDetail(post);
    }

    /**
     * 삭제: 휴지통으로 옮긴다. 복구와 영구 삭제는 코어의 휴지통 화면이 한다.
     */
    @Transactional
    public void delete(long id) {
        trash.moveToTrash(require(id));
    }

    // ---- 번역 만들기 ----

    /**
     * 번역할 글자: 제목과 본문.
     */
    @Transactional(readOnly = true)
    public TranslationText translationText(long id) {
        BoardPost post = require(id);
        return new TranslationText(post.getTitle(), post.getBody());
    }

    /**
     * 원문에서 다른 언어의 임시 글을 만든다. 게시판, 분류, 상단 고정, 첨부 문서는 원문을 따른다. 번역 묶음은 코어({@code Translations})가 맞춘다.
     *
     * @return 새 글의 id
     */
    @Transactional
    public long createTranslationDraft(AdminPrincipal admin, long sourceId, Locale target, String title,
            BodyRequest body) {
        BoardPost source = require(sourceId);
        Board board = source.getBoard();
        requireOpen("boardId", board);
        BoardPost post = new BoardPost(target, board, title);
        post.place(board, source.getCategory());
        post.changePinned(source.isPinned());
        repository.save(post);
        Owner owner = owner(BoardViews.idOf(post));
        SavedBody saved = bodies.save(admin, owner, body);
        post.changeBody(saved.html(), saved.sanitizerVersion());
        List<String> attachments = files.links(owner(sourceId), BoardFeature.ATTACHMENT_ROLE)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList();
        fileAccess.requireLinkable(admin, attachments);
        files.link(owner, BoardFeature.ATTACHMENT_ROLE, attachments);
        auditLog.record(AuditEntry.builder(BoardAction.POST_CREATE)
                .target(BoardFeature.POST_TYPE, post.getId(), post.getTitle())
                .detail("board", board.getSlug())
                .detail("translationOf", sourceId)
                .build());
        repository.flush();
        return BoardViews.idOf(post);
    }

    private void applyContent(AdminPrincipal admin, BoardPost post, BoardPostRequest request) {
        Owner owner = owner(BoardViews.idOf(post));
        SavedBody body = bodies.save(admin, owner, request.body());
        post.changeBody(body.html(), body.sanitizerVersion());

        List<String> requested = request.attachmentFileIds();
        List<String> attachments = requested == null ? List.of() : requested;
        List<String> linked = files.links(owner, BoardFeature.ATTACHMENT_ROLE)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList();
        // 새로 붙이는 파일만 확인한다: 자기가 올린 임시 파일이거나, 볼 수 있는 글에 쓰인 파일이어야 한다.
        List<String> added = attachments.stream()
                .filter(fileId -> !linked.contains(fileId))
                .toList();
        fileAccess.requireLinkable(admin, added);
        for (String fileId : added) {
            if (files.find(fileId)
                    .filter(file -> file.kind() == FileKind.DOCUMENT)
                    .isEmpty()) {
                throw InvalidInputException.of("attachmentFileIds", "kasl.files.error.unknown-file");
            }
        }
        files.link(owner, BoardFeature.ATTACHMENT_ROLE, attachments);
    }

    private BoardPostDetail detail(BoardPost post, RenderedHtml renderedHtml,
            List<PublicDocument> attachments) {
        // 게시판·분류 이름은 글의 언어의 값이고, 없으면 기본 언어의 값이다
        String defaultLocale = defaultLocaleTag();
        return new BoardPostDetail(BoardViews.idOf(post), BoardViews.ref(post.getBoard(), declared, post.getLocale()),
                BoardViews.categoryOrNull(post.getCategory(), post.getLocale(), defaultLocale), post.getTitle(),
                post.getLocale(), post.isPinned(), post.getPublishedAt(), renderedHtml, attachments,
                publicLabel(owner(BoardViews.idOf(post))));
    }

    private String defaultLocaleTag() {
        return locales.defaultLocale()
                .toLanguageTag();
    }

    private BoardPostAdminDetail adminDetail(BoardPost post) {
        long id = BoardViews.idOf(post);
        Owner owner = owner(id);
        List<BoardPostAttachment> attachments = new ArrayList<>();
        for (FileLink link : files.links(owner, BoardFeature.ATTACHMENT_ROLE)) {
            attachments.add(new BoardPostAttachment(link.file()
                    .id(),
                    link.file()
                            .originalName(),
                    link.file()
                            .sizeBytes()));
        }
        BoardCategory category = post.getCategory();
        return new BoardPostAdminDetail(id, BoardViews.idOf(post.getBoard()),
                category == null ? null : category.getId(),
                post.getTitle(), post.isPinned(), post.getLocale(), post.getStatus(), post.getPublishedAt(),
                post.getScheduledAt(), bodies.forEdit(owner, post.getBody()), attachments,
                publishing.missingDescriptions(post), BoardViews.updatedAtOf(post), post.getVersion(),
                aiMarks.stream()
                        .map(marks -> marks.find(owner))
                        .flatMap(Optional::stream)
                        .findFirst()
                        .orElse(null));
    }

    private @Nullable AiAssistKind publicLabel(Owner owner) {
        return aiMarks.stream()
                .map(marks -> marks.publicLabel(owner))
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(null);
    }

    /**
     * 요청의 게시판을 찾는다. 사이트 설정에서 빠진 게시판은 글이 이미 거기 있을 때만 받는다.
     */
    private Board boardOf(BoardPostRequest request, @Nullable Board current) {
        Board board = boards.findById(request.boardId())
                .orElseThrow(() -> InvalidInputException.of("boardId", "kasl.board.error.unknown-board"));
        boolean staying = current != null && BoardViews.idOf(current) == BoardViews.idOf(board);
        if (!staying && !isOpen(board)) {
            throw InvalidInputException.of("boardId", "kasl.board.error.board-not-open");
        }
        return board;
    }

    private boolean isOpen(Board board) {
        return declared.contains(board.getSlug());
    }

    private void requireOpen(String field, Board board) {
        if (!isOpen(board)) {
            throw InvalidInputException.of(field, "kasl.board.error.board-not-open");
        }
    }

    /** 요청의 분류를 찾는다. 그 게시판의 분류가 아니면 거부한다. */
    private static @Nullable BoardCategory categoryOf(Board board, @Nullable Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        for (BoardCategory category : board.getCategories()) {
            if (categoryId.equals(category.getId())) {
                return category;
            }
        }
        throw InvalidInputException.of("categoryId", "kasl.board.error.category-not-in-board");
    }

    private BoardPost require(long id) {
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

    private static Owner owner(long id) {
        return Owner.of(BoardFeature.POST_TYPE, id);
    }
}
