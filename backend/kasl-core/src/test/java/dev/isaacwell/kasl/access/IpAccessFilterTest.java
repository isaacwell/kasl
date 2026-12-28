package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.AccessSettings;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessFilter;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.internal.IpRange;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * IP 접근 제어를 실제 요청으로 확인한다: 관리자 영역 404 / 사이트 전체 403, 적용 범위, 만료, 국내만과 예외 허용, 국내 IP 목록이 없을 때, 앞단을 거친 요청, 막힌 접속의 기록.
 *
 * <p>
 * 로그인하지 않은 요청으로 본다. 관리자 API({@code /api/admin/auth/me})가 401이면 IP 접근 제어를 통과한 것이고 404이면 막힌 것이다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class IpAccessFilterTest {

    private static final String ADMIN_API = "/api/admin/auth/me";

    private static final String PUBLIC_API = "/api/public/test/ping";

    private static final String FOREIGN = "203.0.113.5";

    private static final String DOMESTIC = "198.51.100.9";

    private static final String CADDY = "10.89.0.2";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private ProblemResponseWriter problems;

    @Autowired
    private MutableClock clock;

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

    private IpAccessRule createRule(IpRuleKind kind, String range, IpRuleScope scope, @Nullable Instant expiresAt) {
        return ipAccess.addRule(new IpRuleDraft(kind, range, scope, expiresAt), "시험", null);
    }

    private MockHttpServletResponse request(String remoteAddress, String path) {
        AdminBrowser browser = admins.newBrowser()
                .remoteAddress(remoteAddress);
        return browser.get(path);
    }

    /** 앞단(Caddy)을 거쳐 온 요청을 필터에 직접 넣는다. 통합 테스트의 앱에는 신뢰 프록시 설정이 없어 필터를 따로 만든다. */
    private @Nullable MockHttpServletRequest filterThroughProxy(String header, String value) {
        IpAccessFilter filter = new IpAccessFilter(ipAccess, new ClientIpResolver(List.of(IpRange.parse(CADDY))),
                problems, "/kasl-admin", "/health");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", ADMIN_API);
        request.setRemoteAddr(CADDY);
        request.addHeader(header, value);
        MockFilterChain chain = new MockFilterChain();
        try {
            filter.doFilter(request, new MockHttpServletResponse(), chain);
        } catch (IOException | ServletException e) {
            throw new IllegalStateException(e);
        }
        return (MockHttpServletRequest) chain.getRequest();
    }

    @Nested
    @DisplayName("관리자 영역 테스트")
    class AdminAreaTest {

        @Test
        @DisplayName("규칙이 없으면 관리자 API는 IP 접근 제어를 통과한다(로그인하지 않았으니 401)")
        void adminApi_noRules_passes() {
            // Given
            String address = FOREIGN;

            // When
            MockHttpServletResponse response = request(address, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("관리자 영역 차단에 걸린 IP의 관리자 API 요청은 404다(주소가 있다는 것도 알리지 않는다)")
        void adminApi_blockedAddress_notFound() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("막힌 관리자 API의 응답은 없는 API의 404와 같은 모양이다(code가 not-found)")
        void adminApi_blockedAddress_sameProblemAsMissingApi() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress(FOREIGN);

            // When
            MockHttpServletResponse response = browser.get(ADMIN_API);

            // Then
            assertThat(browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("not-found");
        }

        @Test
        @DisplayName("관리자 영역 차단은 다른 IP를 막지 않는다")
        void adminApi_otherAddress_passes() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request("203.0.113.6", ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("관리자 영역 차단에 걸린 IP도 공개 API는 쓸 수 있다")
        void publicApi_adminScopeBlock_passes() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, PUBLIC_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("전용 허용 목록이 있으면 목록 밖의 IP는 관리자 API가 404다")
        void adminApi_outsideAllowOnly_notFound() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("전용 허용 목록 안의 IP는 통과한다")
        void adminApi_insideAllowOnly_passes() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request(DOMESTIC, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("차단 규칙의 만료 시각이 지나면 다시 통과한다")
        void adminApi_blockExpired_passes() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(30)));
            clock.advance(Duration.ofDays(31));

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("IPv6 대역의 차단은 그 대역의 IPv6 주소를 막는다")
        void adminApi_ipv6Blocked_notFound() {
            // Given
            createRule(IpRuleKind.BLOCK, "2001:db8:1::/48", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request("2001:db8:1:2::7", ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("사이트 전체 차단 테스트")
    class SiteBlockTest {

        @Test
        @DisplayName("사이트 전체 차단에 걸린 IP의 공개 API 요청은 403이다")
        void publicApi_siteBlock_forbidden() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.SITE, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, PUBLIC_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("사이트 전체 차단의 응답은 code가 ip-blocked인 안내다")
        void publicApi_siteBlock_explains() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.SITE, null);
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress(FOREIGN);

            // When
            MockHttpServletResponse response = browser.get(PUBLIC_API);

            // Then
            assertThat(browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("ip-blocked");
        }

        @Test
        @DisplayName("사이트 전체 차단에 걸린 IP는 공개 화면도 403 안내 화면을 받는다")
        void publicPage_siteBlock_forbiddenHtml() throws IOException {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.SITE, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, "/");

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString()
                    .contains("이 주소에서는 사이트를 이용할 수 없습니다")).isEqualTo("403 true");
        }

        @Test
        @DisplayName("사이트 전체 차단에 걸린 IP는 관리자 API도 403이다")
        void adminApi_siteBlock_forbidden() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.SITE, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("상태 확인 주소는 사이트 전체 차단에 걸린 IP에도 답한다")
        void health_siteBlock_stillAnswers() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.SITE, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, "/health");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("국내만 테스트")
    class DomesticOnlyTest {

        @Test
        @DisplayName("국내 IP 목록이 있으면 새 사이트는 국외 IP의 관리자 API가 404다(국내만이 켠 상태로 시작)")
        void adminApi_foreignAddress_notFound() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("국내 IP는 통과한다")
        void adminApi_domesticAddress_passes() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);

            // When
            MockHttpServletResponse response = request(DOMESTIC, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("국내 IPv6 주소는 통과한다")
        void adminApi_domesticIpv6_passes() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);

            // When
            MockHttpServletResponse response = request("2001:db8:aaaa::7", ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("예외 허용에 넣은 국외 IP는 통과한다")
        void adminApi_foreignAddressWithException_passes() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            createRule(IpRuleKind.ALLOW_EXCEPTION, FOREIGN, IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(7)));

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("예외 허용의 만료일이 지나면 다시 막힌다")
        void adminApi_exceptionExpired_notFound() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            createRule(IpRuleKind.ALLOW_EXCEPTION, FOREIGN, IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(7)));
            clock.advance(Duration.ofDays(8));

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("예외 허용은 전용 허용 목록을 통과시키지 않는다")
        void adminApi_exceptionButNotAllowListed_notFound() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);
            createRule(IpRuleKind.ALLOW_EXCEPTION, FOREIGN, IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(7)));

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("국내만을 끄면 국외 IP도 통과한다")
        void adminApi_domesticOnlyOff_passes() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("국내만은 공개 API에 적용하지 않는다")
        void publicApi_foreignAddress_passes() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);

            // When
            MockHttpServletResponse response = request(FOREIGN, PUBLIC_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("국내 IP 목록 파일이 없으면 국내만 규칙을 적용하지 않는다(관리자가 모두 잠기지 않게)")
        void adminApi_listMissing_passes() {
            // Given: 설정은 켠 상태이고 목록 파일만 없다
            String address = FOREIGN;

            // When
            MockHttpServletResponse response = request(address, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("국내 IP 목록이 없어도 차단 규칙은 그대로 적용한다")
        void adminApi_listMissingButBlocked_notFound() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = request(FOREIGN, ADMIN_API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("앞단을 거친 요청 테스트")
    class ThroughProxyTest {

        @Test
        @DisplayName("운영자 IP라고 주장하는 헤더를 붙여도 특권이 없고 규칙대로 막힌다")
        void filter_claimedOperatorHeader_blocked() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletRequest passed = filterThroughProxy("X-Kasl-Operator-Ip", "198.51.100.9");

            // Then
            assertThat(passed).isNull();
        }

        @Test
        @DisplayName("같은 앞단을 거친 방문자는 규칙대로 막힌다")
        void filter_visitorHeaderFromProxy_blocked() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletRequest passed = filterThroughProxy(ClientIpResolver.DEFAULT_CLIENT_IP_HEADER, FOREIGN);

            // Then
            assertThat(passed).isNull();
        }
    }

    @Nested
    @DisplayName("recordBlocked 테스트")
    class RecordBlockedTest {

        @Test
        @DisplayName("막힌 접속을 감사 로그에 남긴다")
        void request_blocked_recordsAudit() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);

            // When
            request(FOREIGN, ADMIN_API);

            // Then
            assertThat(AccessTestSupport.auditCount(AccessAuditAction.BLOCKED)).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 IP가 한 시간 안에 여러 번 막혀도 한 건만 남긴다")
        void request_sameAddressWithinHour_recordsOnce() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);
            request(FOREIGN, ADMIN_API);
            clock.advance(Duration.ofMinutes(30));

            // When
            request(FOREIGN, ADMIN_API);

            // Then
            assertThat(AccessTestSupport.auditCount(AccessAuditAction.BLOCKED)).isEqualTo(1);
        }

        @Test
        @DisplayName("이 인스턴스가 기억하지 못해도(다른 인스턴스가 이미 남김) 한 시간 안에는 다시 남기지 않는다")
        void request_recordedByOtherInstance_recordsOnce() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);
            request(FOREIGN, ADMIN_API);
            ipAccess.refresh();

            // When
            request(FOREIGN, ADMIN_API);

            // Then
            assertThat(AccessTestSupport.auditCount(AccessAuditAction.BLOCKED)).isEqualTo(1);
        }

        @Test
        @DisplayName("한 시간이 지나 다시 막히면 한 건을 더 남긴다")
        void request_sameAddressAfterHour_recordsAgain() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);
            request(FOREIGN, ADMIN_API);
            clock.advance(Duration.ofMinutes(61));

            // When
            request(FOREIGN, ADMIN_API);

            // Then
            assertThat(AccessTestSupport.auditCount(AccessAuditAction.BLOCKED)).isEqualTo(2);
        }

        @Test
        @DisplayName("다른 IP는 따로 남긴다")
        void request_differentAddresses_recordsEach() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN, null);
            request("203.0.113.5", ADMIN_API);

            // When
            request("203.0.113.6", ADMIN_API);

            // Then
            assertThat(AccessTestSupport.auditCount(AccessAuditAction.BLOCKED)).isEqualTo(2);
        }

        @Test
        @DisplayName("통과한 요청은 남기지 않는다")
        void request_allowed_recordsNothing() {
            // Given
            createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.ADMIN, null);

            // When
            request(FOREIGN, PUBLIC_API);

            // Then
            assertThat(AccessTestSupport.auditCount(AccessAuditAction.BLOCKED)).isZero();
        }
    }

    @Nested
    @DisplayName("blockedAccesses 테스트")
    class BlockedAccessesTest {

        @Test
        @DisplayName("막힌 접속 현황은 IP와 막힌 이유, 막은 규칙을 알려 준다")
        void blockedAccesses_afterBlock_reportsAddressAndVerdict() {
            // Given
            IpAccessRule rule = createRule(IpRuleKind.BLOCK, FOREIGN, IpRuleScope.SITE, null);
            request(FOREIGN, PUBLIC_API);

            // When
            List<BlockedAccess> blocked = ipAccess.blockedAccesses(null, null, PageRequest.of(0, 10))
                    .getContent();

            // Then
            assertThat(blocked).extracting(BlockedAccess::ip, BlockedAccess::adminArea, BlockedAccess::verdict,
                    BlockedAccess::ruleId)
                    .containsExactly(tuple(FOREIGN, false, IpAccessVerdict.BLOCKED,
                            rule.id()));
        }

        @Test
        @DisplayName("전용 허용 목록에 없어 막힌 접속은 이유가 NOT_ALLOW_LISTED다")
        void blockedAccesses_notAllowListed_reportsVerdict() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);
            request(FOREIGN, ADMIN_API);

            // When
            List<BlockedAccess> blocked = ipAccess.blockedAccesses(null, null, PageRequest.of(0, 10))
                    .getContent();

            // Then
            assertThat(blocked).extracting(BlockedAccess::verdict)
                    .containsExactly(IpAccessVerdict.NOT_ALLOW_LISTED);
        }
    }
}
