package org.example.demo.exampleordered;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 견본 정렬 항목의 조회. 휴지통 항목은 엔티티의 {@code @SQLRestriction}이 이미 뺀다.
 */
public interface ExampleOrderedRepository extends JpaRepository<ExampleOrdered, Long> {

    List<ExampleOrdered> findAllByOrderBySortOrderAscIdAsc();
}
