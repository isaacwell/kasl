package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteHandler;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 탈퇴 화면에 표시하는 기능의 안내: 회원의 선택과 관계없이 남는 것의 건수·이유와 실제 처리, 감사 기록.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberWithdrawalNoticeTest {

    private static final String NOTICES = "/api/member/me/withdrawal-notices";

    private static final String SUSPENDED_NOTICES = "/api/member/auth/suspended/withdrawal-notices";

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

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "회원 " + name);
    }

    private static long memberId(String name) {
        return MemberFixtures.memberId(MemberFixtures.email(name));
    }

    private static void createNote(String name, String body) {
        MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:member, :body)")
                .param("member", memberId(name))
                .param("body", body)
                .update();
    }

    private static List<String> notes() {
        return MemberFixtures.superuser()
                .sql("SELECT body || ' ' || coalesce(member_id::text, '없음') || ' ' || hidden FROM site.member_note ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static int withdraw(AdminBrowser member) {
        return member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                MemberFixtures.PASSWORD) + ",\"contentChoice\":\"DELETE\"}")
                .getStatus();
    }

    private static List<String> keptInAudit() {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(detail ->> 'keptRegardless', '없음') FROM kasl_audit.audit_log WHERE action = 'member.withdraw'")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    @Nested
    @DisplayName("withdrawalNotices 테스트")
    class WithdrawalNoticesTest {

        @Test
        @DisplayName("선택과 관계없이 남는 글의 건수와 이유를 회원의 언어로 알린다")
        void withdrawalNotices_keptContent_hasCountAndReason() {
            // Given
            AdminBrowser member = createMember("group");
            createNote("group", NoteHandler.GROUP_PREFIX + "모임 안내");
            createNote("group", "내 글");

            // When
            JsonNode korean = member.json(member.get(NOTICES));
            JsonNode english = member.json(member.get(NOTICES + "?locale=en"));

            // Then
            assertThat(korean.size()).isEqualTo(1);
            assertThat(korean.get(0)
                    .path("handler")
                    .asString()).isEqualTo("member-note");
            assertThat(korean.get(0)
                    .path("kept")
                    .asBoolean()).isTrue();
            assertThat(korean.get(0)
                    .path("count")
                    .asLong()).isEqualTo(1);
            assertThat(korean.get(0)
                    .path("text")
                    .asString()).startsWith("단체의 이름으로 게시한 글 1건은");
            assertThat(english.get(0)
                    .path("text")
                    .asString()).startsWith("1 notes posted in the name of the group");
        }

        @Test
        @DisplayName("남는 글이 없는 회원에게는 안내가 없고, 로그인하지 않으면 401이다")
        void withdrawalNotices_nothingKept_isEmpty() {
            // Given
            AdminBrowser member = createMember("plain");
            createNote("plain", "내 글");

            // When, Then
            assertThat(member.json(member.get(NOTICES))
                    .size()).isZero();
            assertThat(admins.newBrowser()
                    .get(NOTICES)
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("이용이 정지된 회원은 본인 확인을 한 브라우저에서만 같은 안내를 받는다")
        void suspendedWithdrawalNotices_confirmed_hasSameNotices() {
            // Given
            createMember("suspended");
            createNote("suspended", NoteHandler.GROUP_PREFIX + "모임 안내");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = 'SUSPENDED', suspended_at = :at WHERE id = :id")
                    .param("at", Timestamp.from(clock.instant()
                            .minusSeconds(60)))
                    .param("id", memberId("suspended"))
                    .update();
            AdminBrowser browser = admins.newBrowser();
            int before = browser.get(SUSPENDED_NOTICES)
                    .getStatus();
            browser.postJson("/api/member/auth/login", MemberFixtures.loginBody(MemberFixtures.email("suspended"),
                    MemberFixtures.PASSWORD));

            // When
            JsonNode notices = browser.json(browser.get(SUSPENDED_NOTICES));

            // Then
            assertThat(before).isEqualTo(401);
            assertThat(notices.size()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("withdraw 테스트")
    class WithdrawTest {

        @Test
        @DisplayName("\"모두 삭제\"를 선택해도 안내한 글은 남고 작성자는 지워지며, 감사 기록에 기능의 이름과 건수가 남는다")
        void withdraw_deleteWithKeptContent_keepsContentWithoutAuthor() {
            // Given
            AdminBrowser member = createMember("leaver");
            long memberId = memberId("leaver");
            createNote("leaver", NoteHandler.GROUP_PREFIX + "모임 안내");
            createNote("leaver", "내 글");
            MemberPurgeInspector inspector = new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            int status = withdraw(member);

            // Then
            assertThat(status).isEqualTo(204);
            assertThat(notes()).containsExactly("[단체] 모임 안내 없음 false", "내 글 없음 true");
            assertThat(inspector.remainingRows(memberId)).isEmpty();
            assertThat(keptInAudit()).containsExactly("{\"member-note\": 1}");
        }

        @Test
        @DisplayName("남는 것이 없는 회원의 탈퇴는 감사 기록이 전과 같다")
        void withdraw_nothingKept_hasNoKeptDetail() {
            // Given
            AdminBrowser member = createMember("ordinary");

            // When
            withdraw(member);

            // Then
            assertThat(keptInAudit()).containsExactly("없음");
        }
    }
}
