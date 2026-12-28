package dev.isaacwell.kasl.trash;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 휴지통을 쓰는 엔티티. 테이블에 {@code deleted_at timestamptz}, {@code deleted_by bigint} 열을 두고, 엔티티에 아래를 붙인다.
 *
 * <pre>
 * &#64;Entity
 * &#64;Table(name = "notice")
 * &#64;SQLRestriction("deleted_at is null")
 * public class Notice extends Publishable implements Trashable {
 * </pre>
 *
 * <p>
 * {@code @SQLRestriction}이 휴지통 글을 모든 조회에서 뺀다. 휴지통 글이 공개 API에 실수로 나오는 일을 원천에서 막는다(kasl-test의 ArchUnit 규칙이 이 애너테이션이 있는지
 * 본다). 휴지통으로 옮기기는 {@link Trash#moveToTrash}로, 복구와 영구 삭제는 코어의 휴지통 화면이 한다.
 */
public interface Trashable {

    /**
     * 글의 id.
     */
    @Nullable
    Long getId();

    /**
     * 휴지통으로 옮긴 시각. 휴지통에 없으면 {@code null}.
     */
    @Nullable
    Instant getDeletedAt();

    /**
     * 휴지통으로 옮겼다고 적는다. {@link Trash#moveToTrash}가 부른다(기능 코드가 직접 부르지 않는다).
     *
     * @param at
     *            옮긴 시각
     * @param by
     *            옮긴 관리자의 id. 시스템 작업이면 {@code null}
     */
    void markDeleted(Instant at, @Nullable Long by);
}
