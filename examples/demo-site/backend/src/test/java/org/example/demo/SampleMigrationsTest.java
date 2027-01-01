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
 * 견본의 스키마 변경 등록({@link SampleMigrations}): 견본마다 이름과 이력 테이블이 따로 있고 버전은 {@code V1}부터다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class SampleMigrationsTest {

    @Autowired
    private PolicyFacts policyFacts;

    @Test
    @DisplayName("견본은 KASL의 모듈이 모두 끝난 뒤 저마다의 이력 테이블에 V1부터 적용한다")
    void migrate_emptyDatabase_appliesEachSampleFromV1() {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();

        // When
        MigrationReport report = database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());

        // Then
        assertThat(report.stages()).extracting(MigrationReport.Stage::name, MigrationReport.Stage::historyTable)
                .endsWith(tuple("commerce_mock", "kasl.schema_history_commerce_mock"),
                        tuple("example_post", "site.schema_history_example_post"),
                        tuple("example_ordered", "site.schema_history_example_ordered"),
                        tuple("example_page", "site.schema_history_example_page"),
                        tuple("member_post", "site.schema_history_member_post"),
                        tuple("sample_order", "site.schema_history_sample_order"),
                        tuple("helpful_vote", "site.schema_history_helpful_vote"),
                        tuple("seminar", "site.schema_history_seminar"),
                        tuple("club_room", "site.schema_history_club_room"),
                        tuple("club_profile", "site.schema_history_club_profile"),
                        tuple("club_grade", "site.schema_history_club_grade"),
                        tuple("partner_visit", "site.schema_history_partner_visit"),
                        tuple("open_post", "site.schema_history_open_post"),
                        tuple("shop", "site.schema_history_shop"));
        List<String> scripts = JdbcClient.create(database.appDataSource())
                .sql("""
                        SELECT script FROM site.schema_history_example_post WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_example_ordered WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_example_page WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_member_post WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_sample_order WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_helpful_vote WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_seminar WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_club_room WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_club_profile WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_club_grade WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_partner_visit WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_open_post WHERE version <> '0'
                        UNION ALL SELECT script FROM site.schema_history_shop WHERE version <> '0'
                        """)
                .query((result, rowNumber) -> result.getString("script"))
                .list();
        assertThat(scripts).containsExactlyInAnyOrder("V1__example_post.sql", "V1__example_ordered.sql",
                "V1__example_page.sql", "V1__member_post.sql", "V2__member_post_author_name.sql",
                "V3__member_post_notice.sql",
                "V1__sample_order.sql", "V2__sample_advertisement.sql", "V1__helpful_vote.sql",
                "V1__seminar.sql", "V1__club_room.sql",
                "V1__club_profile.sql", "V1__club_grade.sql", "V1__partner_visit.sql", "V1__open_post.sql",
                "V1__shop.sql");
    }

    @Test
    // 주문·결제 모듈은 의존성에 있어 테이블을 만들므로 판매하지 않는 구성에서도 사실에 있다. 처리방침의 글은 판매의 선언(sales.*)으로 정해진다
    // 데모는 AI를 꺼 두었으므로 module.ai도 없다
    @DisplayName("견본은 켠 선택 모듈이 아니므로 처리방침의 사실에 모듈로 나오지 않는다")
    void policyFacts_samplesRegistered_listOnlyKaslModules() {
        assertThat(policyFacts.current()
                .keySet()
                .stream()
                .filter(name -> name.startsWith("module."))).containsExactly("module.board", "module.comment",
                        "module.comment_member", "module.commerce", "module.commerce_member", "module.commerce_mock",
                        "module.member", "module.moderation");
    }
}
