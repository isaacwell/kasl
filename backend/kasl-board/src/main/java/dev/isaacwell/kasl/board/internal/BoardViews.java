package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.board.BoardDtos.BoardCategoryView;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostAdminItem;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSummary;
import dev.isaacwell.kasl.board.BoardDtos.BoardRef;
import dev.isaacwell.kasl.board.DeclaredBoards.BoardName;
import dev.isaacwell.kasl.board.DeclaredBoards;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 게시판·분류·글의 행을 응답으로 바꾼다. 응답 타입은 공개 패키지에 있어 내부 엔티티를 받는 변환을 여기에 둔다.
 */
public final class BoardViews {

    private BoardViews() {
    }

    public static BoardCategoryView category(BoardCategory category, String locale, String defaultLocale) {
        Long id = category.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 분류입니다");
        }
        String localized = locale.equals(defaultLocale) ? null : category.nameIn(locale);
        return localized == null
                ? new BoardCategoryView(id, category.getName(), defaultLocale)
                : new BoardCategoryView(id, localized, locale);
    }

    static @Nullable BoardCategoryView categoryOrNull(@Nullable BoardCategory category, String locale,
            String defaultLocale) {
        return category == null ? null : category(category, locale, defaultLocale);
    }

    static BoardRef ref(Board board, DeclaredBoards declared, String locale) {
        BoardName name = declared.nameOf(board.getSlug(), locale);
        return new BoardRef(board.getSlug(), name.text(), name.locale());
    }

    static BoardPostAdminItem adminItem(BoardPost post, DeclaredBoards declared, @Nullable AiAssistKind aiAssist,
            String defaultLocale) {
        Board board = post.getBoard();
        return new BoardPostAdminItem(idOf(post), idOf(board), declared.defaultNameOf(board.getSlug()),
                declared.contains(board.getSlug()),
                categoryOrNull(post.getCategory(), defaultLocale, defaultLocale), post.getTitle(),
                post.isPinned(),
                post.getLocale(), post.getStatus(), post.getPublishedAt(), post.getScheduledAt(),
                updatedAtOf(post), post.getVersion(), aiAssist);
    }

    static BoardPostSummary summary(BoardPost post, String defaultLocale) {
        return new BoardPostSummary(idOf(post), post.getBoard()
                .getSlug(), categoryOrNull(post.getCategory(), post.getLocale(), defaultLocale),
                post.getTitle(), post.isPinned(), post.getPublishedAt());
    }

    public static long idOf(Board board) {
        Long id = board.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 게시판입니다");
        }
        return id;
    }

    static long idOf(BoardPost post) {
        Long id = post.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 글입니다");
        }
        return id;
    }

    static Instant updatedAtOf(BoardPost post) {
        Instant updatedAt = post.getUpdatedAt();
        if (updatedAt == null) {
            throw new IllegalStateException("아직 저장하지 않은 글입니다");
        }
        return updatedAt;
    }
}
