package dev.isaacwell.kasl.core;

import org.jspecify.annotations.Nullable;

/**
 * 관리자가 순서를 직접 정하는 엔티티(배너, 교역자, 연혁 등 정렬 목록형). 테이블에 {@code sort_order integer NOT NULL} 열을 두고 목록은 이 값의 오름차순으로 읽는다
 * ({@code docs/recipes/ordered.md}).
 */
public interface Sortable {

    /**
     * 엔티티의 id.
     */
    @Nullable
    Long getId();

    /**
     * 목록에서의 순서(0부터).
     */
    int getSortOrder();

    /**
     * 순서를 바꾼다. {@link Reorder#apply}가 부른다.
     */
    void changeSortOrder(int sortOrder);
}
