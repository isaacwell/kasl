package dev.isaacwell.kasl.board.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 게시판의 조회. 게시판은 개수가 적어 목록을 나누지 않는다.
 */
public interface BoardRepository extends JpaRepository<Board, Long> {

    Optional<Board> findBySlug(String slug);

    /** 그 주소 이름들의 게시판 id. 행이 없는 이름은 결과에 없다. */
    @Query("SELECT b.id FROM Board b WHERE b.slug IN :slugs")
    List<Long> findIdsBySlugIn(@Param("slugs") Collection<String> slugs);

    /** 게시판의 행 전부(분류 포함). 순서는 사이트 설정이 정한다. */
    @EntityGraph(attributePaths = "categories")
    List<Board> findAllByOrderByIdAsc();

    /**
     * 그 주소 이름의 게시판이 없으면 만든다. 인스턴스 여럿이 함께 시작해도 하나만 생긴다.
     *
     * @return 만든 행의 수
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO kasl.board (created_at, updated_at, version, slug, description)
            VALUES (now(), now(), 0, :slug, '')
            ON CONFLICT (slug) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("slug") String slug);

    /**
     * 게시판의 주소 이름을 바꾼다. 새 이름의 게시판이 이미 있으면 바꾸지 않는다.
     *
     * @return 바꾼 행의 수
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE kasl.board SET slug = :to, updated_at = now(), version = version + 1
             WHERE slug = :from AND NOT EXISTS (SELECT 1 FROM kasl.board WHERE slug = :to)
            """, nativeQuery = true)
    int rename(@Param("from") String from, @Param("to") String to);
}
