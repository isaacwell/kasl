package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 운영자의 직접 조치와 불법촬영물등이 아닌 사유의 개인 요청 등록. */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationOperatorMeasureTest.Targets.class})
class ModerationOperatorMeasureTest extends MeasureTestSupport {

    private static final String AUTHOR = "operated-author@example.com";

    private static final String NOTE = "내부에서만 보는 판단 근거";

    private static final String RIGHTS_BLOCK = "\"reason\":\"RIGHTS_INFRINGEMENT\",\"action\":\"TEMPORARY_BLOCK\",\"days\":7";

    private static final String KINDS = "\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]";

    @Autowired
    private OperatedPosts posts;

    @Autowired
    private OperatorMeasures measures;

    @Autowired
    private ReportLookup lookup;

    @Override
    MemoryPosts posts() {
        return posts;
    }

    private long post() {
        long id = posts.create();
        posts.noticeTo(id, AUTHOR);
        return id;
    }

    private MockHttpServletResponse operate(AdminBrowser admin, long post, String fields) {
        return admin.postJson(REPORTS + "/operator", "{" + target(post) + "," + fields + ",\"note\":\"" + NOTE
                + "\"}");
    }

    private JsonNode operated(long post, String fields) {
        AdminBrowser admin = reportAdmin();
        MockHttpServletResponse response = operate(admin, post, fields);
        assertThat(response.getStatus()).as(fields)
                .isEqualTo(201);
        return admin.json(response);
    }

    private static AdminPrincipal admin(PermissionAction... actions) {
        Set<AdminPermission> permissions = Arrays.stream(actions)
                .map(action -> new AdminPermission(ReportLookup.MENU, action))
                .collect(Collectors.toSet());
        return new AdminPrincipal(1, "operator", "운영 담당", 1, "운영", false, permissions, null);
    }

