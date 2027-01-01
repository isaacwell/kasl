package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 관리자가 바뀐 이용약관에 다시 동의한 것을 취소한다: 전에 동의한 버전과 시각으로 되돌아가고, 회원 기능이 다시 막히고, 감사 기록과 메일이 남는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.upload.enabled=true")
class MemberTermsCancelTest {

    private static final String BASE = "/api/admin/members/";

    private static final String ME = "/api/member/me";

    private static final String USAGE = "/api/member/uploads/usage";

    private static final String EMAIL_NAME = "terms-cancel";

    private static final String VERIFICATION = "가입한 이메일로 받은 요청에 답장해 확인";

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
        MemberFixtures.cleanUp(mails, admins);
    }

    /** 버전 1로 가입한 회원. */
    private AdminBrowser createMember() {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(EMAIL_NAME), "취소할 회원");
    }

    /** 버전 1로 가입하고 10분 뒤 불리한 버전 2에 다시 동의한 회원. */
    private AdminBrowser createReagreedMember() {
        AdminBrowser member = createMember();
        clock.advance(Duration.ofMinutes(10));
        admins.enforceAdverseTerms();
        assertThat(agree(member, 2)).isEqualTo(200);
        outbox.deliverPending();
        mails.clear();
        return member;
    }

    private static int agree(AdminBrowser member, int version) {
        return member.postJson(ME + "/terms-agreement", "{\"version\":" + version + "}")
                .getStatus();
    }

    private static long memberId() {
        return MemberFixtures.memberId(MemberFixtures.email(EMAIL_NAME));
    }

    private AdminBrowser admin() {
        return admins.loginWith("members:VIEW", "members:UPDATE")
                .reauthenticate();
    }

    private static JsonNode detail(AdminBrowser admin) {
        return admin.json(admin.get(BASE + memberId()));
    }

    private static MockHttpServletResponse cancel(AdminBrowser admin, long version, int agreedVersion,
            int termsVersion) {
        return admin.postJson(BASE + memberId() + "/terms-agreement/cancel", "{\"version\":" + version
                + ",\"agreedVersion\":" + agreedVersion + ",\"termsVersion\":" + termsVersion
                + ",\"requestedBy\":\"MEMBER\",\"verification\":"
                + MemberFixtures.json(VERIFICATION) + "}");
    }

    /** 지금 보이는 상세를 읽고 그 버전의 재동의부터 취소한다. */
    private static MockHttpServletResponse cancel(AdminBrowser admin, int termsVersion) {
        JsonNode shown = detail(admin);
        return cancel(admin, shown.get("version")
                .asLong(),
                shown.at("/terms/agreedVersion")
                        .asInt(),
                termsVersion);
    }

    /** 버전 1로 가입하고 불리한 버전 2와 3에 차례로 다시 동의한 회원. */
    private AdminBrowser createTwiceReagreedMember() {
        AdminBrowser member = createReagreedMember();
        clock.advance(Duration.ofMinutes(10));
        admins.enforceAdverseTerms();
        assertThat(agree(member, 3)).isEqualTo(200);
        outbox.deliverPending();
        mails.clear();
        return member;
    }

    /** 지금 동의한 버전, 이력의 버전(뒤부터, 없으면 none), 지금 동의가 가입할 때의 것인지. */
    private static String agreement() {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT m.terms_version || ' ' || coalesce((SELECT string_agg(h.version::text, ',' ORDER BY h.version DESC)
                                  FROM kasl.member_terms_history h WHERE h.member_id = m.id), 'none') || ' '
                               || (m.terms_agreed_at = m.created_at)
                          FROM kasl.member m WHERE m.id = :id
                        """)
                .param("id", memberId())
                .query(String.class)
                .single();
    }

    @Test
    @DisplayName("다시 동의하면 직전에 동의한 버전과 시각이 관리자의 상세와 내 정보에 나온다")
    void agree_again_showsPreviousAgreement() {
        // Given
        AdminBrowser member = createMember();
        String first = member.json(member.get(ME))
                .at("/terms/agreedAt")
                .asString();
        clock.advance(Duration.ofMinutes(10));
        admins.enforceAdverseTerms();

        // When
        agree(member, 2);

        // Then
        JsonNode mine = member.json(member.get(ME))
                .get("terms");
        JsonNode shown = detail(admin()).get("terms");
        assertThat(List.of(mine.at("/previousAgreements/0/version")
                .asInt(),
                shown.at("/previousAgreements/0/version")
                        .asInt()))
                .containsExactly(1, 1);
        assertThat(List.of(mine.at("/previousAgreements/0/agreedAt")
                .asString(),
                shown.at("/previousAgreements/0/agreedAt")
                        .asString()))
                .containsOnly(first);
    }

    @Test
    @DisplayName("취소하면 전에 동의한 버전과 시각으로 되돌아가고, 다음 요청부터 회원 기능이 다시 막힌다")
    void cancel_reagreement_restoresPreviousAndRestricts() {
        // Given
        AdminBrowser member = createReagreedMember();
        int before = member.get(USAGE)
                .getStatus();
        AdminBrowser admin = admin();

        // When
        MockHttpServletResponse response = cancel(admin, 2);

        // Then
        JsonNode terms = admin.json(response)
                .get("terms");
        assertThat(List.of(before, response.getStatus(), member.get(USAGE)
                .getStatus(),
                member.get(ME)
                        .getStatus()))
                .containsExactly(200, 200, 403, 200);
        assertThat(List.of(terms.get("agreedVersion")
                .asInt(),
                terms.get("agreementRequired")
                        .asBoolean(),
                terms.get("previousAgreements")
                        .isEmpty(),
                agreement()))
                .containsExactly(1, true, true, "1 none true");
    }

    @Test
    @DisplayName("취소한 버전, 되돌린 버전, 요청한 사람, 확인한 방법이 관리자를 행위자로 감사 기록에 남는다")
    void cancel_reagreement_isAudited() {
        // Given
        createReagreedMember();

        // When
        cancel(admin(), 2);

        // Then
        String audited = MemberFixtures.superuser()
                .sql("""
                        SELECT concat_ws('|', actor_type, subject_ref, detail ->> 'cancelledVersions',
                                         detail ->> 'restoredVersion', detail ->> 'requestedBy',
                                         detail ->> 'verification', detail ->> 'memberNoticeSent')
                          FROM kasl_audit.audit_log WHERE action = 'member.terms.agree-cancel'
                        """)
                .query(String.class)
                .single();
        assertThat(audited).isEqualTo("ADMIN|member:" + memberId() + "|[2]|1|MEMBER|" + VERIFICATION + "|true");
    }

    @Test
    @DisplayName("회원에게 되돌린 버전과 다시 동의할 때까지 할 수 있는 일을 메일로 알리고, 확인한 방법은 싣지 않는다")
    void cancel_reagreement_mailsMember() {
        // Given
        createReagreedMember();

        // When
        cancel(admin(), 2);

        // Then
        outbox.deliverPending();
        assertThat(mails.all()).hasSize(1);
        MailMessage mail = mails.lastTo(MemberFixtures.email(EMAIL_NAME));
        assertThat(mail.subject()).contains("변경된 이용약관에 한 동의를 취소했습니다");
        assertThat(mail.text()).contains("이용약관 버전 2에 한 동의를 취소", "전에 동의한 버전 1(", "회원 기능을 사용할 수 없습니다", "문의처",
                "/terms")
                .doesNotContain(VERIFICATION);
    }

    @Test
    @DisplayName("복원 뒤 본인 확인이 필요한 정지 회원도 취소할 수 있고, 메일은 보내지 않는다")
    void cancel_identityCheckMember_sendsNoMail() {
        // Given
        createReagreedMember();
        MemberFixtures.superuser()
                .sql("""
                        UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = now(), identity_check = true
                         WHERE id = :id
                        """)
                .param("id", memberId())
                .update();

        // When
        MockHttpServletResponse response = cancel(admin(), 2);

        // Then
        outbox.deliverPending();
        assertThat(List.of(response.getStatus(), mails.all()
                .size(), agreement())).containsExactly(200, 0, "1 none true");
    }

    @Test
    @DisplayName("정지된 회원에게는 취소한 사실만 알리고 로그인해서 할 수 있는 일은 적지 않는다")
    void cancel_suspendedMember_mailsWithoutLoginGuide() {
        // Given
        createReagreedMember();
        MemberFixtures.superuser()
                .sql("UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = now() WHERE id = :id")
                .param("id", memberId())
                .update();

        // When
        cancel(admin(), 2);

        // Then
        outbox.deliverPending();
        assertThat(mails.lastTo(MemberFixtures.email(EMAIL_NAME))
                .text()).contains("전에 동의한 버전 1(")
                .doesNotContain("회원 기능을 사용할 수 없습니다", "로그인");
    }

    @Test
    @DisplayName("다시 동의한 적이 없으면 409이고 취소할 재동의가 없다고 알린다")
    void cancel_neverReagreed_isConflict() {
        // Given
        createMember();
        AdminBrowser admin = admin();

        // When
        MockHttpServletResponse response = cancel(admin, 1);

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(admin.json(response)
                .get("detail")
                .asString()).startsWith("취소할 재동의가 없습니다.");
        assertThat(agreement()).isEqualTo("1 none true");
    }

    @Test
    @DisplayName("화면을 연 뒤 회원이 더 새 버전에 동의했으면 409이고 그 동의를 취소하지 않는다")
    void cancel_newerAgreementMeanwhile_isConflict() {
        // Given
        AdminBrowser member = createReagreedMember();
        AdminBrowser admin = admin();
        long version = detail(admin).get("version")
                .asLong();
        clock.advance(Duration.ofMinutes(1));
        admins.enforceAdverseTerms();
        agree(member, 3);

        // When
        MockHttpServletResponse response = cancel(admin, version, 2, 2);

        // Then
        assertThat(List.of(response.getStatus(), agreement())).containsExactly(409, "3 2,1 false");
    }

    @Test
    @DisplayName("버전 1, 2, 3에 동의한 회원의 상세에는 앞서 동의한 버전이 뒤의 것부터 나온다")
    void detail_twiceReagreed_listsPreviousAgreements() {
        // Given
        createTwiceReagreedMember();

        // When
        JsonNode terms = detail(admin()).get("terms");

        // Then
        assertThat(List.of(terms.get("agreedVersion")
                .asInt(),
                terms.at("/previousAgreements/0/version")
                        .asInt(),
                terms.at("/previousAgreements/1/version")
                        .asInt(),
                terms.get("previousAgreements")
                        .size()))
                .containsExactly(3, 2, 1, 2);
    }

    @Test
    @DisplayName("버전 3의 재동의만 취소하면 버전 2로 되돌아가고, 이어서 2도 취소하면 가입할 때의 버전 1이 된다")
    void cancel_lastThenEarlier_restoresStepByStep() {
        // Given
        createTwiceReagreedMember();
        AdminBrowser admin = admin();

        // When
        int first = cancel(admin, 3).getStatus();
        String afterFirst = agreement();
        int second = cancel(admin, 2).getStatus();
        String afterSecond = agreement();
        int third = cancel(admin, 1).getStatus();

        // Then
        assertThat(List.of(first, afterFirst, second, afterSecond, third, agreement()))
                .containsExactly(200, "2 1 false", 200, "1 none true", 409, "1 none true");
    }

    @Test
    @DisplayName("버전 2의 재동의를 취소하면 뒤에 한 3도 함께 취소되어 버전 1이 되고, 감사 기록과 메일에 두 버전이 모두 남는다")
    void cancel_earlierReagreement_cancelsLaterToo() {
        // Given
        AdminBrowser member = createTwiceReagreedMember();

        // When
        MockHttpServletResponse response = cancel(admin(), 2);

        // Then
        String audited = MemberFixtures.superuser()
                .sql("""
                        SELECT concat_ws('|', detail ->> 'cancelledVersions', detail ->> 'restoredVersion')
                          FROM kasl_audit.audit_log WHERE action = 'member.terms.agree-cancel'
                        """)
                .query(String.class)
                .single();
        outbox.deliverPending();
        assertThat(List.of(response.getStatus(), agreement(), member.get(USAGE)
                .getStatus(), audited)).containsExactly(200, "1 none true", 403, "[2, 3]|1");
        assertThat(mails.lastTo(MemberFixtures.email(EMAIL_NAME))
                .text()).contains("이용약관 버전 2, 3에 한 동의를 취소", "전에 동의한 버전 1(");
    }

    @Test
    @DisplayName("가입할 때 한 동의는 409이고 강제 탈퇴로 처리하라고 알린다")
    void cancel_signupAgreement_isConflict() {
        // Given
        createTwiceReagreedMember();
        AdminBrowser admin = admin();

        // When
        MockHttpServletResponse response = cancel(admin, 1);

        // Then
        assertThat(List.of(response.getStatus(), agreement())).containsExactly(409, "3 2,1 false");
        assertThat(admin.json(response)
                .get("detail")
                .asString()).contains("가입할 때 한 동의는", "강제 탈퇴");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4})
    @DisplayName("동의한 적이 없는 버전을 취소하라고 하면 409이고 되돌리지 않는다")
    void cancel_neverAgreedVersion_isConflict(int termsVersion) {
        // Given
        createTwiceReagreedMember();

        // When
        MockHttpServletResponse response = cancel(admin(), termsVersion);

        // Then
        assertThat(List.of(response.getStatus(), agreement())).containsExactly(409, "3 2,1 false");
    }

    @Test
    @DisplayName("앞의 재동의부터 취소한 뒤 지금 버전에 다시 동의하면 건너뛴 버전 없이 남고, 그 동의도 취소할 수 있다")
    void cancel_afterCancelAndAgreeAgain_restoresSignup() {
        // Given
        AdminBrowser member = createTwiceReagreedMember();
        AdminBrowser admin = admin();
        cancel(admin, 2);
        clock.advance(Duration.ofMinutes(1));

        // When
        int agreed = agree(member, 3);
        String afterAgree = agreement();
        int cancelled = cancel(admin, 3).getStatus();

        // Then
        assertThat(List.of(agreed, afterAgree, cancelled, agreement()))
                .containsExactly(200, "3 1 false", 200, "1 none true");
    }

    @Test
    @DisplayName("같은 화면에서 동시에 두 번 취소하면 한 번만 되고 하나는 409다")
    void cancel_concurrently_appliesOnce() throws Exception {
        // Given
        createTwiceReagreedMember();
        List<AdminBrowser> browsers = List.of(admin(), admin());
        long version = detail(browsers.get(0)).get("version")
                .asLong();

        // When
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> results = executor.invokeAll(browsers.stream()
                    .<Callable<Integer>>map(browser -> () -> cancel(browser, version, 3, 3).getStatus())
                    .toList());
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
        }

        // Then
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(agreement()).isEqualTo("2 1 false");
    }

    /** 취소가 먼저 끝나면 그 뒤의 동의는 남고, 동의가 먼저 끝나면 화면이 읽은 값과 달라져 취소가 409다. 두 결과 말고는 없다. */
    @Test
    @DisplayName("재동의와 취소가 겹치면 차례로 처리되어, 동의한 버전과 이력이 어긋나지 않는다")
    void cancel_whileMemberAgreesAgain_staysConsistent() throws Exception {
        // Given
        AdminBrowser member = createReagreedMember();
        clock.advance(Duration.ofMinutes(10));
        admins.enforceAdverseTerms();
        AdminBrowser admin = admin();
        long version = detail(admin).get("version")
                .asLong();

        // When
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            for (Future<Integer> result : executor.invokeAll(List.<Callable<Integer>>of(() -> cancel(admin, version, 2,
                    2).getStatus(), () -> agree(member, 3)))) {
                statuses.add(result.get());
            }
        }

        // Then
        assertThat(statuses + " " + agreement()).isIn("[200, 200] 3 1 false", "[409, 200] 3 2,1 false");
    }

    @Test
    @DisplayName("탈퇴하면 앞서 동의한 버전의 이력도 함께 지워진다")
    void withdraw_reagreedMember_deletesHistory() {
        // Given
        createTwiceReagreedMember();
        long id = memberId();

        // When
        MemberFixtures.superuser()
                .sql("DELETE FROM kasl.member WHERE id = :id")
                .param("id", id)
                .update();

        // Then
        assertThat(MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_terms_history WHERE member_id = :id")
                .param("id", id)
                .query(Long.class)
                .single()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"신분증 900101-1234560 확인", "신분증 9001011234560 확인", "신분증 900101 - 1234560 확인",
            "외국인등록증 900101-5234560 확인",
            "여권 M12345678 확인"})
    @DisplayName("확인한 방법에 신분증의 번호 형식이 있으면 400이고, 오류 응답과 감사 기록에 그 값이 남지 않으며 되돌리지 않는다")
    void cancel_identityNumberInVerification_isRejected(String verification) {
        // Given
        createReagreedMember();
        AdminBrowser admin = admin();

        // When
        MockHttpServletResponse response = admin.postJson(BASE + memberId() + "/terms-agreement/cancel",
                "{\"version\":" + detail(admin).get("version")
                        .asLong()
                        + ",\"agreedVersion\":2,\"termsVersion\":2,\"requestedBy\":\"GUARDIAN\",\"verification\":"
                        + MemberFixtures.json(verification) + "}");

        // Then
        JsonNode body = admin.json(response);
        long audited = MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'member.terms.agree-cancel'")
                .query(Long.class)
                .single();
        assertThat(List.of(response.getStatus(), body.at("/errors/0/field")
                .asString(), audited, agreement())).containsExactly(400, "verification", 0L, "2 1 false");
        assertThat(body.at("/errors/0/message")
                .asString()).contains("번호를 삭제하고 방법만 입력해 주세요.");
        assertThat(body.toString()).doesNotContain(verification, "1234560", "5234560", "M12345678");
    }

    @Test
    @DisplayName("취소한 뒤 다시 동의한 것은, 취소 전에 연 화면에서 취소하지 못한다")
    void cancel_staleScreenAfterReagreement_isConflict() {
        // Given
        AdminBrowser member = createReagreedMember();
        AdminBrowser admin = admin();
        long version = detail(admin).get("version")
                .asLong();
        cancel(admin, version, 2, 2);
        clock.advance(Duration.ofMinutes(1));
        agree(member, 2);

        // When
        MockHttpServletResponse response = cancel(admin, version, 2, 2);

        // Then
        assertThat(List.of(response.getStatus(), agreement(), member.get(USAGE)
                .getStatus())).containsExactly(409, "2 1 false", 200);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"agreedVersion\":2,\"termsVersion\":2,\"verification\":\"전화\"",
            "\"agreedVersion\":2,\"termsVersion\":2,\"requestedBy\":\"MEMBER\",\"verification\":\" \"",
            "\"agreedVersion\":2,\"requestedBy\":\"MEMBER\",\"verification\":\"전화\"",
            "\"termsVersion\":2,\"requestedBy\":\"MEMBER\",\"verification\":\"전화\""})
    @DisplayName("요청한 사람, 확인한 방법, 취소할 버전, 화면이 읽은 버전 가운데 하나라도 없으면 400이고 되돌리지 않는다")
    void cancel_missingField_isRejected(String fields) {
        // Given
        createReagreedMember();
        AdminBrowser admin = admin();

        // When
        MockHttpServletResponse response = admin.postJson(BASE + memberId() + "/terms-agreement/cancel",
                "{\"version\":" + detail(admin).get("version")
                        .asLong() + "," + fields + "}");

        // Then
        assertThat(List.of(response.getStatus(), agreement())).containsExactly(400, "2 1 false");
    }

    @Test
    @DisplayName("조회 권한만 있거나 재인증하지 않았으면 403이고 되돌리지 않는다")
    void cancel_withoutPermissionOrReauth_isForbidden() {
        // Given
        createReagreedMember();
        long version = detail(admin()).get("version")
                .asLong();

        // When
        List<Integer> statuses = List.of(cancel(admins.loginWith("members:VIEW")
                .reauthenticate(), version, 2, 2)
                .getStatus(),
                cancel(admins.loginWith("members:VIEW", "members:UPDATE"), version, 2, 2)
                        .getStatus());

        // Then
        assertThat(statuses).containsOnly(403);
        assertThat(agreement()).isEqualTo("2 1 false");
    }
}
