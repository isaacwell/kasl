package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 법적 보류가 걸린 회원의 정보주체 요구는 최고관리자만 처리한다. 보류와 요구 가운데 어느 것이 먼저였는지, 어디로 접수했는지와 관계없이 읽을 때의 보류로 정한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberPrivacyRequestHoldTest {

    private static final String REQUESTS = "/api/admin/privacy-requests";

    private static final String HOLDS = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PrivacyRequests requests;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    private long createMember(String name) {
        String email = MemberFixtures.email(name);
        MemberFixtures.activeMember(admins, mails, email, "회원 " + name);
        return MemberFixtures.memberId(email);
    }

    private AdminBrowser createHandler() {
        return admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE", "privacy-requests:UPDATE");
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private long createHold(long memberId) {
        AdminBrowser admin = createSuperAdmin();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":" + memberId
                + ",\"basis\":\"OTHER\",\"reason\":\"보전 요청 공문\",\"reference\":\"시험-2026-0199\",\"expiresOn\":\""
                + today().plusDays(60) + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private void releaseHold(long holdId) {
        AdminBrowser admin = createSuperAdmin();
        assertThat(admin.postJson(HOLDS + "/" + holdId + "/release", "{\"reason\":\"종결 통보\",\"version\":0}")
                .getStatus()).as("보류 해제 응답")
                .isEqualTo(200);
    }

    /** 홈페이지로 낸 열람 요구. 대상은 비어 있다. */
    private long createOnlineRequest() {
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.postJson("/api/public/privacy-requests", "{\"kinds\":[\"ACCESS\"],"
                + "\"relation\":\"SELF\",\"requestDetail\":\"제 정보를 보여 주세요\",\"requesterName\":\"김방문\","
                + "\"requesterContact\":\"visitor-0119@example.com\",\"website\":\"\"}"))
                .get("id")
                .asLong();
    }

    /** 담당자가 접수 내용의 수정에서 대상 회원을 고른다. */
    private MockHttpServletResponse linkMember(AdminBrowser admin, long requestId, long memberId, long version) {
        return admin.putJson(REQUESTS + "/" + requestId, "{\"receivedOn\":\"" + today()
                + "\",\"channel\":\"ONLINE\",\"kinds\":[\"ACCESS\"],\"relation\":\"SELF\","
                + "\"requestDetail\":\"제 정보를 보여 주세요\",\"requesterName\":\"김방문\","
                + "\"requesterContact\":\"visitor-0119@example.com\",\"subjectRefs\":[\"member:" + memberId
                + "\"],\"version\":" + version + "}");
    }

    private MockHttpServletResponse decide(AdminBrowser admin, long requestId, String outcome) {
        long version = admin.json(admin.get(REQUESTS + "/" + requestId))
                .get("version")
                .asLong();
        return admin.postJson(REQUESTS + "/" + requestId + "/decision",
                "{\"identityCheck\":\"회신 메일로 확인\",\"outcome\":\"" + outcome + "\",\"version\":" + version + "}");
    }

    private static String statusAndCode(AdminBrowser admin, MockHttpServletResponse response) {
        return response.getStatus() == 200
                ? "200"
                : response.getStatus() + " " + admin.json(response)
                        .path("code")
                        .asString();
    }

    @Nested
    @DisplayName("decide 테스트")
    class DecideTest {

        @Test
        @DisplayName("홈페이지로 온 요구 뒤에 그 회원의 보류가 걸리면 담당자의 결정·통지·\"요구가 아님\"은 모두 최고관리자가 필요하다고 거절된다")
        void handle_holdAfterRequest_needsSuperAdmin() {
            // Given
            long memberId = createMember("hold-after");
            long requestId = createOnlineRequest();
            AdminBrowser handler = createHandler();
            linkMember(handler, requestId, memberId, 0);
            createHold(memberId);

            // When
            List<String> answers = List.of(statusAndCode(handler, decide(handler, requestId, "DONE")),
                    statusAndCode(handler, handler.postJson(REQUESTS + "/" + requestId + "/notice",
                            "{\"notifiedOn\":\"" + today() + "\",\"method\":\"이메일\",\"version\":1}")),
                    statusAndCode(handler, handler.postJson(REQUESTS + "/" + requestId + "/dismiss",
                            "{\"reason\":\"광고\",\"version\":1}")));

            // Then
            assertThat(answers).containsOnly("409 super-admin-required");
        }

        @Test
        @DisplayName("보류가 걸린 회원의 요구는 최고관리자도 \"보유 정보 없음\"으로 결정하지 못한다")
        void decide_noDataWhileHeld_isRejected() {
            // Given
            long memberId = createMember("hold-no-data");
            long requestId = createOnlineRequest();
            linkMember(createHandler(), requestId, memberId, 0);
            createHold(memberId);

            // When
            MockHttpServletResponse response = decide(createSuperAdmin(), requestId, "NO_DATA");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("회원 없이 접수한 요구를 보류 중인 회원에 이으면 그때부터 최고관리자만 처리한다")
        void decide_linkedToHeldMemberByUpdate_needsSuperAdmin() {
            // Given
            long memberId = createMember("hold-before");
            createHold(memberId);
            long requestId = createOnlineRequest();
            AdminBrowser handler = createHandler();

            // When
            int linked = linkMember(handler, requestId, memberId, 0).getStatus();
            MockHttpServletResponse decided = decide(handler, requestId, "DONE");

            // Then
            assertThat(linked + " " + statusAndCode(handler, decided)).isEqualTo("200 409 super-admin-required");
        }

        @Test
        @DisplayName("보류를 해제하면 담당자가 처리할 수 있고 \"보유 정보 없음\"으로도 결정한다")
        void decide_afterRelease_isOpenToHandler() {
            // Given
            long memberId = createMember("hold-released");
            long holdId = createHold(memberId);
            AdminBrowser handler = createHandler();
            long requestId = handler.json(handler.postJson(REQUESTS, "{\"receivedOn\":\"" + today()
                    + "\",\"channel\":\"EMAIL\",\"kinds\":[\"ACCESS\"],\"relation\":\"SELF\","
                    + "\"requestDetail\":\"열람\",\"requesterName\":\"홍길동\",\"requesterContact\":\"hong@example.com\","
                    + "\"subjectRefs\":[\"member:" + memberId + "\"],\"version\":0}"))
                    .get("id")
                    .asLong();
            String held = statusAndCode(handler, decide(handler, requestId, "NO_DATA"));
            releaseHold(holdId);

            // When
            MockHttpServletResponse decided = decide(handler, requestId, "NO_DATA");

            // Then
            assertThat(held + " " + statusAndCode(handler, decided)).isEqualTo("409 super-admin-required 200");
        }

        @Test
        @DisplayName("이어진 보류가 끝나도 그 회원에게 다른 보류가 살아 있으면 계속 최고관리자만 처리한다")
        void decide_otherActiveHold_needsSuperAdmin() {
            // Given
            long memberId = createMember("hold-second");
            long first = createHold(memberId);
            long second = createHold(memberId);
            AdminBrowser handler = createHandler();
            long requestId = createOnlineRequest();
            linkMember(handler, requestId, memberId, 0);
            releaseHold(first);

            // When
            MockHttpServletResponse decided = decide(handler, requestId, "DONE");

            // Then
            AdminBrowser superAdmin = createSuperAdmin();
            assertThat(statusAndCode(handler, decided) + " " + (superAdmin.json(superAdmin.get(REQUESTS + "/"
                    + requestId))
                    .get("holdId")
                    .asLong() == second)).isEqualTo("409 super-admin-required true");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("목록에도 지금 보류가 걸린 회원의 요구만 최고관리자가 처리한다는 표시가 붙고 담당자에게 보류의 번호는 주지 않는다")
        void list_marksOnlyHeldMembers() {
            // Given
            long held = createMember("list-held");
            long free = createMember("list-free");
            AdminBrowser handler = createHandler();
            long heldRequest = createOnlineRequest();
            long freeRequest = createOnlineRequest();
            linkMember(handler, heldRequest, held, 0);
            linkMember(handler, freeRequest, free, 0);
            createHold(held);

            // When
            JsonNode items = handler.json(handler.get(REQUESTS))
                    .get("items");

            // Then
            assertThat(items.valueStream()
                    .map(item -> item.get("id")
                            .asLong() + " "
                            + item.get("superAdminRequired")
                                    .asBoolean()
                            + " " + item.get("holdId")
                                    .isNull())
                    .toList()).containsExactlyInAnyOrder(heldRequest + " true true", freeRequest + " false true");
        }
    }

    @Nested
    @DisplayName("due 테스트")
    class DueTest {

        @Test
        @DisplayName("기한이 다가온 요구가 모두 지금 보류 중인 회원의 것일 때만 최고관리자의 일로 알리고, 해제하면 담당자의 일로 돌아온다")
        void due_holdOnly_followsCurrentHold() {
            // Given
            long memberId = createMember("due-held");
            long requestId = createOnlineRequest();
            linkMember(createHandler(), requestId, memberId, 0);
            clock.advance(Duration.ofDays(8));
            boolean before = requests.due()
                    .holdOnly();
            long holdId = createHold(memberId);

            // When
            boolean held = requests.due()
                    .holdOnly();
            releaseHold(holdId);
            boolean after = requests.due()
                    .holdOnly();

            // Then
            assertThat(List.of(before, held, after)).containsExactly(false, true, false);
        }
    }
}
