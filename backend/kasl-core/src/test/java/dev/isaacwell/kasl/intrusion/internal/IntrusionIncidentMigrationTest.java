package dev.isaacwell.kasl.intrusion.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;

class IntrusionIncidentMigrationTest {

    private static final List<String> FILES = List.of("db/kasl/V2__intrusion_incident.sql",
            "db/kasl/V3__intrusion_incident_link_check.sql");

    @Nested
    @DisplayName("V2와 V3 테스트")
    class MigrationTest {

        @Test
        @DisplayName("침해사고 신고를 입력한 유출 사고가 있는 DB에 적용하면 그 값이 그대로 남고 연결은 비어 있다")
        void migrate_existingReports_keepsThem() throws IOException {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();
            database.bootstrap();
            database.migrate(List.of(), MigrationSettings.defaults());
            JdbcClient db = JdbcClient.create(database.migratorDataSource());
            // 이 파일들을 적용하기 전의 모양으로 되돌린다
            db.sql("ALTER TABLE kasl.privacy_incident DROP COLUMN intrusion_incident_id CASCADE")
                    .update();
            db.sql("DROP TABLE kasl.intrusion_incident")
                    .update();
            db.sql("""
                    INSERT INTO kasl.privacy_incident (title, kind, known_at, known_how, affected_groups,
                            sensitive_or_unique, external_intrusion, report_status, intrusion_report_status,
                            intrusion_reported_at, status, created_by_name, created_at)
                    VALUES ('유출', 'BREACH', now(), '경위', '{OTHER}', 'NO', 'YES', 'PENDING', 'REPORTED', now(), 'OPEN',
                            '관리자', now())
                    """)
                    .update();

            // When
            for (String file : FILES) {
                db.sql(new ClassPathResource(file).getContentAsString(StandardCharsets.UTF_8))
                        .update();
            }

            // Then
            assertThat(db.sql("SELECT intrusion_report_status || ' ' || (intrusion_incident_id IS NULL) "
                    + "FROM kasl.privacy_incident")
                    .query(String.class)
                    .single()).isEqualTo("REPORTED true");
        }
    }
}
