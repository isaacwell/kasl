package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.DataSubjectGroups.GroupField;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 시작할 때의 정보주체 종류 검사. 틀린 파기 확인 SQL은 밤 작업이 제공 기록과 정보주체 요구의 연결을 지우게 하므로 앱이 시작하기 전에 잡는다. 테이블이 비어 있어도 잡아야 한다.
 */
class DataSubjectsVerifyTest {

    private static final String LABEL = "site.counsel.name";

    private final JdbcClient jdbc = TestArticles.db();

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
    }

    private DataSubjectSearch createSearch() {
        return DataSubjectSearch.sql(jdbc, """
                SELECT id, title AS label, created_at AS date FROM site.test_article WHERE id = :id
                """, """
                SELECT id, title AS label, created_at AS date FROM site.test_article WHERE id IN (:ids) ORDER BY id
                """);
    }

    private SubjectExistence createExistence() {
        return SubjectExistence.table(jdbc, "site.test_article");
    }

    private SubjectCount createCount() {
        return SubjectCount.records(jdbc, "SELECT count(*) FROM site.test_article");
    }

    private DataSubjectKind createKind(String type, SubjectExistence existence) {
        return DataSubjectKind.of(type, LABEL, createSearch(), existence, createCount());
    }

    private static DataSubjects createSubjects(DataSubjectKind... kinds) {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage(LABEL, KaslLocales.ADMIN_LOCALE, "상담 신청");
        return new DataSubjects(() -> List.of(kinds), messages);
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("찾기·파기 확인·세기가 모두 맞으면 통과한다")
        void verify_validKinds_passes() {
            // Given
            DataSubjects subjects = createSubjects(createKind("counsel", createExistence()), createKind("applicant",
                    SubjectExistence.sql(jdbc, "SELECT id FROM site.test_article WHERE id IN (:ids)")));

            // When, Then
            assertThatCode(subjects::verify).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("같은 이름의 종류가 둘이면 거부하고 이름을 알린다")
        void verify_duplicateType_throws() {
            // Given
            DataSubjects subjects = createSubjects(createKind("member", createExistence()), createKind("member",
                    createExistence()));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("두 번 등록됐습니다: member");
        }

        @Test
        @DisplayName("표시 이름의 문구가 없으면 거부하고 메시지 키를 알린다")
        void verify_missingLabel_throws() {
            // Given
            DataSubjects subjects = createSubjects(DataSubjectKind.of("counsel", "site.counsel.nmae", createSearch(),
                    createExistence(), createCount()));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("counsel")
                    .hasMessageContaining("site.counsel.nmae");
        }

        @Test
        @DisplayName("파기 확인 SQL이 실행되지 않으면 거부하고 종류와 자리를 알린다")
        void verify_brokenExistenceSql_throws() {
            // Given
            DataSubjects subjects = createSubjects(createKind("counsel", SubjectExistence.sql(jdbc,
                    "SELECT id FROM site.no_such_table WHERE id IN (:ids)")));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("counsel의 파기 확인(SubjectExistence)")
                    .hasMessageContaining("no_such_table");
        }

        @Test
        @DisplayName("파기 확인 SQL이 id 대신 수를 세면 빈 테이블에서도 거부한다")
        void verify_existenceSqlCounting_throws() {
            // Given
            DataSubjects subjects = createSubjects(createKind("counsel", SubjectExistence.sql(jdbc,
                    "SELECT count(*) FROM site.test_article WHERE id IN (:ids)")));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("파기 확인(SubjectExistence)");
        }

        @Test
        @DisplayName("파기 확인 SQL의 첫 열이 정수가 아니면 빈 테이블에서도 거부한다")
        void verify_existenceSqlReadingText_throws() {
            // Given
            DataSubjects subjects = createSubjects(createKind("counsel", SubjectExistence.sql(jdbc,
                    "SELECT title, id FROM site.test_article WHERE id IN (:ids)")));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("첫 열은 기록의 id(정수)여야 합니다");
        }

        @Test
        @DisplayName("직접 만든 파기 확인이 없는 번호를 파기됐다고 답하지 않으면 거부한다")
        void verify_existenceNeverMissing_throws() {
            // Given
            DataSubjects subjects = createSubjects(createKind("counsel", ids -> Set.of()));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("파기됐다고 답하지 않았습니다");
        }

        @Test
        @DisplayName("다시 보이기 SQL에 필수 열이 없으면 거부한다")
        void verify_describeSqlWithoutDate_throws() {
            // Given
            DataSubjects subjects = createSubjects(DataSubjectKind.of("counsel", LABEL, DataSubjectSearch.sql(jdbc,
                    "SELECT id, title AS label, created_at AS date FROM site.test_article WHERE id = :id",
                    "SELECT id, title AS label FROM site.test_article WHERE id IN (:ids)"), createExistence(),
                    createCount()));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("다시 보이기 SQL이 읽지 않는 필수 열: date");
        }

        @Test
        @DisplayName("세기 SQL이 실행되지 않으면 거부한다")
        void verify_brokenCountSql_throws() {
            // Given
            DataSubjects subjects = createSubjects(DataSubjectKind.of("counsel", LABEL, createSearch(),
                    createExistence(), SubjectCount.people(jdbc, "SELECT count(*) FROM site.test_article WHERE gone")));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("counsel의 세기(SubjectCount)");
        }

        @Test
        @DisplayName("묶음의 조건 입력란 이름이 겹치면 거부한다")
        void verify_duplicateGroupField_throws() {
            // Given
            DataSubjectGroups groups = new DataSubjectGroups() {

                @Override
                public List<GroupField> fields() {
                    return List.of(GroupField.date("from", LABEL), GroupField.date("from", LABEL));
                }

                @Override
                public List<Long> snapshot(GroupCondition condition, LocalDate asOf) {
                    return List.of();
                }
            };
            DataSubjects subjects = createSubjects(createKind("counsel", createExistence()).withGroups(groups));

            // When, Then
            assertThatThrownBy(subjects::verify).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("입력란의 이름이 겹칩니다: from");
        }
    }

    @Nested
    @DisplayName("SubjectExistence.sql 테스트")
    class ExistenceSqlTest {

        @Test
        @DisplayName("SQL에 :ids가 없으면 만들 수 없다")
        void sql_withoutIds_throws() {
            // When, Then
            assertThatThrownBy(() -> SubjectExistence.sql(jdbc, "SELECT id FROM site.test_article"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(":ids");
        }

        @Test
        @DisplayName("다른 열을 읽어 묻지 않은 번호를 돌려주면 파기됐다고 답하지 않고 실패한다")
        void missing_wrongColumn_throwsInsteadOfReportingMissing() {
            // Given
            SubjectExistence existence = SubjectExistence.sql(jdbc,
                    "SELECT v.id + 100 FROM (VALUES (1), (2)) AS v (id) WHERE v.id IN (:ids)");

            // When, Then
            assertThatThrownBy(() -> existence.missing(List.of(1L, 2L))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("묻지 않은 번호");
        }

        @Test
        @DisplayName("아직 있는 번호를 뺀 나머지를 파기된 것으로 돌려준다")
        void missing_someExist_returnsRest() {
            // Given
            SubjectExistence existence = SubjectExistence.sql(jdbc,
                    "SELECT v.id FROM (VALUES (1), (2)) AS v (id) WHERE v.id IN (:ids)");

            // When
            Set<Long> missing = existence.missing(List.of(1L, 2L, 3L));

            // Then
            assertThat(missing).containsExactly(3L);
        }
    }
}
