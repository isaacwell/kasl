package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.board.BoardDtos.BoardAdminView;
import dev.isaacwell.kasl.board.BoardDtos.BoardCategoryRemovalRequest;
import dev.isaacwell.kasl.board.BoardDtos.BoardCategoryRequest;
import dev.isaacwell.kasl.board.BoardDtos.BoardChoice;
import dev.isaacwell.kasl.board.BoardDtos.BoardRequest;
import dev.isaacwell.kasl.board.BoardDtos.BoardView;
import dev.isaacwell.kasl.board.DeclaredBoards.DeclaredBoard;
import dev.isaacwell.kasl.board.internal.Board;
import dev.isaacwell.kasl.board.internal.BoardAction;
import dev.isaacwell.kasl.board.internal.BoardCategory;
import dev.isaacwell.kasl.board.internal.BoardCategoryPostCount;
import dev.isaacwell.kasl.board.internal.BoardPostCount;
import dev.isaacwell.kasl.board.internal.BoardPostRepository;
import dev.isaacwell.kasl.board.internal.BoardPublicPages;
import dev.isaacwell.kasl.board.internal.BoardRepository;
import dev.isaacwell.kasl.board.internal.BoardViews;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.web.Redirects;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시판의 업무 규칙. 게시판이 무엇무엇인지와 주소·이름·순서는 사이트 설정({@link DeclaredBoards})이 정하고, 관리자는 설명과 분류만
 * 바꾼다({@code docs/recipes/modules.md} "기본 게시판").
 *
 * <p>
 * 설정에서 빠진 게시판은 행과 글을 지우지 않는다. 방문자에게 보이지 않게 하고, 시작 로그와 관리자 화면에 드러낸다. 설정에 다시 적으면 글이 그대로 돌아온다.
 *
 * <p>
 * 설명과 분류 이름은 언어별 값을 갖는다: 기본 언어의 값이 원본이고 다른 언어의 값은 선택이다. 값이 없는 언어는 기본 언어의 값으로 보이고, 응답이 그 글자의 언어를 함께 알려 화면이 {@code lang}을
 * 붙인다.
 */
public class BoardService {

    private static final Logger log = LoggerFactory.getLogger(BoardService.class);

    private final BoardRepository repository;

    private final BoardPostRepository posts;

    private final AuditLog auditLog;

    private final Redirects redirects;

    private final KaslLocales locales;

    private final DeclaredBoards declared;

    private final StoredFiles files;

    BoardService(BoardRepository repository, BoardPostRepository posts, AuditLog auditLog,
            Redirects redirects, KaslLocales locales, DeclaredBoards declared, StoredFiles files) {
        this.declared = declared;
        this.files = files;
        this.redirects = redirects;
        this.repository = repository;
        this.posts = posts;
        this.auditLog = auditLog;
        this.locales = locales;
    }

    // ---- 설정과 맞추기 ----

    /**
     * 게시판의 행을 사이트 설정에 맞춘다. 앱이 요청을 받기 전에 한 번 부른다. 여러 번 불러도 결과가 같다.
     *
     * <ol>
     * <li>옛 주소 이름({@code former-slugs})의 게시판이 있으면 새 이름으로 바꾸고, 옛 주소를 새 주소로 보내는 리다이렉트를 남긴다.
     * <li>설정에 있는데 행이 없는 게시판을 만든다.
     * <li>공개 글의 파일 공개 범위를 맞춘다: 설정에 있는 게시판은 공개, 빠진 게시판은 비공개.
     * <li>설정에서 빠졌는데 글이 남은 게시판을 경고로 알린다. 시작은 막지 않는다: 이전 버전으로 되돌릴 때 사이트가 멈추지 않아야 한다.
     * </ol>
     */
    @Transactional
    public void syncDeclared() {
        for (DeclaredBoard board : declared.all()) {
            for (String former : board.formerSlugs()) {
                if (repository.rename(former, board.slug()) > 0) {
                    redirects.moved(BoardPublicPages.listPath(former), BoardPublicPages.listPath(board.slug()), true,
                            BoardFeature.REDIRECT_SOURCE);
                    log.info("게시판의 주소를 바꾸고 옛 주소를 새 주소로 연결했습니다: {} -> {}", former, board.slug());
                }
            }
            repository.insertIfAbsent(board.slug());
        }
        for (Board board : repository.findAllByOrderByIdAsc()) {
            long id = BoardViews.idOf(board);
            boolean open = declared.contains(board.getSlug());
            OwnerVisibility visibility = open ? OwnerVisibility.PUBLIC : OwnerVisibility.PRIVATE;
            for (Long postId : posts.findPublishedWithOtherFileVisibility(id, visibility.name())) {
                files.setOwnerVisibility(Owner.of(BoardFeature.POST_TYPE, postId), visibility);
            }
            long remaining = open ? 0 : posts.countIncludingTrashed(id);
            if (remaining > 0) {
                log.warn("게시판 {}에 글이 {}건(휴지통 포함) 있지만 kasl.board.boards에 이 게시판이 없어 방문자에게 보이지 않습니다. 다시 공개하려면 설정에 적으세요. "
                        + "주소를 바꾼 것이면 새 게시판의 former-slugs에 {}을(를) 적으세요. 없앤 게시판이면 관리자 화면에서 글을 다른 게시판으로 옮기거나 삭제하세요.",
                        board.getSlug(), remaining, board.getSlug());
            }
        }
    }

