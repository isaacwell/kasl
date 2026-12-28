package dev.isaacwell.kasl.ai.testposts;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 테스트용 글의 리포지토리.
 */
public interface TestPostRepository extends JpaRepository<TestPost, Long> {
}
