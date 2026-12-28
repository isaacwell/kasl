package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 순서 바꾸기.
 */
class ReorderTest {

    private static final class Item implements Sortable {

        private final long id;

        private int sortOrder;

        private Item(long id, int sortOrder) {
            this.id = id;
            this.sortOrder = sortOrder;
        }

        @Override
        public @Nullable Long getId() {
            return id;
        }

        @Override
        public int getSortOrder() {
            return sortOrder;
        }

        @Override
        public void changeSortOrder(int newSortOrder) {
            this.sortOrder = newSortOrder;
        }
    }

    private static List<Item> createItems() {
        return List.of(new Item(10, 0), new Item(20, 1), new Item(30, 2));
    }

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("id 목록의 순서대로 0부터 다시 매긴다")
        void apply_permutation_renumbersFromZero() {
            // Given
            List<Item> items = createItems();

            // When
            Reorder.apply(items, List.of(30L, 10L, 20L));

            // Then
            assertThat(items).extracting(Item::getSortOrder)
                    .containsExactly(1, 2, 0);
        }

        @Test
        @DisplayName("항목이 빠진 목록은 거부한다")
        void apply_missingId_isRejected() {
            // Given
            List<Item> items = createItems();

            // When, Then
            assertThatThrownBy(() -> Reorder.apply(items, List.of(30L, 10L))).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("같은 id가 두 번 있는 목록은 거부한다")
        void apply_duplicateId_isRejected() {
            // Given
            List<Item> items = createItems();

            // When, Then
            assertThatThrownBy(() -> Reorder.apply(items, List.of(30L, 10L, 10L)))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("모르는 id가 있는 목록은 거부한다")
        void apply_unknownId_isRejected() {
            // Given
            List<Item> items = createItems();

            // When, Then
            assertThatThrownBy(() -> Reorder.apply(items, List.of(30L, 10L, 99L)))
                    .isInstanceOf(InvalidInputException.class);
        }
    }
}
