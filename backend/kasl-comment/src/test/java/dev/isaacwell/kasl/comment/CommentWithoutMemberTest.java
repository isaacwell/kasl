package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.MEMBER;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.list;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원 모듈 없이 댓글 모듈과 신고 모듈만 켠 사이트: 비회원 댓글만 받는다. 댓글을 작성할 수 있는 사람이 "둘 다"인 글도 비회원만으로 좁히고, 회원 댓글 API는 없다. 테스트 앱의 클래스패스에는 회원
 * 모듈이 있으므로 그 자동 구성을 빼서 같은 구성을 만든다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class, properties = "spring.autoconfigure.exclude=dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
class CommentWithoutMemberTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private Settings settings;

    @BeforeEach
    void resetSharedTestState() {
        CommentFixtures.cleanUp(mails, admins);
    }

    @AfterEach
    void restoreSettings() {
        // 같은 앱을 쓰는 다른 테스트에 이름이 남지 않게 한다
        CommentFixtures.superuser()
                .sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", PolicyContacts.PROCESSOR_NAME.name())
                .update();
        CommentFixtures.clearSiteName(settings);
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("댓글을 작성할 수 있는 사람이 둘 다인 글도 회원 모듈이 없으면 비회원만 받는다고 알린다")
        void list_bothWithoutMembers_narrowsToGuests() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode page = list(browser, postId);

            // Then
            JsonNode policy = page.get("policy");
            assertThat(policy.get("audience")
                    .asString() + " "
                    + policy.get("membersAvailable")
                            .asBoolean())
                    .isEqualTo("GUESTS false");
        }

        @Test
        @DisplayName("회원 모듈이 없는 사이트에서도 댓글 관리의 검색이 닉네임과 내용으로 찾는다")
        void adminList_query_worksWithoutMembers() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            writeAsGuest(admins.newBrowser()
                    .remoteAddress("203.0.113.121"), postId, null, "주차장 문의");
            AdminBrowser admin = admins.loginWith("comments:VIEW", "board:VIEW");

            // When
            int byBody = admin
                    .json(admin.get("/api/admin/comments?q=" + "주차"))
                    .get("totalItems")
                    .asInt();

            // Then
            assertThat(byBody).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("비회원 댓글을 쓰면 바로 공개되고 목록에 보인다")
        void createGuest_withoutMembers_publishes() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.120");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "회원 모듈 없는 사이트의 댓글");

            // Then
            assertThat(response.getStatus() + " " + list(browser, postId).get("total")
                    .asInt()).isEqualTo("201 1");
        }
    }

    @Nested
    @DisplayName("이용약관 테스트")
    class TermsTest {

        /** 비회원 댓글을 다루는 처리방침만 시행한 상태로 돌린다. */
        private void createPrivacyPolicyOnly() {
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            CommentFixtures.enforceGuestPrivacyPolicy(admins);
        }

        @Test
        @DisplayName("회원 모듈이 없어도 이용약관이 있고, 시행하기 전에는 공개 화면이 준비 중이며 비회원 댓글을 받지 않는다")
        void terms_notEnforced_closesGuestComments() {
            // Given
            createPrivacyPolicyOnly();
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.122");

            // When
            JsonNode terms = browser.json(browser.get("/api/public/terms"));
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "약관 전의 댓글");

            // Then
            assertThat(List.of(terms.get("current")
                    .isNull(),
                    browser.get("/terms")
                            .getStatus(),
                    response.getStatus(), browser.json(response)
                            .get("code")
                            .asString()))
                    .containsExactly(true, 200, 409, TermsRequiredException.CODE);
        }

        @Test
        @DisplayName("관리자 화면에 비회원만 댓글을 쓰는 사이트라고 알리고, 이용약관을 시행하면 막혔다고 알리지 않는다")
        void guestStatus_guestsOnly_isBlockedUntilAnyTerms() {
            // Given
            createPrivacyPolicyOnly();
            openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            JsonNode before = browser.json(browser.get("/api/admin/comments/guest-status"));

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            JsonNode after = browser.json(browser.get("/api/admin/comment-settings/guest-status"));
            assertThat(List.of(before.get("blockedByTerms")
                    .asBoolean(),
                    before.get("guestsOnly")
                            .asBoolean(),
                    after.get("blockedByTerms")
                            .asBoolean(),
                    after.get("guestsOnly")
                            .asBoolean()))
                    .containsExactly(true, true, false, true);
        }

        @Test
        @DisplayName("사이트 공개 준비에 이용약관의 두 단계가 필수로 있고, 시행해야 비회원 댓글을 받는다고 알린다")
        void terms_launchChecklist_requiresTerms() {
            // Given
            createPrivacyPolicyOnly();
            openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode checklist = browser.json(browser.get("/api/admin/dashboard/launch-checklist"));

            // Then
            assertThat(checklist.get("steps")
                    .valueStream()
                    .filter(step -> step.get("code")
                            .asString()
                            .startsWith("terms-"))
                    .map(step -> step.get("code")
                            .asString() + " "
                            + step.get("duty")
                                    .asString()
                            + " " + step.get("reason")
                                    .asString()
                                    .startsWith("이용약관을 시행해야 비회원 댓글을 받습니다."))
                    .toList()).containsExactly("terms-draft REQUIRED true", "terms-effect REQUIRED true");
        }

        @Test
        @DisplayName("댓글을 받는 곳이 없으면 이용약관의 공개 준비 단계도 점검 알림도 없고, 비회원 댓글을 켜면 단계가 나타난다")
        void terms_commentsOff_requiresNothing() {
            // Given
            createPrivacyPolicyOnly();
            long postId = openPost("OFF", "IMMEDIATE", "IMMEDIATE");
            List<String> off = CommentFixtures.termsNotices(admins);

            // When
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "GUESTS", "IMMEDIATE", "IMMEDIATE");

            // Then
            assertThat(List.of(off, CommentFixtures.termsNotices(admins))).containsExactly(List.of(), List.of(
                    "terms-draft OPEN 이용약관을 시행해야 비회원 댓글을 받습니다.", "terms-effect OPEN 이용약관을 시행해야 비회원 댓글을 받습니다."));
        }

        @Test
        @DisplayName("댓글을 끈 채 이용약관을 먼저 시행해도 비회원용 약관이라, 비회원 댓글을 켜면 바로 받는다")
        void terms_enforcedBeforeCommentsOn_accepts() {
            // Given
            createPrivacyPolicyOnly();
            long postId = openPost("OFF", "IMMEDIATE", "IMMEDIATE");
            admins.enforceDocument(PolicyKind.TERMS);
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.123");

            // When
            CommentFixtures.allow(CommentFixtures.boardOf(postId), "GUESTS", "IMMEDIATE", "IMMEDIATE");

            // Then
            assertThat(List.of(writeAsGuest(browser, postId, null, "먼저 시행한 약관 뒤의 댓글").getStatus(),
                    CommentFixtures.termsNotices(admins)))
                    .containsExactly(201, List.of("terms-draft DONE 이용약관을 시행해야 비회원 댓글을 받습니다.",
                            "terms-effect DONE 이용약관을 시행해야 비회원 댓글을 받습니다."));
        }

        @Test
        @DisplayName("답할 질문이 없고 처리방침 연락처가 있으면 모듈이 내는 사실로 비회원용 약관의 초안을 만든다")
        void terms_realFacts_createsGuestDraft() {
            // Given
            createPrivacyPolicyOnly();
            openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.loginAsSuperAdmin();
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단 홈페이지", SettingChange.withoutReason());
            settings.set(PolicyContacts.PROCESSOR_NAME, "데모재단", SettingChange.withoutReason());
            settings.set(PolicyContacts.OFFICER_NAME, "윤정호", SettingChange.withoutReason());
            settings.set(PolicyContacts.OFFICER_PHONE, "02-0000-0000", SettingChange.withoutReason());
            settings.set(PolicyContacts.OFFICER_EMAIL, "privacy@example.org", SettingChange.withoutReason());

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/policy-documents",
                    "{\"kind\":\"TERMS\",\"source\":\"ANSWERS\"}");

            // Then
            assertThat(response.getStatus()).as("초안 만들기: %s", browser.json(response))
                    .isEqualTo(201);
            assertThat(browser.json(response)
                    .get("bodyHtml")
                    .asString()).contains("작성자가 사이트에 올린 댓글입니다", "최대 30일 동안 운영자의 확인을 거친 뒤에만", "그 글에 새 댓글을 작성할 수 없게 하고",
                            "02-0000-0000")
                    .doesNotContain("[작성 필요", "회원");
        }
    }

    @Nested
    @DisplayName("requestEmailCode 테스트")
    class RequestEmailCodeTest {

        @Test
        @DisplayName("회원 모듈이 없어도 메일로 받은 코드로 이메일을 인증하고 댓글에 남긴다")
        void requestEmailCode_withoutMembers_verifiesAndSaves() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.121");
            LogLeakMarkers.register("guest-alone-0199");

            // When
            MockHttpServletResponse response = CommentFixtures.writeAsGuest(browser, mails, postId, null, "인증한 댓글",
                    "guest-alone-0199@example.org", false);

            // Then
            assertThat(response.getStatus() + " " + CommentFixtures.column(CommentFixtures.idOf(browser, response),
                    "guest_email IS NOT NULL")).isEqualTo("201 true");
        }
    }

    @Nested
    @DisplayName("memberApi 테스트")
    class MemberApiTest {

        @Test
        @DisplayName("회원 댓글 API는 없다")
        void memberApi_withoutMembers_isNotServed() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get(MEMBER + "?type=" + TYPE + "&id=" + postId);

            // Then
            assertThat(response.getStatus()).isNotEqualTo(200);
        }
    }
}
