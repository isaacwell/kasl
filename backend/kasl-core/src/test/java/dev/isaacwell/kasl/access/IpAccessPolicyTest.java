package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccessDecision;
import dev.isaacwell.kasl.access.internal.IpAccessPolicy;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import java.net.InetAddress;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * IP 접근 제어의 판정 순서(차단 → 전용 허용 → 국내만), 예외 허용의 범위, 만료, 적용 범위, IPv6.
 */
class IpAccessPolicyTest {

    private static final Instant NOW = Instant.parse("2026-11-27T03:00:00Z");

    /** 테스트에서 "국내"로 치는 대역(문서용 대역). */
    private static final String DOMESTIC = "198.51.100.";

    private static long nextId = 1;

    private static IpAccessRule createRule(IpRuleKind kind, String range, IpRuleScope scope,
            @Nullable Instant expiresAt) {
        return new IpAccessRule(nextId++, kind, range, scope, expiresAt, "시험", null, NOW.minusSeconds(60));
    }

    private static IpAccessRule createRule(IpRuleKind kind, String range) {
        return createRule(kind, range, IpRuleScope.ADMIN, null);
    }

    /** "국내만"이 적용되는 판정기. 198.51.100.0/24와 2001:db8:aaaa::/48만 국내로 본다. */
    private static IpAccessPolicy createPolicy(boolean domesticOnly, IpAccessRule... rules) {
        return new IpAccessPolicy(List.of(rules), () -> domesticOnly, address -> address.getHostAddress()
                .startsWith(DOMESTIC)
                || address.getHostAddress()
                        .startsWith("2001:db8:aaaa:"));
    }

    private static InetAddress createAddress(String text) {
        return InetAddress.ofLiteral(text);
    }

    @Nested
    @DisplayName("decide 테스트")
    class DecideTest {