    // ---- 공개용 ----

    /**
     * 공개 화면의 게시판 하나(이름, 설명, 분류 목록). 값은 그 언어의 것이고, 없으면 기본 언어의 것이다.
     *
     * @throws NotFoundException
     *             사이트 설정에 그 주소 이름의 게시판이 없을 때
     */
    @Transactional(readOnly = true)
    public BoardView getPublic(String slug, Locale locale) {
        if (!declared.contains(slug)) {
            throw new NotFoundException();
        }
        return BoardView.from(repository.findBySlug(slug)
                .orElseThrow(NotFoundException::new), declared, locale.toLanguageTag(), defaultLocaleTag());
    }

    /**
     * 공개 화면의 게시판 전부(사이트 설정의 순서대로). sitemap에 쓴다. 값은 그 언어의 것이고, 없으면 기본 언어의 것이다.
     */
    @Transactional(readOnly = true)
    public List<BoardView> findAllPublic(Locale locale) {
        String tag = locale.toLanguageTag();
        String defaultLocale = defaultLocaleTag();
        return openBoards()
                .map(board -> BoardView.from(board, declared, tag, defaultLocale))
                .toList();
    }

    // ---- 관리용 ----

    /**
     * 관리자 목록: 사이트 설정에 있는 게시판을 설정의 순서대로, 그 뒤에 설정에서 빠졌지만 글(휴지통 포함)이 남은 게시판을. 분류와 글 수(휴지통 제외)를 함께 준다.
     */
    @Transactional(readOnly = true)
    public List<BoardAdminView> findAll() {
        Map<Long, Long> counts = new HashMap<>();
        for (BoardPostCount count : posts.countByBoard()) {
            counts.put(count.boardId(), count.posts());
        }
        Map<Long, Long> categoryCounts = categoryCounts(posts.countByCategory());
        return adminBoards()
                .map(board -> BoardAdminView.from(board, declared, counts.getOrDefault(board.getId(), 0L),
                        categoryCounts))
                .toList();
    }

    /**
     * 글을 쓰는 화면이 고를 게시판과 분류. 순서와 범위는 {@link #findAll}과 같다.
     *
     * @param locale
     *            관리자 화면의 언어
     */
    @Transactional(readOnly = true)
    public List<BoardChoice> findChoices(Locale locale) {
        String tag = locale.toLanguageTag();
        String defaultLocale = defaultLocaleTag();
        return adminBoards()
                .map(board -> BoardChoice.from(board, declared, tag, defaultLocale))
                .toList();
    }

    /**
     * 관리자 상세(편집 화면에 넣을 값).
     */
    @Transactional(readOnly = true)
    public BoardAdminView get(long id) {
        return view(require(id));
    }

    /**
     * 게시판 수정: 설명과 다른 언어의 설명, 분류 목록. 분류만 바꿔도 게시판의 버전이 오른다(분류는 게시판에 딸린 값이라 동시 수정을 게시판의 버전으로 감지한다).
     *
     * <p>
     * 지우는 분류에 휴지통 밖의 글이 있으면 요청이 그 글을 옮길 곳(다른 분류 또는 분류 없음)을 반드시 밝힌다. 휴지통의 글도 같은 곳으로 옮긴다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws InvalidInputException
     *             글이 있는 분류를 옮길 곳 없이 지울 때, 옮길 곳이 남는 분류가 아닐 때
     */
    @Transactional
    public BoardAdminView update(long id, BoardRequest request) {
        Board board = require(id);
        board.beginEdit(request.version());
        board.changeDescription(descriptionOf(request));
        Map<String, String> descriptions = request.descriptions();
        if (descriptions != null) {
            board.replaceDescriptions(resolveOtherLocales("descriptions", descriptions));
        }
        List<Map<String, Object>> moves = List.of();
        List<BoardCategoryRequest> categories = request.categories();
        if (categories != null) {
            List<BoardCategory> resolved = resolveCategories(board, categories);
            moves = moveRemovedCategoryPosts(board, resolved, request.categoryRemovals());
            board.replaceCategories(resolved);
        }
        AuditEntry.Builder audit = AuditEntry.builder(BoardAction.BOARD_UPDATE)
                .target(BoardFeature.BOARD_TYPE, id, declared.defaultNameOf(board.getSlug()))
                .detail("slug", board.getSlug());
        if (!moves.isEmpty()) {
            audit = audit.detail("categoryMoves", moves);
        }
        auditLog.record(audit.build());
        repository.flush();
        return view(board);
    }

