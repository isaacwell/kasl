package dev.isaacwell.kasl.board;

import dev.isaacwell.kasl.board.DeclaredBoards.BoardName;
import dev.isaacwell.kasl.board.internal.Board;
import dev.isaacwell.kasl.board.internal.BoardCategory;
import dev.isaacwell.kasl.board.internal.BoardViews;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.BodyView;
import dev.isaacwell.kasl.files.PublicDocument;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.publishing.AiAssistClaim;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import dev.isaacwell.kasl.publishing.PublishStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 기본 게시판의 요청과 응답. 요청 본문의 이름은 {@code Request}로 끝내고, 이름이 코어의 API 타입과 겹치지 않게 모두 {@code Board}로 시작한다.
 */
public final class BoardDtos {

    private BoardDtos() {
    }

    // ---- 게시판 ----

    /**
     * 게시판의 분류 하나(수정 요청).
     *
     * @param id
     *            이미 있는 분류의 id. 없으면 새 분류다
     * @param name
     *            기본 언어의 분류 이름(필수)
     * @param names
     *            다른 언어의 분류 이름(언어 표기 → 이름). 비운 언어는 기본 언어의 이름으로 보인다. 보내지 않으면 새 분류는 없음, 이미 있는 분류는 그대로 둔다
     */
    public record BoardCategoryRequest(@Nullable Long id, @NotBlank @Size(max = 50) String name,
            @Nullable Map<String, @Size(max = 50) String> names) {
    }

    /**
     * 지우는 분류의 글을 옮길 곳.
     *
     * @param id
     *            지우는 분류(이번 요청의 {@code categories}에 없는 이미 있던 분류)
     * @param moveTo
     *            글을 옮길 분류(이번 요청의 {@code categories}에 남는 이미 있던 분류). {@code null}이면 분류 없음이다
     */
    public record BoardCategoryRemovalRequest(@NotNull Long id, @Nullable Long moveTo) {
    }

    /**
     * 게시판 수정 요청: 설명과 분류.
     *
     * @param description
     *            기본 언어의 설명. 보내지 않으면 빈 글자다
     * @param descriptions
     *            다른 언어의 설명(언어 표기 → 설명). 기본 언어가 아닌 켠 언어만 받는다. 보내면 통째로 맞추고(없거나 빈 언어는 지운다), 보내지 않으면 그대로 둔다
     * @param categories
     *            분류 목록. 목록의 순서가 분류의 순서다. 이 목록에 통째로 맞춘다(목록에 없는 분류는 지워진다). 보내지 않으면 그대로 둔다
     * @param categoryRemovals
     *            지우는 분류의 글을 옮길 곳. 휴지통 밖의 글이 있는 분류를 지우면 반드시 적는다(없으면 400). 글이 없는 분류는 적지 않아도 된다
     * @param version
     *            화면이 읽은 게시판의 버전
     */
    public record BoardRequest(@Nullable @Size(max = 500) String description,
            @Nullable Map<String, @Size(max = 500) String> descriptions,
            @Nullable @Size(max = 50) List<@NotNull @Valid BoardCategoryRequest> categories,
            @Nullable @Size(max = 50) List<@NotNull @Valid BoardCategoryRemovalRequest> categoryRemovals,
            @NotNull Long version) {
    }

    /**
     * 분류 하나.
     *
     * @param name
     *            요청한 언어의 이름. 그 언어의 이름이 없으면 기본 언어의 이름이다
     * @param locale
     *            {@code name}의 언어(BCP 47). 화면은 요청한 언어와 다르면 그 글자에 {@code lang}을 붙인다(WCAG 3.1.2)
     */
    public record BoardCategoryView(long id, String name, String locale) {

        static List<BoardCategoryView> listOf(Board board, String locale, String defaultLocale) {
            return board.getCategories()
                    .stream()
                    .map(category -> BoardViews.category(category, locale, defaultLocale))
                    .toList();
        }
    }

    /**
     * 관리자 화면의 분류 하나.
     *
     * @param name
     *            기본 언어의 이름
     * @param names
     *            다른 언어의 이름(언어 표기 → 이름). 이름이 없는 언어는 빠져 있다
     * @param postCount
     *            이 분류의 글 수(휴지통의 글은 세지 않는다)
     */
    public record BoardCategoryAdminView(long id, String name, Map<String, String> names, long postCount) {

        static BoardCategoryAdminView from(BoardCategory category, Map<Long, Long> counts) {
            Long id = category.getId();
            if (id == null) {
                throw new IllegalStateException("아직 저장하지 않은 분류입니다");
            }
            return new BoardCategoryAdminView(id, category.getName(), new TreeMap<>(category.getNames()),
                    counts.getOrDefault(id, 0L));
        }
    }

