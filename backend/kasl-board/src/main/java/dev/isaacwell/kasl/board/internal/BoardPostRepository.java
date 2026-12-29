package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.board.BoardDtos.BoardPostSitemapItem;
import dev.isaacwell.kasl.publishing.PublishStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 게시글의 조회. 휴지통 글은 엔티티의 {@code @SQLRestriction}이 이미 뺀다. 목록은 조건(게시판, 분류, 검색어)이 선택이라 {@link BoardPostSpecifications}로 만든다.
 */
public interface BoardPostRepository extends JpaRepository<BoardPost, Long>, JpaSpecificationExecutor<BoardPost> {

    @EntityGraph(attributePaths = {"board", "category"})
    Optional<BoardPost> findByIdAndStatusAndLocaleAndBoardSlugIn(Long id, PublishStatus status, String locale,
            Collection<String> boardSlugs);

    /** sitemap에 넣을 그 언어의 공개 글(최근 것부터). 글이 많아도 본문을 읽지 않게 쓰는 값만 읽는다. */
    @Query("""
            SELECT new dev.isaacwell.kasl.board.BoardDtos$BoardPostSitemapItem(p.id, b.slug, p.updatedAt,
                                                                               p.translationGroupId)
              FROM BoardPost p
              JOIN p.board b
             WHERE p.status = :status AND p.locale = :locale AND b.slug IN :boardSlugs
             ORDER BY p.id DESC
            """)
    List<BoardPostSitemapItem> findSitemapItems(@Param("status") PublishStatus status, @Param("locale") String locale,
            @Param("boardSlugs") Collection<String> boardSlugs, Limit limit);

    /** 같은 번역 묶음의 글. */
    @EntityGraph(attributePaths = "board")
    List<BoardPost> findByTranslationGroupIdAndStatusAndBoardSlugIn(UUID translationGroupId, PublishStatus status,
            Collection<String> boardSlugs);

    /** 그 게시판의 글 수(휴지통 제외). */
    long countByBoardId(Long boardId);

    /** 게시판마다의 글 수(휴지통 제외). 글이 없는 게시판은 결과에 없다. */
    @Query("""
            SELECT new dev.isaacwell.kasl.board.internal.BoardPostCount(p.board.id, count(p))
              FROM BoardPost p
             GROUP BY p.board.id
            """)
    List<BoardPostCount> countByBoard();

    /** 분류마다의 글 수(휴지통 제외). 글이 없는 분류는 결과에 없다. */
    @Query("""
            SELECT new dev.isaacwell.kasl.board.internal.BoardCategoryPostCount(p.category.id, count(p))
              FROM BoardPost p
             WHERE p.category IS NOT NULL
             GROUP BY p.category.id
            """)
    List<BoardCategoryPostCount> countByCategory();

    /** 그 게시판의 분류마다의 글 수(휴지통 제외). 글이 없는 분류는 결과에 없다. */
    @Query("""
            SELECT new dev.isaacwell.kasl.board.internal.BoardCategoryPostCount(p.category.id, count(p))
              FROM BoardPost p
             WHERE p.board.id = :boardId AND p.category IS NOT NULL
             GROUP BY p.category.id
            """)
    List<BoardCategoryPostCount> countByCategoryOfBoard(@Param("boardId") long boardId);

    /**
     * 지우는 분류의 글(휴지통의 글 포함)을 다른 분류로 옮긴다. 분류를 지우기 전에 부른다.
     *
     * @return 옮긴 글 수
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE kasl.board_post SET category_id = :to WHERE category_id = :from", nativeQuery = true)
    int moveCategory(@Param("from") long from, @Param("to") long to);

    /**
     * 지우는 분류의 글(휴지통의 글 포함)을 분류 없음으로 둔다. 분류를 지우기 전에 부른다.
     *
     * @return 옮긴 글 수
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE kasl.board_post SET category_id = NULL WHERE category_id = :from", nativeQuery = true)
    int clearCategory(@Param("from") long from);

    /**
     * 그 게시판의 글 수(휴지통의 글 포함). 설정에서 빠진 게시판에 글이 남았는지 확인할 때 쓴다. 휴지통 글은 엔티티 조회에서 빠지므로 SQL로 센다.
     */
    @Query(value = "SELECT count(*) FROM kasl.board_post WHERE board_id = :boardId", nativeQuery = true)
    long countIncludingTrashed(@Param("boardId") long boardId);

    /**
     * 그 게시판의 공개 글(휴지통 제외) 가운데 파일의 공개 범위가 {@code visibility}가 아닌 글의 id.
     */
    @Query(value = """
            SELECT p.id
              FROM kasl.board_post p
              JOIN kasl.file_owner o ON o.owner_type = 'board-post' AND o.owner_id = p.id
             WHERE p.board_id = :boardId AND p.status = 'PUBLISHED' AND p.deleted_at IS NULL
               AND o.visibility <> :visibility
             ORDER BY p.id
            """, nativeQuery = true)
    List<Long> findPublishedWithOtherFileVisibility(@Param("boardId") long boardId,
            @Param("visibility") String visibility);
}