    /** 설정에 있는 게시판의 행(설정의 순서대로). */
    private Stream<Board> openBoards() {
        Map<String, Board> bySlug = new HashMap<>();
        for (Board board : repository.findAllByOrderByIdAsc()) {
            bySlug.put(board.getSlug(), board);
        }
        return declared.slugs()
                .stream()
                .map(bySlug::get)
                .filter(Objects::nonNull);
    }

    private Stream<Board> adminBoards() {
        Stream<Board> closed = repository.findAllByOrderByIdAsc()
                .stream()
                .filter(board -> !declared.contains(board.getSlug())
                        && posts.countIncludingTrashed(BoardViews.idOf(board)) > 0);
        return Stream.concat(openBoards(), closed);
    }

    /**
     * 분류 이름을 비교할 모양: 앞뒤 공백을 떼고, 유니코드 정규화(NFC) 뒤 대소문자를 가리지 않는다. 화면의 검사와 같은 규칙이다.
     */
    static String comparable(String name) {
        return Normalizer.normalize(name.strip(), Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT);
    }

    /**
     * 요청의 분류 목록을 엔티티로 옮긴다: 이미 있던 분류는 이름과 순서를 바꾸고, id가 없는 것은 새로 만든다. 이름은 같은 언어 안에서 겹칠 수 없다.
     */
    private List<BoardCategory> resolveCategories(Board board, List<BoardCategoryRequest> requests) {
        Map<Long, BoardCategory> existing = new HashMap<>();
        for (BoardCategory category : board.getCategories()) {
            Long categoryId = category.getId();
            if (categoryId != null) {
                existing.put(categoryId, category);
            }
        }
        List<BoardCategory> resolved = new ArrayList<>();
        Map<String, Set<String>> namesByLocale = new HashMap<>();
        Set<Long> used = new HashSet<>();
        for (int index = 0; index < requests.size(); index++) {
            BoardCategoryRequest request = requests.get(index);
            String field = "categories[" + index + "]";
            String name = request.name()
                    .strip();
            if (!namesByLocale.computeIfAbsent(defaultLocaleTag(), key -> new HashSet<>())
                    .add(comparable(name))) {
                throw InvalidInputException.of(field + ".name", "kasl.board.error.duplicate-category");
            }
            Map<String, String> names = null;
            Map<String, String> requestedNames = request.names();
            if (requestedNames != null) {
                names = resolveOtherLocales(field + ".names", requestedNames);
                for (Map.Entry<String, String> entry : names.entrySet()) {
                    if (!namesByLocale.computeIfAbsent(entry.getKey(), key -> new HashSet<>())
                            .add(comparable(entry.getValue()))) {
                        throw InvalidInputException.of(field + ".names." + entry.getKey(),
                                "kasl.board.error.duplicate-category");
                    }
                }
            }
            Long categoryId = request.id();
            BoardCategory category;
            if (categoryId == null) {
                category = new BoardCategory(board, name, index);
            } else {
                category = existing.get(categoryId);
                if (category == null || !used.add(categoryId)) {
                    throw InvalidInputException.of(field + ".id", "kasl.board.error.unknown-category");
                }
                category.change(name, index);
            }
            if (names != null) {
                category.replaceNames(names);
            }
            resolved.add(category);
        }
        // 이름을 보내지 않은(그대로 둔) 이미 있는 분류의 다른 언어 이름도 같은 언어 안에서 겹치지 않아야 한다
        for (int index = 0; index < requests.size(); index++) {
            if (requests.get(index)
                    .names() != null) {
                continue;
            }
            for (Map.Entry<String, String> entry : resolved.get(index)
                    .getNames()
                    .entrySet()) {
                if (!namesByLocale.computeIfAbsent(entry.getKey(), key -> new HashSet<>())
                        .add(comparable(entry.getValue()))) {
                    throw InvalidInputException.of("categories[" + index + "].names." + entry.getKey(),
                            "kasl.board.error.duplicate-category");
                }
            }
        }
        return resolved;
    }

