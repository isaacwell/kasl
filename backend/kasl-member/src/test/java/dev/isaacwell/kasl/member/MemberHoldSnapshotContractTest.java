package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원의 사본이 계약을 지키는지: 회원 보류는 그 순간의 닉네임·이메일과 회원 모듈 표의 행을 뜨고, 회원이 닉네임을 고치거나 탈퇴해도 사본은 그대로다. 회원 보류가 그 회원이 낸 폼 제출을 함께 뜨는지도 회원
 * 모듈의 실제 등록 경로(로그인한 회원이 공개 폼으로 냄)로 확인한다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberHoldSnapshotContractTest extends HoldSnapshotContractTest {

    private static final String ME = "/api/member/me";

    /** 공개 폼 제출의 보류 종류. */
    private static final String FORM_SUBMISSION = "form-submission";

    private static final String SUBMIT = "/api/public/forms/" + MemberTestApplication.QUESTION_FORM + "/submissions";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private RetentionHoldOperations holds;

    /** 만든 회원의 로그인한 브라우저(고치기·탈퇴에 쓴다). */
    private final Map<Long, AdminBrowser> browsers = new HashMap<>();

    @Override
    protected String targetType() {
        return RetentionHoldOperations.MEMBER_TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        // 처리방침을 시행하기 전에는 가입을 받지 않는다
        admins.enforceRequiredDocuments();
        String email = MemberFixtures.email("snapshot");
        AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, marker);
        long id = MemberFixtures.memberId(email);
        browsers.put(id, member);
        return id;
    }

    @Override
    protected boolean editTarget(long id, String marker) {
        int status = browser(id)
                .putJson(ME,
                        "{\"nickname\":" + MemberFixtures.json(marker) + ",\"locale\":\"ko\",\"version\":"
                                + MemberFixtures.version(browser(id)) + "}")
                .getStatus();
        assertThat(status).as("닉네임 변경 응답")
                .isEqualTo(200);
        return true;
    }

    @Override
    protected boolean deleteTarget(long id) {
        int status = browser(id)
                .postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                        + ",\"contentChoice\":\"KEEP\"}")
                .getStatus();
        assertThat(status).as("탈퇴 응답")
                .isEqualTo(204);
        return true;
    }

    @ParameterizedTest
    @ValueSource(strings = {"COURT_ORDER", "STATUTORY"})
    @DisplayName("회원 보류는 그 회원이 로그인해 낸 폼 제출을 함께 뜨고, 회원이 탈퇴해도 남는다")
    void registerMemberHold_memberFormSubmission_capturedViaMember(String basis) {
        // Given
        admins.enforceRequiredDocuments();
        String email = MemberFixtures.email("form-author");
        AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "폼 낸 회원");
        long memberId = MemberFixtures.memberId(email);
        long submissionId = submit(member, email, "회원이-낸-문의-0799");
        long otherId = submit(admins.newBrowser(), MemberFixtures.email("guest"), "비회원-문의-0799");

        // When
        long holdId = register(memberId, basis);
        member.postJson(ME + "/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(MemberFixtures.PASSWORD)
                + ",\"contentChoice\":\"KEEP\"}");

        // Then
        List<RetainedSnapshot> snapshots = holds.snapshots(holdId);
        assertThat(snapshots).extracting(snapshot -> snapshot.targetType() + ":" + snapshot.targetId() + " "
                + snapshot.via())
                .containsExactlyInAnyOrder(RetentionHoldOperations.MEMBER_TYPE + ":" + memberId + " DIRECT",
                        FORM_SUBMISSION + ":" + submissionId + " MEMBER")
                .doesNotContain(FORM_SUBMISSION + ":" + otherId + " MEMBER");
        RetainedSnapshot submission = snapshots.stream()
                .filter(snapshot -> snapshot.targetType()
                        .equals(FORM_SUBMISSION))
                .findFirst()
                .orElseThrow();
        assertThat(holds.openSnapshot(holdId, submission.id())
                .fields()
                .stream()
                .map(RetainedField::value)
                .collect(Collectors.joining("\n"))).contains("회원이-낸-문의-0799");
    }

    @Test
    @DisplayName("회원 보류를 건 뒤에 낸 폼 제출은 사본에 없다 (기간은 등록한 때까지)")
    void registerMemberHold_submissionAfterHold_notCaptured() {
        // Given
        admins.enforceRequiredDocuments();
        String email = MemberFixtures.email("form-late");
        AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "늦게 낸 회원");
        long memberId = MemberFixtures.memberId(email);
        long holdId = register(memberId, "COURT_ORDER");

        // When: 등록한 순간과 겹치지 않게 시계를 넘긴다
        clock.advance(Duration.ofMinutes(1));
        submit(member, email, "보류-뒤-문의-0899");

        // Then
        assertThat(holds.snapshots(holdId)).extracting(RetainedSnapshot::targetType)
                .containsExactly(RetentionHoldOperations.MEMBER_TYPE);
    }

    private AdminBrowser browser(long id) {
        AdminBrowser browser = browsers.get(id);
        if (browser == null) {
            throw new IllegalStateException("만들지 않은 회원: " + id);
        }
        return browser;
    }

    private long submit(AdminBrowser browser, String email, String message) {
        MockHttpServletResponse response = browser.postJson(SUBMIT, MemberFixtures.json(Map.of("values", Map.of(
                "email", email, "message", message), "consent",
                Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion", "1"))));
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private long register(long memberId, String basis) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson("/api/admin/retention-holds",
                "{\"targetType\":\"member\",\"targetId\":" + memberId + ",\"basis\":\"" + basis
                        + "\",\"reason\":\"압수수색 영장에 따른 보전\",\"reference\":\"시험-2026-0799\",\"expiresOn\":\""
                        + KstTime.today(clock)
                                .plusDays(60)
                        + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }
}
