package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.ArrayList;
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
 * 회원 메일 통지 경로 (개인정보 보호법 제34조): 코어의 유출 사고에 회원 메일로 통지를 더한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberIncidentChannelTest {

    private static final String INCIDENTS = "/api/admin/privacy-incidents";

    private static final String INCIDENT = """
            {"title":"시험 사고","kind":"BREACH","knownAt":"2020-01-01T00:00:00Z","knownHow":"시험용 경위",
             "affectedGroups":["MEMBERS"],"subjectEstimate":2,"sensitiveOrUnique":"NO","externalIntrusion":"NO",
             "reportStatus":"PENDING","version":0}
            """;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private Settings settings;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    @AfterEach
    void resetSiteName() {
        MemberFixtures.clearSiteName(settings);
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

    /** 통지문을 두 언어로 만들고 미리보기로 확인한 발송 요청. */
    private static String createNotice(AdminBrowser admin, long id) {
        String draft = INCIDENTS + "/" + id + "/notice-draft";
        ok(admin, admin.postJson(draft + "/start", "{\"kind\":\"BREACH\"}"));
        ok(admin, admin.putJson(draft + "/answers",
                """
                        {"answers":{"incidentType":"LEAK","leakedItems":{"MEMBERS":{"items":["EMAIL","NICKNAME","PASSWORD"],"others":[],
                                                              "sameAsFirst":false}},
                                    "passwordState":"HASHED","whenAndHowUnknown":true,"measures":["BLOCKED"],
                                    "contact":{"department":"개인정보 보호 담당","email":"privacy-0199@example.org"}},
                         "languages":{"en":"WRITE"},"version":1}
                        """));
        JsonNode notice = ok(admin, admin.postJson(INCIDENTS + "/" + id + "/member-notices/preview",
                "{\"scope\":\"ALL\"}")).get("notice");
        assertThat(notice.get("problems")
                .toString()).as("보낼 수 있는 통지문")
                .isEqualTo("[]");
        return "{\"target\":{\"scope\":\"ALL\"},\"draftVersion\":" + notice.get("draftVersion")
                .asLong() + ",\"previewHash\":\""
                + notice.get("previewHash")
                        .asString()
                + "\",\"expectedCounts\":" + notice.get("byLocale") + ",\"version\":0}";
    }

    @Nested
    @DisplayName("channels 테스트")
    class ChannelsTest {

        @Test
        @DisplayName("회원 모듈이 있으면 통지 경로 목록에 회원 메일이 회원 집단의 경로로 나온다")
        void channels_withMemberModule_listsMemberMail() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            JsonNode channels = admin.json(admin.get(INCIDENTS + "/channels"));

            // Then
            List<String> found = new ArrayList<>();
            for (JsonNode channel : channels) {
                found.add(channel.get("key")
                        .asString() + " "
                        + channel.get("group")
                                .asString());
            }
            assertThat(found).contains("member-mail MEMBERS");
        }
    }

    @Nested
    @DisplayName("send 테스트")
    class SendTest {

        @Test
        @DisplayName("대상 회원 모두에게 통지 문안이 메일로 가고, 메일은 회원의 언어로 간다")
        void send_toAllMembers_deliversNoticeInMemberLocale() {
            // Given
            String korean = MemberFixtures.email("notice-ko");
            String english = MemberFixtures.email("notice-en");
            MemberFixtures.activeMember(admins, mails, korean, "한국어 회원");
            AdminBrowser englishMember = MemberFixtures.activeMember(admins, mails, english, "English member");
            englishMember.putJson("/api/member/me", "{\"nickname\":\"English member\",\"locale\":\"en\",\"version\":"
                    + MemberFixtures.version(englishMember) + "}");
            mails.clear();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/member-notices",
                    createNotice(admin, id));
            outbox.deliverPending();

            // Then
            MailMessage toKorean = mails.lastTo(korean);
            MailMessage toEnglish = mails.lastTo(english);
            assertThat(List.of(String.valueOf(response.getStatus()), toKorean.subject(), toEnglish.subject()))
                    .containsExactly("200", "[www.example.org] 개인정보 유출 사실을 알려 드립니다",
                            "[www.example.org] Notice of a personal information leak");
            assertThat(toKorean.text()).contains("닉네임, 이메일 주소, 비밀번호 총 3개 항목",
                    "저희 사이트의 비밀번호를 변경하시기를 권합니다", "privacy-0199@example.org");
            assertThat(toEnglish.text()).doesNotContain("개인정보가 유출");
        }

        @Test
        @DisplayName("통지 메일의 제목·머리말·맺음말에는 회원이 아는 사이트 이름이 회원의 언어로 들어간다")
        void send_withSiteName_usesNameInMemberLocale() {
            // Given
            String korean = MemberFixtures.email("name-ko");
            String english = MemberFixtures.email("name-en");
            MemberFixtures.activeMember(admins, mails, korean, "한국어 회원");
            AdminBrowser englishMember = MemberFixtures.activeMember(admins, mails, english, "English member");
            englishMember.putJson("/api/member/me", "{\"nickname\":\"English member\",\"locale\":\"en\",\"version\":"
                    + MemberFixtures.version(englishMember) + "}");
            mails.clear();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);
            settings.set(SiteSettings.SITE_NAME, "ko", "데모재단", SettingChange.withoutReason());
            settings.set(SiteSettings.SITE_NAME, "en", "Demo Foundation", SettingChange.withoutReason());

            // When
            admin.postJson(INCIDENTS + "/" + id + "/member-notices", createNotice(admin, id));
            outbox.deliverPending();

            // Then
            MailMessage toKorean = mails.lastTo(korean);
            MailMessage toEnglish = mails.lastTo(english);
            assertThat(List.of(toKorean.subject(), toEnglish.subject())).containsExactly(
                    "[데모재단] 개인정보 유출 사실을 알려 드립니다", "[Demo Foundation] Notice of a personal information leak");
            assertThat(toKorean.text()).startsWith("데모재단")
                    .contains("본 이메일은 데모재단(www.example.org)에서 자동으로 보냈습니다.");
            assertThat(toEnglish.text()).contains(
                    "This message was sent automatically by Demo Foundation (www.example.org).");
        }

        @Test
        @DisplayName("보낸 통지는 사고에 경로·대상·인원과 함께 남고, 받은 회원은 표와 감사 로그의 정보주체 참조로 남는다")
        void send_recordsNoticeRecipientsAndAuditSubjects() {
            // Given
            String email = MemberFixtures.email("record");
            MemberFixtures.activeMember(admins, mails, email, "기록 대상");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);

            // When
            JsonNode incident = admin
                    .json(admin.postJson(INCIDENTS + "/" + id + "/member-notices", createNotice(admin, id)));

            // Then
            JsonNode notice = incident.get("notices")
                    .get(0);
            long memberId = MemberFixtures.memberId(email);
            assertThat(List.of(notice.get("channel")
                    .asString(),
                    notice.get("audience")
                            .asString(),
                    notice.get("recipientCount")
                            .asString(),
                    MemberFixtures.superuser()
                            .sql("SELECT count(*) FROM kasl.member_incident_recipient WHERE member_id = :id")
                            .param("id", memberId)
                            .query((result, row) -> result.getLong(1))
                            .single()
                            .toString(),
                    MemberFixtures.superuser()
                            .sql("SELECT subject_ref FROM kasl_audit.audit_log"
                                    + " WHERE action = 'member.breach-notice.send'")
                            .query((result, row) -> String.valueOf(result.getString(1)))
                            .single()))
                    .containsExactly("member-mail", "모든 회원", "1", "1", "member:" + memberId);
        }

        @Test
        @DisplayName("대상이 한 명도 없으면 보내지 않고 400이다")
        void send_withoutRecipients_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/member-notices",
                    createNotice(admin, id));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("통지문을 만들지 않은 사고에는 보내지 않고 메일이 한 통도 가지 않는다")
        void send_withoutDraft_sendsNothing() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("empty"), "빈 문안");
            mails.clear();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/member-notices",
                    "{\"target\":{\"scope\":\"ALL\"},\"version\":0}");
            outbox.deliverPending();

            // Then
            assertThat(response.getStatus() + " " + mails.all()
                    .size()).isEqualTo("400 0");
        }

        @Test
        @DisplayName("같은 화면에서 통지를 두 번 보내면 두 번째는 409이고 회원은 메일을 한 통만 받는다")
        void send_sameVersionTwice_sendsOnce() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("twice"), "두 번 누름");
            mails.clear();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);
            String body = createNotice(admin, id);
            int first = admin.postJson(INCIDENTS + "/" + id + "/member-notices", body)
                    .getStatus();

            // When
            int second = admin.postJson(INCIDENTS + "/" + id + "/member-notices", body)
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
        @DisplayName("회원 관리 권한이 있어도 최고관리자가 아니면 보낼 수 없다")
        void send_byNonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser superAdmin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(superAdmin);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE", "members:DELETE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/member-notices",
                    createNotice(superAdmin, id));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        @Test
        @DisplayName("미리 보기는 대상 수와 게시 최소 기간을 알려 주고 메일을 보내지 않는다")
        void preview_allMembers_countsWithoutSending() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("target"), "대상");
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("target-two"), "대상 둘");
            mails.clear();
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);

            // When
            JsonNode preview = admin.json(admin.postJson(INCIDENTS + "/" + id + "/member-notices/preview",
                    "{\"scope\":\"ALL\"}"));
            outbox.deliverPending();

            // Then
            assertThat(preview.get("recipientCount")
                    .asInt() + "/"
                    + preview.get("postingMinimum")
                            .asString()
                    + "/" + mails.all()
                            .size())
                    .isEqualTo("2/P30D/0");
        }

        @Test
        @DisplayName("유출 가능성만 알린 회원은 유출 건의 추가 통지에서 제외하고, 회원 수는 여러 번 알려도 한 번만 센다 (시행령 제39조 ②)")
        void preview_followUpAfterMixedNotices_skipsPossibilityOnly() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("told"), "유출");
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("possible"), "가능성");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            send(admin, id, "\"kind\":\"POSSIBILITY\"", ALL);
            ok(admin, admin.putJson(INCIDENTS + "/" + id, INCIDENT.replace("\"version\":0",
                    "\"breachConfirmedAt\":\"2020-01-01T00:00:00Z\",\"version\":" + version(admin, id))));
            send(admin, id, "\"kind\":\"BREACH\"", "{\"scope\":\"MEMBERS\",\"memberIds\":[" + MemberFixtures.memberId(
                    MemberFixtures.email("told")) + "]}");
            JsonNode tally = send(admin, id, "\"kind\":\"FOLLOW_UP\",\"purpose\":\"UPDATE\"", ALL).get("tally");

            // When
            JsonNode preview = preview(admin, id, ALL);

            // Then
            assertThat(preview.get("recipientCount") + " " + preview.at("/notice/excludedCount") + " " + tally.get(
                    "mostPeople") + " " + tally.get("subjects") + " " + tally.get("awaitingResult")).isEqualTo(
                            "1 1 2 2 1");
        }

        @Test
        @DisplayName("앞선 통지를 받은 회원에게만 보내면 빠진 회원을 이유마다 한 번씩만 세고, 받는 회원과 더하면 대상 전체와 같다")
        void preview_previousNoticeOnly_countsEachSkippedMemberOnce() {
            // Given
            for (String name : List.of("told", "possible", "never")) {
                MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), name);
            }
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            String members = "{\"scope\":\"MEMBERS\",\"memberIds\":[%s]}";
            long told = MemberFixtures.memberId(MemberFixtures.email("told"));
            send(admin, id, "\"kind\":\"POSSIBILITY\"", members.formatted(told + "," + MemberFixtures.memberId(
                    MemberFixtures.email("possible"))));
            ok(admin, admin.putJson(INCIDENTS + "/" + id, INCIDENT.replace("\"version\":0",
                    "\"breachConfirmedAt\":\"2020-01-01T00:00:00Z\",\"version\":" + version(admin, id))));
            send(admin, id, "\"kind\":\"BREACH\"", members.formatted(told));
            send(admin, id, "\"kind\":\"FOLLOW_UP\",\"purpose\":\"UPDATE\"", members.formatted(told));

            // When
            JsonNode preview = preview(admin, id, "{\"scope\":\"ALL\",\"previousNoticeOnly\":true}");

            // Then
            assertThat(preview.get("recipientCount") + " " + preview.at("/notice/excludedCount") + " " + preview.at(
                    "/notice/excludedReason") + " " + preview.at("/notice/withoutPreviousCount")).isEqualTo(
                            "1 1 \"BREACH_NOT_NOTICED\" 1");
        }

        @Test
        @DisplayName("유출되지 않음 통지를 다시 보내면 이미 받은 회원은 빼고, 빠진 회원을 이유마다 한 번씩만 센다")
        void send_notLeakedAgain_skipsAlreadyNoticed() {
            // Given
            for (String name : List.of("done", "waiting", "never")) {
                MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), name);
            }
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            String members = "{\"scope\":\"MEMBERS\",\"memberIds\":[%s]}";
            long done = MemberFixtures.memberId(MemberFixtures.email("done"));
            send(admin, id, "\"kind\":\"POSSIBILITY\"", members.formatted(done + "," + MemberFixtures.memberId(
                    MemberFixtures.email("waiting"))));
            send(admin, id, "\"kind\":\"NOT_LEAKED\"", members.formatted(done));
            outbox.deliverPending();
            mails.clear();
            String previousOnly = "{\"scope\":\"ALL\",\"previousNoticeOnly\":true}";
            JsonNode preview = preview(admin, id, previousOnly);

            // When
            send(admin, id, "\"kind\":\"NOT_LEAKED\"", previousOnly);
            outbox.deliverPending();

            // Then
            assertThat(mails.all()
                    .stream()
                    .map(MailMessage::to)
                    .toList()).containsExactly(MemberFixtures.email("waiting"));
            assertThat(preview.get("recipientCount") + " " + preview.at("/notice/excludedCount") + " " + preview.at(
                    "/notice/alreadyNoticedCount") + " " + preview.at("/notice/withoutPreviousCount")).isEqualTo(
                            "1 0 1 1");
        }

        @Test
        @DisplayName("결과를 받지 못한 회원이 탈퇴하면 더 알릴 수 없으므로 남은 사람 수에서 빼고, 통지한 회원 수에는 남긴다")
        void tally_awaitingMemberWithdrawn_isNotCounted() {
            // Given
            AdminBrowser leaving = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("leaving"), "탈퇴");
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("staying"), "유지");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, INCIDENT.replace("BREACH", "POSSIBILITY")))
                    .get("id")
                    .asLong();
            JsonNode before = send(admin, id, "\"kind\":\"POSSIBILITY\"", ALL).get("tally");

            // When
            int withdrawn = leaving.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                    MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                    .getStatus();

            // Then
            JsonNode after = admin.json(admin.get(INCIDENTS + "/" + id))
                    .get("tally");
            assertThat(withdrawn).as("탈퇴 응답")
                    .isLessThan(300);
            assertThat(before.get("awaitingResult") + " " + after.get("awaitingResult") + " " + after.get(
                    "mostPeople")).isEqualTo("2 1 2");
        }

        @Test
        @DisplayName("전송하지 못한 회원을 보이고, 그 뒤 이메일을 바꾼 회원은 알 수 없다고 표시하며, 탈퇴한 회원은 찾을 수 없는 수로만 센다")
        void failedRecipients_changedAndWithdrawn_areTold() {
            // Given
            MemberFixtures.activeMember(admins, mails, "fail-a-0199@example.org", "그대로");
            MemberFixtures.activeMember(admins, mails, "fail-b-0199@example.org", "이메일 변경");
            MemberFixtures.activeMember(admins, mails, "fail-c-0199@example.org", "탈퇴");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = openIncident(admin);
            send(admin, id, "\"kind\":\"BREACH\"", ALL);
            failUntilGivenUp();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET email = 'moved-0199@example.org' WHERE email LIKE 'fail-b%'")
                    .update();
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member WHERE email LIKE 'fail-c%'")
                    .update();
            admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            String found = failedPeople(admin, id);

            // Then
            assertThat(found).isEqualTo("2 [fail-a-0199@example.org member:번호, moved-0199@example.org member:번호 바뀜]");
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

        private static final String ALL = "{\"scope\":\"ALL\"}";

        private static long version(AdminBrowser admin, long id) {
            return admin.json(admin.get(INCIDENTS + "/" + id))
                    .get("version")
                    .asLong();
        }

        private static JsonNode preview(AdminBrowser admin, long id, String target) {
            return ok(admin, admin.postJson(INCIDENTS + "/" + id + "/member-notices/preview", target));
        }

        /** 통지문을 새로 만들어 그 회원에게 보낸다. */
        private static JsonNode send(AdminBrowser admin, long id, String kind, String target) {
            String draft = INCIDENTS + "/" + id + "/notice-draft";
            JsonNode before = ok(admin, admin.get(draft)).at("/draft/version");
            JsonNode started = ok(admin, admin.postJson(draft + "/start", "{" + kind + (before.isNumber()
                    ? ",\"version\":" + before
                    : "") + "}"));
            ok(admin, admin.putJson(draft + "/answers", """
                    {"answers":{"incidentType":"LEAK","leakedItems":{"MEMBERS":{"items":["EMAIL"],"others":[],
                                                          "sameAsFirst":false}},
                                "whenAndHowUnknown":true,"measures":["BLOCKED"],"update":"더 확인된 내용입니다",
                                "contact":{"department":"개인정보 보호 담당","email":"privacy-0199@example.org"}},
                     "languages":{"en":"DEFAULT"},"version":%s}
                    """.formatted(started.at("/draft/version"))));
            JsonNode notice = preview(admin, id, target).get("notice");
            return ok(admin, admin.postJson(INCIDENTS + "/" + id + "/member-notices", "{\"target\":" + target
                    + ",\"draftVersion\":" + notice.get("draftVersion") + ",\"previewHash\":"
                    + notice.get("previewHash")
                    + ",\"expectedCounts\":" + notice.get("byLocale") + ",\"version\":" + version(admin, id) + "}"));
        }
    }
}
