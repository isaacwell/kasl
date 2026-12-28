package org.example.demo.examplepage;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 견본 페이지의 조회.
 */
public interface ExamplePageRepository extends JpaRepository<ExamplePage, Long> {

    Optional<ExamplePage> findByLocale(String locale);
}
