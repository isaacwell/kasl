package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.internal.MemberConsents;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberConsentOption;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberConsentState;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 제공받는 자 목록에서 만든 회원의 제공 동의 항목 (개인정보 보호법 제17조 ① 1호·② 후단).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberProvisionConsentTest {

    private static final String RECIPIENTS = "/api/admin/privacy-provisions/recipients";

    private static final String PROVISIONS = "/api/admin/privacy-provisions";

    private static final String ACCESS_INFO = "/api/member/me/access-info";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberConsents consents;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    /** 회원 가입·내 정보에서 동의를 받아 주는 목록 항목. */
    private String recipient(String delivery, String retention, long version) {
        return "{\"thirdPartyConfirmed\":true,\"name\":\"가상 협력기관\",\"contact\":\"02-000-0000\","
                + "\"purpose\":\"공동 행사 운영\",\"items\":\"닉네임, 이메일\",\"recipientRetention\":\"" + retention
                + "\",\"basisArticle\":\"A17_1_1\",\"basisReason\":\"회원에게 동의를 받음\","
                + "\"consentSource\":\"MEMBER_ITEM\",\"subjectType\":\"member\",\"refusalDisadvantageExists\":false,"
                + "\"delivery\":\"" + delivery + "\",\"deliveryReason\":\"시험\",\"overseas\":false,"
                + "\"visibility\":\"SHOWN\",\"startedOn\":\"" + today() + "\",\"reason\":\"시험\",\"version\":"
                + version + "}";
    }

    private static JsonNode register(AdminBrowser admin, String body) {
        MockHttpServletResponse response = admin.postJson(RECIPIENTS, body);
        assertThat(response.getStatus()).as("목록 등록 응답")
                .isEqualTo(201);
        return admin.json(response);
    }

    @Nested
    @DisplayName("options 테스트")
    class OptionsTest {

        @Test
        @DisplayName("목록 항목마다 동의 항목(provision-<id>, 버전 r<버전>)이 생기고 다섯 사항을 함께 알린다")
        void options_memberItem_addsProvisionConsent() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = register(admin, recipient("PER_ROUND", "행사 뒤 1년", 0)).get("id")
                    .asLong();

            // When
            MemberConsentOption option = consents.options(Locale.KOREAN)
                    .stream()
                    .filter(found -> found.item()
                            .equals("provision-" + id))
                    .findFirst()
                    .orElseThrow();

            // Then
            assertThat(List.of(option.version(), option.label(), String.valueOf(option.provision())))
                    .containsExactly("r1", "개인정보 제3자 제공 동의: 가상 협력기관에 아래와 같이 개인정보를 제공하는 데 동의합니다.",
                            "MemberProvisionNotice[recipient=가상 협력기관, contact=02-000-0000, purpose=공동 행사 운영, "
                                    + "items=닉네임, 이메일, retention=행사 뒤 1년, "
                                    + "refusalDisadvantage=동의를 거부할 권리가 있습니다. 거부해도 불이익은 없습니다.]");
        }
    }

    @Nested
    @DisplayName("states 테스트")
    class StatesTest {

        @Test
        @DisplayName("동의 고지 사항이 바뀌어 버전이 오르면 예전 버전에 동의한 회원은 다시 동의해야 한다 (제17조 ② 후단)")
        void states_revisionBumped_requiresReconsent() {
            // Given
            String email = MemberFixtures.email("provision-reconsent");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시 동의");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = register(admin, recipient("PER_ROUND", "행사 뒤 1년", 0)).get("id")
                    .asLong();
            member.putJson("/api/member/me/consents/provision-" + id, "{}");

            // When
            admin.putJson(RECIPIENTS + "/" + id, recipient("PER_ROUND", "행사 뒤 2년", 0));
            MemberConsentState state = consents.states(MemberFixtures.memberId(email), Locale.KOREAN)
                    .stream()
                    .filter(found -> found.item()
                            .equals("provision-" + id))
                    .findFirst()
                    .orElseThrow();

            // Then
            assertThat(List.of(String.valueOf(state.agreedVersion()), state.version(), String.valueOf(state
                    .reconsentRequired())))
                    .containsExactly("r1", "r2", "true");
        }
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("동의하지 않은 회원을 회차의 대상으로 직접 고르면 적지 않는다")
        void record_pickedWithoutConsent_isRejected() {
            // Given
            String email = MemberFixtures.email("provision-picked");
            MemberFixtures.activeMember(admins, mails, email, "동의 안 함");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = register(admin, recipient("PER_ROUND", "행사 뒤 1년", 0)).get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(PROVISIONS, "{\"recipientId\":" + id
                    + ",\"providedOn\":\"" + today()
                    + "\",\"scopes\":[{\"method\":\"PICKED\",\"subjectType\":\"member\","
                    + "\"subjectRefs\":[\"member:" + MemberFixtures.memberId(email) + "\"]}],\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).endsWith("subjectRefs")
                    .startsWith("400");
        }
    }

    @Nested
    @DisplayName("previewGroup 테스트")
    class PreviewGroupTest {

        @Test
        @DisplayName("회원 묶음은 그날 그 버전에 동의한 회원만 남긴다")
        void previewGroup_withRecipient_keepsConsentingOnly() {
            // Given
            String agreedEmail = MemberFixtures.email("provision-group-yes");
            AdminBrowser agreed = MemberFixtures.activeMember(admins, mails, agreedEmail, "동의 회원");
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("provision-group-no"), "미동의 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = register(admin, recipient("PER_ROUND", "행사 뒤 1년", 0)).get("id")
                    .asLong();
            agreed.putJson("/api/member/me/consents/provision-" + id, "{}");

            // When
            JsonNode preview = admin.json(admin.postJson("/api/admin/data-subjects/group-preview",
                    "{\"context\":\"provisions\",\"type\":\"member\",\"condition\":{},\"asOf\":\"" + today()
                            + "\",\"recipientId\":" + id + "}"));

            // Then
            assertThat(preview.get("count")
                    .asInt()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("accessInfo 테스트")
    class AccessInfoTest {

        @Test
        @DisplayName("계속 제공 항목은 동의한 회원의 내 정보에 동의한 기간과 함께 보이고, 동의하지 않은 회원에게는 보이지 않는다")
        void accessInfo_continuous_showsToConsentingMember() {
            // Given
            AdminBrowser agreed = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("provision-cont-yes"),
                    "계속 동의");
            AdminBrowser other = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("provision-cont-no"),
                    "계속 미동의");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = register(admin, recipient("CONTINUOUS", "제휴 기간 동안", 0)).get("id")
                    .asLong();
            agreed.putJson("/api/member/me/consents/provision-" + id, "{}");

            // When
            JsonNode mine = agreed.json(agreed.get(ACCESS_INFO));
            JsonNode others = other.json(other.get(ACCESS_INFO));

            // Then
            assertThat(List.of(mine.get("continuous")
                    .size(),
                    mine.get("continuous")
                            .get(0)
                            .get("consentPeriods")
                            .size(),
                    others.get("continuous")
                            .size()))
                    .containsExactly(1, 1, 0);
        }
    }
}
