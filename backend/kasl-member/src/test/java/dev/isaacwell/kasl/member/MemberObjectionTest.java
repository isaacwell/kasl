package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.moderation.ObjectionStatus;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 회원 게시자가 조치에 대한 의견을 제출하는 경로: 메일의 링크와 그 회원의 로그인, 사이트의 화면. */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.report.objection.page-path=/report-objection")
class MemberObjectionTest {

    private static final String BY_LINK = "/api/public/report-objections";

    private static final String BY_MEMBER = "/api/member/report-objections";

    private static final String SETTINGS = "/api/admin/report-objection-settings";

    private static final Pattern LINK = Pattern.compile("/report-objection#(\\S+)");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private ReportLookup lookup;

    private String email = "";

    private @Nullable AdminBrowser signedIn;

    private long noteId;

    @BeforeEach
    void setUp() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        AdminBrowser admin = admins.loginAsSuperAdmin();
        String version = admin.json(admin.get(SETTINGS))
                .get("version")
                .asString();
        assertThat(admin.putJson(SETTINGS,
                "{\"channel\":\"FORM\",\"removalDays\":30,\"reason\":\"시험\",\"version\":\"" + version + "\"}")
                .getStatus()).isEqualTo(200);
        email = MemberFixtures.email("objector");
        signedIn = MemberFixtures.activeMember(admins, mails, email, "의견낸이");
        noteId = MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '시험 글') RETURNING id")
                .param("memberId", MemberFixtures.memberId(email))
                .query(Long.class)
                .single();
        report();
    }

    /** 방문자가 불법촬영물로 신고해 접수하면서 숨김 처리된다. */
    private void report() {
        assertThat(admins.newBrowser()
                .remoteAddress("203.0.113.70")
                .postJson("/api/public/reports",
                        "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                                + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}")
                .getStatus()).isEqualTo(201);
    }

    private String token() {
        outbox.deliverPending();
        Matcher link = LINK.matcher(mails.to(email)
                .getLast()
                .text());
        assertThat(link.find()).isTrue();
        return link.group(1);
    }

    private static int byLink(AdminBrowser browser, String token) {
        return browser.postJson(BY_LINK, "{\"token\":\"" + token + "\",\"body\":\"제 사진입니다\"}")
                .getStatus();
    }

    private int byMember(AdminBrowser browser) {
        return browser.postJson(BY_MEMBER, "{\"targetType\":\"" + NoteReportTarget.TYPE + "\",\"targetId\":" + noteId
                + ",\"body\":\"제 사진입니다\"}")
                .getStatus();
    }

    private AdminBrowser author() {
        return Objects.requireNonNull(signedIn);
    }

    private @Nullable ObjectionStatus status() {
        return lookup.authorMeasures(NoteReportTarget.TYPE, noteId)
                .getFirst()
                .objection();
    }

    @Nested
    @DisplayName("메일의 링크로 제출하기")
    class ByLinkTest {

        @Test
        @DisplayName("그 회원으로 로그인해야 받는다. 로그인하지 않았거나 다른 회원이면 링크가 소멸하지 않는다")
        void objection_memberToken_requiresThatMember() {
            // Given
            String token = token();
            AdminBrowser other = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("other"), "다른이");

            // When
            List<Integer> statuses = List.of(byLink(admins.newBrowser(), token), byLink(other, token), byLink(author(),
                    token));

            // Then
            assertThat(statuses).containsExactly(422, 400, 204);
            assertThat(status()).isEqualTo(ObjectionStatus.RECEIVED);
        }
    }

    @Nested
    @DisplayName("사이트의 화면에서 제출하기")
    class ByMemberTest {

        @Test
        @DisplayName("작성한 회원만 한 번 제출하고, 다른 회원에게는 없는 글과 같다")
        void memberObjection_onlyAuthorOnce() {
            // Given
            String token = token();
            AdminBrowser other = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("other"), "다른이");

            // When
            List<Integer> statuses = List.of(byMember(admins.newBrowser()), byMember(other), byMember(author()),
                    byMember(
                            author()));

            // Then
            assertThat(statuses).containsExactly(401, 404, 204, 409);
            assertThat(byLink(author(), token)).isEqualTo(400);
        }

        @Test
        @DisplayName("회원을 파기하면 의견에서 회원 번호를 비우고 의견은 신고 기록과 함께 남긴다")
        void memberObjection_memberPurged_clearsMemberId() {
            // Given
            assertThat(byMember(author())).isEqualTo(204);

            MemberFixtures.superuser()
                    .sql("DELETE FROM site.member_note WHERE id = :id")
                    .param("id", noteId)
                    .update();

            // When
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member WHERE id = :id")
                    .param("id", MemberFixtures.memberId(email))
                    .update();

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.report_objection WHERE author_member_id IS NULL AND body <> ''")
                    .query(Long.class)
                    .single()).isEqualTo(1);
        }
    }
}
