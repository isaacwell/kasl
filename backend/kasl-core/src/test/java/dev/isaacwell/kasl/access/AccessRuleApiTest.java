package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.AccessSettings;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * IP 접근 제어 API({@code /api/admin/access-rules}): 권한(최고관리자·재인증·사유), 규칙 추가·목록·삭제, "국내만" 변경, 상태, 미리 보기, <b>지금 접속한 IP를 막는
 * 변경의 저장 거부</b>.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AccessRuleApiTest {

    private static final String BASE = "/api/admin/access-rules";

    private static final String OFFICE = "203.0.113.5";

    private static final String DOMESTIC = "198.51.100.9";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private AuditLog auditLog;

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

    /** 재인증까지 마친 최고관리자. 그 뒤의 요청은 주어진 주소에서 온 것으로 보낸다. */
    private AdminBrowser createSuperAdminAt(String remoteAddress) {
        return admins.loginAsSuperAdmin()
                .reauthenticate()
                .remoteAddress(remoteAddress);
    }

    private IpAccessRule createRule(IpRuleKind kind, String range, IpRuleScope scope, @Nullable Instant expiresAt) {
        return ipAccess.addRule(new IpRuleDraft(kind, range, scope, expiresAt), "시험", null);
    }

    private static String createRuleBody(String kind, String range, @Nullable String scope, @Nullable Instant expiresAt,
            @Nullable String reason) {
        StringBuilder json = new StringBuilder("{\"kind\":\"" + kind + "\",\"range\":\"" + range + "\"");
        if (scope != null) {
            json.append(",\"scope\":\"")
                    .append(scope)
                    .append('"');
        }
        if (expiresAt != null) {
            json.append(",\"expiresAt\":\"")
                    .append(expiresAt)
                    .append('"');
        }
        if (reason != null) {
            json.append(",\"reason\":\"")
                    .append(reason)
                    .append('"');
        }
        return json.append('}')
                .toString();
    }

    private static MockHttpServletResponse deleteRule(AdminBrowser browser, long id, String body) {
        return browser.perform(MockMvcRequestBuilders.delete(BASE + "/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static List<String> ranges(AdminBrowser browser, MockHttpServletResponse response) {
        List<String> ranges = new ArrayList<>();
        for (JsonNode item : browser.json(response)
                .path("items")) {
            ranges.add(item.path("range")
                    .asString());
        }
        return ranges;
    }

    @Nested
    @DisplayName("권한 테스트")
    class PermissionTest {

        @Test
        @DisplayName("최고관리자가 아니면 규칙 목록을 볼 수 없다")
        void list_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자도 재인증하지 않으면 규칙 목록을 볼 수 없다")
        void list_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("reauth-required");
        }

        @Test
        @DisplayName("최고관리자도 재인증하지 않으면 규칙을 넣을 수 없다")
        void add_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("BLOCK", "203.0.113.77", null, null, "도배"));

            // Then
            assertThat(browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("reauth-required");
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void list_anonymous_isUnauthenticated() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("add 테스트")
    class AddTest {

        @Test
        @DisplayName("차단 규칙을 넣으면 201과 표준 표기의 대역을 돌려준다")
        void add_block_returnsCreatedRule() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE, createRuleBody("BLOCK", "198.51.100.77/24",
                    "SITE", clock.instant()
                            .plus(Duration.ofDays(30)),
                    "글 도배"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("range")
                    .asString()).isEqualTo("201 198.51.100.0/24");
        }

        @Test
        @DisplayName("넣은 규칙은 바로 적용된다")
        void add_block_appliesImmediately() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);
            browser.postJson(BASE, createRuleBody("BLOCK", "198.51.100.77", "SITE", null, "글 도배"));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .remoteAddress("198.51.100.77")
                    .get("/api/public/test/ping");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("사유가 없으면 400이다")
        void add_withoutReason_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("BLOCK", "198.51.100.77", null, null, null));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("대역 표기가 틀리면 400이고 어느 항목인지 알려 준다")
        void add_invalidRange_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("BLOCK", "198.51.100.77/40", null, null, "시험"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 range");
        }

        @Test
        @DisplayName("예외 허용에 만료일이 없으면 400이다")
        void add_exceptionWithoutExpiry_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("ALLOW_EXCEPTION", "192.0.2.10", null, null, "해외 출장"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 expiresAt");
        }

        @Test
        @DisplayName("만료일이 지난 시각이면 400이다")
        void add_expiryInPast_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE, createRuleBody("BLOCK", "198.51.100.77", null,
                    clock.instant()
                            .minusSeconds(1),
                    "시험"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("허용 규칙에 사이트 전체 범위를 주면 400이다")
        void add_allowWithSiteScope_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("ALLOW_ONLY", "203.0.113.0/24", "SITE", null, "사무실"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("같은 종류에 같은 대역의 규칙이 이미 있으면 409다")
        void add_duplicate_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);
            createRule(IpRuleKind.BLOCK, "198.51.100.77", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("BLOCK", "198.51.100.77", null, null, "다시"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("규칙을 넣으면 사유와 함께 감사 로그에 남는다")
        void add_block_recordsAuditWithReason() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            browser.postJson(BASE, createRuleBody("BLOCK", "198.51.100.77", null, null, "글 도배"));

            // Then
            assertThat(AccessTestSupport.auditDetails(AccessAuditAction.RULE_ADD, "reason")).containsExactly("글 도배");
        }

        @Test
        @DisplayName("IPv6 대역의 규칙을 넣을 수 있다")
        void add_ipv6Range_returnsCanonicalRange() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("BLOCK", "2001:db8:1:0:0:0:0:0/48", null, null, "시험"));

            // Then
            assertThat(browser.json(response)
                    .path("range")
                    .asString()).isEqualTo("2001:db8:1::/48");
        }
    }

    @Nested
    @DisplayName("자기 잠금 방지 테스트")
    class SelfLockoutTest {

        @Test
        @DisplayName("지금 접속한 IP를 막는 차단 규칙은 저장하지 않고 409 ip-self-lockout으로 답한다")
        void add_blockCoveringCurrentAddress_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("BLOCK", "203.0.113.0/24", null, null, "대역 차단"));

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("409 ip-self-lockout");
        }

        @Test
        @DisplayName("거부한 차단 규칙은 DB에 남지 않는다")
        void add_blockCoveringCurrentAddress_storesNothing() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            browser.postJson(BASE, createRuleBody("BLOCK", "203.0.113.0/24", "SITE", null, "대역 차단"));

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)).isEmpty();
        }

        @Test
        @DisplayName("지금 접속한 IP가 빠진 전용 허용 규칙은 저장하지 않는다")
        void add_allowOnlyWithoutCurrentAddress_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("ALLOW_ONLY", "198.51.100.0/24", null, null, "본사"));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("지금 접속한 IP가 든 전용 허용 규칙은 저장한다")
        void add_allowOnlyWithCurrentAddress_isCreated() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE,
                    createRuleBody("ALLOW_ONLY", "203.0.113.0/24", null, null, "사무실"));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("지금 접속한 IP를 들여보내는 하나뿐인 전용 허용 규칙은 다른 전용 허용 규칙이 남는 한 지울 수 없다")
        void remove_allowOnlyCoveringCurrentAddress_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);
            IpAccessRule mine = createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24", IpRuleScope.ADMIN, null);
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, null);

            // When
            MockHttpServletResponse response = deleteRule(browser, mine.id(), "{\"reason\":\"정리\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("409 ip-self-lockout");
        }

        @Test
        @DisplayName("국외 IP에서 접속한 채로는 '국내만'을 켤 수 없다")
        void setDomesticOnly_fromForeignAddress_isRejected() {
            // Given
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/domestic-only",
                    "{\"enabled\":true,\"reason\":\"보안 강화\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .path("code")
                    .asString()).isEqualTo("409 ip-self-lockout");
        }

        @Test
        @DisplayName("거부한 '국내만' 변경은 저장되지 않는다")
        void setDomesticOnly_fromForeignAddress_keepsSetting() {
            // Given
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            browser.putJson(BASE + "/domestic-only", "{\"enabled\":true,\"reason\":\"보안 강화\"}");

            // Then
            assertThat(ipAccess.domesticOnly()).isFalse();
        }

        @Test
        @DisplayName("국외 IP라도 예외 허용에 먼저 넣었으면 '국내만'을 켤 수 있다")
        void setDomesticOnly_fromExceptedAddress_isAccepted() {
            // Given
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            createRule(IpRuleKind.ALLOW_EXCEPTION, OFFICE, IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(7)));
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/domestic-only",
                    "{\"enabled\":true,\"reason\":\"보안 강화\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("종류로 걸러 최근에 넣은 것부터 준다")
        void list_byKind_returnsNewestFirst() {
            // Given
            createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, null);
            createRule(IpRuleKind.ALLOW_EXCEPTION, "192.0.2.10", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(7)));
            createRule(IpRuleKind.BLOCK, "198.51.100.2", IpRuleScope.SITE, null);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.get(BASE + "?kind=BLOCK");

            // Then
            assertThat(ranges(browser, response)).containsExactly("198.51.100.2", "198.51.100.1");
        }

        @Test
        @DisplayName("만료된 규칙은 기본으로 목록에서 뺀다")
        void list_default_excludesExpired() {
            // Given
            createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofMinutes(1)));
            createRule(IpRuleKind.BLOCK, "198.51.100.2", IpRuleScope.ADMIN, null);
            AdminBrowser browser = createSuperAdminAt(OFFICE);
            clock.advance(Duration.ofMinutes(2));

            // When
            MockHttpServletResponse response = browser.get(BASE);

            // Then
            assertThat(ranges(browser, response)).containsExactly("198.51.100.2");
        }

        @Test
        @DisplayName("includeExpired를 주면 만료된 규칙도 만료 표시와 함께 준다")
        void list_includeExpired_marksExpired() {
            // Given
            createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofMinutes(1)));
            AdminBrowser browser = createSuperAdminAt(OFFICE);
            clock.advance(Duration.ofMinutes(2));

            // When
            MockHttpServletResponse response = browser.get(BASE + "?includeExpired=true");

            // Then
            assertThat(browser.json(response)
                    .path("items")
                    .path(0)
                    .path("expired")
                    .asBoolean()).isTrue();
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("만료된 규칙만 지우고, 적용 중이거나 만료일이 없는 규칙은 남긴다")
        void purgeExpired_mixedRules_deletesOnlyExpired() {
            // Given
            createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofMinutes(1)));
            createRule(IpRuleKind.ALLOW_EXCEPTION, "192.0.2.10", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofMinutes(1)));
            createRule(IpRuleKind.BLOCK, "198.51.100.2", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofDays(1)));
            createRule(IpRuleKind.BLOCK, "198.51.100.3", IpRuleScope.ADMIN, null);
            clock.advance(Duration.ofMinutes(1));

            // When
            int deleted = ipAccess.purgeExpired();

            // Then
            assertThat(deleted).isEqualTo(2);
            assertThat(ipAccess.allRules()).extracting(IpAccessRule::range)
                    .containsExactly("198.51.100.2", "198.51.100.3");
        }

        @Test
        @DisplayName("지운 건수를 시스템의 파기 기록으로 감사 로그에 남기고, 지운 대역은 적지 않는다")
        void purgeExpired_expiredRule_recordsCount() {
            // Given
            createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, clock.instant()
                    .plus(Duration.ofMinutes(1)));
            clock.advance(Duration.ofMinutes(2));

            // When
            ipAccess.purgeExpired();

            // Then
            AuditRecord record = auditLog.find(AuditLogQuery.builder()
                    .action(AccessAuditAction.RULE_PURGE)
                    .build(), PageRequest.of(0, 1))
                    .getContent()
                    .getFirst();
            assertThat(record.actorType()).isEqualTo(AuditActorType.SYSTEM);
            assertThat(record.detail()).isEqualTo(Map.of("count", 1));
        }
    }

    @Nested
    @DisplayName("remove 테스트")
    class RemoveTest {

        @Test
        @DisplayName("규칙을 지우면 204이고 규칙이 없어진다")
        void remove_existingRule_deletes() {
            // Given
            IpAccessRule rule = createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, null);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = deleteRule(browser, rule.id(), "{\"reason\":\"오탐\"}");

            // Then
            assertThat(response.getStatus() + " " + AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)
                    .size()).isEqualTo("204 0");
        }

        @Test
        @DisplayName("사유 없이 지울 수 없다")
        void remove_withoutReason_isRejected() {
            // Given
            IpAccessRule rule = createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, null);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = deleteRule(browser, rule.id(), "{\"reason\":\" \"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("없는 규칙이면 404다")
        void remove_unknownRule_isNotFound() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = deleteRule(browser, 987654, "{\"reason\":\"정리\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("지운 것도 사유와 함께 감사 로그에 남는다")
        void remove_existingRule_recordsAudit() {
            // Given
            IpAccessRule rule = createRule(IpRuleKind.BLOCK, "198.51.100.1", IpRuleScope.ADMIN, null);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            deleteRule(browser, rule.id(), "{\"reason\":\"오탐\"}");

            // Then
            assertThat(AccessTestSupport.auditDetails(AccessAuditAction.RULE_REMOVE, "reason")).containsExactly("오탐");
        }
    }

    @Nested
    @DisplayName("setDomesticOnly 테스트")
    class SetDomesticOnlyTest {

        @Test
        @DisplayName("'국내만'을 끄면 설정이 꺼진다")
        void setDomesticOnly_disable_turnsOff() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            browser.putJson(BASE + "/domestic-only", "{\"enabled\":false,\"reason\":\"해외 지부 개설\"}");

            // Then
            assertThat(ipAccess.domesticOnly()).isFalse();
        }

        @Test
        @DisplayName("사유가 없으면 400이다")
        void setDomesticOnly_withoutReason_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.putJson(BASE + "/domestic-only", "{\"enabled\":false}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("변경은 설정 변경으로 감사 로그에 남는다")
        void setDomesticOnly_disable_recordsSettingChange() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            browser.putJson(BASE + "/domestic-only", "{\"enabled\":false,\"reason\":\"해외 지부 개설\"}");

            // Then
            assertThat(AccessTestSupport.db()
                    .sql("SELECT detail->>'reason' FROM kasl_audit.audit_log WHERE action = 'setting.change' "
                            + "AND target_id = 'kasl.access.admin-domestic-only' AND detail->>'after' = 'false'")
                    .query(String.class)
                    .list()).containsExactly("해외 지부 개설");
        }
    }

    @Nested
    @DisplayName("status 테스트")
    class StatusTest {

        @Test
        @DisplayName("서버가 본 지금 접속한 IP를 알려 준다")
        void status_reportsCurrentAddress() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.get(BASE + "/status");

            // Then
            assertThat(browser.json(response)
                    .path("currentIp")
                    .asString()).isEqualTo(OFFICE);
        }

        @Test
        @DisplayName("전용 허용의 수와 모두 만료되는 시각을 알려 주고, 만료일이 없는 규칙이 하나라도 있으면 시각이 없다")
        void status_allowOnlyRules_reportsWhenAllExpire() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);
            Instant first = clock.instant()
                    .plus(Duration.ofDays(1));
            Instant last = clock.instant()
                    .plus(Duration.ofDays(3));
            createRule(IpRuleKind.ALLOW_ONLY, "203.0.113.0/24", IpRuleScope.ADMIN, last);
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN, first);

            // When
            JsonNode expiring = browser.json(browser.get(BASE + "/status"));
            createRule(IpRuleKind.ALLOW_ONLY, "192.0.2.0/24", IpRuleScope.ADMIN, null);
            JsonNode kept = browser.json(browser.get(BASE + "/status"));

            // Then
            assertThat(expiring.path("allowOnlyRules")
                    .asInt() + " "
                    + expiring.path("allowOnlyEndsAt")
                            .asString())
                    .isEqualTo("2 " + last);
            assertThat(kept.path("allowOnlyRules")
                    .asInt() + " "
                    + kept.path("allowOnlyEndsAt")
                            .isNull())
                    .isEqualTo("3 true");
        }

        @Test
        @DisplayName("국내 IP 목록이 없으면 '국내만'이 켜져 있어도 적용되지 않는다고 알려 준다")
        void status_listMissing_reportsNotEnforced() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            JsonNode status = browser.json(browser.get(BASE + "/status"));

            // Then
            assertThat(status.path("domesticOnly")
                    .asBoolean() + " "
                    + status.path("domesticOnlyEnforced")
                            .asBoolean()
                    + " " + status.path("krList")
                            .path("problem")
                            .asString())
                    .isEqualTo("true false MISSING");
        }

        @Test
        @DisplayName("국내 IP 목록이 있으면 대역 수와 지금 IP가 국내인지를 알려 준다")
        void status_listLoaded_reportsRangesAndDomestic() {
            // Given
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            AdminBrowser browser = createSuperAdminAt(DOMESTIC);

            // When
            JsonNode status = browser.json(browser.get(BASE + "/status"));

            // Then
            assertThat(status.path("krList")
                    .path("ipv4Ranges")
                    .asInt() + " "
                    + status.path("krList")
                            .path("ipv6Ranges")
                            .asInt()
                    + " " + status.path("currentIpDomestic")
                            .asBoolean())
                    .isEqualTo("1 1 true");
        }

        @Test
        @DisplayName("값이 없는 항목은 생략하지 않고 null로 낸다")
        void status_listMissing_keepsNullFields() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            JsonNode status = browser.json(browser.get(BASE + "/status"));

            // Then
            assertThat(status.path("krList")
                    .has("lastUpdate") && status.has("currentIpDomestic")).isTrue();
        }
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("지금 접속한 IP를 막는 규칙이면 저장 전에 막힌다고 알려 준다")
        void check_blockCoveringCurrentAddress_wouldBlock() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            JsonNode result = browser.json(browser.postJson(BASE + "/check",
                    "{\"change\":\"ADD_RULE\",\"kind\":\"BLOCK\",\"range\":\"203.0.113.0/24\"}"));

            // Then
            assertThat(result.path("wouldBlock")
                    .asBoolean() + " "
                    + result.path("verdict")
                            .asString())
                    .isEqualTo("true BLOCKED");
        }

        @Test
        @DisplayName("지금 접속한 IP와 관계없는 규칙이면 막히지 않는다고 알려 준다")
        void check_unrelatedBlock_wouldNotBlock() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            JsonNode result = browser.json(browser.postJson(BASE + "/check",
                    "{\"change\":\"ADD_RULE\",\"kind\":\"BLOCK\",\"range\":\"198.51.100.0/24\"}"));

            // Then
            assertThat(result.path("wouldBlock")
                    .asBoolean()).isFalse();
        }

        @Test
        @DisplayName("미리 보기는 아무것도 저장하지 않는다")
        void check_addRule_storesNothing() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            browser.postJson(BASE + "/check",
                    "{\"change\":\"ADD_RULE\",\"kind\":\"BLOCK\",\"range\":\"198.51.100.0/24\"}");

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)).isEmpty();
        }

        @Test
        @DisplayName("'국내만'을 켜면 국외 IP인 지금 접속이 막힌다고 알려 준다")
        void check_enableDomesticOnlyFromForeignAddress_wouldBlock() {
            // Given
            settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, false, SettingChange.because("시험"));
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            JsonNode result = browser.json(
                    browser.postJson(BASE + "/check", "{\"change\":\"SET_DOMESTIC_ONLY\",\"enabled\":true}"));

            // Then
            assertThat(result.path("verdict")
                    .asString()).isEqualTo("NOT_DOMESTIC");
        }

        @Test
        @DisplayName("변경의 종류에 필요한 값이 빠지면 400이다")
        void check_missingRange_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminAt(OFFICE);

            // When
            MockHttpServletResponse response = browser.postJson(BASE + "/check",
                    "{\"change\":\"ADD_RULE\",\"kind\":\"BLOCK\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }
}
