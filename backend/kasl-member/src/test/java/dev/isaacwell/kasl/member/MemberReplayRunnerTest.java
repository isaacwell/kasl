package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.file.Path;
import java.sql.Timestamp;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 모듈의 다시 적용 처리기를 실제 실행기({@link ReplayRunner})로 확인한다. 처리기를 직접 부르면 실행기가 여는 바깥 트랜잭션이 없어, 안쪽에서 되돌리기로 표시한 트랜잭션이 커밋에서 실패하는
 * 것을 발견할 수 없다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberReplayRunnerTest {

    private static final String MISSING = "999999999";

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path dir;

    private final List<Fixture> fixtures = new ArrayList<>();

    @BeforeEach
    void cleanUp() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private void write(String kind, String type, Object id, Map<String, Object> payload) {
        ReplayLog log = new ReplayLog(clock, dir, "app-test", null);
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> log.record(kind, new ReplayTarget(type, String.valueOf(id)), payload));
        log.destroy();
        clock.advance(Duration.ofMillis(1));
    }

    private ReplayReport run() {
        return new ReplayRunner(dir, handlers, List.of(), transactionManager)
                .run(new ReplayOptions(Instant.EPOCH, false, Set.of()));
    }

    private Set<String> registeredKinds() {
        Set<String> kinds = new TreeSet<>();
        for (ReplayHandler handler : handlers) {
            if (handler.kind()
                    .startsWith("member.")) {
                kinds.add(handler.kind());
            }
        }
        return kinds;
    }

    /** 대상 말고는 읽을 수 있는 값이 모두 든 기록의 값. 처리기가 값에서 먼저 그만두지 않고 대상을 찾는 데까지 가게 한다. */
    private static Map<String, Object> fullPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("choice", "DELETE");
        payload.put("startsAt", "2026-01-01T00:00:00Z");
        payload.put("endsAt", "2099-01-01T00:00:00Z");
        payload.put("source", "legal-request");
        payload.put("requestId", 7);
        payload.put("deadline", "2099-01-01T00:00:00Z");
        payload.put("item", MemberTestApplication.CONSENT);
        payload.put("termsVersion", 1);
        payload.put("method", "PHONE");
        payload.put("receivedOn", "2026-01-01");
        return payload;
    }

    private void fixture(String kind, String type, long id, Map<String, Object> payload) {
        fixtures.add(new Fixture(kind, type, id, payload));
    }

    private long member(String name) {
        String email = MemberFixtures.email("replay-run-" + name);
        MemberFixtures.activeMember(admins, mails, email, "실행 " + name);
        return MemberFixtures.memberId(email);
    }

    private void sql(String sql, long memberId) {
        MemberFixtures.superuser()
                .sql(sql)
                .param("id", memberId)
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    /** 버전 1에 가입한 뒤 버전 2에 다시 동의한 회원. */
    private long reagreedMember() {
        long id = member("terms");
        sql("""
                INSERT INTO kasl.member_terms_history (member_id, version, agreed_at)
                SELECT id, terms_version, terms_agreed_at FROM kasl.member WHERE id = :id AND created_at <= :now
                """, id);
        sql("UPDATE kasl.member SET terms_version = 2, terms_agreed_at = :now WHERE id = :id", id);
        return id;
    }

    private void createFixtures() {
        String type = MemberFeature.MEMBER_TYPE;
        fixture("member.destroy", type, member("destroy"), Map.of("choice", "KEEP"));
        fixture("member.suspend", type, member("suspend"), Map.of());
        fixture("member.suspend", type, member("period"), fullPayload());
        fixture("member.under-14.mark", type, member("mark"), fullPayload());
        long required = member("revert");
        sql("UPDATE kasl.member SET status = 'GUARDIAN_REQUIRED' WHERE id = :id AND created_at <= :now", required);
        sql("""
                INSERT INTO kasl.member_guardian (member_id, requested_at, expires_at)
                VALUES (:id, :now, '2099-01-01T00:00:00Z')
                """, required);
        fixture("member.under-14.revert", type, required, Map.of());
        String consenting = MemberFixtures.email("replay-run-consent");
        MemberFixtures.activeMember(admins, mails, consenting, "실행 consent")
                .putJson("/api/member/me/consents/" + MemberTestApplication.CONSENT, "{}");
        fixture("member.consent.withdraw", type, MemberFixtures.memberId(consenting), Map.of("item",
                MemberTestApplication.CONSENT));
        fixture("member.terms.agree-cancel", type, reagreedMember(), Map.of("termsVersion", 2));
        fixture("member.credential.close", type, member("credential"), Map.of("method", "PASSWORD_CHANGE"));
        long refusing = member("accept");
        sql("INSERT INTO kasl.member_usage_notice_refusal (member_id, refused_at, method) VALUES (:id, :now, 'SELF')",
                refusing);
        fixture("member.usage-notice.accept", type, refusing, Map.of());
        fixture("member.usage-notice.refuse", type, member("refuse"), fullPayload());
    }

    @Test
    @DisplayName("이 모듈의 모든 처리기는 대상이 복원된 DB에 없으면 실패가 아니라 건너뛴 것으로 보고한다")
    void run_missingTarget_everyHandlerSkips() {
        // Given
        for (String kind : registeredKinds()) {
            for (String type : List.of(MemberFeature.MEMBER_TYPE, "없는-종류")) {
                write(kind, type, MISSING, fullPayload());
                write(kind, type, MISSING, Map.of());
            }
        }

        // When
        ReplayReport report = run();

        // Then
        assertThat(kindsNot(report, ReplayStatus.SKIPPED)).isEmpty();
    }

    @Test
    @DisplayName("이 모듈의 모든 처리기는 같은 기록을 두 번째 실행해도 실패하지 않고 건너뛴다")
    void run_secondTime_everyHandlerSkips() {
        // Given
        createFixtures();
        for (Fixture fixture : fixtures) {
            write(fixture.kind(), fixture.type(), fixture.id(), fixture.payload());
        }

        // When
        ReplayReport first = run();
        ReplayReport second = run();

        // Then
        assertThat(List.of(kindsNot(first, ReplayStatus.APPLIED), kindsNot(second, ReplayStatus.SKIPPED))).isEqualTo(
                List.of(List.of(), List.of()));
    }

    @Test
    @DisplayName("두 번째 실행의 확인은 이 모듈의 처리기를 빠짐없이 다룬다")
    void fixtures_coverEveryRegisteredKind() {
        // When
        createFixtures();

        // Then
        assertThat(new TreeSet<>(fixtures.stream()
                .map(Fixture::kind)
                .toList())).isEqualTo(registeredKinds());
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

    private record Fixture(String kind, String type, long id, Map<String, Object> payload) {
    }
}