    /**
     * 관리자 화면의 게시판 하나(목록의 한 줄이자 편집 화면에 넣을 값).
     *
     * @param name
     *            사이트 설정에 적은 기본 언어의 이름. 설정에 없는 게시판이면 주소 이름이다
     * @param open
     *            사이트 설정에 있는 게시판인지. 거짓이면 글이 방문자에게 보이지 않는다
     * @param description
     *            기본 언어의 설명
     * @param descriptions
     *            다른 언어의 설명(언어 표기 → 설명). 값이 없는 언어는 빠져 있다
     * @param categories
     *            분류 목록(순서대로)
     * @param postCount
     *            글 수(휴지통의 글은 세지 않는다)
     */
    public record BoardAdminView(long id, String slug, String name, boolean open, String description,
            Map<String, String> descriptions, List<BoardCategoryAdminView> categories, long postCount,
            Instant updatedAt, long version) {

        static BoardAdminView from(Board board, DeclaredBoards declared, long postCount,
                Map<Long, Long> categoryCounts) {
            Instant updatedAt = board.getUpdatedAt();
            if (updatedAt == null) {
                throw new IllegalStateException("아직 저장하지 않은 게시판입니다");
            }
            return new BoardAdminView(BoardViews.idOf(board), board.getSlug(), declared.defaultNameOf(board.getSlug()),
                    declared.contains(board.getSlug()), board.getDescription(),
                    new TreeMap<>(board.getDescriptions()), board.getCategories()
                            .stream()
                            .map(category -> BoardCategoryAdminView.from(category, categoryCounts))
                            .toList(),
                    postCount, updatedAt, board.getVersion());
        }
    }

    /**
     * 글을 쓰는 화면이 고를 게시판과 분류. 이름과 분류는 관리자 화면의 언어의 값이고, 없으면 기본 언어의 값이다.
     *
     * @param open
     *            사이트 설정에 있는 게시판인지. 거짓이면 새 글을 넣거나 글을 공개할 수 없고, 있던 글을 다른 게시판으로 옮길 수만 있다
     */
    public record BoardChoice(long id, String slug, String name, boolean open, List<BoardCategoryView> categories) {

        static BoardChoice from(Board board, DeclaredBoards declared, String locale, String defaultLocale) {
            return new BoardChoice(BoardViews.idOf(board), board.getSlug(), declared.nameOf(board.getSlug(), locale)
                    .text(), declared.contains(board.getSlug()),
                    BoardCategoryView.listOf(board, locale, defaultLocale));
        }
    }

    /**
     * 공개 화면의 게시판 하나: 목록 화면의 제목·설명과 분류 필터에 쓴다. 이름·설명·분류는 요청한 언어의 값이고, 그 언어의 값이 없으면 기본 언어의 값이다.
     *
     * @param nameLocale
     *            {@code name}의 언어(BCP 47). 요청한 언어와 다르면 화면이 {@code lang}을 붙인다
     * @param descriptionLocale
     *            {@code description}의 언어(BCP 47)
     */
    public record BoardView(long id, String slug, String name, String nameLocale, String description,
            String descriptionLocale, List<BoardCategoryView> categories) {

        static BoardView from(Board board, DeclaredBoards declared, String locale, String defaultLocale) {
            BoardName name = declared.nameOf(board.getSlug(), locale);
            String localized = locale.equals(defaultLocale) ? null : board.descriptionIn(locale);
            return new BoardView(BoardViews.idOf(board), board.getSlug(), name.text(), name.locale(),
                    localized == null ? board.getDescription() : localized, localized == null ? defaultLocale : locale,
                    BoardCategoryView.listOf(board, locale, defaultLocale));
        }
    }

    /**
     * 글이 속한 게시판(공개 상세에 싣는 최소한의 값). 이름은 글의 언어의 값이고, 없으면 기본 언어의 값이다.
     *
     * @param nameLocale
     *            {@code name}의 언어(BCP 47)
     */
    public record BoardRef(String slug, String name, String nameLocale) {
    }

    // ---- 게시글 ----

