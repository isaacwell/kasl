package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.retention.internal.RetentionScheduledJobs;
import dev.isaacwell.kasl.retention.internal.RetentionSchedules;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestHoldSnapshots;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.Period;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;

/** 기한 삭제 선언: 기한이 지난 행만 삭제하고, 보류를 지키고, 처리방침에 같은 기간을 표시한다. */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.replay.dir=build/tmp/retention-schedule/${random.uuid}")
@Import(RetentionScheduleTest.CounselConfiguration.class)
class RetentionScheduleTest {

    private static final String REASON = "test.counsel.policy.retention-reason";

    private static final SettingKey<Long> KEEP_DAYS = SettingKey.builder("test.counsel.keep-days", SettingTypes.LONG,
            90L)
            .range(1, 3650)
            .validator(days -> days < 1 ? "test.settings.error.blank" : null)
            .requiresReason()
            .build();

    private static final Instant NOW = Instant.parse("2026-12-10T03:00:00Z");

    @Autowired
    private RetentionSchedules registered;

    @Autowired
    @Qualifier("testCounselHoldType")
    private RetentionHoldType counselType;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private Settings settings;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MessageSource messages;

    @Autowired
    private PolicyFacts facts;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    /** 상담 기능의 선언: 보관 일수를 사이트 설정에서 정한다. */
    @TestConfiguration(proxyBeanMethods = false)
    static class CounselConfiguration {

        @Bean
        RetentionHoldType testCounselHoldType(JdbcClient jdbcClient) {
            return RetentionHoldType.of("test-counsel", "test.counsel.name", HoldTargetReauth.NOT_REQUIRED,
                    RetentionHoldTargetSearch.sql(jdbcClient, "SELECT id, status AS label, created_at AS date "
                            + "FROM site.test_counsel WHERE status ILIKE :pattern ESCAPE '\\' OR id = :id"),
                    TestHoldSnapshots.none());
        }

        @Bean
        RetentionTables testCounselTables(@Qualifier("testCounselHoldType") RetentionHoldType testCounselHoldType) {
            return RetentionTables.heldBy(testCounselHoldType, "site.test_counsel");
        }

        @Bean
        SettingDefinitions testCounselSettings() {
            return () -> List.of(KEEP_DAYS);
        }

        @Bean
        RetentionSchedule testCounselExpiry(@Qualifier("testCounselHoldType") RetentionHoldType testCounselHoldType) {
            return RetentionSchedule.of("test-counsel-expiry", "site.test_counsel", "closed_at")
                    .keepFor(KEEP_DAYS, REASON)
                    .heldBy(testCounselHoldType)
                    .onlyWhere("status = 'CLOSED'")
                    .memberColumn("member_id", "created_at");
        }

