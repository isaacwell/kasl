package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 내 정보의 열람 안내 (개인정보 보호법 제35조): 제3자 제공 현황은 운영자가 "보임"으로 고른 기록만, 열람 요구에 답변할 때 넣는 안내 문구는 사이트가 누구에게나 보이기로 골랐을 때만 보인다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberAccessInfoTest {

    private static final String HOLDS = "/api/admin/retention-holds";

    private static final String ACCESS_INFO = "/api/member/me/access-info";

    private static final String PROVISIONS = "/api/admin/privacy-provisions";

    private static final String SUBJECTS = "/api/admin/data-subjects";

    /** 대장 행의 입력(1호 별도 동의로 이용·제공함, 보임). */
    private String provision(String useType, String scopes) {
        return "{\"useType\":\"" + useType + "\",\"status\":\"PROVIDED\",\"recipientOrg\":\""
                + ("THIRD_PARTY".equals(useType) ? "가상 행사 대행사" : "가상 연구 부서")
                + "\",\"purpose\":\"행사 운영\",\"basisArticle\":\"A18_2\",\"basisItem\":1,\"items\":\"닉네임\",\"providedOn\":\""
                + today() + "\",\"limitationRequest\":\"목적 외 사용 금지\","
                + "\"visibility\":\"SHOWN\",\"choiceReason\":\"시험\",\"scopes\":" + scopes + ",\"version\":0}";
    }

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    /** 그 회원에 영장 보류를 걸고, 넘긴 자료 기록을 보임·숨김으로 하나씩 적는다. */
    private void createProvisions(long memberId) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse hold = admin.postJson(HOLDS, "{\"targetType\":\"member\",\"targetId\":" + memberId
                + ",\"basis\":\"COURT_ORDER\",\"reason\":\"압수수색 영장\",\"reference\":\"시험-2026-0500\","
                + "\"expiresOn\":\"" + today().plusDays(60) + "\"" + RetentionHoldRequests.requiredFields("COURT_ORDER")
                + "}");
        long holdId = admin.json(hold)
                .get("id")
                .asLong();
        admin.postJson(HOLDS + "/" + holdId + "/provisions", "{\"providedOn\":\"" + today()
                + "\",\"recipient\":\"가상경찰서 사이버팀\",\"purpose\":\"범죄 수사\",\"items\":\"가입 정보와 접속 기록\",\"requestType\":\"WARRANT\","
                + "\"visibility\":\"SHOWN\",\"choiceReason\":\"비밀유지 요청 없음\"}");
        admin.postJson(HOLDS + "/" + holdId + "/provisions", "{\"providedOn\":\"" + today()
                + "\",\"recipient\":\"숨긴 기관\",\"purpose\":\"범죄 수사\",\"items\":\"숨긴 항목\",\"requestType\":\"WARRANT\","
                + "\"visibility\":\"HIDDEN\",\"hiddenBasis\":\"통신비밀보호법 제11조\",\"choiceReason\":\"비밀유지 요청\"}");
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("제3자 제공 현황에는 보임으로 고른 기록만 나오고 숨긴 기록은 건수도 나오지 않는다")
        void get_shownAndHiddenProvisions_returnsShownOnly() {
            // Given
            String email = MemberFixtures.email("access-info");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "열람 회원");
            createProvisions(MemberFixtures.memberId(email));

            // When
            JsonNode info = member.json(member.get(ACCESS_INFO));

            // Then
            assertThat(info.get("provisions")
                    .size() + " "
                    + info.get("provisions")
                            .get(0)
                            .get("recipient")
                            .asString()
                    + " " + info.get("provisions")
                            .get(0)
                            .get("basisArticle")
                            .asString()
                    + " " + info.toString()
                            .contains("숨긴"))
                    .isEqualTo("1 가상경찰서 사이버팀 WARRANT false");
        }

        @Test
        @DisplayName("회원 묶음으로 적은 기록은 기준일 명단에 든 회원에게만 보이고 나중에 가입한 회원에게는 보이지 않는다")
        void get_groupScope_showsSnapshotMembersOnly() {
            // Given
            String email = MemberFixtures.email("group-before");
            AdminBrowser before = MemberFixtures.activeMember(admins, mails, email, "먼저 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            int count = admin.json(admin.postJson(SUBJECTS + "/group-preview", "{\"context\":\"provisions\","
                    + "\"type\":\"member\",\"condition\":{},\"asOf\":\"" + today() + "\"}"))
                    .get("count")
                    .asInt();
            MockHttpServletResponse created = admin.postJson(PROVISIONS, provision("THIRD_PARTY",
                    "[{\"method\":\"GROUP\",\"subjectType\":\"member\",\"condition\":{},\"asOf\":\"" + today()
                            + "\",\"confirmedCount\":" + count + "}]"));
            AdminBrowser after = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("group-after"),
                    "나중 회원");

            // When
            JsonNode beforeInfo = before.json(before.get(ACCESS_INFO));
            JsonNode afterInfo = after.json(after.get(ACCESS_INFO));

            // Then
            assertThat(created.getStatus() + " " + beforeInfo.get("provisions")
                    .size() + " "
                    + afterInfo.get("provisions")
                            .size())
                    .isEqualTo("201 1 0");
        }

        @Test
        @DisplayName("목적 외 이용은 제3자 제공 현황이 아니라 추가로 이용한 목적(additionalUses)으로 나뉘어 보인다")
        void get_purposeOutUse_isSeparated() {
            // Given
            String email = MemberFixtures.email("purpose-out");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "이용 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admin.postJson(PROVISIONS, provision("PURPOSE_OUT_USE",
                    "[{\"method\":\"PICKED\",\"subjectType\":\"member\",\"subjectRefs\":[\"member:"
                            + MemberFixtures.memberId(email) + "\"]}]"));

            // When
            JsonNode info = member.json(member.get(ACCESS_INFO));

            // Then
            assertThat(info.get("provisions")
                    .size() + " "
                    + info.get("additionalUses")
                            .size()
                    + " " + info.at("/additionalUses/0/recipient")
                            .asString())
                    .isEqualTo("0 1 가상 연구 부서");
        }

        @Test
        @DisplayName("회원 찾기는 이메일을 가려 보이고 회원 종류가 종류 목록에 나온다")
        void search_member_masksEmail() {
            // Given
            String email = MemberFixtures.email("search-me");
            MemberFixtures.activeMember(admins, mails, email, "찾을 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode kinds = admin.json(admin.get(SUBJECTS + "/kinds?context=provisions"));
            JsonNode found = admin.json(admin.get(SUBJECTS + "/search?context=provisions&type=member&q=찾을"));

            // Then
            assertThat(kinds.toString()
                    .contains("\"type\":\"member\"") + " "
                    + found.at("/items/0/ref")
                            .asString()
                    + " " + found.at("/items/0/secondary")
                            .asString()
                            .contains("***")
                    + " " + found.at("/items/0/status")
                            .asString())
                    .isEqualTo("true member:" + MemberFixtures.memberId(email) + " true 활성");
        }

        @Test
        @DisplayName("다른 회원에게 넘긴 기록은 보이지 않는다")
        void get_otherMembersProvision_isEmpty() {
            // Given
            String target = MemberFixtures.email("held");
            MemberFixtures.activeMember(admins, mails, target, "대상 회원");
            createProvisions(MemberFixtures.memberId(target));
            AdminBrowser other = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("other"), "다른 회원");

            // When
            JsonNode info = other.json(other.get(ACCESS_INFO));

            // Then
            assertThat(info.get("provisions")
                    .size()).isZero();
        }

        @Test
        @DisplayName("사이트가 안내 문구를 누구에게나 보이기로 고르면 그 문구가 나오고, 고르지 않았으면 비어 있다")
        void get_accessResponseNoticeIncluded_returnsText() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("notice"), "문구");
            String before = member.json(member.get(ACCESS_INFO))
                    .get("accessResponseNotice")
                    .toString();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admin.putJson(HOLDS + "/access-response-notice",
                    "{\"choice\":\"INCLUDE\",\"text\":\"법률이 제한하는 정보는 포함되지 않을 수 있습니다.\"}");

            // When
            JsonNode info = member.json(member.get(ACCESS_INFO));

            // Then
            assertThat(before + " " + info.get("accessResponseNotice")
                    .asString()).isEqualTo("null 법률이 제한하는 정보는 포함되지 않을 수 있습니다.");
        }

        @Test
        @DisplayName("사이트가 안내 문구를 고치지 않았으면 이 화면에 맞춘 기본 문구가 나온다")
        void get_accessResponseNoticeWithoutText_returnsScreenDefault() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("notice"), "문구");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            admin.putJson(HOLDS + "/access-response-notice", "{\"choice\":\"INCLUDE\",\"text\":\"\"}");

            // When
            JsonNode info = member.json(member.get(ACCESS_INFO));

            // Then
            assertThat(info.get("accessResponseNotice")
                    .asString()).contains("이 화면에 나오지 않을 수 있습니다")
                    .doesNotContain("이 응답");
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void get_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(ACCESS_INFO);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }
}
