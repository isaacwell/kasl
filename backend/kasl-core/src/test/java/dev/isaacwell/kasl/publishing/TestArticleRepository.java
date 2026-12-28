package dev.isaacwell.kasl.publishing;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestArticleRepository extends JpaRepository<TestArticle, Long> {

    List<TestArticle> findByStatusAndLocaleOrderByIdAsc(PublishStatus status, String locale);

    List<TestArticle> findByTranslationGroupIdAndStatus(UUID translationGroupId, PublishStatus status);
}
