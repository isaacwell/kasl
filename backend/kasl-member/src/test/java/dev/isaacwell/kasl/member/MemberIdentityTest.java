package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeIdentityVerifier;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 본인인증 연결 지점: 업체 연동이 푼 결과에서 고른 항목만 보관하고, DI는 HMAC으로만 두고, 같은 사람의 중복을 거부한다. 업체는 테스트용 구현이다(실제 통신 없음).
 *
 * <p>
 * DI와 성명은 지어낸 값이고 로그 누출 검사에 알린다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberIdentityTest {

    private static final String IDENTITY = "/api/member/me/identity";

    private static final String DI = "DI-TEST-0199-AAAA-BBBB";

    private static final String NAME = "시험성명영일구구";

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
        LogLeakMarkers.register(DI, NAME);
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static String start(AdminBrowser member) {
        return MemberFixtures.startIdentity(member, FakeIdentityVerifier.PROVIDER);
    }

    private static MockHttpServletResponse send(AdminBrowser member, String token) {
        return MemberFixtures.sendIdentity(member, FakeIdentityVerifier.PROVIDER, token);
    }

    /** 업체가 그 요청 번호의 인증을 마치고 돌려준 값(테스트용 업체의 모양). */
    private static String okToken(String requestId, String di) {
        return "ok|" + requestId + "|" + di + "|" + NAME + "|true";
    }

    /** 인증을 시작하고, 업체가 그 요청에 돌려준 결과를 보낸다. */
    private static MockHttpServletResponse verify(AdminBrowser member, String di) {
        return send(member, okToken(start(member), di));
    }

    private static long storedCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member_identity")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("업체의 결과가 검증되면 200이고 인증한 업체가 상태에 실린다")
        void verify_validResponse_storesIdentity() {
            // Given
            AdminBrowser member = createMember("verify");

            // When
            MockHttpServletResponse response = verify(member, DI);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("identity")
                    .get("provider")
                    .asString())).containsExactly("200", FakeIdentityVerifier.PROVIDER);
        }

        @Test
        @DisplayName("DI는 원문이 아니라 HMAC 값(16진수 64자)으로만 저장된다")
        void verify_validResponse_storesDiAsHmacOnly() {
            // Given
            AdminBrowser member = createMember("hmac");

            // When
            verify(member, DI);

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT di_hmac FROM kasl.member_identity")
                    .query(String.class)
                    .single()).matches("[0-9a-f]{64}")
                    .doesNotContain(DI);
        }

        @Test
        @DisplayName("기본 설정(DI만 보관)에서는 업체가 성명과 성인 여부를 줘도 저장하지 않는다")
        void verify_defaultStore_keepsNeitherNameNorAdult() {
            // Given
            AdminBrowser member = createMember("minimal");

            // When
            JsonNode identity = member.json(verify(member, DI))
                    .get("identity");

            // Then
            assertThat(List.of(Boolean.toString(identity.get("name")
                    .isNull()),
                    identity.get("adult")
                            .asString(),
                    Long.toString(MemberFixtures.superuser()
                            .sql("SELECT count(*) FROM kasl.member_identity WHERE name IS NULL "
                                    + "AND adult_verified_on IS NULL AND ci_encrypted IS NULL")
                            .query(Long.class)
                            .single())))
                    .containsExactly("true", "false", "1");
        }

        @Test
        @DisplayName("업체 연동이 검증하지 못한 결과는 400이고 아무것도 저장하지 않는다")
        void verify_invalidResponse_isBadRequest() {
            // Given
            AdminBrowser member = createMember("invalid");
            start(member);

            // When
            MockHttpServletResponse response = send(member, "forged");

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString(),
                    Long.toString(MemberFixtures.superuser()
                            .sql("SELECT count(*) FROM kasl.member_identity")
                            .query(Long.class)
                            .single())))
                    .containsExactly("400", "response", "0");
        }

        @Test
        @DisplayName("같은 사람이 다른 계정으로 인증하면 409 identity-duplicate다(중복 가입 방지)")
        void verify_sameDiFromOtherMember_isConflict() {
            // Given
            verify(createMember("first"), DI);
            AdminBrowser second = createMember("second");

            // When
            MockHttpServletResponse response = verify(second, DI);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), second.json(response)
                    .get("code")
                    .asString())).containsExactly("409", "identity-duplicate");
        }

        @Test
        @DisplayName("등록되지 않은 업체의 이름으로 보내면 404다")
        void verify_unknownProvider_isNotFound() {
            // Given
            AdminBrowser member = createMember("unknown");

            // When
            MockHttpServletResponse response = member.postJson(IDENTITY,
                    "{\"provider\":\"nobody\",\"response\":{\"token\":\"x\"}}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("감사 로그에는 보관한 항목의 이름만 남고 DI와 성명은 남지 않는다")
        void verify_validResponse_auditsWithoutValues() {
            // Given
            AdminBrowser member = createMember("audit");

            // When
            verify(member, DI);

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'member.identity.verify'")
                    .query(String.class)
                    .single()).contains("\"DI\"")
                    .doesNotContain(DI, NAME);
        }
    }

    @Nested
    @DisplayName("start 테스트")
    class StartTest {

        @Test
        @DisplayName("시작하면 서버가 만든 요청 번호와 기한이 온다")
        void start_knownProvider_returnsRequestIdAndExpiry() {
            // Given
            AdminBrowser member = createMember("start");

            // When
            JsonNode started = member.json(member.postJson(IDENTITY + "/start", "{\"provider\":\""
                    + FakeIdentityVerifier.PROVIDER + "\"}"));

            // Then
            assertThat(List.of(Boolean.toString(started.get("requestId")
                    .asString()
                    .length() >= 32),
                    started.get("provider")
                            .asString(),
                    started.get("expiresAt")
                            .asString()))
                    .containsExactly("true", FakeIdentityVerifier.PROVIDER,
                            "2026-01-01T00:10:00Z");
        }

        @Test
        @DisplayName("시작의 응답에는 업체 연동이 만든, 업체 화면을 띄울 값이 함께 온다")
        void start_knownProvider_returnsProviderParameters() {
            // Given
            AdminBrowser member = createMember("start-params");

            // When
            JsonNode started = member.json(member.postJson(IDENTITY + "/start", "{\"provider\":\""
                    + FakeIdentityVerifier.PROVIDER + "\"}"));

            // Then
            assertThat(started.get("parameters")
                    .get("request")
                    .asString()).isEqualTo("fake-request-"
                            + started.get("requestId")
                                    .asString());
        }

        @Test
        @DisplayName("등록되지 않은 업체로는 시작할 수 없다(404)")
        void start_unknownProvider_isNotFound() {
            // Given
            AdminBrowser member = createMember("start-unknown");

            // When
            MockHttpServletResponse response = member.postJson(IDENTITY + "/start", "{\"provider\":\"nobody\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("로그인하지 않으면 시작할 수 없다(401)")
        void start_withoutLogin_isUnauthorized() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson(IDENTITY + "/start", "{\"provider\":\""
                    + FakeIdentityVerifier.PROVIDER + "\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("requestBinding 테스트")
    class RequestBindingTest {

        @Test
        @DisplayName("시작하지 않고 보낸 결과는 거부한다(400, 필드 request): 업체 연동을 부르지도 않고 저장하지도 않는다")
        void verify_withoutStart_isRejected() {
            // Given
            AdminBrowser member = createMember("nostart");

            // When
            MockHttpServletResponse response = send(member, okToken("made-up-request-id", DI));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), member.json(response)
                    .path("errors")
                    .path(0)
                    .path("field")
                    .asString(""), Long.toString(storedCount()))).containsExactly("400", "request", "0");
        }

        @Test
        @DisplayName("다른 회원이 시작해 받은 결과를 가져와 보내면 거부한다(남의 인증 결과를 내 계정에 붙이지 못한다)")
        void verify_resultOfOtherMembersRequest_isRejected() {
            // Given
            AdminBrowser other = createMember("other");
            String othersResult = okToken(start(other), DI);
            AdminBrowser attacker = createMember("attacker");
            start(attacker);

            // When
            MockHttpServletResponse response = send(attacker, othersResult);

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Long.toString(storedCount()))).containsExactly(
                    "400", "0");
        }

        @Test
        @DisplayName("한 번 쓴 결과를 다시 보내면 거부한다(요청 번호는 일회용이다)")
        void verify_sameResultTwice_isRejectedSecondTime() {
            // Given
            AdminBrowser member = createMember("replay");
            String result = okToken(start(member), DI);
            send(member, result);

            // When
            MockHttpServletResponse replayed = send(member, result);

            // Then
            assertThat(replayed.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("검증에 실패한 뒤에도 그 요청 번호는 다시 쓸 수 없다(처음부터 다시 시작한다)")
        void verify_afterFailedAttempt_requestIdIsConsumed() {
            // Given
            AdminBrowser member = createMember("consumed");
            String requestId = start(member);
            send(member, "forged");

            // When
            MockHttpServletResponse response = send(member, okToken(requestId, DI));

            // Then
            assertThat(List.of(Integer.toString(response.getStatus()), Long.toString(storedCount()))).containsExactly(
                    "400", "0");
        }

        @Test
        @DisplayName("시작한 지 10분이 넘은 요청의 결과는 거부한다")
        void verify_afterExpiry_isRejected() {
            // Given
            AdminBrowser member = createMember("expired");
            String result = okToken(start(member), DI);
            clock.advance(Duration.ofMinutes(10)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = send(member, result);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("다시 시작하면 앞 요청 번호의 결과는 쓸 수 없다(진행 중인 요청은 하나뿐이다)")
        void verify_resultOfSupersededRequest_isRejected() {
            // Given
            AdminBrowser member = createMember("superseded");
            String first = okToken(start(member), DI);
            start(member);

            // When
            MockHttpServletResponse response = send(member, first);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("identity 테스트")
    class IdentityStateTest {

        @Test
        @DisplayName("인증한 적이 없는 회원의 상태에는 업체 목록만 있고 결과는 null이다")
        void identity_notVerified_listsProvidersOnly() {
            // Given
            AdminBrowser member = createMember("state");

            // When
            JsonNode state = member.json(member.get(IDENTITY));

            // Then
            assertThat(List.of(state.get("providers")
                    .toString(),
                    Boolean.toString(state.get("identity")
                            .isNull())))
                    .containsExactly("[\"" + FakeIdentityVerifier.PROVIDER + "\"]", "true");
        }
    }
}
