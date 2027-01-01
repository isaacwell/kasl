package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.List;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 주문·결제 테이블의 백업과 복원. 복원하면 이 모듈의 DB만 백업할 때로 돌아가고 결제대행 업체의 결제와 환급, 다시 적용 기록은 그대로 남는다.
 *
 * <p>
 * 사용하는 테스트 클래스에 {@code @ExtendWith(CommerceBackup.class)}를 지정한다. DB를 함께 사용하는 다른 테스트에 백업이 남지 않게 클래스가 끝나면 삭제한다.
 */
final class CommerceBackup implements AfterAllCallback {

    @Override
    public void afterAll(ExtensionContext context) {
        inTransaction(CommerceBackup::drop);
    }

    /** 지금의 상태를 백업한다. 앞의 백업은 없어진다. */
    static void take() {
        TrackedPaymentTasks.awaitIdle();
        inTransaction(jdbc -> {
            drop(jdbc);
            jdbc.sql("CREATE SCHEMA commerce_backup")
                    .update();
            for (String table : tables(jdbc)) {
                // nosemgrep: kasl-sql-string-concat -- DB에서 읽은 테이블 이름이다
                jdbc.sql("CREATE TABLE commerce_backup." + table + " AS TABLE kasl." + table)
                        .update();
            }
        });
    }

    /** 백업한 상태로 되돌린다. 변경을 제한하는 트리거와 외래 키를 적용하지 않고, 번호도 백업할 때부터 다시 부여한다. */
    static void restore() {
        // 복원하기 전에 시작한 일이 복원한 뒤의 데이터를 처리하지 않게 한다
        TrackedPaymentTasks.awaitIdle();
        inTransaction(jdbc -> {
            jdbc.sql("SET LOCAL session_replication_role = replica")
                    .update();
            for (String table : tables(jdbc)) {
                // nosemgrep: kasl-sql-string-concat -- DB에서 읽은 테이블 이름이다
                jdbc.sql("DELETE FROM kasl." + table)
                        .update();
                // nosemgrep: kasl-sql-string-concat -- DB에서 읽은 테이블 이름이다
                jdbc.sql(
                        "INSERT INTO kasl." + table + " OVERRIDING SYSTEM VALUE SELECT * FROM commerce_backup." + table)
                        .update();
            }
            for (String table : identities(jdbc)) {
                // nosemgrep: kasl-sql-string-concat -- DB에서 읽은 테이블 이름이다
                jdbc.sql("SELECT setval(pg_get_serial_sequence('kasl." + table + "', 'id'), coalesce(max(id), 1),"
                        + " max(id) IS NOT NULL) FROM kasl." + table)
                        .query(Long.class)
                        .single();
            }
        });
    }

    private static void drop(JdbcClient jdbc) {
        jdbc.sql("DROP SCHEMA IF EXISTS commerce_backup CASCADE")
                .update();
    }

    private static List<String> tables(JdbcClient jdbc) {
        return jdbc.sql("""
                SELECT table_name FROM information_schema.tables
                 WHERE table_schema = 'kasl' AND table_name LIKE 'commerce\\_%' AND table_type = 'BASE TABLE'
                """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static List<String> identities(JdbcClient jdbc) {
        return jdbc
                .sql("""
                        SELECT table_name FROM information_schema.columns
                         WHERE table_schema = 'kasl' AND table_name LIKE 'commerce\\_%' AND column_name = 'id' AND is_identity = 'YES'
                        """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static void inTransaction(Consumer<JdbcClient> work) {
        DataSource superuser = KaslPostgres.shared()
                .database()
                .superuserDataSource();
        new TransactionTemplate(new DataSourceTransactionManager(superuser)).executeWithoutResult(status -> work.accept(
                JdbcClient.create(superuser)));
    }
}
