package dev.isaacwell.kasl.replay;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 코어에 등록된 모든 다시 적용 처리기를 실제 실행기({@link ReplayRunner})로 확인한다. 처리기를 직접 부르면 실행기가 여는 바깥 트랜잭션이 없어, 안쪽에서 되돌리기로 표시한 트랜잭션이 커밋에서
 * 실패하는 것을 발견할 수 없다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class RegisteredReplayHandlersTest {

    private static final String MISSING = "999999999";

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestArticles articles;

    @Autowired
    private TestFiles files;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path dir;

    private final Map<String, Fixture> fixtures = new LinkedHashMap<>();

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        clock.reset();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private void write(String kind, String type, String id, Map<String, Object> payload) {
        ReplayLog log = new ReplayLog(clock, dir, "app-test", null);
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> log.record(kind, new ReplayTarget(type, id), payload));
        log.destroy();
        clock.advance(Duration.ofMillis(1));
    }

    private ReplayReport run() {
        return new ReplayRunner(dir, handlers, List.of(), transactionManager)
                .run(new ReplayOptions(Instant.EPOCH, false, Set.of()));
    }

    /** 대상 말고는 읽을 수 있는 값이 모두 든 기록의 값. 처리기가 값에서 먼저 그만두지 않고 대상을 찾는 데까지 가게 한다. */
    private static Map<String, Object> fullPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("range", "대역이 아닌 값");
        payload.put("roleId", 1);
        payload.put("expires_on", "2027-01-01");
        payload.put("removed", List.of("test:VIEW"));
        payload.put("status", "DRAFT");
        payload.put("storageKeys", List.of());
        payload.put("signature", "Win.Trojan.Example-1");
        return payload;
    }

    private static long insertRecoveryCode(long adminId) {
        return db().sql("""
                INSERT INTO kasl.admin_recovery_code (admin_user_id, code_sealed, batch_id, created_at)
                VALUES (:id, 'sealed', gen_random_uuid(), now()) RETURNING id
                """)
                .param("id", adminId)
                .query(Long.class)
                .single();
    }

    private static long credentialOf(long adminId) {
        return db().sql("SELECT min(id) FROM kasl.admin_credential WHERE admin_user_id = :id")
                .param("id", adminId)
                .query(Long.class)
                .single();
    }

    private static long roleOf(long adminId) {
        return db().sql("SELECT admin_role_id FROM kasl.admin_user WHERE id = :id")
                .param("id", adminId)
                .query(Long.class)
                .single();
    }

    private void fixture(String kind, String type, Object id, Map<String, Object> payload) {
        fixtures.put(kind, new Fixture(type, String.valueOf(id), payload));
    }

    private void createFixtures() {
        TestAdmin spare = admins.createAdmin("test:VIEW");
        fixture("admin.account.suspend", "admin", admins.createAdmin()
                .id(), Map.of());
        fixture("admin.account.role-change", "admin", admins.createAdmin("test:VIEW")
                .id(), Map.of("roleId", roleOf(spare.id())));
        fixture("admin.account.expiry", "admin", admins.createAdmin("test:VIEW")
                .id(), Map.of("expires_on", "2027-01-01"));
        fixture("admin.account.reset", "admin", admins.createAdmin()
                .id(), Map.of());
        fixture("admin.role.permission-revoke", "admin-role", roleOf(admins.createAdmin("test:VIEW")
                .id()), Map.of("removed", List.of("test:VIEW")));
        fixture("admin.credential.delete", "admin-credential", credentialOf(admins.createAdmin()
                .id()), Map.of());
        fixture("admin.credential.suspend", "admin-credential", credentialOf(admins.createAdmin()
                .id()), Map.of());
        fixture("admin.token.revoke", "admin", admins.invite(roleOf(spare.id()))
                .adminUserId(), Map.of());
        long codeOwner = admins.createAdmin()
                .id();
        fixture("admin.recovery-code.use", "admin-recovery-code", insertRecoveryCode(codeOwner), Map.of());
        long revokedOwner = admins.createAdmin()
                .id();
        insertRecoveryCode(revokedOwner);
        fixture("admin.recovery-code.revoke", "admin", revokedOwner, Map.of());
        fixture("access.block.add", "ip-rule", 1, Map.of("range", "203.0.113.77", "scope", "ADMIN"));
        db().sql("""
                INSERT INTO kasl.form_submission (form_key, field_values, locale, status, purge_at, created_at, version)
                VALUES ('inquiry', '{}', 'ko', 'RECEIVED', now(), now(), 0)
                """)
                .update();
        fixture("form.submission.purge", "form-submission", db().sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single(), Map.of("form", "inquiry"));
        StoredFile deleted = files.uploadDocument();
        fixture("file.delete", "file", deleted.id(), Map.of("storageKeys", List.of(deleted.storageKey())));
        fixture("file.quarantine", "file", files.uploadDocument()
                .id(), Map.of());
        long published = articles.create("공개 글");
        db().sql("UPDATE site.test_article SET status = 'PUBLISHED' WHERE id = :id")
                .param("id", published)
                .update();
        fixture("content.unpublish", TestContentFeatures.ARTICLE, published, Map.of("status", "DRAFT"));
        fixture("content.trash", TestContentFeatures.ARTICLE, articles.create("휴지통 글"), Map.of());
        fixture("content.purge", TestContentFeatures.ARTICLE, articles.create("지울 글"), Map.of());
        db().sql("INSERT INTO site.test_note (created_at, updated_at, version, title) VALUES (now(), now(), 0, '쪽지')")
                .update();
        fixture("test.note.delete", "note", db().sql("SELECT max(id) FROM site.test_note")
                .query(Long.class)
                .single(), Map.of());
        // 앞의 추가를 다시 해제하므로 맨 뒤에 둔다
        fixture("access.block.remove", "ip-rule", 1, Map.of("range", "203.0.113.77"));
    }

    @Test
    @DisplayName("등록된 모든 처리기는 대상이 복원된 DB에 없으면 실패가 아니라 건너뛴 것으로 보고한다")
    void run_missingTarget_everyHandlerSkips() {
        // Given
        for (ReplayHandler handler : handlers) {
            for (String type : List.of(TestContentFeatures.ARTICLE, "없는-종류")) {
                write(handler.kind(), type, MISSING, fullPayload());
                write(handler.kind(), type, MISSING, Map.of());
            }
        }

        // When
        ReplayReport report = run();

        // Then
        assertThat(report.outcomes()).filteredOn(outcome -> outcome.status() != ReplayStatus.SKIPPED)
                .isEmpty();
    }

    @Test
    @DisplayName("등록된 모든 처리기는 같은 기록을 두 번째 실행해도 실패하지 않는다")
    void run_secondTime_noHandlerFails() {
        // Given
        createFixtures();
        fixtures.forEach((kind, fixture) -> write(kind, fixture.type(), fixture.id(), fixture.payload()));

        // When
        ReplayReport first = run();
        ReplayReport second = run();

        // Then: 재설정은 두 번째에도 "적용"이라 답하고, 차단 규칙은 추가와 해제를 차례로 되풀이한다
        assertThat(List.of(kindsNot(first, ReplayStatus.APPLIED), kindsNot(second, ReplayStatus.SKIPPED))).isEqualTo(
                List.of(List.of(), List.of("admin.account.reset APPLIED", "access.block.add APPLIED",
                        "access.block.remove APPLIED")));
    }

    @Test
    @DisplayName("두 번째 실행의 확인은 등록된 처리기를 빠짐없이 다룬다")
    void fixtures_coverEveryRegisteredKind() {
        // When
        createFixtures();

        // Then
        assertThat(new TreeSet<>(fixtures.keySet())).isEqualTo(new TreeSet<>(handlers.stream()
                .map(ReplayHandler::kind)
                .toList()));
    }

    private static List<String> kindsNot(ReplayReport report, ReplayStatus expected) {
        List<String> kinds = new ArrayList<>();
        for (Outcome outcome : report.outcomes()) {
            if (outcome.status() != expected) {
                kinds.add(outcome.record()
                        .kind() + " " + outcome.status());
            }
        }
        return kinds;
    }

    private record Fixture(String type, String id, Map<String, Object> payload) {
    }
}
