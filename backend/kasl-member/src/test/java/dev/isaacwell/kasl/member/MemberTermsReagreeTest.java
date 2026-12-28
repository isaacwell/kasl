package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestImages;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/**
 * 회원에게 불리한 이용약관의 변경과 다시 동의: 시행한 뒤 동의할 때까지 내 정보와 로그인 주소 밖의 회원 기능을 막고, 동의하면 풀린다. 댓글은 댓글 모듈의 테스트가, 회원 글은 데모 사이트의 테스트가 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.upload.enabled=true")
class MemberTermsReagreeTest {

    private static final String ME = "/api/member/me";

    private static final String AGREE = ME + "/terms-agreement";

    private static final String USAGE = "/api/member/uploads/usage";

    private static final String EMAIL_NAME = "reagree";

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

    /** 버전 1에 동의한 로그인한 회원. */
    private AdminBrowser createMember() {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(EMAIL_NAME), "다시 동의할 회원");
    }

    /** 버전 1에 동의한 뒤 불리한 버전 2가 시행된 로그인한 회원. */
    private AdminBrowser createUnagreedMember() {
        AdminBrowser member = createMember();
        admins.enforceAdverseTerms();
        return member;
    }

    private static MockHttpServletResponse agree(AdminBrowser member, int version) {
        return member.postJson(AGREE, "{\"version\":" + version + "}");
    }

    private static String code(AdminBrowser browser, MockHttpServletResponse response) {
        return response.getStatus() + " " + browser.json(response)
                .path("code")
                .asString();
    }

    private static JsonNode terms(AdminBrowser member) {
        return member.json(member.get(ME))
                .get("terms");
    }

    private static MockHttpServletResponse upload(AdminBrowser member) {
        return member.perform(multipart("/api/member/uploads/images").file(new MockMultipartFile("file", "사진.jpg",
                "image/jpeg", TestImages.jpeg(320, 240)))
                .param("slot", "content"));
    }

    private static String lastActivity() {
        return MemberFixtures.superuser()
                .sql("SELECT last_activity_at::text FROM kasl.member_session")
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("이용 제한 테스트")
    class RestrictionTest {

        @Test
        @DisplayName("불리한 변경이 시행되면 내 정보와 관리자의 회원 상세가 다시 동의해야 한다고 알린다")
        void adverseChange_enforced_requiresAgreement() {
            // Given
            AdminBrowser member = createMember();
            boolean before = terms(member).get("agreementRequired")
                    .asBoolean();

            // When
            admins.enforceAdverseTerms();

            // Then
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();
            JsonNode detail = admin.json(admin.get("/api/admin/members/" + MemberFixtures.memberId(MemberFixtures.email(
                    EMAIL_NAME))))
                    .get("terms");
            assertThat(List.of(before, terms(member).get("agreementRequired")
                    .asBoolean(),
                    detail.get("agreementRequired")
                            .asBoolean(),
                    detail.get("agreedVersion")
                            .asInt(),
                    detail.get("currentVersion")
                            .asInt()))
                    .containsExactly(false, true, true, 1, 2);
        }

        @Test
        @DisplayName("불리한 변경이 시행 예정이면 내 정보가 버전과 시행일을 미리 알리고, 불리하지 않은 변경은 알리지 않는다")
        void adverseChange_scheduled_isAnnouncedInMe() {
            // Given
            AdminBrowser member = createMember();
            boolean before = terms(member).get("upcomingAdverse")
                    .isNull();
            admins.enforceAdverseTerms();
            boolean enforced = terms(member).get("upcomingAdverse")
                    .isNull();
            Instant effectiveFrom = clock.instant()
                    .plus(Duration.ofDays(20))
                    .truncatedTo(ChronoUnit.SECONDS);

            // When
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.policy_document SET status = 'SCHEDULED', effective_from = :at"
                            + " WHERE kind = 'TERMS' AND version = 2")
                    .param("at", Timestamp.from(effectiveFrom))
                    .update();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.policy_document SET status = 'CURRENT', effective_to = NULL"
                            + " WHERE kind = 'TERMS' AND version = 1")
                    .update();
            JsonNode adverse = terms(member);
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.policy_document SET major_change = false, reconsent_required = false"
                            + " WHERE kind = 'TERMS' AND version = 2")
                    .update();
            JsonNode favorable = terms(member);

            // Then
            assertThat(List.of(before, enforced, adverse.get("agreementRequired")
                    .asBoolean(),
                    favorable.get("upcomingAdverse")
                            .isNull()))
                    .containsExactly(true, true, false, true);
            assertThat(adverse.get("upcomingAdverse")
                    .toString()).isEqualTo("{\"version\":2,\"effectiveFrom\":\"" + effectiveFrom + "\"}");
        }

        @Test
        @DisplayName("다시 동의하기 전의 업로드와 사용량 조회는 403 terms-agreement-required다")
        void upload_beforeReagreement_isForbidden() {
            // Given
            AdminBrowser member = createUnagreedMember();

            // When
            List<String> results = List.of(code(member, upload(member)), code(member, member.get(USAGE)));

            // Then
            assertThat(results).containsOnly("403 terms-agreement-required");
        }

        @Test
        @DisplayName("막힌 요청은 세션의 마지막 활동 시각을 갱신하지 않는다")
        void upload_beforeReagreement_doesNotTouchSession() {
            // Given
            AdminBrowser member = createUnagreedMember();
            String before = lastActivity();
            clock.advance(Duration.ofMinutes(3));

            // When
            upload(member);

            // Then
            assertThat(lastActivity()).isEqualTo(before);
        }

        @Test
        @DisplayName("신고는 막지 않고 비회원의 신고로 받는다")
        void report_beforeReagreement_isAcceptedWithoutMember() {
            // Given
            AdminBrowser member = createUnagreedMember();
            long noteId = MemberFixtures.superuser()
                    .sql("INSERT INTO site.member_note (body) VALUES ('시험 글') RETURNING id")
                    .query(Long.class)
                    .single();

            // When
            MockHttpServletResponse response = member.postJson("/api/public/reports", "{\"targetType\":\""
                    + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                    + ",\"reason\":\"SPAM\",\"illegalKinds\":null,\"detail\":\"시험 신고\"}");

            // Then
            long attached = MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.report WHERE reporter_member_id IS NOT NULL")
                    .query(Long.class)
                    .single();
            assertThat(List.of(response.getStatus(), attached)).containsExactly(201, 0L);
        }

        @Test
        @DisplayName("내 정보의 확인과 수정, 동의 철회, 세션 연장은 그대로 된다")
        void me_beforeReagreement_staysOpen() {
            // Given
            AdminBrowser member = createUnagreedMember();
            String consent = ME + "/consents/" + MemberTestApplication.CONSENT;

            // When
            List<Integer> statuses = List.of(member.get(ME)
                    .getStatus(),
                    member.putJson(ME, "{\"nickname\":\"바꾼 이름\",\"locale\":\"ko\",\"version\":" + MemberFixtures
                            .version(member) + "}")
                            .getStatus(),
                    member.putJson(consent, "{}")
                            .getStatus(),
                    member.perform(delete(consent))
                            .getStatus(),
                    member.get(ME + "/inquiries")
                            .getStatus(),
                    member.get(ME + "/access-info")
                            .getStatus(),
                    member.postJson(ME + "/keepalive", "{}")
                            .getStatus());

            // Then
            assertThat(statuses).containsOnly(200);
        }

        @Test
        @DisplayName("로그아웃하고 다시 로그인할 수 있고, 로그인 응답이 다시 동의해야 한다고 알린다")
        void login_beforeReagreement_reportsRequirement() {
            // Given
            AdminBrowser member = createUnagreedMember();
            int loggedOut = member.postJson("/api/member/auth/logout", "{}")
                    .getStatus();

            // When
            MockHttpServletResponse response = member.postJson("/api/member/auth/login", MemberFixtures.loginBody(
                    MemberFixtures.email(EMAIL_NAME), MemberFixtures.PASSWORD));

            // Then
            assertThat(List.of(loggedOut, response.getStatus(), member.json(response)
                    .at("/terms/agreementRequired")
                    .asBoolean()))
                    .containsExactly(204, 200, true);
        }

        @Test
        @DisplayName("동의하지 않고 탈퇴할 수 있다")
        void withdraw_beforeReagreement_succeeds() {
            // Given
            AdminBrowser member = createUnagreedMember();

            // When
            MockHttpServletResponse response = member.postJson(ME + "/withdrawal", "{\"currentPassword\":"
                    + MemberFixtures.json(MemberFixtures.PASSWORD) + ",\"contentChoice\":\"DELETE\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("불리하지 않은 변경은 아무것도 막지 않는다")
        void favorableChange_enforced_restrictsNothing() {
            // Given
            AdminBrowser member = createMember();

            // When
            admins.enforceDocument(PolicyKind.TERMS);

            // Then
            assertThat(List.of(terms(member).get("agreementRequired")
                    .asBoolean(),
                    member.get(USAGE)
                            .getStatus()))
                    .containsExactly(false, 200);
        }

        @Test
        @DisplayName("불리한 변경 뒤에 가입한 회원에게는 다시 동의를 요구하지 않는다")
        void signUp_afterAdverseChange_isNotRestricted() {
            // Given
            admins.enforceAdverseTerms();
            String email = MemberFixtures.email("newcomer");
            AdminBrowser member = admins.newBrowser();
            MemberFixtures.verifyEmail(member, mails, email);
            member.postJson("/api/member/auth/signup", MemberFixtures.signUpBody("새 회원", 2));
            member.postJson("/api/member/auth/login", MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));

            // When
            MockHttpServletResponse response = member.get(USAGE);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("agreeTerms 테스트")
    class AgreeTermsTest {

        @Test
        @DisplayName("지금 버전에 동의하면 바로 다음 요청부터 회원 기능이 풀린다")
        void agreeTerms_currentVersion_liftsRestriction() {
            // Given
            AdminBrowser member = createUnagreedMember();

            // When
            JsonNode agreed = member.json(agree(member, 2))
                    .get("terms");

            // Then
            assertThat(List.of(agreed.get("agreedVersion")
                    .asInt(),
                    agreed.get("agreementRequired")
                            .asBoolean(),
                    upload(member).getStatus()))
                    .containsExactly(2, false, 201);
        }

        @Test
        @DisplayName("동의한 버전이 회원을 행위자로 감사 기록에 남는다")
        void agreeTerms_currentVersion_isAudited() {
            // Given
            AdminBrowser member = createUnagreedMember();

            // When
            agree(member, 2);

            // Then
            String audited = MemberFixtures.superuser()
                    .sql("""
                            SELECT (actor_type || ' ' || (detail ->> 'termsVersion')) FROM kasl_audit.audit_log
                             WHERE action = 'member.terms.agree'
                            """)
                    .query(String.class)
                    .single();
            assertThat(audited).isEqualTo("MEMBER 2");
        }

        @Test
        @DisplayName("화면을 연 뒤에 새 버전이 시행됐으면 409 terms-changed이고 막힌 채다")
        void agreeTerms_staleVersion_isRejected() {
            // Given
            AdminBrowser member = createUnagreedMember();
            admins.enforceDocument(PolicyKind.TERMS);

            // When
            MockHttpServletResponse response = agree(member, 2);

            // Then
            assertThat(List.of(code(member, response), code(member, member.get(USAGE))))
                    .containsExactly("409 terms-changed", "403 terms-agreement-required");
        }

        @Test
        @DisplayName("이미 동의한 버전에 다시 동의해도 처음 동의한 시각과 한 번의 감사 기록만 남는다")
        void agreeTerms_twice_keepsFirstAgreement() {
            // Given
            AdminBrowser member = createUnagreedMember();
            agree(member, 2);
            String first = terms(member).get("agreedAt")
                    .asString();
            clock.advance(Duration.ofMinutes(1));

            // When
            int status = agree(member, 2).getStatus();

            // Then
            long audits = MemberFixtures.auditActions()
                    .stream()
                    .filter("member.terms.agree"::equals)
                    .count();
            assertThat(List.of(status, terms(member).get("agreedAt")
                    .asString()
                    .equals(first), audits))
                    .containsExactly(200, true, 1L);
        }

        @Test
        @DisplayName("버전 없이 보내면 400이다")
        void agreeTerms_withoutVersion_isRejected() {
            // Given
            AdminBrowser member = createUnagreedMember();

            // When
            MockHttpServletResponse response = member.postJson(AGREE, "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }
}
