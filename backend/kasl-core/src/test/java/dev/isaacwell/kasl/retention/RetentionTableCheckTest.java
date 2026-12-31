package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemEntity;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.TestArticle;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.test.TestHoldSnapshots;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

class RetentionTableCheckTest {

    private static List<String> createCoreTables() {
        List<String> tables = new ArrayList<>();
        for (RetentionTables declaration : RetentionTableCheck.coreDeclarations()) {
            tables.addAll(declaration.tables());
        }
        return tables;
    }

    private static List<String> createActual(String... siteTables) {
        List<String> tables = createCoreTables();
        tables.addAll(List.of(siteTables));
        return tables;
    }

    private static RetentionHoldType createHoldType(String type) {
        return RetentionHoldType.of(type, "site." + type + ".name", HoldTargetReauth.NOT_REQUIRED,
                TestHoldSnapshots.noTargets(),
                TestHoldSnapshots.none());
    }

    private static ContentType<TestArticle> createArticleType() {
        return ContentType.of("test-article", TestArticle.class, "test", "test.article.label", TestArticle::getTitle)
                .publicContent();
    }

    @Nested
    @DisplayName("compare 테스트")
    class CompareTest {

        @Test
        @DisplayName("보류 종류, 콘텐츠 종류(자동), 보류 대상 아님으로 모든 테이블을 선언하면 문제가 없다")
        void compare_allDeclared_noProblems() {
            // Given
            RetentionHoldType counsel = createHoldType("counsel");
            List<RetentionTables> declared = List.of(
                    RetentionTables.heldBy(counsel, "site.counsel", "site.counsel_reply"),
                    RetentionTables.notHeld("예배 시간 설정 값만 있다", "site.service_time"));

            // When
            List<String> problems = RetentionTableCheck.compare(
                    createActual("site.counsel", "site.counsel_reply", "site.service_time", "site.test_article"),
                    declared, List.of(counsel), List.of(createArticleType()));

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("코어 목록의 테이블이 등록된 코어 콘텐츠 종류의 엔티티 테이블이어도 두 번 선언한 것으로 보지 않는다")
        void compare_coreContentTypeTable_notDuplicate() {
            // Given
            ContentType<PopupZoneItemEntity> popupZone = ContentType.of("popup-zone", PopupZoneItemEntity.class,
                    "popup-zone", "kasl.popupzone.label", PopupZoneItemEntity::getTitle)
                    .publicContent();

            // When
            List<String> problems = RetentionTableCheck.compare(createActual(), List.of(), List.of(),
                    List.of(popupZone));

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("선언 없는 사이트 테이블은 테이블 이름과 선언하는 법을 담아 걸린다")
        void compare_undeclaredTable_reportsTableAndHowTo() {
            // Given
            List<String> actual = createActual("site.counsel");

            // When
            List<String> problems = RetentionTableCheck.compare(actual, List.of(), List.of(), List.of());

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("site.counsel", "RetentionTables.heldBy", "RetentionTables.notHeld");
        }

        @Test
        @DisplayName("새 버전의 변경이 적용된 스키마의 선언 없는 테이블만 경고로 나누고, 다른 스키마의 것은 그대로 걸린다")
        void check_newerSchema_separatesOnlyThatSchema() {
            // Given
            List<String> actual = createActual("site.future_note", "kasl.future_table");

            // When
            RetentionTableCheck.Outcome outcome = RetentionTableCheck.check(actual, List.of(), List.of(), List.of(),
                    Map.of(), Set.of("site"));

            // Then
            assertThat(outcome.newerTables()).containsExactly("site.future_note");
            assertThat(outcome.problems()).singleElement()
                    .asString()
                    .contains("kasl.future_table")
                    .doesNotContain("site.future_note");
        }

        @Test
        @DisplayName("새 버전의 스키마여도 선언했지만 없는 테이블과 두 번 선언한 테이블은 그대로 걸린다")
        void check_newerSchemaWithOtherProblems_stillReports() {
            // Given
            List<RetentionTables> declared = List.of(RetentionTables.notHeld("설정 값", "site.missing"),
                    RetentionTables.notHeld("시험", "site.twice"), RetentionTables.notHeld("시험", "site.twice"));

            // When
            RetentionTableCheck.Outcome outcome = RetentionTableCheck.check(createActual("site.twice"), declared,
                    List.of(), List.of(), Map.of(), Set.of("site", "kasl", "kasl_audit", "kasl_retained"));

            // Then
            assertThat(outcome.problems()).hasSize(2)
                    .anySatisfy(problem -> assertThat(problem).contains("site.missing", "DB에 없는"))
                    .anySatisfy(problem -> assertThat(problem).contains("site.twice", "두 번"));
        }

        @Test
        @DisplayName("빈으로 등록하지 않은 보류 종류로 선언하면 걸린다(받기만 하고 지키지 못하는 선언)")
        void compare_unregisteredHoldType_reports() {
            // Given
            RetentionTables declared = RetentionTables.heldBy(createHoldType("counsel"), "site.counsel");

            // When
            List<String> problems = RetentionTableCheck.compare(createActual("site.counsel"), List.of(declared),
                    List.of(), List.of());

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("보류 종류 counsel");
        }

        @Test
        @DisplayName("콘텐츠 종류의 엔티티 테이블을 다시 선언하면 두 번 선언한 것으로 걸린다")
        void compare_contentTableDeclaredAgain_reportsDuplicate() {
            // Given
            RetentionTables declared = RetentionTables.notHeld("시험", "site.test_article");

            // When
            List<String> problems = RetentionTableCheck.compare(createActual("site.test_article"), List.of(declared),
                    List.of(), List.of(createArticleType()));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("site.test_article", "두 번");
        }

        @Test
        @DisplayName("선언했지만 DB에 없는 테이블은 걸린다(이름을 틀리게 적었다)")
        void compare_declaredButMissing_reports() {
            // Given
            RetentionTables declared = RetentionTables.notHeld("설정 값", "site.servce_time");

            // When
            List<String> problems = RetentionTableCheck.compare(createActual(), List.of(declared), List.of(),
                    List.of());

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("site.servce_time", "DB에 없는");
        }

        @Test
        @DisplayName("회원만 보는 글의 테이블 이름이 DB에 없으면 걸린다(틀린 이름이면 코어가 그 글을 막지 못한다)")
        void compare_membersOnlyTableMissing_reports() {
            // Given
            Map<String, String> membersOnly = Map.of("site.membr_post", "member-post");

            // When
            List<String> problems = RetentionTableCheck.compare(createActual(), List.of(), List.of(), List.of(),
                    membersOnly);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("member-post", "site.membr_post", "DB에 없습니다");
        }

        @Test
        @DisplayName("회원만 보는 글의 테이블에 보관 성격 선언이 없으면 그 글을 가리켜 걸린다")
        void compare_membersOnlyTableUndeclared_reports() {
            // Given
            Map<String, String> membersOnly = Map.of("site.member_post", "member-post");

            // When
            List<String> problems = RetentionTableCheck.compare(createActual("site.member_post"), List.of(),
                    List.of(), List.of(), membersOnly);

            // Then
            assertThat(problems).anySatisfy(problem -> assertThat(problem).contains("member-post", "보관 성격 선언이 없습니다"));
        }

        @Test
        @DisplayName("DB에 있고 선언한 회원만 보는 글의 테이블은 문제가 없다")
        void compare_membersOnlyTableDeclared_noProblems() {
            // Given
            RetentionTables declared = RetentionTables.notHeld("시험", "site.member_post");
            Map<String, String> membersOnly = Map.of("site.member_post", "member-post");

            // When
            List<String> problems = RetentionTableCheck.compare(createActual("site.member_post"), List.of(declared),
                    List.of(), List.of(), membersOnly);

            // Then
            assertThat(problems).isEmpty();
        }
    }

    @Nested
    @DisplayName("notHeld 테스트")
    class NotHeldTest {

        @Test
        @DisplayName("보류 대상이 아닌 이유를 비우면 선언을 만들 수 없다")
        void notHeld_blankReason_throws() {
            // When & Then
            assertThatThrownBy(() -> RetentionTables.notHeld(" ", "site.service_time"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("스키마를 붙이지 않은 테이블 이름은 받지 않는다")
        void notHeld_unqualifiedTable_throws() {
            // When & Then
            assertThatThrownBy(() -> RetentionTables.notHeld("설정 값", "service_time"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("findProblems 테스트")
    class FindProblemsTest {

        @Test
        @DisplayName("코어의 스키마 변경만 적용한 DB의 kasl·kasl_audit 테이블은 모두 코어의 선언 목록에 있고, 목록의 테이블은 모두 DB에 있다")
        void findProblems_coreOnlyDatabase_coreListMatches() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();
            database.bootstrap();
            database.migrate(List.of(), MigrationSettings.defaults());
            // 코어의 테스트 자원에 있는 사이트 스키마 변경(테스트용 테이블)은 테스트가 선언한다
            List<RetentionTables> testSite = List.of(
                    RetentionTables.notHeld("시험용 테이블", "site.test_article", "site.test_note",
                            "site.test_member_note", "site.test_member_memo", "site.test_order",
                            "site.test_counsel"));

            // When
            List<String> problems = RetentionTableCheck.findProblems(
                    JdbcClient.create(database.migratorDataSource()), testSite, List.of(), List.of());

            // Then
            assertThat(problems).isEmpty();
        }
    }
}
