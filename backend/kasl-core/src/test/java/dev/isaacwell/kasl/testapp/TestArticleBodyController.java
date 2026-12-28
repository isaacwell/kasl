package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.publishing.TestArticle;
import dev.isaacwell.kasl.publishing.TestArticleRepository;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트용 글의 본문 저장 API. 기능의 관리 API가 하듯 저장 트랜잭션 안에서 {@link HtmlBodies#save}를 부른다(개인정보 노출 경고). {@link HtmlBodies}는 부를 때 꺼낸다:
 * 시작할 때 만들면 파일 저장소와 이미지 처리기가 먼저 만들어져, 운영 환경 설정 검사의 순서를 보는 테스트({@code KaslApplicationTest})가 다른 오류를 받는다.
 */
@RestController
public class TestArticleBodyController {

    private final TestArticleRepository repository;

    private final ObjectProvider<HtmlBodies> bodies;

    private final TransactionTemplate transaction;

    TestArticleBodyController(TestArticleRepository repository, ObjectProvider<HtmlBodies> bodies,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.bodies = bodies;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @PutMapping("/api/admin/test/articles/{id}/body")
    @RequiresPermission(menu = TestAdminFeatures.MENU, action = PermissionAction.UPDATE)
    Map<String, Long> saveBody(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody BodyRequest body) {
        transaction.executeWithoutResult(status -> {
            TestArticle article = repository.findById(id)
                    .orElseThrow(NotFoundException::new);
            SavedBody saved = bodies.getObject()
                    .save(admin, TestArticles.owner(id), body);
            article.changeBody(saved.html(), saved.sanitizerVersion());
        });
        return Map.of("id", id);
    }
}
