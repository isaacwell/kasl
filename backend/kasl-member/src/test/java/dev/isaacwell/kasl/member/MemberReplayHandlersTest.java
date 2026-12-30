package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 회원 모듈의 다시 적용 처리기: 복원한 DB에 백업 뒤의 파기, 로그인 수단 닫기, 정지, 동의 철회, 이용·제공 내역 통지 거부를 다시 적용한다. 등록된 처리기 빈을 종류로 찾아 기록 한 줄을 넘긴다(복원
 * 뒤의 {@code replay} 명령이 하는 일과 같다).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberReplayHandlersTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private List<ReplayHandler> handlers;

    @Autowired
    private MemberJobs jobs;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private ReplayResult apply(String kind, String targetId, Map<String, Object> payload) {
        ReplayHandler handler = handlers.stream()
                .filter(candidate -> candidate.kind()
                        .equals(kind))
                .findFirst()
                .orElseThrow();
        return handler.apply(new ReplayRecord(clock.instant(), "test-writer", 1, kind, new ReplayTarget(
                MemberFeature.MEMBER_TYPE, targetId), "tx-1", new LinkedHashMap<>(payload)));
    }

    private static String statusOf(long memberId) {
        return MemberFixtures.superuser()
                .sql("SELECT status FROM kasl.member WHERE id = :id")
                .param("id", memberId)
                .query(String.class)
                .single();
    }

    /** 복원으로 되살아난 로그인 수단: 패스키 하나와 소셜 연결 하나. 패스키의 id를 돌려준다. */
    private static long createRestoredLoginMethods(long memberId) {
        MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member_social (member_id, provider, provider_user_id, linked_at)
                        VALUES (:memberId, 'fake', 'restored-account', now())
                        """)
                .param("memberId", memberId)
                .update();
        return MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member_credential (member_id, credential_id, public_key, aaguid, sign_count,
                                                            uv_initialized, backup_eligible, backup_state, name,
                                                            created_at)
                        VALUES (:memberId, '\\x01', '\\x02', '\\x00', 0, true, false, false, '되살아난 패스키', now())
                        RETURNING id
                        """)
                .param("memberId", memberId)
                .query(Long.class)
                .single();
    }

    /** 비밀번호가 있는지, 패스키 수, 소셜 연결 수. */
    private static String loginMethodsOf(long memberId) {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT (password_hash IS NOT NULL)::text
                               || '/' || (SELECT count(*) FROM kasl.member_credential WHERE member_id = m.id)
                               || '/' || (SELECT count(*) FROM kasl.member_social WHERE member_id = m.id)
                          FROM kasl.member m WHERE id = :id
                        """)
                .param("id", memberId)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("member.destroy 처리기 테스트")
    class DestroyTest {

        @Test
        @DisplayName("기록보다 먼저 가입한 회원은 파기한다(복원으로 되살아난 탈퇴 회원)")
        void apply_memberCreatedBeforeRecord_destroysMember() {
            // Given
            String email = MemberFixtures.email("replay-destroy");
            MemberFixtures.activeMember(admins, mails, email, "탈퇴했던 회원");
            long id = MemberFixtures.memberId(email);
            clock.advance(Duration.ofHours(1));

            // When
            ReplayResult result = apply("member.destroy", Long.toString(id), Map.of("choice", "KEEP"));

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.APPLIED);
        }

        @Test
        @DisplayName("기록 뒤에 가입한 회원은 파기하지 않는다(복원 뒤 같은 id를 받은 새 회원)")
        void apply_memberCreatedAfterRecord_keepsMember() {
            // Given: 기록은 이 회원이 가입하기 한 시간 전에 쓰였다
            String email = MemberFixtures.email("replay-new");
            MemberFixtures.activeMember(admins, mails, email, "새 회원");
            long id = MemberFixtures.memberId(email);
            ReplayHandler handler = handlers.stream()
                    .filter(candidate -> candidate.kind()
                            .equals("member.destroy"))
                    .findFirst()
                    .orElseThrow();
            ReplayRecord old = new ReplayRecord(clock.instant()
                    .minus(Duration.ofHours(1)), "test-writer", 1, "member.destroy",
                    new ReplayTarget(
                            MemberFeature.MEMBER_TYPE, Long.toString(id)),
                    "tx-1", new LinkedHashMap<>(Map.of(
                            "choice", "KEEP")));

            // When
            handler.apply(old);

            // Then
            assertThat(statusOf(id)).isEqualTo("ACTIVE");
        }
    }

    /** 복원으로 되살아난 로그인 유지 행 하나. id를 돌려준다. */
    private static long createRestoredKeepLogin(long memberId, String series) {
        return MemberFixtures.superuser()
                .sql("""
                        INSERT INTO kasl.member_keep_login (member_id, series_hash, token_hash, created_at, last_used_at,
                                                            expires_at)
                        VALUES (:memberId, :series, 'restored-token', now(), now(), now() + interval '30 days')
                        RETURNING id
                        """)
                .param("memberId", memberId)
                .param("series", series)
                .query(Long.class)
                .single();
    }

    private static long keepLoginRows(long memberId) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_keep_login WHERE member_id = :id")
                .param("id", memberId)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("member.credential.close 처리기 테스트")
    class CredentialCloseTest {

        @Test
        @DisplayName("메일 링크 재설정을 다시 적용하면 이전 비밀번호를 못 쓰게 하고 되살아난 패스키와 소셜 연결을 모두 해제한다")
        void apply_passwordReset_clearsPasswordAndLoginMethods() {
            // Given
            String email = MemberFixtures.email("replay-reset");
            MemberFixtures.activeMember(admins, mails, email, "재설정한 회원");
            long id = MemberFixtures.memberId(email);
            createRestoredLoginMethods(id);

            // When
            ReplayResult result = apply("member.credential.close", Long.toString(id), Map.of("method",
                    "PASSWORD_RESET"));

            // Then
            assertThat(List.of(result.status()
                    .name(), loginMethodsOf(id))).containsExactly(ReplayStatus.APPLIED.name(), "false/0/0");
        }

        @Test
        @DisplayName("패스키 삭제를 다시 적용하면 그 패스키만 다시 지운다")
        void apply_passkeyDelete_deletesThatPasskey() {
            // Given
            String email = MemberFixtures.email("replay-passkey");
            MemberFixtures.activeMember(admins, mails, email, "패스키 지운 회원");
            long id = MemberFixtures.memberId(email);
            long passkeyId = createRestoredLoginMethods(id);

            // When
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSKEY_DELETE", "passkeyId",
                    passkeyId));

            // Then
            assertThat(loginMethodsOf(id)).isEqualTo("true/0/1");
        }

        @Test
        @DisplayName("소셜 연결 해제를 다시 적용하면 그 제공자의 연결만 다시 해제한다")
        void apply_socialUnlink_deletesThatLink() {
            // Given
            String email = MemberFixtures.email("replay-social");
            MemberFixtures.activeMember(admins, mails, email, "연결 해제한 회원");
            long id = MemberFixtures.memberId(email);
            createRestoredLoginMethods(id);

            // When
            apply("member.credential.close", Long.toString(id), Map.of("method", "SOCIAL_UNLINK", "provider", "fake"));

            // Then
            assertThat(loginMethodsOf(id)).isEqualTo("true/1/0");
        }

        @Test
        @DisplayName("닫을 것이 없으면 건너뛴다(여러 번 실행해도 같다)")
        void apply_twice_secondIsSkipped() {
            // Given
            String email = MemberFixtures.email("replay-twice");
            MemberFixtures.activeMember(admins, mails, email, "두 번 적용");
            long id = MemberFixtures.memberId(email);
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSWORD_CHANGE"));

            // When
            ReplayResult second = apply("member.credential.close", Long.toString(id), Map.of("method",
                    "PASSWORD_CHANGE"));

            // Then
            assertThat(second.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("모르는 값의 기록은 아무것도 바꾸지 않고 건너뛴다")
        void apply_unknownMethod_isSkipped() {
            // Given
            String email = MemberFixtures.email("replay-unknown");
            MemberFixtures.activeMember(admins, mails, email, "모르는 값");
            long id = MemberFixtures.memberId(email);

            // When
            ReplayResult result = apply("member.credential.close", Long.toString(id), Map.of("method", "SOMETHING"));

            // Then
            assertThat(List.of(result.status()
                    .name(), loginMethodsOf(id))).containsExactly(ReplayStatus.SKIPPED.name(), "true/0/0");
        }

        @Test
        @DisplayName("로그인 유지 끊기를 다시 적용하면 되살아난 그 로그인 유지만 다시 지운다")
        void apply_keepLoginEnd_deletesThatKeepLogin() {
            // Given
            String email = MemberFixtures.email("replay-keep");
            MemberFixtures.activeMember(admins, mails, email, "기기 끊은 회원");
            long id = MemberFixtures.memberId(email);
            long ended = createRestoredKeepLogin(id, "series-a");
            createRestoredKeepLogin(id, "series-b");

            // When
            ReplayResult result = apply("member.credential.close", Long.toString(id), Map.of("method",
                    "KEEP_LOGIN_END", "keepLoginId", ended));

            // Then
            assertThat(List.of(result.status()
                    .name(), Long.toString(keepLoginRows(id)))).containsExactly(ReplayStatus.APPLIED.name(), "1");
        }

        @Test
        @DisplayName("모두 끊기를 다시 적용하면 그 회원의 되살아난 로그인 유지를 모두 지운다")
        void apply_keepLoginEndAll_deletesAll() {
            // Given
            String email = MemberFixtures.email("replay-keep-all");
            MemberFixtures.activeMember(admins, mails, email, "모두 끊은 회원");
            long id = MemberFixtures.memberId(email);
            createRestoredKeepLogin(id, "series-c");
            createRestoredKeepLogin(id, "series-d");

            // When
            apply("member.credential.close", Long.toString(id), Map.of("method", "KEEP_LOGIN_END_ALL"));

            // Then
            assertThat(keepLoginRows(id)).isZero();
        }

        @Test
        @DisplayName("2단계 로그인 활성화를 다시 적용하면 꺼진 채 되살아난 회원의 2단계 로그인을 켜고 로그인 유지와 세션을 끊는다")
        void apply_twoStepEnable_enablesAndEndsLogins() {
            // Given
            String email = MemberFixtures.email("replay-two-step");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "2단계 켠 회원");
            long id = MemberFixtures.memberId(email);
            createRestoredKeepLogin(id, "series-two-step");

            // When
            ReplayResult result = apply("member.credential.close", Long.toString(id), Map.of("method",
                    "TWO_STEP_ENABLE"));

            // Then
            assertThat(List.of(result.status()
                    .name(), twoStep(id), Long.toString(keepLoginRows(id)),
                    Integer.toString(member.get(
                            "/api/member/me")
                            .getStatus())))
                    .containsExactly(ReplayStatus.APPLIED.name(), "true", "0", "401");
        }

        private static String twoStep(long memberId) {
            return MemberFixtures.superuser()
                    .sql("SELECT (two_step_enabled_at IS NOT NULL)::text FROM kasl.member WHERE id = :id")
                    .param("id", memberId)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("비밀번호 변경을 다시 적용하면 되살아난 로그인 유지도 끊는다")
        void apply_passwordChange_endsKeepLogins() {
            // Given
            String email = MemberFixtures.email("replay-keep-password");
            MemberFixtures.activeMember(admins, mails, email, "비밀번호 바꾼 회원");
            long id = MemberFixtures.memberId(email);
            createRestoredKeepLogin(id, "series-e");

            // When
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSWORD_CHANGE"));

            // Then
            assertThat(keepLoginRows(id)).isZero();
        }
    }

    @Nested
    @DisplayName("sendResetNotices 테스트")
    class SendResetNoticesTest {

        @Test
        @DisplayName("다시 적용이 이전 비밀번호를 지운 회원에게 앱이 돌기 시작하면 재설정 링크가 든 안내를 보낸다")
        void sendResetNotices_afterPasswordCleared_mailsResetLink() {
            // Given
            String email = MemberFixtures.email("notice-reset");
            MemberFixtures.activeMember(admins, mails, email, "안내 받을 회원");
            long id = MemberFixtures.memberId(email);
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSWORD_CHANGE"));
            mails.clear();

            // When
            int sent = jobs.sendResetNotices();

            // Then: 안내의 링크로 새 비밀번호를 정할 수 있다
            String token = MemberFixtures.tokenOf(mails, email);
            int confirmed = admins.newBrowser()
                    .postJson("/api/member/auth/password-reset/confirm", "{\"token\":" + MemberFixtures.json(token)
                            + ",\"password\":" + MemberFixtures.json(MemberFixtures.OTHER_PASSWORD) + "}")
                    .getStatus();
            assertThat(List.of(sent, confirmed)).containsExactly(1, 204);
            assertThat(mails.lastTo(email)
                    .subject()).endsWith("비밀번호를 다시 설정해 주세요");
        }

        @Test
        @DisplayName("다시 적용을 여러 번 해도 안내는 한 번만 간다")
        void sendResetNotices_twice_mailsOnce() {
            // Given
            String email = MemberFixtures.email("notice-once");
            MemberFixtures.activeMember(admins, mails, email, "한 번만");
            long id = MemberFixtures.memberId(email);
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSWORD_RESET"));
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSWORD_RESET"));
            jobs.sendResetNotices();
            mails.clear();

            // When
            int second = jobs.sendResetNotices();

            // Then
            assertThat(List.of(second, mails.to(email)
                    .size())).containsExactly(0, 0);
        }

        @Test
        @DisplayName("다시 적용이 정지로 닫은 회원에게는 안내를 보내지 않는다")
        void sendResetNotices_suspendedMember_mailsNothing() {
            // Given
            String email = MemberFixtures.email("notice-suspended");
            MemberFixtures.activeMember(admins, mails, email, "정지된 회원");
            long id = MemberFixtures.memberId(email);
            apply("member.credential.close", Long.toString(id), Map.of("method", "PASSWORD_CHANGE"));
            apply("member.credential.close", Long.toString(id), Map.of("method", "EMAIL_CHANGE"));
            mails.clear();

            // When
            int sent = jobs.sendResetNotices();

            // Then
            assertThat(List.of(sent, mails.to(email)
                    .size())).containsExactly(0, 0);
        }
    }

    @Nested
    @DisplayName("member.suspend 처리기 테스트")
    class SuspendTest {

        @Test
        @DisplayName("활성 회원에 정지를 다시 적용하면 정지 상태가 된다")
        void apply_activeMember_suspends() {
            // Given
            String email = MemberFixtures.email("resuspend");
            MemberFixtures.activeMember(admins, mails, email, "다시 정지");
            long id = MemberFixtures.memberId(email);

            // When
            ReplayResult result = apply("member.suspend", Long.toString(id), Map.of());

            // Then
            assertThat(List.of(result.status()
                    .name(), statusOf(id))).containsExactly(ReplayStatus.APPLIED.name(), "SUSPENDED");
        }

        @Test
        @DisplayName("정지를 다시 적용하면 그 회원의 세션이 끝난다")
        void apply_activeMember_endsSessions() {
            // Given
            String email = MemberFixtures.email("resuspend-session");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "세션 종료");
            long id = MemberFixtures.memberId(email);

            // When
            apply("member.suspend", Long.toString(id), Map.of());

            // Then
            assertThat(member.get("/api/member/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("이미 정지된 회원에 한 번 더 적용하면 건너뛴다(여러 번 실행해도 결과가 같다)")
        void apply_twice_secondIsSkipped() {
            // Given
            String email = MemberFixtures.email("resuspend-twice");
            MemberFixtures.activeMember(admins, mails, email, "두 번 정지");
            long id = MemberFixtures.memberId(email);
            apply("member.suspend", Long.toString(id), Map.of());

            // When
            ReplayResult second = apply("member.suspend", Long.toString(id), Map.of());

            // Then
            assertThat(second.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("대상의 id가 숫자가 아니면 건너뛴다")
        void apply_nonNumericTarget_isSkipped() {
            // Given
            String targetId = "not-a-number";

            // When
            ReplayResult result = apply("member.suspend", targetId, Map.of());

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }

    @Nested
    @DisplayName("member.consent.withdraw 처리기 테스트")
    class ConsentWithdrawTest {

        private long activeConsentCount(long memberId) {
            return MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_consent WHERE member_id = :id AND withdrawn_at IS NULL")
                    .param("id", memberId)
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("동의한 항목에 철회를 다시 적용하면 동의가 철회된다")
        void apply_agreedItem_withdraws() {
            // Given
            String email = MemberFixtures.email("rewithdraw");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "다시 철회");
            member.putJson("/api/member/me/consents/" + MemberTestApplication.CONSENT, "{}");
            long id = MemberFixtures.memberId(email);
            long before = activeConsentCount(id);

            // When
            ReplayResult result = apply("member.consent.withdraw", Long.toString(id), Map.of("item",
                    MemberTestApplication.CONSENT));

            // Then
            assertThat(List.of(result.status()
                    .name(), before + "->" + activeConsentCount(id))).containsExactly(ReplayStatus.APPLIED.name(),
                            "1->0");
        }

        @Test
        @DisplayName("철회할 동의가 없으면 건너뛴다(여러 번 실행해도 결과가 같다)")
        void apply_noActiveConsent_isSkipped() {
            // Given
            String email = MemberFixtures.email("rewithdraw-none");
            MemberFixtures.activeMember(admins, mails, email, "동의 없음");
            long id = MemberFixtures.memberId(email);

            // When
            ReplayResult result = apply("member.consent.withdraw", Long.toString(id), Map.of("item",
                    MemberTestApplication.CONSENT));

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("기록에 항목 이름이 없으면 건너뛴다")
        void apply_missingItem_isSkipped() {
            // Given
            String email = MemberFixtures.email("rewithdraw-noitem");
            MemberFixtures.activeMember(admins, mails, email, "항목 없음");
            long id = MemberFixtures.memberId(email);

            // When
            ReplayResult result = apply("member.consent.withdraw", Long.toString(id), Map.of());

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }

    @Nested
    @DisplayName("member.terms.agree-cancel 처리기 테스트")
    class TermsCancelTest {

        /** 버전 1에 가입한 뒤 버전 2에 다시 동의한 회원. */
        private long createReagreedMember(String name) {
            String email = MemberFixtures.email(name);
            MemberFixtures.activeMember(admins, mails, email, "취소 " + name);
            long id = MemberFixtures.memberId(email);
            agreeAgain(id, 2);
            return id;
        }

        private void agreeAgain(long id, int version) {
            MemberFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.member_terms_history (member_id, version, agreed_at)
                            SELECT id, terms_version, terms_agreed_at FROM kasl.member WHERE id = :id
                            """)
                    .param("id", id)
                    .update();
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET terms_version = :version, terms_agreed_at = :now WHERE id = :id")
                    .param("id", id)
                    .param("version", version)
                    .param("now", Timestamp.from(clock.instant()))
                    .update();
        }

        private static String termsOf(long memberId) {
            return MemberFixtures.superuser()
                    .sql("""
                            SELECT m.terms_version || '/' || coalesce((SELECT string_agg(h.version::text, ',' ORDER BY h.version DESC)
                                      FROM kasl.member_terms_history h WHERE h.member_id = m.id), 'none')
                              FROM kasl.member m WHERE m.id = :id
                            """)
                    .param("id", memberId)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("두 번 다시 적용해도 한 번만 되돌리고 두 번째는 건너뛴다")
        void apply_twice_restoresOnceThenSkips() {
            // Given
            long id = createReagreedMember("terms-cancel");
            clock.advance(Duration.ofMinutes(1));

            // When
            ReplayResult first = apply("member.terms.agree-cancel", Long.toString(id), Map.of("termsVersion", 2));
            ReplayResult second = apply("member.terms.agree-cancel", Long.toString(id), Map.of("termsVersion", 2));

            // Then
            assertThat(List.of(first.status()
                    .name(),
                    second.status()
                            .name(),
                    termsOf(id))).containsExactly(ReplayStatus.APPLIED.name(), ReplayStatus.SKIPPED.name(),
                            "1/none");
        }

        @Test
        @DisplayName("기록을 쓴 뒤에 다시 동의한 것은 취소하지 않는다")
        void apply_agreedAfterRecord_isSkipped() {
            // Given: 취소를 기록한 뒤 보호자와 함께 같은 버전에 다시 동의했고, 그 뒤의 백업으로 복원했다
            clock.advance(Duration.ofHours(1));
            long id = createReagreedMember("terms-cancel-later");
            clock.advance(Duration.ofMinutes(-1));

            // When
            ReplayResult result = apply("member.terms.agree-cancel", Long.toString(id), Map.of("termsVersion", 2));

            // Then
            assertThat(List.of(result.status()
                    .name(), termsOf(id))).containsExactly(ReplayStatus.SKIPPED.name(), "2/1");
        }

        @Test
        @DisplayName("앞의 재동의부터 취소한 기록은 뒤의 재동의까지 되돌리고, 뒤의 것만 취소한 기록은 그것만 되돌린다")
        void apply_twiceReagreed_restoresFromRecordedVersion() {
            // Given
            long earlier = createReagreedMember("terms-cancel-earlier");
            agreeAgain(earlier, 3);
            long later = createReagreedMember("terms-cancel-last");
            agreeAgain(later, 3);
            clock.advance(Duration.ofMinutes(1));

            // When
            apply("member.terms.agree-cancel", Long.toString(earlier), Map.of("termsVersion", 2));
            apply("member.terms.agree-cancel", Long.toString(later), Map.of("termsVersion", 3));
            String afterFirst = termsOf(later);
            apply("member.terms.agree-cancel", Long.toString(later), Map.of("termsVersion", 2));

            // Then
            assertThat(List.of(termsOf(earlier), afterFirst, termsOf(later))).containsExactly("1/none", "2/1",
                    "1/none");
        }

        @Test
        @DisplayName("백업에 취소한 재동의가 없으면(그 뒤에 동의했으면) 앞의 재동의는 그대로 둔다")
        void apply_backupBeforeCancelledAgreement_isSkipped() {
            // Given: 버전 3에 동의하기 전의 백업으로 복원했다
            long id = createReagreedMember("terms-cancel-older-backup");
            clock.advance(Duration.ofMinutes(1));

            // When
            ReplayResult result = apply("member.terms.agree-cancel", Long.toString(id), Map.of("termsVersion", 3));

            // Then
            assertThat(List.of(result.status()
                    .name(), termsOf(id))).containsExactly(ReplayStatus.SKIPPED.name(), "2/1");
        }

        @Test
        @DisplayName("기록에 취소한 버전이 없으면 건너뛴다")
        void apply_missingVersion_isSkipped() {
            // Given
            long id = createReagreedMember("terms-cancel-bad");

            // When
            ReplayResult result = apply("member.terms.agree-cancel", Long.toString(id), Map.of());

            // Then
            assertThat(List.of(result.status()
                    .name(), termsOf(id))).containsExactly(ReplayStatus.SKIPPED.name(), "2/1");
        }
    }

    @Nested
    @DisplayName("member.usage-notice.refuse 처리기 테스트")
    class UsageNoticeRefuseTest {

        private static String refusalOf(long memberId) {
            return MemberFixtures.superuser()
                    .sql("""
                            SELECT method || '/' || coalesce(received_on::text, 'none')
                              FROM kasl.member_usage_notice_refusal WHERE member_id = :id
                            """)
                    .param("id", memberId)
                    .query(String.class)
                    .optional()
                    .orElse("receiving");
        }

        @Test
        @DisplayName("거부를 두 번 다시 적용해도 거부 행은 하나이고 두 번째는 건너뛴다")
        void apply_twice_refusesOnceThenSkips() {
            // Given
            String email = MemberFixtures.email("rerefuse");
            MemberFixtures.activeMember(admins, mails, email, "다시 거부");
            long id = MemberFixtures.memberId(email);
            Map<String, Object> payload = Map.of("method", "PHONE", "receivedOn", "2026-01-01");

            // When
            ReplayResult first = apply("member.usage-notice.refuse", Long.toString(id), payload);
            ReplayResult second = apply("member.usage-notice.refuse", Long.toString(id), payload);

            // Then
            assertThat(List.of(first.status()
                    .name(),
                    second.status()
                            .name(),
                    refusalOf(id))).containsExactly(ReplayStatus.APPLIED.name(), ReplayStatus.SKIPPED.name(),
                            "PHONE/2026-01-01");
        }

        @Test
        @DisplayName("기록의 받은 길을 읽을 수 없으면 건너뛰고 거부를 적지 않는다")
        void apply_unreadableMethod_isSkipped() {
            // Given
            String email = MemberFixtures.email("rerefuse-bad");
            MemberFixtures.activeMember(admins, mails, email, "읽을 수 없음");
            long id = MemberFixtures.memberId(email);

            // When
            ReplayResult result = apply("member.usage-notice.refuse", Long.toString(id), Map.of("method", "FAX"));

            // Then
            assertThat(List.of(result.status()
                    .name(), refusalOf(id))).containsExactly(ReplayStatus.SKIPPED.name(), "receiving");
        }

        @Test
        @DisplayName("없는 회원의 철회 기록은 건너뛴다")
        void apply_acceptUnknownMember_isSkipped() {
            // When
            ReplayResult result = apply("member.usage-notice.accept", "999999999", Map.of("method", "SELF"));

            // Then
            assertThat(result.status()).isEqualTo(ReplayStatus.SKIPPED);
        }
    }
}
