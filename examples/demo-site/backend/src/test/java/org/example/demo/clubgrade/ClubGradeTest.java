package org.example.demo.clubgrade;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.MemberPurgeInspector;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.example.demo.DemoApplication;
import org.example.demo.DemoMembers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 관리자 회원 상세에 더한 "동호회 등급" 구역의 API: 권한, 열람 기록, 동시 수정, 회원 파기.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ClubGradeTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        admins.enforceRequiredDocuments();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private AdminBrowser member() {
        return DemoMembers.create(admins, mails, "grade");
    }

    private static long memberId() {
        return superuser().sql("SELECT id FROM kasl.member")
                .query(Long.class)
                .single();
    }

    private static String url(long memberId) {
        return ClubGradeAdminController.BASE + "/" + memberId;
    }

    private static List<String> records(String action) {
        return superuser().sql("SELECT subject_ref FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("action", action)
                .query((result, rowNumber) -> result.getString("subject_ref"))
                .list();
    }

    @Test
    @DisplayName("관리자가 등급을 정하면 조회가 그 값을 돌려주고, 변경과 열람이 그 회원의 기록으로 감사 로그에 남는다")
    void update_grade_isReturnedAndAudited() {
        // Given
        member();
        long id = memberId();
        AdminBrowser admin = admins.loginWith("club-grade:VIEW", "club-grade:UPDATE");

        // When
        MockHttpServletResponse saved = admin.putJson(url(id), "{\"grade\":\"REGULAR\",\"version\":0}");
        String loaded = admin.json(admin.get(url(id)))
                .toString();

        // Then
        assertThat(saved.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(loaded).contains("\"grade\":\"REGULAR\"", "\"version\":1");
        assertThat(records("club-grade.update")).containsExactly("member:" + id);
        assertThat(records("personal-data.view")).contains("member:" + id);
    }

    @Test
    @DisplayName("회원 관리 권한만 있는 관리자는 등급을 조회하거나 변경할 수 없다")
    void api_withoutClubGradePermission_isForbidden() {
        // Given
        member();
        long id = memberId();
        AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE");

        // When
        List<Integer> statuses = List.of(admin.get(url(id))
                .getStatus(),
                admin.putJson(url(id), "{\"grade\":\"STAFF\",\"version\":0}")
                        .getStatus());

        // Then
        assertThat(statuses).containsExactly(HttpStatus.FORBIDDEN.value(), HttpStatus.FORBIDDEN.value());
    }

    @Test
    @DisplayName("다른 관리자가 먼저 정했으면 저장하지 않고 409로 답하고, 없는 회원이면 404로 답한다")
    void update_staleVersionOrUnknownMember_isRejected() {
        // Given
        member();
        long id = memberId();
        AdminBrowser admin = admins.loginWith("club-grade:VIEW", "club-grade:UPDATE");
        admin.putJson(url(id), "{\"grade\":\"REGULAR\",\"version\":0}");

        // When
        int stale = admin.putJson(url(id), "{\"grade\":\"STAFF\",\"version\":0}")
                .getStatus();
        int unknown = admin.putJson(url(id + 1000), "{\"grade\":\"STAFF\",\"version\":0}")
                .getStatus();

        // Then
        assertThat(List.of(stale, unknown)).containsExactly(HttpStatus.CONFLICT.value(), HttpStatus.NOT_FOUND
                .value());
        assertThat(admin.json(admin.get(url(id)))
                .get("grade")
                .asString()).isEqualTo("REGULAR");
    }

    @Test
    @DisplayName("회원이 탈퇴하면 등급도 함께 지운다")
    void withdraw_removesGrade() {
        // Given
        AdminBrowser member = member();
        long id = memberId();
        admins.loginWith("club-grade:VIEW", "club-grade:UPDATE")
                .putJson(url(id), "{\"grade\":\"REGULAR\",\"version\":0}");

        // When
        MockHttpServletResponse response = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":\""
                + DemoMembers.PASSWORD + "\",\"contentChoice\":\"DELETE\"}");

        // Then
        assertThat(response.getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
        assertThat(new MemberPurgeInspector(KaslPostgres.shared()
                .database()
                .superuserDataSource()).remainingRows(id)).isEmpty();
    }
}
