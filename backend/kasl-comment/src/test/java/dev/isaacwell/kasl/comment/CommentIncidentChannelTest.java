package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeVerified;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 비회원 댓글 메일 통지 경로 (개인정보 보호법 제34조): 고른 기간에 쓴 비회원 댓글의 통지용 이메일로 유출 통지를 보낸다. 같은 주소는 한 통이고, 이메일을 남기지 않은 댓글은 연락처를 모르는 사람으로
 * 센다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentIncidentChannelTest {

    private static final String INCIDENTS = "/api/admin/privacy-incidents";

    private static final String INCIDENT = "{\"title\":\"시험 사고\",\"kind\":\"BREACH\","
            + "\"knownAt\":\"2026-01-01T00:00:00Z\",\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"GUEST_COMMENTERS\"],"
            + "\"subjectEstimate\":3,\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"NO\","
            + "\"reportStatus\":\"PENDING\",\"version\":0}";

    private static final String TARGET = "{\"from\":\"2025-12-01T00:00:00Z\",\"until\":\"2026-01-02T00:00:00Z\"}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    /** 비회원 댓글 하나. 주소를 주면 통지용 이메일과 동의를 함께 보낸다. */
    private void createGuestComment(long postId, String ip, @Nullable String email) {
        AdminBrowser browser = admins.newBrowser()
                .remoteAddress(ip);
        String body = guestBody(postId, null, "손님", "시험 댓글", formToken(browser, postId));
        if (email != null) {
            body = body.replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}");
        }
        assertThat((email == null ? browser.postJson(PUBLIC, body) : writeVerified(browser, mails, body)).getStatus())
                .as("댓글 작성")
                .isEqualTo(201);
    }

    private static long openIncident(AdminBrowser admin) {
        return admin.json(admin.postJson(INCIDENTS, INCIDENT))
                .get("id")
                .asLong();
    }

    private static JsonNode ok(AdminBrowser admin, MockHttpServletResponse response) {
        JsonNode body = admin.json(response);
        assertThat(response.getStatus()).as("응답 %s", body)
                .isEqualTo(200);
        return body;
    }

    /** 통지문을 만들고 미리보기로 확인한 발송 요청. */
    private static String createNotice(AdminBrowser admin, long id) {
        String draft = INCIDENTS + "/" + id + "/notice-draft";
        ok(admin, admin.postJson(draft + "/start", "{\"kind\":\"BREACH\"}"));
        ok(admin, admin.putJson(draft + "/answers",
                """
                        {"answers":{"incidentType":"LEAK","leakedItems":{"GUEST_COMMENTERS":{"items":["NICKNAME","EMAIL"],"others":[],
                                                                       "sameAsFirst":false}},
                                    "whenAndHow":"시험용 경위입니다","whenAndHowUnknown":false,"measures":["BLOCKED"],
                                    "contact":{"department":"개인정보 보호 담당","email":"privacy-0199@example.org"}},
                         "languages":{"en":"DEFAULT"},"version":1}
                        """));
        JsonNode notice = ok(admin, admin.postJson(INCIDENTS + "/" + id + "/comment-notices/preview", TARGET))
                .get("notice");
        return "{\"target\":" + TARGET + ",\"draftVersion\":" + notice.get("draftVersion")
                .asLong() + ",\"previewHash\":\""
                + notice.get("previewHash")
                        .asString()
                + "\",\"expectedCounts\":" + notice.get("byLocale") + ",\"version\":0}";
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        @Test
        @DisplayName("미리 보기는 댓글 수, 보낼 주소 수(같은 주소는 한 통), 이메일이 없는 댓글 수를 알려 준다")
        void preview_guestComments_countsAddressesAndUnknown() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            createGuestComment(postId, "203.0.113.31", "guest-a-0199@example.org");
            createGuestComment(postId, "203.0.113.32", "Guest-A-0199@example.org");
            createGuestComment(postId, "203.0.113.33", null);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);

            // When
            JsonNode preview = admin.json(admin.postJson(INCIDENTS + "/" + id + "/comment-notices/preview",
                    TARGET));

            // Then
            assertThat(preview.get("commentCount")
                    .asInt() + "/"
                    + preview.get("mailCount")
                            .asInt()
                    + "/" + preview.get("unknownContactCount")
                            .asInt())
                    .isEqualTo("3/1/1");
        }
    }

    @Nested
    @DisplayName("send 테스트")
    class SendTest {

        @Test
        @DisplayName("보내면 통지용 이메일로 메일이 가고, 받은 댓글과 감사 로그가 남는다")
        void send_guestComments_deliversAndRecords() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            createGuestComment(postId, "203.0.113.41", "guest-b-0199@example.org");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);
            mails.clear();

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/comment-notices",
                    createNotice(admin, id));
            outbox.deliverPending();

            // Then
            long recipients = CommentFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.comment_incident_recipient")
                    .query((result, row) -> result.getLong(1))
                    .single();
            assertThat(admin.json(response)
                    .at("/notices/0/audience")
                    .asString()).as("통지 표의 대상")
                    .isEqualTo("비회원 댓글 작성자");
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(mails.lastTo(
                    "guest-b-0199@example.org")
                    .text()
                    .contains("닉네임, 이메일 주소 총 2개 항목")), String.valueOf(recipients), String.valueOf(
                            CommentFixtures
                                    .auditActions()
                                    .contains("comment.breach-notice.send"))))
                    .containsExactly("200", "true", "1", "true");
        }

        @Test
        @DisplayName("같은 화면에서 통지를 두 번 보내면 두 번째는 409이고 메일은 한 통만 간다")
        void send_sameVersionTwice_sendsOnce() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            createGuestComment(postId, "203.0.113.42", "guest-twice-0199@example.org");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);
            outbox.deliverPending();
            mails.clear();
            String body = createNotice(admin, id);
            int first = admin.postJson(INCIDENTS + "/" + id + "/comment-notices", body)
                    .getStatus();

            // When
            int second = admin.postJson(INCIDENTS + "/" + id + "/comment-notices", body)
                    .getStatus();
            outbox.deliverPending();

            // Then
            int notices = admin.json(admin.get(INCIDENTS + "/" + id))
                    .get("notices")
                    .size();
            assertThat(first + " " + second + " " + notices + " " + mails.all()
                    .size()).isEqualTo("200 409 1 1");
        }

        @Test
        @DisplayName("최고관리자가 아니면 보낼 수 없다")
        void send_byAdmin_isForbidden() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(superAdmin);
            AdminBrowser admin = admins.loginWith("comments:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/comment-notices",
                    createNotice(superAdmin, id));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("앞선 통지와 비교 테스트")
    class EarlierNoticesTest {

        /** 한 시간 간격으로 쓴 비회원 댓글. */
        private void createComments(int count) {
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            for (int index = 0; index < count; index++) {
                createGuestComment(postId, "203.0.113." + (60 + index), "guest-" + index + "-0199@example.org");
                clock.advance(Duration.ofHours(1));
            }
        }

        private static long version(AdminBrowser admin, long id) {
            return admin.json(admin.get(INCIDENTS + "/" + id))
                    .get("version")
                    .asLong();
        }

        private static JsonNode preview(AdminBrowser admin, long id, String target) {
            return ok(admin, admin.postJson(INCIDENTS + "/" + id + "/comment-notices/preview", target)).get("notice");
        }

        /** 통지문을 새로 만들어 그 대상에게 보낸 뒤의 사고. */
        private JsonNode send(AdminBrowser admin, long id, String kind, String target) {
            String draft = INCIDENTS + "/" + id + "/notice-draft";
            JsonNode before = ok(admin, admin.get(draft)).at("/draft/version");
            JsonNode started = ok(admin, admin.postJson(draft + "/start", "{\"kind\":\"" + kind + "\"" + (before
                    .isNumber() ? ",\"version\":" + before : "") + "}"));
            ok(admin, admin.putJson(draft + "/answers", """
                    {"answers":{"incidentType":"LEAK","leakedItems":{"GUEST_COMMENTERS":{"items":["EMAIL"],"others":[],
                                                          "sameAsFirst":false}},
                                "whenAndHowUnknown":true,"measures":["BLOCKED"],
                                "contact":{"department":"개인정보 보호 담당","email":"privacy-0199@example.org"}},
                     "languages":{"en":"DEFAULT"},"version":%s}
                    """.formatted(started.at("/draft/version"))));
            JsonNode notice = preview(admin, id, target);
            JsonNode sent = ok(admin, admin.postJson(INCIDENTS + "/" + id + "/comment-notices", "{\"target\":" + target
                    + ",\"draftVersion\":" + notice.get("draftVersion") + ",\"previewHash\":" + notice.get(
                            "previewHash")
                    + ",\"expectedCounts\":" + notice.get("byLocale") + ",\"version\":" + version(admin, id) + "}"));
            outbox.deliverPending();
            return sent;
        }

        /** 세 명에게 유출 가능성을 알린 뒤, 처음 쓴 한 명에게만 유출을 알린 사고. */
        private long createHalfAnswered(AdminBrowser admin) {
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            send(admin, id, "POSSIBILITY", TARGET);
            ok(admin, admin.putJson(INCIDENTS + "/" + id, INCIDENT.replace("\"version\":0",
                    "\"breachConfirmedAt\":\"" + clock.instant() + "\",\"version\":" + version(admin, id))));
            send(admin, id, "BREACH", TARGET.replace("2026-01-02T00:00:00Z", "2026-01-01T00:30:00Z"));
            return id;
        }

        @Test
        @DisplayName("유출을 알린 사람에게는 유출이 아니라는 메일이 가지 않고, 여러 번 받은 사람은 한 번만 센다")
        void send_notLeakedAfterBreach_excludesBreachRecipient() {
            // Given
            createComments(3);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = createHalfAnswered(admin);
            mails.clear();

            // When
            JsonNode tally = send(admin, id, "NOT_LEAKED", TARGET).get("tally");

            // Then
            assertThat(mails.all()
                    .stream()
                    .map(MailMessage::to)
                    .sorted()
                    .toList()).containsExactly("guest-1-0199@example.org", "guest-2-0199@example.org");
            assertThat(tally.get("mostPeople") + " " + tally.get("leastSubjects") + " " + tally.get("awaitingResult"))
                    .isEqualTo("3 1 0");
        }

        @Test
        @DisplayName("유출되지 않음 통지를 다시 보내면 이미 받은 비회원 댓글 작성자는 빼고, 뺀 수를 미리보기에 보인다")
        void send_notLeakedAgain_skipsAlreadyNoticed() {
            // Given
            createComments(3);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            send(admin, id, "POSSIBILITY", TARGET);
            send(admin, id, "NOT_LEAKED", TARGET.replace("2026-01-02T00:00:00Z", "2026-01-01T00:30:00Z"));
            mails.clear();

            // When
            JsonNode sent = send(admin, id, "NOT_LEAKED", TARGET);

            // Then
            assertThat(mails.all()
                    .stream()
                    .map(MailMessage::to)
                    .sorted()
                    .toList()).containsExactly("guest-1-0199@example.org", "guest-2-0199@example.org");
            assertThat(sent.at("/notices/2/recipientCount") + " " + preview(admin, id, TARGET).get(
                    "alreadyNoticedCount")).isEqualTo("2 3");
        }

        @Test
        @DisplayName("앞선 통지를 받은 사람에게만 보내기로 해서 빠진 비회원 댓글 작성자의 수를 미리보기에 보인다")
        void preview_previousNoticeOnly_countsPeopleWithoutPrevious() {
            // Given
            createComments(3);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            send(admin, id, "POSSIBILITY", TARGET.replace("2026-01-02T00:00:00Z", "2026-01-01T00:30:00Z"));
            ok(admin, admin.postJson(INCIDENTS + "/" + id + "/notice-draft/start",
                    "{\"kind\":\"NOT_LEAKED\",\"version\":" + ok(admin, admin.get(INCIDENTS + "/" + id
                            + "/notice-draft")).at("/draft/version") + "}"));

            // When
            JsonNode narrowed = preview(admin, id, TARGET.replace("}", ",\"previousNoticeOnly\":true}"));
            JsonNode all = preview(admin, id, TARGET);

            // Then
            assertThat(narrowed.at("/byLocale/0/count") + " " + narrowed.get("withoutPreviousCount") + " " + all.at(
                    "/byLocale/0/count") + " " + all.get("withoutPreviousCount")).isEqualTo("1 2 3 0");
        }

        /** 메일 서버가 여러 사람에게 보내는 메일의 기한(5일)이 넘도록 받지 않아 모두 끝내 전송하지 못한다. */
        private void failUntilGivenUp() {
            mails.failing(true);
            for (int hour = 0; hour <= 121; hour++) {
                outbox.deliverPending();
                clock.advance(Duration.ofHours(1));
            }
        }

        /** 첫 통지의 전송하지 못한 사람: 찾지 못한 수와, 이메일·이름·이메일이 바뀌었는지. */
        private static String failedPeople(AdminBrowser admin, long id) {
            String path = INCIDENTS + "/" + id;
            JsonNode found = ok(admin, admin.get(path + "/notices/" + ok(admin, admin.get(path)).at("/notices/0/id")
                    + "/failed-recipients"));
            List<String> people = new ArrayList<>();
            for (JsonNode person : found.at("/people/items")) {
                people.add(person.get("email")
                        .asString() + " "
                        + person.at("/records/0/ref")
                                .asString()
                                .replaceAll("[0-9]+", "번호")
                        + (person.get("addressChanged")
                                .asBoolean() ? " 바뀜" : ""));
            }
            return found.get("unmatched") + " " + people;
        }

        @Test
        @DisplayName("전송하지 못한 비회원 댓글 작성자를 통지용 이메일과 댓글 기록으로 보이고, 지운 댓글의 작성자는 찾을 수 없는 수로만 센다")
        void failedRecipients_commentDeleted_isCountedOnly() {
            // Given
            createComments(2);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);
            mails.failing(true);
            send(admin, id, "BREACH", TARGET);
            failUntilGivenUp();
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET guest_email = NULL WHERE id = (SELECT max(id) FROM kasl.comment)")
                    .update();
            admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            String found = failedPeople(admin, id);

            // Then
            assertThat(found).isEqualTo("1 [guest-0-0199@example.org comment:번호]");
        }

        @Test
        @DisplayName("결과를 받지 못한 사람의 댓글이 지워지면 더 알릴 수 없으므로 남은 사람 수에서 뺀다")
        void tally_awaitingCommentDeleted_isNotCounted() {
            // Given
            createComments(3);
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = createHalfAnswered(admin);
            String path = INCIDENTS + "/" + id;
            JsonNode before = admin.json(admin.get(path))
                    .at("/tally/awaitingResult");

            // When
            long last = CommentFixtures.superuser()
                    .sql("SELECT max(id) FROM kasl.comment")
                    .query(Long.class)
                    .single();
            int deleted = admins.newBrowser()
                    .remoteAddress("203.0.113.62")
                    .postJson(PUBLIC + "/" + last + "/delete", "{\"password\":" + json(CommentFixtures.PASSWORD) + "}")
                    .getStatus();

            // Then
            assertThat(deleted).as("댓글 삭제 응답")
                    .isLessThan(300);
            assertThat(before + " " + admin.json(admin.get(path))
                    .at("/tally/awaitingResult")).isEqualTo("2 1");
        }
    }
}
