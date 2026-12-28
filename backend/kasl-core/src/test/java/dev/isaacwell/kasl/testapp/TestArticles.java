package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.TestArticle;
import dev.isaacwell.kasl.publishing.TestArticleRepository;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.Locale;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 테스트용 글({@link TestArticle})을 만들고 고치는 도우미. 기능의 서비스가 하듯 트랜잭션 안에서 엔티티를 읽어 고친다.
 */
@Component
public class TestArticles {

    private final TestArticleRepository repository;

    private final TransactionTemplate transactions;

    TestArticles(TestArticleRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** 임시 상태의 글을 만든다. */
    public long create(String title) {
        Long id = repository.save(new TestArticle(title))
                .getId();
        if (id == null) {
            throw new IllegalStateException("id가 없습니다");
        }
        return id;
    }

    /** 그 언어의 임시 글을 만든다. */
    public long create(Locale locale, String title) {
        Long id = repository.save(new TestArticle(locale, title))
                .getId();
        if (id == null) {
            throw new IllegalStateException("id가 없습니다");
        }
        return id;
    }

    /** 트랜잭션 안에서 글을 읽어 넘긴다. 휴지통에 있으면 예외다. */
    public void with(long id, Consumer<TestArticle> action) {
        transactions.executeWithoutResult(status -> action.accept(repository.findById(id)
                .orElseThrow()));
    }

    /** 휴지통에 없는 글인지(기능의 조회에 나오는지). */
    public boolean visible(long id) {
        return repository.findById(id)
                .isPresent();
    }

    public TestArticle get(long id) {
        return repository.findById(id)
                .orElseThrow();
    }

    public static Owner owner(long id) {
        return Owner.of(TestContentFeatures.ARTICLE, id);
    }

    /** DB에 적힌 공개 상태. 휴지통 글도 본다. 행이 없으면 {@code null}. */
    public static @Nullable String statusInDb(long id) {
        return db().sql("SELECT status FROM site.test_article WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    public static int auditCount(String action, long id) {
        return db().sql("""
                SELECT count(*) FROM kasl_audit.audit_log
                WHERE action = :action AND target_type = :type AND target_id = :id
                """)
                .param("action", action)
                .param("type", TestContentFeatures.ARTICLE)
                .param("id", Long.toString(id))
                .query(Integer.class)
                .single();
    }

    public static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    public static void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }
}