        @Bean
        PersonalDataProcessing testCounselProcessing(RetentionSchedule testCounselExpiry) {
            return PersonalDataProcessing.of("test-counsel", ProcessingBasis.CONSENT, ProcessingSubjects.SITE_USERS,
                    MemberNickname.NOT_SHOWN, "test.counsel.policy")
                    .withTables("site.test_counsel")
                    .withRetention(testCounselExpiry);
        }
    }

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/retention-schedule"));
    }

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        TestArticles.db()
                .sql("TRUNCATE site.test_counsel")
                .update();
        settings.invalidate();
        clock.set(NOW);
    }

    private long createCounsel(@Nullable Instant closedAt) {
        return createCounsel(closedAt, "CLOSED", null, null, null);
    }

    private long createCounsel(@Nullable Instant closedAt, String status, @Nullable Long parentId,
            @Nullable Long memberId, @Nullable Instant createdAt) {
        return TestArticles.db()
                .sql("INSERT INTO site.test_counsel (closed_at, status, parent_id, member_id, created_at) "
                        + "VALUES (:closed, :status, :parent, :member, :created) RETURNING id")
                .param("closed", closedAt == null ? null : Timestamp.from(closedAt))
                .param("status", status)
                .param("parent", parentId)
                .param("member", memberId)
                .param("created", createdAt == null ? null : Timestamp.from(createdAt))
                .query(Long.class)
                .single();
    }

    private static List<Long> remaining() {
        return TestArticles.db()
                .sql("SELECT id FROM site.test_counsel ORDER BY id")
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private RetentionSchedules createSchedules(RetentionHolds held, RetentionSchedule... schedules) {
        return new RetentionSchedules(List.of(schedules), held, auditLog, settings, jdbcClient,
                new TransactionTemplate(transactionManager), clock);
    }

    /** 이 번호와 회원 범위가 보류된 것으로 답하는 보류. */
    private static RetentionHolds createHolds(Set<Long> ids, RetentionHolds.MemberScope... scopes) {
        RetentionHolds.Held held = mock(RetentionHolds.Held.class);
        when(held.heldIds("test-counsel")).thenReturn(ids);
        when(held.memberScopes()).thenReturn(List.of(scopes));
        RetentionHolds holds = mock(RetentionHolds.class);
        when(holds.autoDelete(any())).thenAnswer(call -> call.<ToIntFunction<RetentionHolds.Held>>getArgument(0)
                .applyAsInt(held));
        return holds;
    }

    private RetentionSchedule createYearly() {
        return RetentionSchedule.of("test-yearly", "site.test_counsel", "closed_at")
                .keepFor(Period.ofYears(1), REASON)
                .heldBy(counselType);
    }

    private static Instant kst(String localDateTime) {
        return OffsetDateTime.parse(localDateTime + "+09:00")
                .toInstant();
    }

    @Nested
    @DisplayName("purge 테스트")
    class PurgeTest {

        @Test
        @DisplayName("기한이 지났고 조건에 맞는 행만 삭제하고 선언의 이름과 건수를 감사 로그에 남긴다")
        void purge_expiredRows_deletesOnlyThoseAndAudits() {
            // Given
            createCounsel(NOW.minus(Duration.ofDays(91)));
            createCounsel(NOW.minus(Duration.ofDays(90)));
            long recent = createCounsel(NOW.minus(Duration.ofDays(89)));
            long open = createCounsel(NOW.minus(Duration.ofDays(400)), "OPEN", null, null, null);
            long unknown = createCounsel(null);

            // When
            new RetentionScheduledJobs(holds, registered).purgeExpired();

            // Then
            assertThat(remaining()).containsExactly(recent, open, unknown);
            assertThat(TestArticles.db()
                    .sql("SELECT detail->>'schedule' || ' ' || (detail->>'count') FROM kasl_audit.audit_log "
                            + "WHERE action = 'retention.purge'")
                    .query(String.class)
                    .list()).containsExactly("test-counsel-expiry 2");
        }

        @Test
        @DisplayName("보관 기간의 상한은 다음 실행까지 기한을 넘기지 않게 실행 간격만큼 앞당겨 삭제한다")
        void purge_keepFor_deletesBeforeLimit() {
            // Given
            createCounsel(kst("2025-12-10T12:59:00"));
            long later = createCounsel(kst("2025-12-10T13:01:00"));

            // When
            createSchedules(createHolds(Set.of()), createYearly()).purge();

            // Then
            assertThat(remaining()).containsExactly(later);
        }

        @ParameterizedTest(name = "{0}부터 {1} 보존하면 {2}부터 삭제한다")
        @DisplayName("법정 최소 보존 기간은 첫날을 세지 않고 마지막 날이 끝나기 전에는 삭제하지 않는다")
        @CsvSource({
                "2021-12-10T00:00:00, P5Y, 2026-12-11T00:00:00", "2021-12-10T23:59:59, P5Y, 2026-12-11T00:00:00",
                // 해당하는 날이 없는 달과 윤년: 그 달의 말일이 끝나야 한다
                "2026-01-30T10:00:00, P1M, 2026-03-01T00:00:00", "2026-01-31T10:00:00, P1M, 2026-03-01T00:00:00",
                "2024-02-29T10:00:00, P1Y, 2025-03-01T00:00:00", "2027-02-28T10:00:00, P1Y, 2028-03-01T00:00:00",
                "2026-12-31T10:00:00, P1D, 2027-01-02T00:00:00"})
        void purge_keepAtLeast_neverDeletesEarly(String closedAt, Period period, String deletableFrom) {
            // Given
            long id = createCounsel(kst(closedAt));
            RetentionSchedules schedules = createSchedules(createHolds(Set.of()), RetentionSchedule.of("test-law",
                    "site.test_counsel", "closed_at")
                    .keepAtLeast(period, REASON)
                    .heldBy(counselType));

            // When
            clock.set(kst(deletableFrom).minusSeconds(1));
            schedules.purge();
            List<Long> before = remaining();
            clock.set(kst(deletableFrom));
            schedules.purge();

            // Then
            assertThat(before).containsExactly(id);
            assertThat(remaining()).isEmpty();
        }

        @Test
        @DisplayName("보류된 행과, 보류된 회원이 그 기간에 작성한 행은 남긴다. 작성 시각을 모르는 행도 남긴다")
        void purge_held_keepsHeldRows() {
            // Given
            Instant old = NOW.minus(Duration.ofDays(500));
            long held = createCounsel(old);
            long inPeriod = createCounsel(old, "CLOSED", null, 7L, old);
            createCounsel(old, "CLOSED", null, 7L, old.minus(Duration.ofDays(30)));
            long unknown = createCounsel(old, "CLOSED", null, 7L, null);
            createCounsel(old, "CLOSED", null, 8L, old);
            createCounsel(old, "CLOSED", null, null, old);
            RetentionHolds.MemberScope scope = new RetentionHolds.MemberScope(7, old.minus(Duration.ofDays(1)), old
                    .plus(Duration.ofDays(1)));

            // When
            createSchedules(createHolds(Set.of(held), scope), createYearly().memberColumn("member_id", "created_at"))
                    .purge();

            // Then
            assertThat(remaining()).containsExactly(held, inPeriod, unknown);
        }

        @Test
        @DisplayName("딸린 테이블은 보류의 대상 번호가 들어 있는 열로 보류를 확인한다")
        void purge_targetColumn_comparesThatColumn() {
            // Given
            Instant old = NOW.minus(Duration.ofDays(500));
            long child = createCounsel(old, "CLOSED", 990L, null, null);
            createCounsel(old, "CLOSED", 991L, null, null);
            long orphan = createCounsel(old);

            // When
            createSchedules(createHolds(Set.of(990L, orphan)), createYearly().holdTargetColumn("parent_id")).purge();

            // Then
            assertThat(remaining()).containsExactly(child);
        }

        @Test
        @DisplayName("백업에서 복원한 뒤 보류를 다시 등록하는 기간에는 삭제하지 않는다")
        void purge_afterRestore_waits() {
            // Given
            long id = createCounsel(NOW.minus(Duration.ofDays(500)));
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));

            // When
            registered.purge();
            List<Long> paused = remaining();
            clock.set(NOW.plus(Duration.ofDays(RestoredHoldGrace.DAYS + 1)));
            registered.purge();

            // Then
            assertThat(paused).containsExactly(id);
            assertThat(remaining()).isEmpty();
        }

        @Test
        @DisplayName("한 묶음보다 많은 행도 모두 삭제하고, 선언 하나가 실패해도 나머지를 실행한 뒤 실패를 알린다")
        void purge_manyRowsAndFailure_continuesAndThrows() {
            // Given
            TestArticles.db()
                    .sql("INSERT INTO site.test_counsel (closed_at) SELECT :closed FROM generate_series(1, 1001)")
                    .param("closed", Timestamp.from(NOW.minus(Duration.ofDays(500))))
                    .update();
            RetentionSchedule broken = createYearly().onlyWhere("missing_column = 1");

            // When & Then
            RetentionSchedule working = RetentionSchedule.of("test-working", "site.test_counsel", "closed_at")
                    .keepFor(Period.ofYears(1), REASON)
                    .heldBy(counselType);
            assertThatThrownBy(() -> createSchedules(createHolds(Set.of()), broken, working).purge())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("test-yearly")
                    .hasMessageNotContaining("test-working");
            assertThat(remaining()).isEmpty();
        }
    }

    @Nested
    @DisplayName("처리방침과 설정 테스트")
    class PolicyTest {

        @Test
        @DisplayName("처리방침의 보유 기간에 지금 보관 기간과 이유가 들어가고, 설정을 변경하면 함께 변경된다")
        void facts_settingChanged_showsCurrentPeriod() {
            // Given
            String before = facts.current()
                    .get("processing.test-counsel.retention");

            // When
            settings.set(KEEP_DAYS, 30L, SettingChange.because("보관 기간 단축"));

            // Then
            assertThat(before).isEqualTo("상담이 끝난 날부터 90일 (보관 이유: 같은 문제로 다시 상담할 때 확인하기 위해)");
            assertThat(facts.current()).containsEntry("processing.test-counsel.retention",
                    "상담이 끝난 날부터 30일 (보관 이유: 같은 문제로 다시 상담할 때 확인하기 위해)");
        }

        @Test
        @DisplayName("보관 기간을 정하는 설정의 안내는 처리방침의 새 버전을 시행하라고 알린다")
        void settings_retentionKey_mentionsPolicy() {
            // Given
            clock.reset();
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            String body = admin.json(admin.get("/api/admin/settings"))
                    .toString();

            // Then
            assertThat(body).contains("상담이 끝난 뒤 보관하는 일수입니다. 변경하면");
        }
    }

    @Nested
    @DisplayName("findProblems 테스트")
    class FindProblemsTest {

        private List<String> problemsOf(RetentionTables tables, RetentionSchedule... schedules) {
            return createSchedules(holds, schedules).findProblems(List.of(tables), messages);
        }

        private RetentionTables createTables() {
            return RetentionTables.heldBy(counselType, "site.test_counsel");
        }

        @Test
        @DisplayName("선언이 DB와 맞으면 문제가 없다")
        void findProblems_valid_isEmpty() {
            // When & Then
            assertThat(problemsOf(createTables(), createYearly().onlyWhere("status LIKE 'CLOS%'"))).isEmpty();
        }

        @Test
        @DisplayName("없는 열, 시각이 아닌 열, 해석할 수 없는 조건, 없는 문구, 중복된 이름을 알린다")
        void findProblems_mismatch_namesEach() {
            // Given
            RetentionSchedule wrongColumn = RetentionSchedule.of("test-column", "site.test_counsel", "status")
                    .keepFor(Period.ofDays(1), "test.counsel.no-such-text")
                    .heldBy(counselType)
                    .memberColumn("no_member", "created_at");

            // When
            List<String> problems = problemsOf(createTables(), wrongColumn, createYearly(), createYearly().onlyWhere(
                    "no_column = 1"));

            // Then
            assertThat(String.join("\n", problems)).contains("test.counsel.no-such-text",
                    "status 열은 timestamp with time zone 형식이어야 합니다", "no_member 열이 없습니다",
                    "이름이 test-yearly인 RetentionSchedule 빈이 둘 이상입니다", "onlyWhere 조건을 DB가 해석하지 못했습니다");
        }

        @Test
        @DisplayName("테이블의 보관 성격 선언이 없거나 보류를 다르게 선언하면 알린다")
        void findProblems_differentHold_namesTable() {
            // Given
            RetentionTables notHeld = RetentionTables.notHeld("시험", "site.test_counsel");
            RetentionSchedule unheld = RetentionSchedule.of("test-unheld", "site.test_counsel", "closed_at")
                    .keepFor(Period.ofDays(1), REASON)
                    .notHeld("시험");

            // When & Then
            assertThat(problemsOf(notHeld, createYearly())).singleElement()
                    .asString()
                    .contains("보류 종류가 테이블 site.test_counsel의 RetentionTables 선언과 다릅니다");
            assertThat(problemsOf(createTables(), unheld)).singleElement()
                    .asString()
                    .contains("보류 대상으로 선언되어 있습니다");
            assertThat(problemsOf(notHeld, unheld)).isEmpty();
            assertThat(problemsOf(RetentionTables.notHeld("시험", "site.other"), createYearly())).singleElement()
                    .asString()
                    .contains("선언되지 않았습니다");
        }

        @Test
        @DisplayName("딸린 테이블에 보류의 대상 열을 지정하지 않으면 알린다")
        void findProblems_childTable_requiresTargetColumn() {
            // Given
            RetentionTables tables = RetentionTables.heldBy(counselType, "site.test_parent", "site.test_counsel");

            // When & Then
            assertThat(problemsOf(tables, createYearly())).singleElement()
                    .asString()
                    .contains("site.test_parent에 딸린 테이블입니다", "holdTargetColumn");
            assertThat(problemsOf(tables, createYearly().holdTargetColumn("parent_id"))).isEmpty();
        }

        @Test
        @DisplayName("보관 기간의 설정이 등록되지 않았으면 알린다")
        void findProblems_unknownSetting_namesKey() {
            // Given
            SettingKey<Long> unknown = SettingKey.builder("test.counsel.unknown", SettingTypes.LONG, 1L)
                    .build();

            // When & Then
            assertThat(problemsOf(createTables(), RetentionSchedule.of("test-setting", "site.test_counsel",
                    "closed_at")
                    .keepFor(unknown, REASON)
                    .heldBy(counselType))).singleElement()
                    .asString()
                    .contains("설정 test.counsel.unknown이(가) 등록되지 않았습니다");
        }
    }

    @Nested
    @DisplayName("긴 글 열의 경고 테스트")
    class TextColumnTest {

        @Test
        @DisplayName("보류 대상이 아닌 테이블의 긴 글 열을 알리고, 이유를 적은 열은 제외한다. 짧은 글과 정해진 값의 열은 알리지 않는다")
        void findTextColumnWarnings_notHeldTable_namesLongColumns() {
            // Given
            RetentionTables plain = RetentionTables.notHeld("시험", "site.test_counsel");

            // When & Then
            assertThat(RetentionTableCheck.findTextColumnWarnings(jdbcClient, List.of(plain))).singleElement()
                    .asString()
                    .contains("site.test_counsel", ": memo, file_name.");
            assertThat(RetentionTableCheck.findTextColumnWarnings(jdbcClient, List.of(plain.withTextColumns(
                    "memo: 관리자가 작성하는 안내", "file_name: 배포한 파일의 이름")))).isEmpty();
            assertThat(RetentionTableCheck.findTextColumnWarnings(jdbcClient, List.of(RetentionTables.heldBy(
                    counselType, "site.test_counsel")))).isEmpty();
        }

        @Test
        @DisplayName("이유가 없는 열 선언은 받지 않는다")
        void withTextColumns_noReason_throws() {
            // Given
            RetentionTables tables = RetentionTables.notHeld("시험", "site.test_counsel");

            // When & Then
            assertThatThrownBy(() -> tables.withTextColumns("memo")).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("보관 기간이 하루보다 짧은 선언은 만들 수 없다")
    void keepFor_zero_throws() {
        // When & Then
        assertThatThrownBy(() -> RetentionSchedule.of("test-zero", "site.test_counsel", "closed_at")
                .keepFor(Period.ZERO, REASON)).isInstanceOf(IllegalArgumentException.class);
    }
}