    private static List<@Nullable String> audit(String action) {
        return db().sql("SELECT detail::text AS detail FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("action", action)
                .query(String.class)
                .list();
    }

    @Nested
    @DisplayName("registerOperator 테스트")
    class RegisterOperatorTest {

        @Test
        @DisplayName("임시조치하면 글을 가리고, 신고라는 말과 관리자의 메모 없이 사유와 기한을 게시자에게 알린다")
        void registerOperator_temporaryBlock_tellsAuthorWithoutMentioningReport() {
            // Given
            long post = post();

            // When
            JsonNode created = operated(post, RIGHTS_BLOCK);

            // Then
            assertThat(posts.blocked(post)).isTrue();
            assertThat(created.get("reporter")
                    .asString()).isEqualTo("OPERATOR");
            assertThat(created.get("status")
                    .asString()).isEqualTo("BLOCKED");
            MailMessage mail = sentTo(AUTHOR).getFirst();
            assertThat(mail.text()).contains("사이트 운영자가 판단해", "조치 사유", "권리 침해", "2026년 4월 13일")
                    .doesNotContain("신고", NOTE);
            assertThat(lookup.measures(posts.type(), post)).singleElement()
                    .satisfies(measure -> assertThat(measure.ground()).isEqualTo(MeasureGround.OPERATOR));
            assertThat(audit("report.create")
                    .toString()).contains("\"source\": \"operator\"");
        }

        @Test
        @DisplayName("삭제하면 사유의 종류를 알리고 신고라고 적지 않는다")
        void registerOperator_remove_tellsReason() {
            // Given
            long post = post();

            // When
            operated(post, "\"reason\":\"SPAM\",\"action\":\"REMOVE\"");

            // Then
            assertThat(posts.removed(post)).isTrue();
            assertThat(sentTo(AUTHOR).getFirst()
                    .text()).contains("광고·도배", "복구할 수 없습니다")
                    .doesNotContain("신고", NOTE);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"BLOCK", "REMOVE"})
        @DisplayName("불법촬영물등으로 조치하면 게시자에게 사유를 알리지 않는다")
        void registerOperator_illegalFilming_hidesReasonFromAuthor(String action) {
            // Given
            long post = post();

            // When
            operated(post, "\"reason\":\"ILLEGAL_FILMING\"," + KINDS + ",\"action\":\"" + action + "\"");

            // Then
            MailMessage mail = sentTo(AUTHOR).getFirst();
            assertThat(mail.subject() + mail.text()).doesNotContain("신고", "사유", "불법", "촬영", NOTE);
            assertThat(lookup.authorMeasures(posts.type(), post)).singleElement()
                    .satisfies(measure -> assertThat(measure.factOnly()).isTrue());
        }

        @ParameterizedTest(name = "{0} {1}")
        @CsvSource(delimiter = '|', value = {
                "ILLEGAL_FILMING | \"illegalKinds\":[\"NONCONSENSUAL_FILMING\"],\"action\":\"TEMPORARY_BLOCK\",\"days\":7",
                "ILLEGAL_FILMING | \"action\":\"REMOVE\"", "SPAM | \"action\":\"BLOCK\"",
                "SPAM | \"action\":\"DISMISS\"", "SPAM | \"action\":\"TEMPORARY_BLOCK\"",
                "SPAM | \"action\":\"TEMPORARY_BLOCK\",\"days\":31",
                "SPAM | \"illegalKinds\":[\"NONCONSENSUAL_FILMING\"],\"action\":\"REMOVE\""})
        @DisplayName("사유와 맞지 않는 조치, 세부 사유, 기간은 거부하고 아무것도 남기지 않는다")
        void registerOperator_invalid_rejects(String reason, String fields) {
            // Given
            long post = post();

            // When
            int status = operate(reportAdmin(), post, "\"reason\":\"" + reason + "\"," + fields).getStatus();

            // Then
            assertThat(status).isEqualTo(400);
            assertThat(posts.blocked(post)).isFalse();
            assertThat(lookup.hasPendingReport(posts.type(), post)).isFalse();
        }

        @Test
        @DisplayName("처리 중인 신고가 있으면 그 신고의 번호와 함께 거부한다")
        void registerOperator_pendingReport_conflicts() {
            // Given
            long post = post();
            long report = report(post, "ABUSE");

            // When
            MockHttpServletResponse response = operate(reportAdmin(), post, RIGHTS_BLOCK);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat(new String(response.getContentAsByteArray(), StandardCharsets.UTF_8)).contains(report + "번",
                    "접수된 신고를 처리해 주세요");
            assertThat(posts.blocked(post)).isFalse();
        }

        @Test
        @DisplayName("법적 요청으로만 가려진 글에는 조치할 수 있고, 해제해도 법적 요청의 차단은 남는다")
        void registerOperator_legalRequestOnly_allowsAndKeepsLegalBlock() {
            // Given
            long post = post();
            correction(post, true);

            // When
            long report = operated(post, RIGHTS_BLOCK).get("id")
                    .asLong();
            handle(report, "\"action\":\"RESTORE\"");

            // Then
            assertThat(posts.blocked(post)).isTrue();
        }

        @Test
        @DisplayName("신고 처리 메뉴의 수정 권한이 없으면 거부한다")
        void registerOperator_withoutPermission_forbidden() {
            assertThat(operate(admins.loginWith("reports:VIEW"), post(), RIGHTS_BLOCK).getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("처음 조치한 때부터 30일을 넘겨 연장할 수 없다")
        void registerOperator_extendBeyondLimit_rejects() {
            // Given
            long report = operated(post(), "\"reason\":\"ABUSE\",\"action\":\"TEMPORARY_BLOCK\",\"days\":30").get("id")
                    .asLong();
            clock.advance(Duration.ofDays(1));

            // When
            int status = tryHandle(report, "\"action\":\"TEMPORARY_BLOCK\",\"days\":30").getStatus();

            // Then
            assertThat(status).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("OperatorMeasures 테스트")
    class OperatorMeasuresTest {

        private final AdminPrincipal editor = admin(PermissionAction.VIEW, PermissionAction.UPDATE);

        @Test
        @DisplayName("임시조치와 해제는 한 조치를 돌려준다")
        void temporaryBlock_thenRelease_returnsMeasures() {
            // Given
            long post = post();

            // When
            TargetMeasure blocked = measures.temporaryBlock(posts.type(), post, ReportReason.ABUSE, 7, NOTE, editor);
            boolean hidden = posts.blocked(post);
            TargetMeasure released = measures.release(posts.type(), post, NOTE, editor);

            // Then
            assertThat(hidden).isTrue();
            assertThat(posts.blocked(post)).isFalse();
            assertThat(blocked.state()).isEqualTo(MeasureState.TEMPORARY_BLOCK);
            assertThat(released.state()).isEqualTo(MeasureState.RELEASED);
            assertThat(released.reportId()).isEqualTo(blocked.reportId());
        }

        @Test
        @DisplayName("권한이 없는 관리자를 넘기면 조치하지 않고 거부한다")
        void remove_withoutPermission_throwsForbidden() {
            // Given
            long post = post();

            // When & Then
            assertThatThrownBy(() -> measures.remove(posts.type(), post, ReportReason.SPAM, NOTE, admin(
                    PermissionAction.VIEW))).isInstanceOf(ForbiddenException.class);
            assertThat(posts.removed(post)).isFalse();
        }

        @Test
        @DisplayName("신고에 따른 차단은 해제하지 않는다")
        void release_reportedBlock_throwsConflict() {
            // Given
            long post = post();
            report(post, "ILLEGAL_FILMING");

            // When & Then
            assertThatThrownBy(() -> measures.release(posts.type(), post, NOTE, editor)).isInstanceOf(
                    ConflictException.class);
            assertThat(posts.blocked(post)).isTrue();
        }

        @Test
        @DisplayName("불법촬영물등과 빈 메모는 받지 않는다")
        void remove_illegalFilmingOrBlankNote_throws() {
            // Given
            long post = post();

            // When & Then
            assertThatThrownBy(() -> measures.remove(posts.type(), post, ReportReason.ILLEGAL_FILMING, NOTE, editor))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> measures.remove(posts.type(), post, ReportReason.SPAM, " ", editor)).isInstanceOf(
                    InvalidInputException.class);
            assertThat(posts.removed(post)).isFalse();
        }
    }

    @Nested
    @DisplayName("registerAgency 테스트")
    class RegisterAgencyTest {

        private static final String NOTIFIED = ",\"applicantNotifiedOn\":\"2026-04-06\",\"applicantNoticeChannel\":\"PHONE\"";

        private MockHttpServletResponse request(long post, String fields) {
            return reportAdmin().postJson(REPORTS + "/agency", "{" + target(post) + "," + fields + "}");
        }

        private long personal(String reason) {
            assertThat(request(post(), "\"requestKind\":\"PERSONAL\",\"channel\":\"PHONE\",\"reason\":\"" + reason
                    + "\"").getStatus()).isEqualTo(201);
            return lastReport();
        }

        @Test
        @DisplayName("개인의 권리침해 요청은 글을 가리지 않고 접수로 등록한다")
        void registerAgency_personalRights_opensWithoutBlocking() {
            // When
            long report = personal("RIGHTS_INFRINGEMENT");

            // Then
            JsonNode view = view(report);
            assertThat(view.get("status")
                    .asString()).isEqualTo("OPEN");
            assertThat(view.get("applicantNoticeRequired")
                    .asBoolean()).isTrue();
            assertThat(posts.blocked(view.get("targetId")
                    .asLong())).isFalse();
        }

        @Test
        @DisplayName("기관·단체의 요청은 불법촬영물등만 받는다")
        void registerAgency_agencyOtherReason_rejects() {
            assertThat(request(post(), "\"agencyName\":\"시험 기관\",\"channel\":\"EMAIL\",\"reason\":\"SPAM\"")
                    .getStatus()).isEqualTo(400);
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', value = {"\"action\":\"TEMPORARY_BLOCK\",\"days\":7", "\"action\":\"REMOVE\"",
                "\"action\":\"DISMISS\""})
        @DisplayName("권리침해 요청은 요청한 사람에게 알린 기록이 있어야 처리할 수 있다")
        void handle_rightsRequest_requiresApplicantNotice(String action) {
            // Given
            long report = personal("RIGHTS_INFRINGEMENT");

            // When
            int missing = tryHandle(report, action).getStatus();
            int withoutChannel = tryHandle(report, action + ",\"applicantNotifiedOn\":\"2026-04-06\"").getStatus();
            int future = tryHandle(report, action
                    + ",\"applicantNotifiedOn\":\"2026-04-07\",\"applicantNoticeChannel\":\"PHONE\"").getStatus();
            int both = tryHandle(report, action + NOTIFIED + ",\"applicantNoticeSkipReason\":\"연락처를 받지 못함\"")
                    .getStatus();
            handle(report, action + NOTIFIED);

            // Then
            assertThat(List.of(missing, withoutChannel, future, both)).containsOnly(400);
            assertThat(view(report).get("applicantNotice")
                    .get("channel")
                    .asString()).isEqualTo("PHONE");
            assertThat(audit("report.handle").toString()).contains("\"applicantNotifiedOn\": \"2026-04-06\"");
        }

        @Test
        @DisplayName("알리지 못한 이유로도 처리할 수 있고, 다음 처리의 기록이 앞의 기록을 대신한다")
        void handle_rightsRequestSkipReason_isReplacedByNextNotice() {
            // Given
            long report = personal("RIGHTS_INFRINGEMENT");

            // When
            handle(report, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7,\"applicantNoticeSkipReason\":\"연락처를 받지 못함\"");
            String skipped = view(report).get("applicantNotice")
                    .get("skipReason")
                    .asString();
            handle(report, "\"action\":\"RESTORE\"" + NOTIFIED);

            // Then
            assertThat(skipped).isEqualTo("연락처를 받지 못함");
            assertThat(view(report).get("applicantNotice")
                    .get("skipReason")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("다른 사유의 개인 요청은 알린 기록 없이 처리하고, 주면 거부한다")
        void handle_otherReason_takesNoApplicantNotice() {
            // Given
            long report = personal("ABUSE");

            // When
            int given = tryHandle(report, "\"action\":\"REMOVE\"" + NOTIFIED).getStatus();
            int absent = tryHandle(report, "\"action\":\"REMOVE\"").getStatus();

            // Then
            assertThat(given).isEqualTo(400);
            assertThat(absent).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("이미 있는 신고의 출처와 차단한 시각을 채운다")
    void migrate_existingReports_fillsOriginAndBlockedAt() throws IOException {
        // Given
        db().sql("""
                INSERT INTO kasl.report (target_type, target_id, reason, status, auto_blocked, agency_name,
                                         agency_channel, personal_channel, created_at)
                VALUES ('operated-post', 1, 'SPAM', 'OPEN', false, NULL, NULL, NULL, :now),
                       ('operated-post', 2, 'ILLEGAL_FILMING', 'BLOCKED', true, '시험 기관', 'EMAIL', NULL, :now),
                       ('operated-post', 3, 'ILLEGAL_FILMING', 'BLOCKED', true, NULL, NULL, 'PHONE', :now)
                """)
                .param("now", Timestamp.from(MONDAY))
                .update();

        // When
        db().sql(new ClassPathResource("db/kasl-moderation/V3__moderation_measures_fill.sql").getContentAsString(
                StandardCharsets.UTF_8))
                .update();

        // Then
        assertThat(db().sql("SELECT origin || ' ' || (blocked_at IS NOT NULL) FROM kasl.report ORDER BY target_id")
                .query(String.class)
                .list()).containsExactly("REPORT false", "AGENCY true", "PERSONAL true");
    }

    @Configuration
    static class Targets {

        @Bean
        OperatedPosts operatedPosts() {
            return new OperatedPosts();
        }
    }

    /** 운영자가 직접 조치하는 테스트의 글. */
    static class OperatedPosts extends MemoryPosts {

        @Override
        public String type() {
            return "operated-post";
        }
    }
}