        @Test
        @DisplayName("규칙이 없고 국내만도 꺼져 있으면 관리자 영역이 통과한다")
        void decide_noRules_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(false);

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.ALLOWED);
        }

        @Test
        @DisplayName("차단을 먼저 본다: 전용 허용 대역 안의 IP라도 차단 규칙에 걸리면 막힌다")
        void decide_blockedInsideAllowOnlyRange_blocks() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24"),
                    createRule(IpRuleKind.BLOCK, "203.0.113.5"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.BLOCKED);
        }

        @Test
        @DisplayName("차단에 걸리면 막은 규칙의 id를 알려 준다")
        void decide_blocked_reportsRuleId() {
            // Given
            IpAccessRule block = createRule(IpRuleKind.BLOCK, "203.0.113.5");
            IpAccessPolicy policy = createPolicy(false, block);

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.ruleId()).isEqualTo(block.id());
        }

        @Test
        @DisplayName("전용 허용 목록이 있으면 그 안의 IP만 관리자 영역에 들어온다")
        void decide_outsideAllowOnly_rejects() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("198.51.100.9"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.NOT_ALLOW_LISTED);
        }

        @Test
        @DisplayName("전용 허용 목록 안의 IP는 통과한다")
        void decide_insideAllowOnly_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.77"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("전용 허용 목록 안에 있어도 국내만 규칙은 따로 본다: 국외 IP이고 예외 허용이 아니면 막힌다")
        void decide_allowListedButForeign_rejectsAsNotDomestic() {
            // Given
            IpAccessPolicy policy = createPolicy(true, createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.77"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.NOT_DOMESTIC);
        }

        @Test
        @DisplayName("국내만이 켜져 있으면 국내 IP는 통과한다")
        void decide_domesticAddress_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(true);

            // When
            IpAccessDecision decision = policy.decide(createAddress("198.51.100.9"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("국내만이 켜져 있으면 국외 IP는 막힌다")
        void decide_foreignAddress_rejects() {
            // Given
            IpAccessPolicy policy = createPolicy(true);

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.NOT_DOMESTIC);
        }

        @Test
        @DisplayName("예외 허용에 있는 국외 IP는 국내만 규칙을 통과한다")
        void decide_foreignAddressWithException_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(true, createRule(IpRuleKind.ALLOW_EXCEPTION, "203.0.113.5",
                    IpRuleScope.ADMIN, NOW.plusSeconds(3600)));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("예외 허용은 국내만 규칙만 통과시킨다: 전용 허용 목록이 있으면 거기에도 있어야 한다")
        void decide_exceptionButNotAllowListed_rejects() {
            // Given
            IpAccessPolicy policy = createPolicy(true, createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24"),
                    createRule(IpRuleKind.ALLOW_EXCEPTION, "203.0.113.5", IpRuleScope.ADMIN, NOW.plusSeconds(3600)));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.NOT_ALLOW_LISTED);
        }

        @Test
        @DisplayName("예외 허용은 차단을 통과시키지 않는다")
        void decide_exceptionButBlocked_blocks() {
            // Given
            IpAccessPolicy policy = createPolicy(true, createRule(IpRuleKind.BLOCK, "203.0.113.0/24"),
                    createRule(IpRuleKind.ALLOW_EXCEPTION, "203.0.113.5", IpRuleScope.ADMIN, NOW.plusSeconds(3600)));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.BLOCKED);
        }

        @Test
        @DisplayName("만료된 차단 규칙은 적용하지 않는다")
        void decide_expiredBlock_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.BLOCK, "203.0.113.5", IpRuleScope.ADMIN,
                    NOW.minusSeconds(1)));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("만료 시각이 된 순간부터 적용하지 않는다")
        void decide_blockExpiringNow_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.BLOCK, "203.0.113.5", IpRuleScope.ADMIN,
                    NOW));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("만료된 예외 허용은 국내만 규칙을 통과시키지 않는다")
        void decide_expiredException_rejects() {
            // Given
            IpAccessPolicy policy = createPolicy(true, createRule(IpRuleKind.ALLOW_EXCEPTION, "203.0.113.5",
                    IpRuleScope.ADMIN, NOW.minusSeconds(1)));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.NOT_DOMESTIC);
        }

        @Test
        @DisplayName("전용 허용 규칙이 모두 만료되면 전용 허용 목록이 없는 것으로 본다")
        void decide_allAllowOnlyExpired_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24",
                    IpRuleScope.ADMIN, NOW.minusSeconds(1)));

            // When
            IpAccessDecision decision = policy.decide(createAddress("198.51.100.9"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("관리자 영역만 막는 차단은 공개 화면의 요청을 막지 않는다")
        void decide_adminScopeBlockOnPublicArea_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.BLOCK, "203.0.113.5"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), false, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("사이트 전체 차단은 공개 화면의 요청도 막는다")
        void decide_siteScopeBlockOnPublicArea_blocks() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.BLOCK, "203.0.113.5", IpRuleScope.SITE,
                    null));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), false, NOW);

            // Then
            assertThat(decision.siteWide()).isTrue();
        }

        @Test
        @DisplayName("전용 허용과 국내만은 공개 화면의 요청에 적용하지 않는다")
        void decide_allowOnlyAndDomesticOnPublicArea_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(true, createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("203.0.113.5"), false, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }

        @Test
        @DisplayName("IPv6 대역의 차단 규칙은 그 대역의 IPv6 주소를 막는다")
        void decide_ipv6Block_blocks() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.BLOCK, "2001:db8:1::/48"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("2001:db8:1:2::7"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.BLOCKED);
        }

        @Test
        @DisplayName("IPv6 전용 허용 대역 밖의 IPv6 주소는 막힌다")
        void decide_ipv6OutsideAllowOnly_rejects() {
            // Given
            IpAccessPolicy policy = createPolicy(false, createRule(IpRuleKind.ALLOW_ONLY, "2001:db8:1::/48"));

            // When
            IpAccessDecision decision = policy.decide(createAddress("2001:db8:2::7"), true, NOW);

            // Then
            assertThat(decision.verdict()).isEqualTo(IpAccessVerdict.NOT_ALLOW_LISTED);
        }

        @Test
        @DisplayName("국내만이 켜져 있으면 국내 IPv6 주소는 통과한다")
        void decide_domesticIpv6_allows() {
            // Given
            IpAccessPolicy policy = createPolicy(true);

            // When
            IpAccessDecision decision = policy.decide(createAddress("2001:db8:aaaa::1"), true, NOW);

            // Then
            assertThat(decision.allowed()).isTrue();
        }
    }
}
