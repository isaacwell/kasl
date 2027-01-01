package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 내 정보의 "내 문의": 로그인해서 낸 1:1 문의가 회원에게 붙고, 답변 알림이 계정 주소로 가며(링크 없음), 다른 사람의 문의는 보이지 않고, 탈퇴하면 연결이 끊긴다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberInquiryTest {

    private static final String SUBMIT = "/api/public/forms/" + MemberTestApplication.QUESTION_FORM + "/submissions";

    private static final String ADMIN = "/api/admin/forms/" + MemberTestApplication.QUESTION_FORM + "/submissions";

    private static final String INQUIRIES = "/api/member/me/inquiries";

    private static final String QUESTION_TEXT = "다음 달 행사 일정을 알고 싶습니다.";

    private static final String REPLY_TEXT = "다음 달 셋째 토요일입니다.";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static String questionBody(String email) {
        return MemberFixtures.json(Map.of("values", Map.of("email", email, "message", QUESTION_TEXT), "consent", Map
                .of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1")));
    }

    private static long ask(AdminBrowser browser, String email) {
        MockHttpServletResponse response = browser.postJson(SUBMIT, questionBody(email));
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private void answer(long id) {
        AdminBrowser admin = admins.loginWith("form-question:VIEW", "form-question:UPDATE");
        long version = MemberFixtures.superuser()
                .sql("SELECT version FROM kasl.form_submission WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
        MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.put(ADMIN + "/" + id + "/reply")
                .contentType("application/json")
                .content(MemberFixtures.json(Map.of("body", REPLY_TEXT, "version", version, "notifyAgain",
                        false))));
        assertThat(response.getStatus()).as("답변 응답")
                .isEqualTo(200);
    }

    private static @Nullable Long submissionMember(long id) {
        return MemberFixtures.superuser()
                .sql("SELECT member_id FROM kasl.form_submission WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .optional()
                .orElse(null);
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("로그인해서 낸 문의는 내 문의 목록에 답변 여부와 함께 나온다")
        void list_ownInquiry_showsWithAnswerState() {
            // Given
            String email = MemberFixtures.email("asker");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "문의자");
            long id = ask(member, email);
            answer(id);

            // When
            JsonNode items = member.json(member.get(INQUIRIES));

            // Then
            assertThat(List.of(String.valueOf(items.size()), items.get(0)
                    .get("id")
                    .asString(),
                    items.get(0)
                            .get("answered")
                            .asString()))
                    .containsExactly("1", String.valueOf(id), "true");
        }

        @Test
        @DisplayName("로그인하지 않고 낸 문의는 회원에게 붙지 않는다")
        void list_anonymousInquiry_isNotAttached() {
            // Given
            String email = MemberFixtures.email("later");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "나중 회원");
            long id = ask(admins.newBrowser(), email);

            // When
            JsonNode items = member.json(member.get(INQUIRIES));

            // Then
            assertThat(items.size() + " " + submissionMember(id)).isEqualTo("0 null");
        }

        @Test
        @DisplayName("로그인하지 않으면 내 문의를 볼 수 없다(401)")
        void list_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(INQUIRIES);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("내 문의 하나를 열면 질문과 답변이 보이고 링크 기한은 없다")
        void get_ownInquiry_showsQuestionAndReply() {
            // Given
            String email = MemberFixtures.email("reader");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "읽는 회원");
            long id = ask(member, email);
            answer(id);

            // When
            JsonNode inquiry = member.json(member.get(INQUIRIES + "/" + id));

            // Then
            assertThat(List.of(inquiry.get("reply")
                    .asString(),
                    inquiry.get("values")
                            .get(1)
                            .get("value")
                            .asString(),
                    String.valueOf(inquiry.get("linkExpiresAt")
                            .isNull())))
                    .containsExactly(REPLY_TEXT, QUESTION_TEXT, "true");
        }

        @Test
        @DisplayName("다른 회원의 문의 번호를 넣으면 404다")
        void get_othersInquiry_isNotFound() {
            // Given
            String ownerEmail = MemberFixtures.email("owner");
            AdminBrowser owner = MemberFixtures.activeMember(admins, mails, ownerEmail, "주인");
            long id = ask(owner, ownerEmail);
            AdminBrowser other = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("other"), "남");

            // When
            MockHttpServletResponse response = other.get(INQUIRIES + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("notify 테스트")
    class NotifyTest {

        @Test
        @DisplayName("회원의 문의에 답변하면 계정 주소로 링크 없는 알림이 발송 대기에 들어가고 링크 토큰은 만들지 않는다")
        void reply_memberInquiry_enqueuesNoticeWithoutLink() {
            // Given
            String email = MemberFixtures.email("notice");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "알림 회원");
            long id = ask(member, email);

            // When
            answer(id);

            // Then
            String outbox = MemberFixtures.superuser()
                    .sql("SELECT kind || ' ' || recipient || ' ' || body FROM kasl.mail_outbox "
                            + "WHERE kind = 'form.reply'")
                    .query(String.class)
                    .single();
            long tokens = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.form_reply_token")
                    .query(Long.class)
                    .single();
            assertThat(outbox).startsWith("form.reply " + email)
                    .contains("내 문의")
                    .doesNotContain("#", REPLY_TEXT, QUESTION_TEXT);
            assertThat(tokens).isZero();
        }
    }

    @Nested
    @DisplayName("withdraw 테스트")
    class WithdrawTest {

        @Test
        @DisplayName("탈퇴하면 문의와 회원의 연결이 끊기고 문의는 보유 기간까지 남는다")
        void withdraw_detachesInquiry() {
            // Given
            String email = MemberFixtures.email("leaver");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "떠나는 회원");
            long id = ask(member, email);

            // When
            MockHttpServletResponse response = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}");

            // Then
            long remaining = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.form_submission WHERE id = :id")
                    .param("id", id)
                    .query(Long.class)
                    .single();
            assertThat(response.getStatus() + " " + remaining + " " + submissionMember(id)).isEqualTo("204 1 null");
        }
    }
}
