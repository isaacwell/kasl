package org.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationReport;
import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 견본의 스키마 변경 등록({@link SampleMigrations}): 견본마다 이름과 이력 테이블이 따로 있고 버전은 {@code V1} 하나다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class SampleMigrationsTest {

    @Autowired
    private PolicyFacts policyFacts;

    @Test
    @DisplayName("견본 다섯 개는 KASL의 모듈이 모두 끝난 뒤 저마다의 이력 테이블로 V1만 적용한다")
    void migrate_emptyDatabase_appliesEachSampleAsV1() {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();

        // When
        MigrationReport report = database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());

        // Then
        assertThat(report.stages()).extracting(MigrationReport.Stage::name, MigrationReport.Stage::historyTable)
                .endsWith(tuple("comment_member", "kasl.schema_history_comment_member"),
                        tuple("example_post", "site.schema_history_example_post"),
                        tuple("example_ordered", "site.schema_history_example_ordered"),
                        tuple("example_page", "site.schema_history_example_page"),
                        tuple("member_post", "site.schema_history_member_post"),
                        tuple("sample_order", "site.schema_history_sample_order"));
        List<String> scripts = JdbcClient.create(database.appDataSource())
                .sql("""
                        SELECT script FROM site.schema_history_example_post WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_example_ordered WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_example_page WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_member_post WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_sample_order WHERE version <> '0'
                        """)
                .query((result, rowNumber) -> result.getString("script"))
                .list();
        assertThat(scripts).containsExactlyInAnyOrder("V1__example_post.sql", "V1__example_ordered.sql",
                "V1__example_page.sql", "V1__member_post.sql", "V1__sample_order.sql");
    }

    @Test
    // 데모는 AI를 꺼 두었으므로 module.ai도 없다
    @DisplayName("견본은 켠 선택 모듈이 아니므로 처리방침의 사실에 모듈로 나오지 않는다")
    void policyFacts_samplesRegistered_listOnlyKaslModules() {
        assertThat(policyFacts.current()
                .keySet()
                .stream()
                .filter(name -> name.startsWith("module."))).containsExactly("module.board", "module.comment",
                        "module.comment_member", "module.member", "module.moderation");
    }
}