    /**
     * 지우는 분류(지금 있지만 새 목록에 없는 분류)의 글을 요청이 고른 곳으로 옮긴다. 휴지통 밖의 글이 있는데 옮길 곳이 없으면 400이다.
     *
     * @return 감사 기록에 남길 옮김 목록(옮긴 글이 있는 것만)
     */
    private List<Map<String, Object>> moveRemovedCategoryPosts(Board board, List<BoardCategory> next,
            @Nullable List<BoardCategoryRemovalRequest> removals) {
        Map<Long, BoardCategory> removed = new LinkedHashMap<>();
        Set<Long> remaining = new HashSet<>();
        for (BoardCategory category : next) {
            Long categoryId = category.getId();
            if (categoryId != null) {
                remaining.add(categoryId);
            }
        }
        for (BoardCategory category : board.getCategories()) {
            Long categoryId = category.getId();
            if (categoryId != null && !remaining.contains(categoryId)) {
                removed.put(categoryId, category);
            }
        }
        Map<Long, @Nullable Long> targets = new HashMap<>();
        List<BoardCategoryRemovalRequest> requested = removals == null ? List.of() : removals;
        for (int index = 0; index < requested.size(); index++) {
            BoardCategoryRemovalRequest removal = requested.get(index);
            String field = "categoryRemovals[" + index + "]";
            if (!removed.containsKey(removal.id()) || targets.containsKey(removal.id())) {
                throw InvalidInputException.of(field + ".id", "kasl.board.error.unknown-category");
            }
            Long moveTo = removal.moveTo();
            if (moveTo != null && !remaining.contains(moveTo)) {
                throw InvalidInputException.of(field + ".moveTo", "kasl.board.error.unknown-category");
            }
            targets.put(removal.id(), moveTo);
        }
        if (removed.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts = categoryCounts(posts.countByCategoryOfBoard(BoardViews.idOf(board)));
        List<Map<String, Object>> moves = new ArrayList<>();
        for (Map.Entry<Long, BoardCategory> entry : removed.entrySet()) {
            long from = entry.getKey();
            if (!targets.containsKey(from)) {
                if (counts.getOrDefault(from, 0L) > 0) {
                    throw InvalidInputException.of("categoryRemovals", "kasl.board.error.category-move-required",
                            entry.getValue()
                                    .getName());
                }
                // 휴지통의 글만 있으면 분류 없음이 된다(참조의 ON DELETE SET NULL)
                continue;
            }
            Long to = targets.get(from);
            int moved = to == null ? posts.clearCategory(from) : posts.moveCategory(from, to);
            if (moved > 0) {
                Map<String, Object> move = new LinkedHashMap<>();
                move.put("from", from);
                move.put("to", to == null ? "none" : to);
                move.put("posts", moved);
                moves.add(move);
            }
        }
        return moves;
    }

    /** 다른 언어의 값(설명, 분류 이름)을 엔티티 값으로 옮긴다. 빈 값은 기본 언어의 값을 따르므로 저장하지 않는다. */
    private Map<String, String> resolveOtherLocales(String field, Map<String, String> requests) {
        Map<String, String> values = new TreeMap<>();
        for (Map.Entry<String, String> entry : requests.entrySet()) {
            String locale = otherLocale(field, entry.getKey());
            String value = blankToNull(entry.getValue());
            if (value != null) {
                values.put(locale, value);
            }
        }
        return values;
    }

    /** 기본 언어가 아닌 켠 언어의 표기(설정에 적은 모양). 아니면 400이다. */
    private String otherLocale(String field, String tag) {
        Locale locale = locales.find(tag)
                .filter(found -> !found.equals(locales.defaultLocale()))
                .orElseThrow(() -> InvalidInputException.of(field, "kasl.error.unknown-locale"));
        return locale.toLanguageTag();
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private static Map<Long, Long> categoryCounts(List<BoardCategoryPostCount> rows) {
        Map<Long, Long> counts = new HashMap<>();
        for (BoardCategoryPostCount count : rows) {
            counts.put(count.categoryId(), count.posts());
        }
        return counts;
    }

    private String defaultLocaleTag() {
        return locales.defaultLocale()
                .toLanguageTag();
    }

    private BoardAdminView view(Board board) {
        long id = BoardViews.idOf(board);
        return BoardAdminView.from(board, declared, posts.countByBoardId(id),
                categoryCounts(posts.countByCategoryOfBoard(id)));
    }

    private Board require(long id) {
        return repository.findById(id)
                .orElseThrow(NotFoundException::new);
    }

    private static String descriptionOf(BoardRequest request) {
        String description = request.description();
        return description == null ? "" : description.strip();
    }
}
