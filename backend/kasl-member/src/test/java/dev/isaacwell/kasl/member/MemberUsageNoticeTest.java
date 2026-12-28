package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 회원에게 보내는 개인정보 이용·제공 내역 통지와 회원의 통지 거부 (개인정보 보호법 제20조의2, 시행령 제15조의3).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberUsageNoticeTest {

    private static final String ADMIN_PATH = "/api/admin/usage-notices/member-mail";

    private static final String ME_PATH = "/api/member/me/usage-notice";

    private static final String BODY = """
            {"items":{"purposes":"회원 관리: 이메일, 닉네임","provisions":"제3자에게 제공하지 않았습니다"},"myPageLink":false}
            """;

    private static final String PREVIEW_MAIL = ADMIN_PATH + "/preview-mail";

    private static final String TEST_SEND = ADMIN_PATH + "/test-send";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 올해 알릴 의무가 있는지 답한다. */
    private void answer(AdminBrowser admin, String usageNotice) {
        MockHttpServletResponse response = admin.postJson("/api/admin/usage-notices/target", """
                {"forYear":%d,"target":"%s"}
                """.formatted(KstTime.today(clock)
                .getYear(), usageNotice));
        assertThat(response.getStatus()).isEqualTo(201);
    }

    /** 화면이 확인 대화상자에 보인 것(메일의 미리보기, 받는 회원의 수, 마지막 통지)을 담은 발송 요청. */
    private static String confirmed(AdminBrowser admin, String body) {
        JsonNode shown = admin.json(admin.get(ADMIN_PATH));
        String seen = ",\"expectedRecipientCount\":" + shown.path("recipientCount")
                .asInt(0) + ",\"lastNoticeId\":"
                + shown.at("/lastNotice/id")
                        .asString("null");
        String hash = admin.json(admin.postJson(PREVIEW_MAIL, body))
                .path("previewHash")
                .asString();
        return body.replaceFirst("}\\s*$", ",\"previewHash\":\"" + hash + "\"" + seen + "}");
    }

    /** 응답의 상태와 {@code code}. */
    private static String outcome(AdminBrowser admin, MockHttpServletResponse response) {
        return response.getStatus() + " " + admin.json(response)
                .path("code")
                .asString("");
    }

    private static long lockWaits(Connection watcher) throws SQLException {
        try (Statement statement = watcher.createStatement();
                ResultSet result = statement.executeQuery("SELECT count(*) FROM pg_stat_activity"
                        + " WHERE datname = current_database() AND wait_event_type = 'Lock'")) {
            result.next();
            return result.getLong(1);
        }
    }

    @Nested
    @DisplayName("send 테스트")
    class SendTest {

        @Test
        @DisplayName("대상이면 거부하지 않은 회원에게 문안이 메일로 가고, 거부한 회원은 빠진다")
        void send_target_deliversExceptRefused() {
            // Given
            String receiver = MemberFixtures.email("usage-receiver");
            String refuser = MemberFixtures.email("usage-refuser");
            MemberFixtures.activeMember(admins, mails, receiver, "받는 회원");
            AdminBrowser refusing = MemberFixtures.activeMember(admins, mails, refuser, "거부한 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            refusing.putJson(ME_PATH, "{\"refuse\":true}");
            mails.clear();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH, confirmed(admin, BODY));
            outbox.deliverPending();

            // Then
            MailMessage sent = mails.lastTo(receiver);
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(sent.subject()).isEqualTo("[www.example.org] 개인정보 이용·제공 내역을 알려 드립니다");
            assertThat(sent.text()).contains("회원 관리: 이메일, 닉네임", "제3자에게 제공하지 않았습니다");
            assertThat(mails.to(refuser)).isEmpty();
        }

        @Test
        @DisplayName("보낸 통지는 이행 점검의 통지 기록(경로 member-mail)으로 남고 받은 회원은 감사 로그의 정보주체 참조로 남는다")
        void send_recordsNoticeAndAuditSubjects() {
            // Given
            String email = MemberFixtures.email("usage-record");
            MemberFixtures.activeMember(admins, mails, email, "기록 대상");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");

            // When
            JsonNode record = admin.json(admin.postJson(ADMIN_PATH, confirmed(admin, BODY)));

            // Then
            long memberId = MemberFixtures.memberId(email);
            assertThat(List.of(record.get("channel")
                    .asString(),
                    record.get("method")
                            .asString(),
                    record.get("recipientCount")
                            .asString(),
                    MemberFixtures.superuser()
                            .sql("SELECT subject_ref FROM kasl_audit.audit_log"
                                    + " WHERE action = 'member.usage-notice.send'")
                            .query((result, row) -> String.valueOf(result.getString(1)))
                            .single()))
                    .containsExactly("member-mail", "EMAIL", "1", "member:" + memberId);
        }

        @Test
        @DisplayName("보낸 직후에는 전송 중으로, 메일 서버가 받은 뒤에는 전송됨으로 통지 기록에 보인다")
        void send_recordShowsActualDelivery() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-delivery"), "결과 대상");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");

            // When
            JsonNode record = admin.json(admin.postJson(ADMIN_PATH, confirmed(admin, BODY)));
            outbox.deliverPending();

            // Then
            assertThat(List.of(record.get("mail")
                    .toString(),
                    admin.json(admin.get(ADMIN_PATH))
                            .at("/lastNotice/mail")
                            .toString()))
                    .containsExactly("{\"pending\":1,\"sent\":0,\"failed\":0}",
                            "{\"pending\":0,\"sent\":1,\"failed\":0}");
        }

        @Test
        @DisplayName("같은 요청이 한 번 더 오면 409이고 회원에게 메일이 한 통만 간다")
        void send_sameRequestTwice_sendsOnce() {
            // Given
            String email = MemberFixtures.email("usage-twice");
            MemberFixtures.activeMember(admins, mails, email, "한 번만 받는 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            String body = confirmed(admin, BODY);
            mails.clear();

            // When
            MockHttpServletResponse first = admin.postJson(ADMIN_PATH, body);
            MockHttpServletResponse second = admin.postJson(ADMIN_PATH, body);
            outbox.deliverPending();

            // Then
            assertThat(List.of(outcome(admin, first), outcome(admin, second), mails.to(email)
                    .size(), noticeCount())).containsExactly("201 ", "409 usage-notice-already-sent", 1, 1L);
            assertThat(admin.json(second)
                    .path("detail")
                    .asString()).contains("받는 사람 1명에게 이미 발송했습니다", "아무에게도 발송하지 않았습니다");
        }

        @Test
        @DisplayName("두 요청이 동시에 와서 둘 다 앞선 기록을 보기 전이어도 하나만 보내고 다른 하나는 409다")
        void send_concurrentRequests_sendsOnce() throws Exception {
            // Given
            String email = MemberFixtures.email("usage-concurrent");
            MemberFixtures.activeMember(admins, mails, email, "동시에 받는 회원");
            AdminBrowser one = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(one, "TARGET");
            AdminBrowser other = admins.loginAsSuperAdmin()
                    .reauthenticate();
            String oneBody = confirmed(one, BODY);
            String otherBody = confirmed(other, BODY);
            mails.clear();

            // When: 통지 기록 테이블을 잠가 두 요청을 모두 보내는 도중에 세운 뒤 함께 풀어 준다
            DataSource superuser = KaslPostgres.shared()
                    .database()
                    .superuserDataSource();
            List<String> outcomes = new ArrayList<>();
            try (ExecutorService executor = Executors.newFixedThreadPool(2);
                    Connection gate = superuser.getConnection();
                    Connection watcher = superuser.getConnection()) {
                gate.setAutoCommit(false);
                try (Statement statement = gate.createStatement()) {
                    statement.execute("LOCK TABLE kasl_audit.usage_notice IN ACCESS EXCLUSIVE MODE");
                }
                Future<MockHttpServletResponse> first = executor.submit(() -> one.postJson(ADMIN_PATH, oneBody));
                Future<MockHttpServletResponse> second = executor.submit(() -> other.postJson(ADMIN_PATH,
                        otherBody));
                long deadline = System.nanoTime() + Duration.ofSeconds(30)
                        .toNanos();
                while (lockWaits(watcher) < 2 && System.nanoTime() < deadline) {
                    Thread.sleep(20);
                }
                long waits = lockWaits(watcher);
                gate.commit();
                outcomes.add(outcome(one, first.get(30, TimeUnit.SECONDS)));
                outcomes.add(outcome(other, second.get(30, TimeUnit.SECONDS)));
                assertThat(waits).as("보내는 도중에 멈춘 요청")
                        .isEqualTo(2);
            }
            outbox.deliverPending();

            // Then
            assertThat(outcomes).containsExactlyInAnyOrder("201 ", "409 usage-notice-already-sent");
            assertThat(List.of(mails.to(email)
                    .size(), noticeCount())).containsExactly(1, 1L);
        }

        @Test
        @DisplayName("이미 보냈어도 마지막 통지를 새로 확인한 요청이면 한 번 더 보낸다")
        void send_confirmedAgain_sendsAgain() {
            // Given
            String email = MemberFixtures.email("usage-again");
            MemberFixtures.activeMember(admins, mails, email, "두 번 받는 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            mails.clear();
            admin.postJson(ADMIN_PATH, confirmed(admin, BODY));

            // When
            MockHttpServletResponse again = admin.postJson(ADMIN_PATH, confirmed(admin, BODY));
            outbox.deliverPending();

            // Then
            assertThat(List.of(again.getStatus(), mails.to(email)
                    .size())).containsExactly(201, 2);
        }

        @Test
        @DisplayName("확인한 뒤에 받는 회원의 수가 바뀌었거나 확인한 수가 없으면 409이고 메일도 통지 기록도 없다")
        void send_recipientsChanged_sendsNothing() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-count"), "먼저 있던 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            String body = confirmed(admin, BODY);
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-count-new"), "그사이 가입한 회원");
            mails.clear();

            // When
            MockHttpServletResponse changed = admin.postJson(ADMIN_PATH, body);
            MockHttpServletResponse missing = admin.postJson(ADMIN_PATH, body.replaceFirst(
                    "\"expectedRecipientCount\":\\d+", "\"expectedRecipientCount\":null"));
            outbox.deliverPending();

            // Then
            assertThat(List.of(outcome(admin, changed), outcome(admin, missing), mails.all()
                    .size(), noticeCount(),
                    admin.json(admin.get(ADMIN_PATH))
                            .path("lastNotice")
                            .isNull()))
                    .containsExactly("409 recipients-changed", "409 recipients-changed", 0, 0L,
                            true);
        }

        @Test
        @DisplayName("이행 점검에서 대상 아님으로 답했으면 보내지 않고 409다")
        void send_notTarget_isConflict() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-not-target"), "대상 아님");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "NOT_TARGET");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH, confirmed(admin, BODY));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("내 정보 링크를 넣을지 고르지 않으면 보내지 않는다")
        void send_withoutMyPageChoice_isRejected() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-my-page-none"), "링크 미선택");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH, BODY.replace(",\"myPageLink\":false", ""));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("내 정보 링크를 넣기로 고르면 메일에 내 정보에서 제공 기록이 있는 탭의 주소가 들어간다(법 제20조의2 ①의 접속 방법)")
        void send_withMyPageLink_includesMePage() {
            // Given
            String email = MemberFixtures.email("usage-my-page");
            MemberFixtures.activeMember(admins, mails, email, "링크 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            mails.clear();

            // When
            admin.postJson(ADMIN_PATH, confirmed(admin, BODY.replace("\"myPageLink\":false",
                    "\"myPageLink\":true")));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(email)
                    .text()).contains("/member/me?tab=records");
        }

        @Test
        @DisplayName("점검 표에 법령상 의무 제공 후보가 있으면 넣을지와 사유를 고르지 않고는 보내지 않는다 (시행령 제15조의3 ② 4호)")
        void send_candidateWithoutDecision_isRejected() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-candidate"), "후보 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            admin.postJson("/api/admin/privacy-provisions", "{\"useType\":\"THIRD_PARTY\",\"status\":\"PROVIDED\","
                    + "\"recipientOrg\":\"가상 감독기관\",\"purpose\":\"법정 감독\",\"basisArticle\":\"A18_2\","
                    + "\"basisItem\":2,\"legalBasisNote\":\"가상법 제10조\",\"items\":\"회원 명단\",\"providedOn\":\""
                    + KstTime.today(clock) + "\",\"limitationRequest\":\"감독 목적 외 사용 금지\",\"visibility\":\"SHOWN\","
                    + "\"choiceReason\":\"시험\",\"scopes\":[{\"method\":\"UNLISTED\",\"description\":\"전체\","
                    + "\"sourceLocation\":\"명부\",\"approxCount\":3}],\"version\":0}");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH, confirmed(admin, BODY));

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString()).isEqualTo("400 provisionChecks");
        }

        @Test
        @DisplayName("법정 항목이 비어 있으면 보내지 않는다")
        void send_blankItem_isRejected() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-blank"), "빈 문안");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH,
                    "{\"items\":{\"purposes\":\"회원 관리\",\"provisions\":\" \"}}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("재인증하지 않은 최고관리자는 보낼 수 없다")
        void send_withoutReauth_isRefused() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-reauth"), "재인증");
            AdminBrowser admin = admins.loginAsSuperAdmin();
            answer(admin, "TARGET");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH, confirmed(admin, BODY));

            // Then
            assertThat(response.getStatus()).isIn(401, 403);
        }

        @Test
        @DisplayName("회원 관리 권한이 있어도 최고관리자가 아니면 보낼 수 없다")
        void send_byNonSuperAdmin_isForbidden() {
            // Given
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE", "members:DELETE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN_PATH, confirmed(admin, BODY));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("preview 테스트")
    class PreviewTest {

        @Test
        @DisplayName("미리 보기는 보낼 수와 거부해 빠지는 수를 알려 주고 메일을 보내지 않는다")
        void preview_countsWithoutSending() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-preview"), "대상");
            AdminBrowser refusing = MemberFixtures.activeMember(admins, mails,
                    MemberFixtures.email("usage-preview-refuse"), "거부");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            refusing.putJson(ME_PATH, "{\"refuse\":true}");
            mails.clear();

            // When
            JsonNode preview = admin.json(admin.get(ADMIN_PATH));
            outbox.deliverPending();

            // Then
            assertThat(preview.get("target")
                    .asBoolean() + "/"
                    + preview.get("recipientCount")
                            .asInt()
                    + "/" + preview.get("refusedCount")
                            .asInt()
                    + "/" + mails.all()
                            .size())
                    .isEqualTo("true/1/1/0");
        }
    }

    @Nested
    @DisplayName("previewMails 테스트")
    class PreviewMailsTest {

        /** 회원마다 다른 "받지 않기" 링크의 토큰을 미리보기의 자리로 바꾼 글. */
        private String withoutToken(String text) {
            return text.replaceAll("(/member/usage-notice)#\\S+", "$1#(회원마다 다른 주소)");
        }

        @Test
        @DisplayName("미리보기의 제목과 본문은 회원이 실제로 받는 메일과 같다(회원마다 다른 링크의 토큰만 다르다)")
        void previewMails_equalsDeliveredMail() {
            // Given
            String email = MemberFixtures.email("usage-same");
            MemberFixtures.activeMember(admins, mails, email, "같은 글");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            mails.clear();
            JsonNode preview = admin.json(admin.postJson(PREVIEW_MAIL, BODY))
                    .at("/mail/0/preview");

            // When
            admin.postJson(ADMIN_PATH, confirmed(admin, BODY));
            outbox.deliverPending();

            // Then
            MailMessage sent = mails.lastTo(email);
            assertThat(preview.get("subject")
                    .asString() + "\n"
                    + preview.get("text")
                            .asString())
                    .isEqualTo(sent.subject() + "\n" + withoutToken(sent.text()));
        }

        @Test
        @DisplayName("확인한 미리보기와 다른 글이나 미리보기 없이 보내면 409이고 메일도 통지 기록도 없다")
        void send_staleOrMissingPreview_sendsNothing() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-stale"), "옛 미리보기");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            mails.clear();
            String changed = confirmed(admin, BODY).replace("회원 관리", "회원 관리와 상담");

            // When
            MockHttpServletResponse stale = admin.postJson(ADMIN_PATH, changed);
            MockHttpServletResponse missing = admin.postJson(ADMIN_PATH, BODY);
            outbox.deliverPending();

            // Then
            assertThat(List.of(stale.getStatus() + " " + admin.json(stale)
                    .path("code")
                    .asString(), String.valueOf(missing.getStatus()), String.valueOf(
                            mails.all()
                                    .size()),
                    String.valueOf(noticeCount())))
                    .containsExactly("409 preview-stale", "409", "0", "0");
        }
    }

    @Nested
    @DisplayName("testSend 테스트")
    class TestSendTest {

        @Test
        @DisplayName("테스트 발송은 로그인한 관리자에게만 한 통 가고 회원에게 가지 않으며 통지 기록을 만들지 않는다")
        void testSend_goesOnlyToAdmin() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-test"), "테스트 발송 때의 회원");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.admin_user SET email = 'admin-0199@example.org', email_verified_at = now()")
                    .update();
            mails.clear();

            // When
            int status = admin.postJson(TEST_SEND, BODY)
                    .getStatus();
            outbox.deliverPending();

            // Then
            assertThat(List.of(String.valueOf(status), String.valueOf(mails.all()
                    .size()), mails.lastTo("admin-0199@example.org")
                            .subject(),
                    String.valueOf(noticeCount())))
                    .containsExactly("204", "1", "[테스트 발송] [www.example.org] 개인정보 이용·제공 내역을 알려 드립니다", "0");
            assertThat(MemberFixtures.auditActions()).contains("member.usage-notice.test-send");
        }
    }

    private static long noticeCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'member.usage-notice.send'")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("choose 테스트")
    class ChooseTest {

        @Test
        @DisplayName("대상인 사이트에서 회원이 거부하면 시각이 남고 감사 로그에 남으며, 다시 받으면 시각이 지워진다")
        void choose_refuseThenAccept_recordsAndClears() {
            // Given
            String email = MemberFixtures.email("usage-choose");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "고르는 회원");
            answer(admins.loginAsSuperAdmin(), "TARGET");

            // When
            JsonNode refused = member.json(member.putJson(ME_PATH, "{\"refuse\":true}"));
            JsonNode accepted = member.json(member.putJson(ME_PATH, "{\"refuse\":false}"));

            // Then
            assertThat(refused.get("applies")
                    .asBoolean()).isTrue();
            assertThat(refused.get("refusedAt")
                    .isNull()).isFalse();
            assertThat(accepted.get("refusedAt")
                    .isNull()).isTrue();
            assertThat(MemberFixtures.auditActions()).contains("member.usage-notice.refuse",
                    "member.usage-notice.accept");
        }

        @Test
        @DisplayName("대상이 아닌 사이트에서는 구역이 보이지 않고 거부를 받지 않는다")
        void choose_notTarget_isConflict() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("usage-quiet"),
                    "대상 아님");
            answer(admins.loginAsSuperAdmin(), "NOT_TARGET");

            // When
            JsonNode state = member.json(member.get(ME_PATH));
            MockHttpServletResponse response = member.putJson(ME_PATH, "{\"refuse\":true}");

            // Then
            assertThat(state.get("applies")
                    .asBoolean()).isFalse();
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void choose_withoutSession_isUnauthorized() {
            // Given
            AdminBrowser anonymous = admins.newBrowser();

            // When
            MockHttpServletResponse response = anonymous.get(ME_PATH);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    /** 회원 상세에서 관리자가 대신 적는 거부. 가입 때의 시계(2026-01-01 KST)가 가입한 날이자 오늘이다. */
    @Nested
    @DisplayName("chooseByAdmin 테스트")
    class ChooseByAdminTest {

        private static final String PROXY_BODY = """
                {"refuse":true,"method":"PHONE","receivedOn":"2026-01-01"}
                """;

        private String path(long memberId) {
            return "/api/admin/members/" + memberId + "/usage-notice";
        }

        private long member(String name) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, name);
            return MemberFixtures.memberId(email);
        }

        @Test
        @DisplayName("회원 관리 권한과 재인증이 있으면 받은 방법·날과 함께 거부를 적고, 감사 로그에 관리자의 대리 입력으로 남는다")
        void chooseByAdmin_recordsRefusalWithMethodAndDate() {
            // Given
            long memberId = member("usage-proxy");
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            JsonNode state = admin.json(admin.postJson(path(memberId), PROXY_BODY));
            JsonNode shown = admin.json(admin.get(path(memberId)));

            // Then
            assertThat(List.of(state.get("method")
                    .asString(),
                    state.get("receivedOn")
                            .asString(),
                    shown.get("refusedAt")
                            .isNull() ? "receiving" : "refused",
                    MemberFixtures.superuser()
                            .sql("""
                                    SELECT actor_type || '/' || (detail ->> 'proxy') || '/' || (detail ->> 'method')
                                           || '/' || (detail ->> 'receivedOn')
                                      FROM kasl_audit.audit_log
                                     WHERE action = 'member.usage-notice.refuse' AND subject_ref = :subject
                                    """)
                            .param("subject", "member:" + memberId)
                            .query(String.class)
                            .single()))
                    .containsExactly("PHONE", "2026-01-01", "refused", "ADMIN/true/PHONE/2026-01-01");
        }

        @Test
        @DisplayName("대신 적은 거부는 다시 받기로 되돌릴 수 있고 감사 로그에 accept로 남는다")
        void chooseByAdmin_accept_clearsRefusal() {
            // Given
            long memberId = member("usage-proxy-accept");
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            admin.postJson(path(memberId), PROXY_BODY);

            // When
            JsonNode state = admin.json(admin.postJson(path(memberId), """
                    {"refuse":false,"method":"PAPER","receivedOn":"2026-01-01"}
                    """));

            // Then
            assertThat(state.get("refusedAt")
                    .isNull()).isTrue();
            assertThat(MemberFixtures.auditActions()).contains("member.usage-notice.accept");
        }

        @Test
        @DisplayName("받은 방법·받은 날이 없거나 맞지 않으면 400이고 칸 이름을 알려 준다")
        void chooseByAdmin_missingFields_isRejected() {
            // Given
            long memberId = member("usage-proxy-fields");
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            List<String> fields = List.of("{\"refuse\":true,\"receivedOn\":\"2026-01-01\"}",
                    "{\"refuse\":true,\"method\":\"SELF\",\"receivedOn\":\"2026-01-01\"}",
                    "{\"refuse\":true,\"method\":\"OTHER\",\"receivedOn\":\"2026-01-01\"}",
                    "{\"refuse\":true,\"method\":\"PHONE\"}",
                    "{\"refuse\":true,\"method\":\"PHONE\",\"receivedOn\":\"2026-01-02\"}",
                    "{\"refuse\":true,\"method\":\"PHONE\",\"receivedOn\":\"2025-12-31\"}")
                    .stream()
                    .map(body -> {
                        MockHttpServletResponse response = admin.postJson(path(memberId), body);
                        return response.getStatus() + ":" + admin.json(response)
                                .get("errors")
                                .get(0)
                                .get("field")
                                .asString();
                    })
                    .toList();

            // Then
            assertThat(fields).containsExactly("400:method", "400:method", "400:methodNote", "400:receivedOn",
                    "400:receivedOn", "400:receivedOn");
            assertThat(MemberFixtures.auditActions()).doesNotContain("member.usage-notice.refuse");
        }

        @Test
        @DisplayName("기타는 설명이 있으면 적힌다")
        void chooseByAdmin_otherWithNote_isRecorded() {
            // Given
            long memberId = member("usage-proxy-other");
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(path(memberId), """
                    {"refuse":true,"method":"OTHER","methodNote":"문자 메시지","receivedOn":"2026-01-01"}
                    """);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT detail ->> 'methodNote' FROM kasl_audit.audit_log"
                            + " WHERE action = 'member.usage-notice.refuse' AND subject_ref = :subject")
                    .param("subject", "member:" + memberId)
                    .query(String.class)
                    .single()).isEqualTo("문자 메시지");
        }

        @Test
        @DisplayName("설명에 신분증의 번호가 있으면 400이고 감사 로그에 남지 않는다")
        void chooseByAdmin_noteWithIdNumber_isRejected() {
            // Given
            long memberId = member("usage-proxy-number");
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(path(memberId), """
                    {"refuse":true,"method":"OTHER","methodNote":"신분증 900101-1234560 확인","receivedOn":"2026-01-01"}
                    """);

            // Then
            assertThat(response.getStatus() + ":" + admin.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("400:methodNote");
            assertThat(MemberFixtures.auditActions()).doesNotContain("member.usage-notice.refuse");
        }

        @Test
        @DisplayName("재인증하지 않았거나 보기 권한만 있으면 적을 수 없다")
        void chooseByAdmin_withoutReauthOrUpdate_isRefused() {
            // Given
            long memberId = member("usage-proxy-permission");
            answer(admins.loginAsSuperAdmin(), "TARGET");
            AdminBrowser notReauthenticated = admins.loginWith("members:VIEW", "members:UPDATE");
            AdminBrowser viewer = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            int withoutReauth = notReauthenticated.postJson(path(memberId), PROXY_BODY)
                    .getStatus();
            int viewOnly = viewer.postJson(path(memberId), PROXY_BODY)
                    .getStatus();

            // Then
            assertThat(withoutReauth).isIn(401, 403);
            assertThat(viewOnly).isEqualTo(403);
            assertThat(MemberFixtures.auditActions()).doesNotContain("member.usage-notice.refuse");
        }

        @Test
        @DisplayName("대상이 아닌 사이트에서는 구역이 보이지 않고 적으면 409다")
        void chooseByAdmin_notTarget_isConflict() {
            // Given
            long memberId = member("usage-proxy-quiet");
            answer(admins.loginAsSuperAdmin(), "NOT_TARGET");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            JsonNode state = admin.json(admin.get(path(memberId)));
            MockHttpServletResponse response = admin.postJson(path(memberId), PROXY_BODY);

            // Then
            assertThat(state.get("applies")
                    .asBoolean()).isFalse();
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    /** 통지 메일의 "이 통지를 받지 않기" 링크. */
    @Nested
    @DisplayName("chooseByLink 테스트")
    class ChooseByLinkTest {

        private static final String CHECK = "/api/member/auth/usage-notice/check";

        private static final String CHOOSE = "/api/member/auth/usage-notice/choose";

        @Autowired
        private ServerKeys serverKeys;

        /** 대상으로 답하고 통지를 보내 그 회원이 받은 링크의 토큰을 꺼낸다. */
        private String linkToken(String email) {
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            answer(admin, "TARGET");
            mails.clear();
            assertThat(admin.postJson(ADMIN_PATH, confirmed(admin, BODY))
                    .getStatus()).isEqualTo(201);
            outbox.deliverPending();
            return mails.tokenOf(mails.lastTo(email));
        }

        private String body(String token, boolean refuse) {
            return "{\"token\":" + MemberFixtures.json(token) + ",\"refuse\":" + refuse + "}";
        }

        private String sign(String keyPurpose, String message) throws Exception {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(serverKeys.derive(keyPurpose), "HmacSHA256"));
            return HexFormat.of()
                    .formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        }

        private long refusalCount(long memberId) {
            return MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_usage_notice_refusal WHERE member_id = :id")
                    .param("id", memberId)
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("메일에 링크가 있고, 링크를 확인하기만 해서는 바뀌지 않으며 GET으로는 부를 수 없다")
        void check_doesNotChange() {
            // Given
            String email = MemberFixtures.email("usage-link-check");
            MemberFixtures.activeMember(admins, mails, email, "링크 확인");
            String token = linkToken(email);
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode state = browser.json(browser.postJson(CHECK, "{\"token\":" + MemberFixtures.json(token) + "}"));
            int byGet = browser.get(CHOOSE)
                    .getStatus();

            // Then
            assertThat(state.get("refused")
                    .asBoolean()).isFalse();
            assertThat(byGet).isNotEqualTo(200);
            assertThat(refusalCount(MemberFixtures.memberId(email))).isZero();
            assertThat(state.toString()).doesNotContain(email, "링크 확인");
        }

        @Test
        @DisplayName("버튼(POST)으로 거부하면 회원 본인의 행위로 남고, 같은 링크로 다시 눌러도 기록이 늘지 않으며 다시 받기도 된다")
        void choose_refuseIsIdempotentAndReversible() {
            // Given
            String email = MemberFixtures.email("usage-link-choose");
            MemberFixtures.activeMember(admins, mails, email, "링크 거부");
            String token = linkToken(email);
            long memberId = MemberFixtures.memberId(email);
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode first = browser.json(browser.postJson(CHOOSE, body(token, true)));
            JsonNode again = browser.json(browser.postJson(CHOOSE, body(token, true)));
            long refuses = MemberFixtures.auditActions()
                    .stream()
                    .filter("member.usage-notice.refuse"::equals)
                    .count();
            JsonNode accepted = browser.json(browser.postJson(CHOOSE, body(token, false)));

            // Then
            assertThat(List.of(first.get("refused")
                    .asBoolean(),
                    again.get("refused")
                            .asBoolean(),
                    accepted.get("refused")
                            .asBoolean()))
                    .containsExactly(true, true, false);
            assertThat(refuses).isEqualTo(1);
            assertThat(MemberFixtures.superuser()
                    .sql("""
                            SELECT actor_type || '/' || actor_id || '/' || (detail ->> 'method')
                              FROM kasl_audit.audit_log WHERE action = 'member.usage-notice.refuse'
                            """)
                    .query(String.class)
                    .single()).isEqualTo("MEMBER/" + memberId + "/MAIL_LINK");
        }

        @Test
        @DisplayName("서명을 고친 링크, 다른 목적의 서명, 기한이 지난 링크, 없는 회원의 링크는 모두 같은 404다")
        void choose_unusableLinks_areNotFound() throws Exception {
            // Given
            String email = MemberFixtures.email("usage-link-forged");
            MemberFixtures.activeMember(admins, mails, email, "위조");
            String token = linkToken(email);
            long memberId = MemberFixtures.memberId(email);
            String[] parts = token.split("-", -1);
            String tampered = parts[0] + "-" + parts[1] + "-" + (parts[2].charAt(0) == '0' ? "1" : "0")
                    + parts[2].substring(1);
            String otherPurpose = memberId + "-" + parts[1] + "-"
                    + sign("kasl.member.other-link", "usage-notice-refusal:" + memberId + ":" + parts[1]);
            String otherMessage = memberId + "-" + parts[1] + "-"
                    + sign("kasl.member.usage-notice-link", "other-purpose:" + memberId + ":" + parts[1]);
            long missing = memberId + 1_000_000;
            String noMember = missing + "-" + parts[1] + "-"
                    + sign("kasl.member.usage-notice-link", "usage-notice-refusal:" + missing + ":" + parts[1]);
            AdminBrowser browser = admins.newBrowser();

            // When
            List<Integer> statuses = new ArrayList<>(List.of(tampered, otherPurpose, otherMessage, noMember,
                    "garbage")
                    .stream()
                    .map(candidate -> browser.postJson(CHOOSE, body(candidate, true))
                            .getStatus())
                    .toList());
            clock.advance(MemberUsageNotices.LINK_VALIDITY.plusDays(1));
            statuses.add(browser.postJson(CHOOSE, body(token, true))
                    .getStatus());

            // Then
            assertThat(statuses).containsOnly(404);
            assertThat(refusalCount(memberId)).isZero();
        }

        @Test
        @DisplayName("사이트가 대상이 아니게 되면 링크로도 거부를 받지 않고 409다")
        void choose_notTarget_isConflict() {
            // Given
            String email = MemberFixtures.email("usage-link-quiet");
            MemberFixtures.activeMember(admins, mails, email, "대상 아님");
            String token = linkToken(email);
            answer(admins.loginAsSuperAdmin(), "NOT_TARGET");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(CHOOSE, body(token, true));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("CSRF 토큰이 없는 요청은 받지 않는다")
        void choose_withoutCsrf_isForbidden() {
            // Given
            String email = MemberFixtures.email("usage-link-csrf");
            MemberFixtures.activeMember(admins, mails, email, "CSRF");
            String token = linkToken(email);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(MockMvcRequestBuilders.post(CHOOSE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(token, true)));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(refusalCount(MemberFixtures.memberId(email))).isZero();
        }
    }
}
