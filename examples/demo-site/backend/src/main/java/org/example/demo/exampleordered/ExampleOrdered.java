package org.example.demo.exampleordered;

import dev.isaacwell.kasl.core.BaseEntity;
import dev.isaacwell.kasl.core.Sortable;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;

/**
 * 견본 정렬 항목. 순서는 {@code sort_order}(0부터)이고 {@code Reorder.apply}가 다시 매긴다.
 */
@Entity
@Table(name = "example_ordered")
@SQLRestriction("deleted_at is null")
public class ExampleOrdered extends BaseEntity implements Trashable, Sortable {

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private int sortOrder;

    @Column
    private @Nullable Instant deletedAt;

    @Column
    private @Nullable Long deletedBy;

    /** JPA용. */
    protected ExampleOrdered() {
        this.name = "";
        this.description = "";
    }

    /**
     * @param sortOrder
     *            목록에서의 순서. 새 항목은 맨 끝에 둔다
     */
    public ExampleOrdered(String name, String description, int sortOrder) {
        this.name = name;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public int getSortOrder() {
        return sortOrder;
    }

    public void change(String newName, String newDescription) {
        this.name = newName;
        this.description = newDescription;
    }

    @Override
    public void changeSortOrder(int newSortOrder) {
        this.sortOrder = newSortOrder;
    }

    @Override
    public @Nullable Instant getDeletedAt() {
        return deletedAt;
    }

    @Override
    public void markDeleted(Instant at, @Nullable Long by) {
        this.deletedAt = at;
        this.deletedBy = by;
    }

    public @Nullable Long getDeletedBy() {
        return deletedBy;
    }
}
