package dev.isaacwell.kasl.popupzone.internal;

import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 팝업존 공지의 조회. 휴지통의 공지는 엔티티의 {@code @SQLRestriction}이 이미 뺀다.
 */
public interface PopupZoneItemRepository extends JpaRepository<PopupZoneItemEntity, Long> {

    List<PopupZoneItemEntity> findAllByOrderBySortOrderAscIdAsc();

    /** 그 언어에서 지금 게시 중인 공지(순서대로). */
    @Query("""
            SELECT i FROM PopupZoneItemEntity i
             WHERE i.locale = :locale AND i.startsAt <= :now AND (i.endsAt IS NULL OR i.endsAt > :now)
             ORDER BY i.sortOrder, i.id
            """)
    List<PopupZoneItemEntity> findActive(@Param("locale") String locale, @Param("now") Instant now);

    /** 그 언어와 위치에서 지금 게시 중인 공지(순서대로). */
    @Query("""
            SELECT i FROM PopupZoneItemEntity i
             WHERE i.locale = :locale AND i.placement = :placement
               AND i.startsAt <= :now AND (i.endsAt IS NULL OR i.endsAt > :now)
             ORDER BY i.sortOrder, i.id
            """)
    List<PopupZoneItemEntity> findActive(@Param("locale") String locale,
            @Param("placement") PopupZonePlacement placement, @Param("now") Instant now);
}
