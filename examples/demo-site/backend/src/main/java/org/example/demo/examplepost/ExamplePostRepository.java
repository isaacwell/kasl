package org.example.demo.examplepost;

import dev.isaacwell.kasl.publishing.PublishStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostSitemapItem;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 견본 게시물의 조회. 휴지통 글은 엔티티의 {@code @SQLRestriction}이 이미 뺀다. 검색 패턴은 {@code SearchPattern.contains}가 만든 값이다.
 */
public interface ExamplePostRepository extends JpaRepository<ExamplePost, Long> {

    Page<ExamplePost> findByStatusAndLocale(PublishStatus status, String locale, Pageable pageable);

    @Query("""
            SELECT p FROM ExamplePost p
             WHERE p.status = :status AND p.locale = :locale
               AND lower(p.title) LIKE lower(:pattern) ESCAPE '\\'
            """)
    Page<ExamplePost> searchByStatusAndLocale(@Param("status") PublishStatus status, @Param("locale") String locale,
            @Param("pattern") String pattern, Pageable pageable);

    Optional<ExamplePost> findByIdAndStatusAndLocale(Long id, PublishStatus status, String locale);

    @Query("SELECT p FROM ExamplePost p WHERE lower(p.title) LIKE lower(:pattern) ESCAPE '\\'")
    Page<ExamplePost> searchAll(@Param("pattern") String pattern, Pageable pageable);

    /** 관리자 목록의 언어 필터: 그 언어의 글(상태를 가리지 않는다). */
    Page<ExamplePost> findByLocale(String locale, Pageable pageable);

    @Query("SELECT p FROM ExamplePost p WHERE p.locale = :locale AND lower(p.title) LIKE lower(:pattern) ESCAPE '\\'")
    Page<ExamplePost> searchByLocale(@Param("locale") String locale, @Param("pattern") String pattern,
            Pageable pageable);

    /** sitemap에 넣을 그 언어의 공개 글(최근 것부터). 글이 많아도 본문을 읽지 않게 쓰는 값만 읽는다. */
    @Query("""
            SELECT new org.example.demo.examplepost.ExamplePostDtos$ExamplePostSitemapItem(p.id, p.updatedAt,
                                                                                           p.translationGroupId)
              FROM ExamplePost p
             WHERE p.status = :status AND p.locale = :locale
             ORDER BY p.id DESC
            """)
    List<ExamplePostSitemapItem> findSitemapItems(@Param("status") PublishStatus status,
            @Param("locale") String locale, Limit limit);

    /** 같은 번역 묶음의 글. */
    List<ExamplePost> findByTranslationGroupIdAndStatus(UUID translationGroupId, PublishStatus status);
}