    /**
     * 게시글 등록·수정 요청.
     *
     * @param boardId
     *            글이 속한 게시판. 수정할 때 다른 게시판을 주면 글이 그 게시판으로 옮겨진다
     * @param categoryId
     *            분류. 그 게시판의 분류여야 한다. 보내지 않으면 분류 없음이다
     * @param title
     *            제목
     * @param body
     *            에디터 본문(저장본 HTML과 이미지 설명)
     * @param attachmentFileIds
     *            첨부 문서의 파일 id(순서대로). 보내지 않으면 첨부가 없는 것으로 본다
     * @param pinned
     *            상단 고정. 보내지 않으면 고정하지 않는다
     * @param locale
     *            글의 언어. 등록할 때만 본다(없으면 기본 언어). 만든 뒤에는 바꾸지 않는다
     * @param version
     *            수정할 때 화면이 읽은 글의 버전. 등록할 때는 보지 않는다
     * @param aiAssist
     *            AI 제안을 썼는지 알리는 약속: {@code WRITING}이면 도움 기록을 남기고, {@code NONE}이면 작성 보조 기록을 지우고, 보내지 않으면 기록을 그대로 둔다. AI
     *            모듈이 없는 사이트에서는 아무 일도 없다
     */
    public record BoardPostRequest(@NotNull Long boardId, @Nullable Long categoryId,
            @NotBlank @Size(max = 200) String title, @NotNull @Valid BodyRequest body,
            @Nullable List<@NotBlank @Size(max = 64) String> attachmentFileIds, @Nullable Boolean pinned,
            @Nullable String locale, @Nullable Long version, @Nullable AiAssistClaim aiAssist) {
    }

    /**
     * 관리자 목록의 한 줄. 게시판·분류 이름은 기본 언어의 값이다(관리자 화면).
     *
     * @param boardOpen
     *            사이트 설정에 있는 게시판의 글인지. 거짓이면 공개 상태여도 방문자에게 보이지 않는다
     */
    public record BoardPostAdminItem(long id, long boardId, String boardName, boolean boardOpen,
            @Nullable BoardCategoryView category,
            String title, boolean pinned, String locale, PublishStatus status, @Nullable Instant publishedAt,
            @Nullable Instant scheduledAt, Instant updatedAt, long version, @Nullable AiAssistKind aiAssist) {
    }

    /**
     * 관리자 화면의 첨부 문서 한 줄.
     */
    public record BoardPostAttachment(String fileId, String name, long sizeBytes) {
    }

    /**
     * 관리자 상세(편집 화면에 넣을 값).
     *
     * @param categoryId
     *            분류. 없으면 {@code null}
     * @param body
     *            에디터에 넣을 본문(저장본과 이미지 설명)
     * @param missingDescriptions
     *            설명이 필요한 이미지 수. 0이 아니면 공개할 수 없다
     * @param aiAssist
     *            받은 AI 도움({@code WRITING}·{@code TRANSLATION}). 없으면 {@code null}
     */
    public record BoardPostAdminDetail(long id, long boardId, @Nullable Long categoryId, String title, boolean pinned,
            String locale, PublishStatus status, @Nullable Instant publishedAt, @Nullable Instant scheduledAt,
            BodyView body, List<BoardPostAttachment> attachments, int missingDescriptions, Instant updatedAt,
            long version, @Nullable AiAssistKind aiAssist) {
    }

    /**
     * 공개 목록의 한 줄.
     *
     * @param boardSlug
     *            글이 속한 게시판의 주소 이름. 상세 화면의 주소는 {@code /boards/<boardSlug>/<id>}다
     */
    public record BoardPostSummary(long id, String boardSlug, @Nullable BoardCategoryView category, String title,
            boolean pinned, @Nullable Instant publishedAt) {
    }

    /**
     * 공개 상세. 관리자 미리보기도 같은 모양이다(주소만 서명된 임시 주소).
     *
     * @param renderedHtml
     *            화면에 그대로 넣는 출력본(이미지 주소와 대체 텍스트가 채워져 있다)
     * @param aiAssist
     *            공개 표시: {@code TRANSLATION}이면 "AI 번역"을 표시한다(작성 보조는 사이트가 켠 경우에만 나온다). 표시할 것이 없으면 {@code null}
     */
    public record BoardPostDetail(long id, BoardRef board, @Nullable BoardCategoryView category, String title,
            String locale, boolean pinned, @Nullable Instant publishedAt, RenderedHtml renderedHtml,
            List<PublicDocument> attachments, @Nullable AiAssistKind aiAssist) {
    }

    /**
     * sitemap에 넣을 공개 글 하나.
     *
     * @param translationGroupId
     *            번역 묶음. 번역이 없으면 {@code null}
     */
    public record BoardPostSitemapItem(long id, String boardSlug, @Nullable Instant updatedAt,
            @Nullable UUID translationGroupId) {
    }

    /**
     * 같은 글의 공개된 언어판 하나. 첫 HTML의 {@code hreflang}에 쓴다.
     *
     * @param locale
     *            언어(BCP 47)
     */
    public record BoardPostTranslation(String locale, String boardSlug, long id) {
    }
}
