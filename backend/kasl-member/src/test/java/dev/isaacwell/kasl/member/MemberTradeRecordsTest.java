package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.test.TestHoldSnapshots;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.MemberTradeRecordsTest.TradeConfig;
import dev.isaacwell.kasl.member.internal.MemberAdminService;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordItem;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 물건이나 유료 서비스를 파는 사이트에서 회원이 사라지는 모든 경로가 거래 기록을 분리해 보관하는지: 본인 탈퇴, 관리자의 강제 탈퇴, 장기 미이용 파기, 복원 뒤 다시 적용. 거래 기록은 표 없는 견본이다.
 * 불릴 때 회원의 행이 있으면 그 닉네임을, 없으면 빈 목록을 돌려주므로, 분리한 기록이 있으면 회원을 지우기 전에 불린 것이다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"kasl.legal.sales.kinds=goods",
        "kasl.legal.sales.buyers=members", "kasl.legal.sales.recurring=none",
        "kasl.legal.sales.hosting-provider=견본호스팅"})
@Import(TradeConfig.class)
class MemberTradeRecordsTest {

    private static final String KEY = "sample-trade";

    private static final String ADMIN = "/api/admin/members/";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberJobs jobs;

    @Autowired
    private MemberAdminService adminService;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl_retained.trade_record")
                .update();
    }

    private static List<String> separatedNames() {
        return MemberFixtures.superuser()
                .sql("SELECT name FROM kasl_retained.trade_record WHERE source_key = :key ORDER BY id")
                .param("key", KEY)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    @Test
    @DisplayName("본인이 탈퇴하면 거래 기록을 분리해 보관한다")
    void withdraw_byMember_separatesTrades() {
        // Given
        AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("buyer"), "본인 탈퇴");

        // When
        int status = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                .getStatus();

        // Then
        assertThat(status).isEqualTo(204);
        assertThat(separatedNames()).containsExactly("본인 탈퇴");
    }

    @Test
    @DisplayName("관리자가 강제로 탈퇴시켜도 거래 기록을 분리해 보관한다")
    void withdraw_byAdmin_separatesTrades() {
        // Given
        String email = MemberFixtures.email("forced");
        MemberFixtures.activeMember(admins, mails, email, "강제 탈퇴");
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();

        // When
        int status = admin.deleteJson(ADMIN + MemberFixtures.memberId(email), "{\"reason\":\"신고 확인\",\"memberNotice\":"
                + "\"이용약관에 따라 해지합니다.\",\"contentChoice\":\"KEEP\",\"earlyReason\":\"회원이 탈퇴를 요청함\"}")
                .getStatus();

        // Then
        assertThat(status).isEqualTo(204);
        assertThat(separatedNames()).containsExactly("강제 탈퇴");
    }

    @Test
    @DisplayName("오래 이용하지 않은 회원을 파기해도 거래 기록을 분리해 보관한다")
    void processDormant_expiredMember_separatesTrades() {
        // Given
        MemberFixtures.activeMember(admins, mails, MemberFixtures.email("asleep"), "장기 미이용");
        clock.advance(Duration.ofDays(336));
        jobs.processDormant();
        clock.advance(Duration.ofDays(31));

        // When
        int purged = jobs.processDormant();

        // Then
        assertThat(purged).isEqualTo(1);
        assertThat(separatedNames()).containsExactly("장기 미이용");
    }

    @Test
    @DisplayName("백업을 복원한 뒤 탈퇴를 다시 적용해도 거래 기록을 분리하고, 두 번 적용해도 한 번만 남는다")
    void destroyForReplay_calledTwice_separatesOnce() {
        // Given
        String email = MemberFixtures.email("replayed");
        MemberFixtures.activeMember(admins, mails, email, "다시 적용");
        long id = MemberFixtures.memberId(email);

        // When
        adminService.destroyForReplay(id, MemberContentChoice.KEEP);
        adminService.destroyForReplay(id, MemberContentChoice.KEEP);

        // Then
        assertThat(separatedNames()).containsExactly("다시 적용");
    }

    /** 표 없는 견본 거래 기록. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TradeConfig {

        @Bean
        RetentionHoldType sampleTradeHoldType() {
            return RetentionHoldType.of(KEY, "kasl.retention.type.separated-trade-record", HoldTargetReauth.REQUIRED,
                    TestHoldSnapshots.noTargets(),
                    new HoldSnapshotSource() {

                        @Override
                        public Optional<HoldSnapshot> snapshot(long targetId) {
                            return Optional.empty();
                        }

                        @Override
                        public MemberAuthored memberAuthored() {
                            return MemberAuthored.by((memberId, from, until) -> List.of());
                        }
                    });
        }

        @Bean
        TradeRecordSource sampleTrades(JdbcClient jdbcClient, Clock clock, RetentionHoldType sampleTradeHoldType) {
            return new SampleTrades(jdbcClient, clock, sampleTradeHoldType);
        }
    }

    private record SampleTrades(JdbcClient jdbcClient, Clock clock, RetentionHoldType holdType)
            implements
                TradeRecordSource {

        @Override
        public String key() {
            return KEY;
        }

        @Override
        public Set<TradeRecordKind> kinds() {
            return Set.of(TradeRecordKind.CONTRACT, TradeRecordKind.PAYMENT_AND_SUPPLY);
        }

        @Override
        public List<String> tables() {
            return List.of("site.sample_trade");
        }

        @Override
        public List<TradeRecordItem> items() {
            return List.of(TradeRecordItem.required("kasl.sales.record.field.name"));
        }

        @Override
        public List<SeparatedTradeRecord> separate(long memberId) {
            return jdbcClient.sql("SELECT nickname FROM kasl.member WHERE id = :id")
                    .param("id", memberId)
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list()
                    .stream()
                    .map(nickname -> SeparatedTradeRecord.builder(memberId, kinds(), "T-" + memberId, clock.instant())
                            .name(nickname)
                            .fields(List.of(new RetainedField("kasl.sales.record.field.name", "견본 상품")))
                            .build())
                    .toList();
        }

        @Override
        public List<SeparatedTradeRecord> separateCompleted() {
            return List.of();
        }

        @Override
        public int purgeCompletedBefore(Map<TradeRecordKind, Instant> cutoffs, Set<Long> heldIds) {
            return 0;
        }
    }
}
