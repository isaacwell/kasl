package dev.isaacwell.kasl.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.audit.internal.AuditContext;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.security.internal.SecurityAuditAction;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;

@KaslIntegrationTest(classes = TestApplication.class)
class AuditLogTest {

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private TransactionTemplate createTransaction() {
        return new TransactionTemplate(transactionManager);
    }

    private static AuditEntry createEntry(String targetId) {
        return AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                .target("setting", targetId, "표시 이름")
                .detail("before", "a")
                .detail("after", "b")
                .build();
    }

    private AuditRecord findOnly() {
        return auditLog.find(AuditLogQuery.all(), Pageable.unpaged())
                .getContent()
                .get(0);
    }

    static Stream<AuditActor> nonAdminActors() {
        return Stream.of(AuditActor.member(7, null), AuditActor.system(), AuditActor.system("report"));
    }

    static Stream<AuditActionType> securityActions() {
        return Stream.of(AuthAuditAction.LOGIN_FAILURE, AuthAuditAction.RECOVERY_REQUEST_FAILURE,
                AccessAuditAction.BLOCKED, SecurityAuditAction.ENCODED_PATH_REJECTED);
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("트랜잭션이 커밋되면 기록이 남는다")
        void record_transactionCommitted_rowExists() {
            // Given
            AuditEntry entry = createEntry("k1");

            // When
            createTransaction().executeWithoutResult(status -> auditLog.record(entry));

            // Then
            assertThat(auditLog.count(AuditLogQuery.all())).isEqualTo(1);
        }

        @Test
        @DisplayName("작업의 트랜잭션이 롤백되면 같은 트랜잭션에 쓴 기록도 남지 않는다")
        void record_transactionRolledBack_rowDoesNotExist() {
            // Given
            AuditEntry entry = createEntry("k1");

            // When
            createTransaction().executeWithoutResult(status -> {
                auditLog.record(entry);
                status.setRollbackOnly();
            });

            // Then
            assertThat(auditLog.count(AuditLogQuery.all())).isZero();
        }

        @Test
        @DisplayName("정보주체 2천 명의 참조를 이은 긴 기록도 저장하고, 그중 한 명으로 찾는다")
        void record_manySubjects_storesAndFinds() {
            // Given
            Random random = new Random(7);
            List<String> refs = random.longs(2_000, 1, Long.MAX_VALUE)
                    .mapToObj(id -> "member:" + id)
                    .toList();
            AuditEntry entry = AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                    .subjectRef(String.join(",", refs))
                    .build();

            // When
            createTransaction().executeWithoutResult(status -> auditLog.record(entry));

            // Then
            assertThat(auditLog.count(AuditLogQuery.builder()
                    .subjectRef(refs.get(1_000))
                    .build())).isEqualTo(1);
        }

        @Test
        @DisplayName("트랜잭션 밖에서 부르면 기록만 따로 커밋되지 않도록 거부한다")
        void record_withoutTransaction_throws() {
            // Given
            AuditEntry entry = createEntry("k1");

            // When & Then
            assertThatThrownBy(() -> auditLog.record(entry)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("recordInNewTransaction");
        }

        @Test
        @DisplayName("대상, 상세, 작업 코드가 그대로 저장된다")
        void record_entryWithTargetAndDetail_storesFields() {
            // Given
            AuditEntry entry = AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                    .target("setting", 12L, "표시 이름")
                    .subjectRef("member:7")
                    .detail("before", "a")
                    .detail("count", 3)
                    .build();

            // When
            createTransaction().executeWithoutResult(status -> auditLog.record(entry));

            // Then
            AuditRecord found = findOnly();
            assertThat(found)
                    .extracting(AuditRecord::action, AuditRecord::targetType, AuditRecord::targetId,
                            AuditRecord::targetLabel, AuditRecord::subjectRef, record -> record.detail()
                                    .get("before"),
                            record -> record.detail()
                                    .get("count"))
                    .containsExactly("setting.change", "setting", "12", "표시 이름", "member:7", "a", 3);
        }

        @Test
        @DisplayName("웹 요청 밖(예약 작업, 서버 명령)에서 행위자를 적지 않으면 시스템 행위자와 SYSTEM 경로로 남는다")
        void record_noActorOutsideRequest_storesSystemActor() {
            // Given: 통합 테스트는 가짜 요청을 스레드에 걸어 두므로, 요청 밖의 실행을 만들려면 떼어 낸다
            RequestContextHolder.resetRequestAttributes();
            AuditEntry entry = createEntry("k1");

            // When
            createTransaction().executeWithoutResult(status -> auditLog.record(entry));

            // Then
            AuditRecord found = findOnly();
            assertThat(found).extracting(AuditRecord::actorType, AuditRecord::actorId, AuditRecord::channel)
                    .containsExactly(AuditActorType.SYSTEM, null, AuditChannel.SYSTEM);
        }

        @Test
        @DisplayName("공급 인터페이스가 내놓은 행위자, 경로, IP, User-Agent가 기록에 채워진다")
        void record_contextProviderWithAdminRequest_storesActorAndRequestInfo() {
            // Given
            AuditContextProvider provider = () -> new AuditContext(AuditActor.admin(7, "admin1"), AuditChannel.UI,
                    "203.0.113.7", "TestBrowser/1.0");
            AuditLog requestAuditLog = new AuditLog(jdbcClient, transactionManager, provider);

            // When
            createTransaction().executeWithoutResult(status -> requestAuditLog.record(createEntry("k1")));

            // Then
            AuditRecord found = findOnly();
            assertThat(found)
                    .extracting(AuditRecord::actorType, AuditRecord::actorId, AuditRecord::actorName,
                            AuditRecord::channel, AuditRecord::ip, AuditRecord::userAgent)
                    .containsExactly(AuditActorType.ADMIN, 7L, "admin1", AuditChannel.UI, "203.0.113.7",
                            "TestBrowser/1.0");
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.audit.AuditLogTest#nonAdminActors")
        @DisplayName("회원과 비회원이 요청에서 한 일에는 IP와 User-Agent를 남기지 않는다")
        void record_nonAdminRequest_dropsClientInfo(AuditActor actor) {
            // Given
            AuditContextProvider provider = () -> new AuditContext(actor, AuditChannel.UI, "203.0.113.7",
                    "TestBrowser/1.0");
            AuditLog requestAuditLog = new AuditLog(jdbcClient, transactionManager, provider);

            // When
            createTransaction().executeWithoutResult(status -> requestAuditLog.record(createEntry("k1")));

            // Then
            assertThat(findOnly()).extracting(AuditRecord::actorType, AuditRecord::channel, AuditRecord::ip,
                    AuditRecord::userAgent)
                    .containsExactly(actor.type(), AuditChannel.UI, null, null);
        }

        @ParameterizedTest
        @MethodSource("dev.isaacwell.kasl.audit.AuditLogTest#securityActions")
        @DisplayName("관리자 계정에 대한 시도, 차단한 접속, 의심스러운 요청은 누가 한 일인지 몰라도 IP와 User-Agent를 남긴다")
        void record_securityActionByUnknown_keepsClientInfo(AuditActionType action) {
            // Given
            AuditContextProvider provider = () -> new AuditContext(AuditActor.system(), AuditChannel.UI,
                    "203.0.113.7", "TestBrowser/1.0");
            AuditLog requestAuditLog = new AuditLog(jdbcClient, transactionManager, provider);

            // When
            requestAuditLog.recordInNewTransaction(AuditEntry.builder(action)
                    .build());

            // Then
            assertThat(findOnly()).extracting(AuditRecord::ip, AuditRecord::userAgent)
                    .containsExactly("203.0.113.7", "TestBrowser/1.0");
        }

        @Test
        @DisplayName("관리자가 아닌 행위자의 접속지를 남기는 코어의 작업은 관리자 인증, 차단한 접속, 의심스러운 요청뿐이다")
        void keepsClientInfoOfNonAdmins_coreActions_onlySecurity() {
            // Given
            JavaClasses classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                    .importPackages("dev.isaacwell.kasl");

            // When
            List<String> keeping = classes.stream()
                    .filter(type -> type.isAssignableTo(AuditActionType.class) && type.isEnum())
                    .flatMap(type -> Stream.of(type.reflect()
                            .getEnumConstants()))
                    .map(AuditActionType.class::cast)
                    .filter(AuditActionType::keepsClientInfoOfNonAdmins)
                    .filter(action -> !(action instanceof AuthAuditAction))
                    .map(AuditActionType::code)
                    .toList();

            // Then
            assertThat(keeping).containsExactlyInAnyOrder("access.blocked", "security.encoded-path.reject");
        }

        @Test
        @DisplayName("기록 시각은 Clock 빈이 아니라 DB의 현재 시각이다")
        void record_clockMovedToFuture_usesDatabaseTime() {
            // Given
            clock.set(Instant.parse("2099-01-01T00:00:00Z"));

            // When
            createTransaction().executeWithoutResult(status -> auditLog.record(createEntry("k1")));

            // Then
            assertThat(findOnly().occurredAt()).isBefore(Instant.parse("2099-01-01T00:00:00Z"));
        }
    }

    @Nested
    @DisplayName("recordInNewTransaction 테스트")
    class RecordInNewTransactionTest {

        @Test
        @DisplayName("본 작업의 트랜잭션이 롤백되어도 실패 기록은 남는다")
        void recordInNewTransaction_outerTransactionRolledBack_rowExists() {
            // Given
            AuditEntry entry = createEntry("login-failure");

            // When
            createTransaction().executeWithoutResult(status -> {
                auditLog.recordInNewTransaction(entry);
                status.setRollbackOnly();
            });

            // Then
            assertThat(auditLog.count(AuditLogQuery.all())).isEqualTo(1);
        }

        @Test
        @DisplayName("트랜잭션 밖에서 불러도 기록한다")
        void recordInNewTransaction_withoutTransaction_rowExists() {
            // Given
            AuditEntry entry = createEntry("login-failure");

            // When
            auditLog.recordInNewTransaction(entry);

            // Then
            assertThat(auditLog.count(AuditLogQuery.all())).isEqualTo(1);
        }

        @Test
        @DisplayName("기록한 행의 id를 돌려준다")
        void recordInNewTransaction_anyEntry_returnsId() {
            // Given
            AuditEntry entry = createEntry("login-failure");

            // When
            long id = auditLog.recordInNewTransaction(entry);

            // Then
            assertThat(findOnly().id()).isEqualTo(id);
        }
    }

    @Nested
    @DisplayName("find 테스트")
    class FindTest {

        @Test
        @DisplayName("최신 기록부터 쪽 크기만큼 돌려주고 전체 수를 알려 준다")
        void find_pageRequest_returnsNewestFirstWithTotal() {
            // Given
            for (int index = 1; index <= 5; index++) {
                auditLog.recordInNewTransaction(createEntry("k" + index));
            }

            // When
            Page<AuditRecord> page = auditLog.find(AuditLogQuery.all(), PageRequest.of(0, 2));

            // Then
            assertThat(page.getTotalElements()).isEqualTo(5);
            assertThat(page.getContent()).extracting(AuditRecord::targetId)
                    .containsExactly("k5", "k4");
        }

        @Test
        @DisplayName("둘째 쪽은 첫 쪽 다음 기록을 돌려준다")
        void find_secondPage_returnsNextRecords() {
            // Given
            for (int index = 1; index <= 5; index++) {
                auditLog.recordInNewTransaction(createEntry("k" + index));
            }

            // When
            Page<AuditRecord> page = auditLog.find(AuditLogQuery.all(), PageRequest.of(1, 2));

            // Then
            assertThat(page.getContent()).extracting(AuditRecord::targetId)
                    .containsExactly("k3", "k2");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("subjectQueries")
        @DisplayName("정보주체로 찾으면 수를 세는 조회와 목록 조회가 모두 정보주체 인덱스를 쓴다")
        void find_subjectCondition_usesSubjectIndex(String description, AuditLogQuery query) {
            // Given
            createTransaction().executeWithoutResult(status -> auditLog.record(
                    AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                            .subjectRef("member:1,member:2")
                            .build()));

            // When
            Long scans = createTransaction().execute(status -> {
                long before = subjectIndexScans();
                // 행이 적으면 인덱스가 있어도 테이블을 읽으므로 그 길을 막는다. 쓸 수 없는 인덱스면 막아도 쓰지 않는다.
                jdbcClient.sql("SET LOCAL enable_seqscan = off")
                        .update();
                assertThat(auditLog.find(query, PageRequest.of(0, 10))
                        .getTotalElements()).isEqualTo(1);
                return subjectIndexScans() - before;
            });

            // Then
            assertThat(scans).isEqualTo(2);
        }

        /** 이 연결이 정보주체 인덱스를 읽은 횟수. 앞선 트랜잭션의 것이 남아 있을 수 있어 앞뒤의 차이로 본다. */
        private long subjectIndexScans() {
            return jdbcClient.sql("SELECT pg_stat_get_xact_numscans('kasl_audit.audit_log_subject_refs_ix'::regclass)")
                    .query(Long.class)
                    .single();
        }

        static Stream<Arguments> subjectQueries() {
            return Stream.of(arguments("한 명", AuditLogQuery.builder()
                    .subjectRef("member:1")
                    .build()),
                    arguments("여러 명 가운데 하나", AuditLogQuery.builder()
                            .anySubjectRef(List.of("member:2", "member:3"))
                            .build()));
        }

        @Test
        @DisplayName("대상 조건을 주면 그 대상의 기록만 찾는다")
        void find_targetCondition_returnsMatchingOnly() {
            // Given
            auditLog.recordInNewTransaction(createEntry("k1"));
            auditLog.recordInNewTransaction(createEntry("k2"));
            AuditLogQuery query = AuditLogQuery.builder()
                    .target("setting", "k2")
                    .build();

            // When
            Page<AuditRecord> page = auditLog.find(query, Pageable.unpaged());

            // Then
            assertThat(page.getContent()).extracting(AuditRecord::targetId)
                    .containsExactly("k2");
        }

        @Test
        @DisplayName("작업 종류 조건을 주면 그 종류의 기록만 찾는다")
        void find_actionCondition_returnsMatchingOnly() {
            // Given
            auditLog.recordInNewTransaction(createEntry("k1"));
            auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.AUDIT_PURGE)
                    .build());
            AuditLogQuery query = AuditLogQuery.builder()
                    .action(CoreAuditAction.AUDIT_PURGE)
                    .build();

            // When
            Page<AuditRecord> page = auditLog.find(query, Pageable.unpaged());

            // Then
            assertThat(page.getContent()).extracting(AuditRecord::action)
                    .containsExactly("audit.purge");
        }

        @Test
        @DisplayName("행위자, 경로, IP, 정보주체 조건을 함께 주면 모두 맞는 기록만 찾는다")
        void find_actorChannelIpSubjectConditions_returnsMatchingOnly() {
            // Given
            AuditContextProvider provider = () -> new AuditContext(AuditActor.admin(7, "admin1"), AuditChannel.UI,
                    "203.0.113.7", null);
            AuditLog requestAuditLog = new AuditLog(jdbcClient, transactionManager, provider);
            requestAuditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.SETTING_CHANGE)
                    .subjectRef("member:7")
                    .build());
            auditLog.recordInNewTransaction(createEntry("other"));
            AuditLogQuery query = AuditLogQuery.builder()
                    .actor(AuditActorType.ADMIN, 7L)
                    .channel(AuditChannel.UI)
                    .ip("203.0.113.7")
                    .subjectRef("member:7")
                    .build();

            // When
            long count = auditLog.count(query);

            // Then
            assertThat(count).isEqualTo(1);
        }

        @Test
        @DisplayName("기간 조건의 끝 시각보다 뒤에 쓴 기록은 찾지 않는다")
        void find_periodEndingInPast_returnsNothing() {
            // Given
            auditLog.recordInNewTransaction(createEntry("k1"));
            AuditLogQuery query = AuditLogQuery.builder()
                    .between(null, Instant.parse("2020-01-01T00:00:00Z"))
                    .build();

            // When
            long count = auditLog.count(query);

            // Then
            assertThat(count).isZero();
        }
    }
}
