package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpAccessRuleRepository;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * IP 차단의 다시 적용 기록과 처리기: 차단의 추가·해제가 기록되는지, 복원된 DB에 기록대로 다시 적용되는지.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class IpBlockReplayTest {

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private IpAccessRuleRepository repository;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private AuditContextProvider contextProvider;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @TempDir
    private Path replayDir;

    @BeforeEach
    void cleanUp() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    private ReplayHandler createHandler(String kind) {
        return handlers.stream()
                .filter(handler -> handler.kind()
                        .equals(kind))
                .findFirst()
                .orElseThrow();
    }

    private ReplayRecord createRecord(String kind, Map<String, Object> payload) {
        return new ReplayRecord(clock.instant(), "app-test", 1, kind, ReplayTarget.of(IpAccess.TARGET_RULE, 77), "tx-1",
                payload);
    }

    private Map<String, Object> createBlockPayload(String range, String scope, @Nullable String expiresAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("range", range);
        payload.put("scope", scope);
        if (expiresAt != null) {
            payload.put("expiresAt", expiresAt);
        }
        payload.put("reason", "글 도배");
        return payload;
    }

    /** 다시 적용 기록을 실제 파일에 쓰는 서비스로 작업을 실행하고, 파일에 남은 줄을 돌려준다. 통합 테스트의 앱에는 기록 폴더 설정이 없어 같은 부품으로 따로 만든다. */
    private List<String> recordedLines(Consumer<IpAccess> work) {
        ReplayLog replayLog = new ReplayLog(clock, replayDir, "app-test", null);
        IpAccess recording = new IpAccess(repository, krIpRanges, settings, auditLog, contextProvider, replayLog,
                rateLimiter, clock);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.accept(recording));
        replayLog.destroy();
        List<String> lines = new ArrayList<>();
        try (Stream<Path> files = Files.list(replayDir)) {
            for (Path file : files.sorted()
                    .toList()) {
                lines.addAll(Files.readAllLines(file));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ipAccess.refresh();
        return lines;
    }

    @Nested
    @DisplayName("다시 적용 기록 테스트")
    class RecordTest {

        @Test
        @DisplayName("차단 규칙을 넣으면 대역과 적용 범위가 든 기록을 남긴다")
        void addRule_block_recordsReplayLine() {
            // Given
            IpRuleDraft draft = new IpRuleDraft(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE, null);

            // When
            List<String> lines = recordedLines(access -> access.addRule(draft, "글 도배", null));

            // Then
            assertThat(lines).singleElement()
                    .asString()
                    .contains("\"kind\":\"access.block.add\"", "\"range\":\"203.0.113.0/24\"", "\"scope\":\"SITE\"");
        }

        @Test
        @DisplayName("차단의 사유는 사람이 적는 글이라 기록에 넣지 않는다")
        void addRule_blockWithFreeTextReason_doesNotRecordReason() {
            // Given
            IpRuleDraft draft = new IpRuleDraft(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE, null);
            String reason = "홍길동(010-0000-0000)이 글을 도배함";

            // When
            List<String> lines = recordedLines(access -> access.addRule(draft, reason, null));

            // Then
            assertThat(lines).singleElement()
                    .asString()
                    .doesNotContain("홍길동", "010-0000-0000", "reason");
        }

        @Test
        @DisplayName("허용 규칙을 넣는 것은 기록하지 않는다(닫는 변경만 다시 적용한다)")
        void addRule_allowOnly_recordsNothing() {
            // Given
            IpRuleDraft draft = new IpRuleDraft(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24", IpRuleScope.ADMIN, null);

            // When
            List<String> lines = recordedLines(access -> access.addRule(draft, "사무실", null));

            // Then
            assertThat(lines).isEmpty();
        }

        @Test
        @DisplayName("적용 중인 차단을 풀면 해제 기록을 남긴다")
        void removeRule_activeBlock_recordsReplayLine() {
            // Given
            IpAccessRule rule = ipAccess.addRule(
                    new IpRuleDraft(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE, null), "글 도배", null);

            // When
            List<String> lines = recordedLines(access -> access.removeRule(rule.id(), "오탐", null));

            // Then
            assertThat(lines).singleElement()
                    .asString()
                    .contains("\"kind\":\"access.block.remove\"", "\"range\":\"203.0.113.0/24\"");
        }
    }

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("차단 추가 기록을 다시 적용하면 복원된 DB에 없던 차단 규칙이 다시 생긴다")
        void apply_blockAdd_restoresRule() {
            // Given
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_ADD,
                    createBlockPayload("203.0.113.0/24", "SITE", null));

            // When
            createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // Then
            assertThat(AccessTestSupport.db()
                    .sql("SELECT cidr || ' ' || scope FROM kasl.ip_access_rule WHERE kind = 'BLOCK'")
                    .query(String.class)
                    .list()).containsExactly("203.0.113.0/24 SITE");
        }

        @Test
        @DisplayName("다시 만든 차단 규칙은 기록의 만료일을 그대로 갖는다")
        void apply_blockAddWithExpiry_keepsExpiry() {
            // Given
            String expiresAt = clock.instant()
                    .plus(Duration.ofDays(30))
                    .toString();
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_ADD,
                    createBlockPayload("203.0.113.0/24", "ADMIN", expiresAt));

            // When
            createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // Then
            assertThat(ipAccess.allRules()).extracting(rule -> String.valueOf(rule.expiresAt()))
                    .containsExactly(expiresAt);
        }

        @Test
        @DisplayName("같은 기록을 두 번 적용해도 규칙은 하나이고 두 번째는 건너뛴다")
        void apply_blockAddTwice_skipsSecond() {
            // Given
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_ADD,
                    createBlockPayload("203.0.113.0/24", "SITE", null));
            createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // When
            ReplayResult result = createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // Then
            assertThat(result.status() + " " + AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)
                    .size()).isEqualTo(ReplayStatus.SKIPPED + " 1");
        }

        @Test
        @DisplayName("만료일이 이미 지난 차단은 다시 만들지 않는다")
        void apply_blockAddAlreadyExpired_skips() {
            // Given
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_ADD, createBlockPayload("203.0.113.0/24", "SITE",
                    clock.instant()
                            .minusSeconds(1)
                            .toString()));

            // When
            ReplayResult result = createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("다시 만든 차단은 바로 적용된다")
        void apply_blockAdd_appliesImmediately() {
            // Given
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_ADD,
                    createBlockPayload("203.0.113.5", "ADMIN", null));

            // When
            createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // Then
            assertThat(ipAccess.check(
                    new ClientAddress(InetAddress.ofLiteral("203.0.113.5")),
                    true)
                    .verdict()).isEqualTo(IpAccessVerdict.BLOCKED);
        }

        @Test
        @DisplayName("대역을 읽을 수 없는 기록은 예외 없이 건너뛴다")
        void apply_blockAddWithBadRange_skips() {
            // Given
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_ADD, createBlockPayload("대역 아님", "SITE", null));

            // When
            ReplayResult result = createHandler(IpAccess.REPLAY_BLOCK_ADD).apply(record);

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("차단 해제 기록을 다시 적용하면 복원된 DB에 되살아난 차단 규칙을 지운다")
        void apply_blockRemove_deletesRule() {
            // Given
            ipAccess.addRule(new IpRuleDraft(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE, null), "글 도배", null);
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_REMOVE, Map.of("range", "203.0.113.0/24"));

            // When
            createHandler(IpAccess.REPLAY_BLOCK_REMOVE).apply(record);

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)).isEmpty();
        }

        @Test
        @DisplayName("이미 없는 차단의 해제 기록은 건너뛴다")
        void apply_blockRemoveMissing_skips() {
            // Given
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_REMOVE, Map.of("range", "203.0.113.0/24"));

            // When
            ReplayResult result = createHandler(IpAccess.REPLAY_BLOCK_REMOVE).apply(record);

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("해제 기록은 같은 대역의 허용 규칙을 건드리지 않는다")
        void apply_blockRemove_keepsAllowRules() {
            // Given
            ipAccess.addRule(new IpRuleDraft(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24", IpRuleScope.ADMIN, null), "사무실",
                    null);
            ReplayRecord record = createRecord(IpAccess.REPLAY_BLOCK_REMOVE, Map.of("range", "203.0.113.0/24"));

            // When
            createHandler(IpAccess.REPLAY_BLOCK_REMOVE).apply(record);

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.ALLOW_ONLY)).containsExactly("203.0.113.0/24");
        }
    }
}
