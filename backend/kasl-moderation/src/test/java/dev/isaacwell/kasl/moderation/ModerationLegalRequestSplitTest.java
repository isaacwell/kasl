package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.JsonNode;

/**
 * 저작권 게시중단이 아닌 기관 요청의 글 나누기: 기관이 일부 글만 철회하거나 이의신청이 일부 글만 받아들여졌을 때 그 글만 다시 공개하고 나머지는 계속 가려 두는지, 문서마다 한 번 하는 결과 통보가 두 번이
 * 되거나 사라지지 않는지 본다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = "kasl.replay.dir=build/tmp/moderation-split/${random.uuid}")
class ModerationLegalRequestSplitTest {

    private static final String ADMIN = "/api/admin/legal-requests";

    private static final String NO_NOTICE = ",\"notifyAuthor\":false,\"notifyReason\":\"시험\"";

    private static final String ELECTION = "\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
            + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\"";

    private static final String ORDER = "\"basis\":\"KCC_ORDER\",\"measure\":\"RESTRICT\","
            + "\"requester\":\"시험위원회\",\"documentNo\":\"시험-2026-7\",\"opinion\":\"GIVEN\"" + NO_NOTICE;

    private static final String CORRECTION = "\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
            + "\"requester\":\"시험심의위원회\",\"documentNo\":\"시험-2026-8\",\"opinion\":\"GIVEN\"" + NO_NOTICE;

    private static final String EMERGENCY = "\"basis\":\"COPYRIGHT_EMERGENCY\",\"measure\":\"BLOCK_ACCESS\","
            + "\"requester\":\"시험부처\"" + NO_NOTICE;

    private static final String INFO_ORDER = "\"basis\":\"COPYRIGHT_INFO_ORDER\",\"measure\":\"PROVIDE_INFO\","
            + "\"requester\":\"시험부처\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private LegalRequests requests;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private Settings settings;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/moderation-split"));
    }

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        posts.reset();
        mails.clear();
        // 월요일 9시(한국 시간)
        clock.set(Instant.parse("2026-04-06T00:00:00Z"));
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private static String body(String fields, List<Long> postIds) {
        return "{" + fields + ",\"receivedOn\":\"2026-04-06\",\"targets\":[" + postIds.stream()
                .map(post -> "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post + "}")
                .collect(Collectors.joining(",")) + "]}";
    }

    private static long firstId(AdminBrowser admin, MockHttpServletResponse response) {
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    private long create(String fields, long... postIds) {
        AdminBrowser admin = reportAdmin();
        List<Long> targets = LongStream.of(postIds)
                .boxed()
                .toList();
        return firstId(admin, admin.postJson(ADMIN, body(fields, targets)));
    }

    private JsonNode view(long id) {
        AdminBrowser admin = reportAdmin();
        return admin.json(admin.get(ADMIN + "/" + id));
    }

    private MockHttpServletResponse act(long id, String fields) {
        return reportAdmin().postJson(ADMIN + "/" + id + "/actions", "{" + fields + ",\"version\":" + view(id).get(
                "version")
                .asLong() + "}");
    }

    private void acted(long id, String fields) {
        assertThat(act(id, fields).getStatus()).as(fields)
                .isEqualTo(200);
    }

    /** 마지막 글을 새 요청으로 나누고 새 요청의 번호를 돌려준다. */
    private long splitLast(long id) {
        JsonNode view = view(id);
        JsonNode targets = view.get("targets");
        AdminBrowser admin = reportAdmin();
        MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/split", "{\"targetIds\":[" + targets.get(
                targets.size() - 1)
                .get("id")
                .asLong() + "],\"version\":"
                + view.get("version")
                        .asLong()
                + "}");
        assertThat(response.getStatus()).as("나누기 응답")
                .isEqualTo(200);
        return admin.json(response)
                .get("siblings")
                .get(0)
                .get("id")
                .asLong();
    }

    private String visibility(long... postIds) {
        return LongStream.of(postIds)
                .mapToObj(post -> posts.removed(post) ? "삭제" : posts.blocked(post) ? "가림" : "공개")
                .collect(Collectors.joining(" "));
    }

    private static List<String> kinds(JsonNode view) {
        return view.get("events")
                .valueStream()
                .map(event -> event.get("kind")
                        .asString())
                .toList();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    @Nested
    @DisplayName("split 테스트")
    class SplitTest {

        @Test
        @DisplayName("기관이 일부 글만 철회하면 나눈 요청에 철회를 적어 그 글만 다시 공개하고 나머지는 계속 가린다")
        void split_partlyWithdrawn_restoresOnlyMoved() {
            // Given
            long stays = posts.create();
            long moves = posts.create();
            long id = create(ORDER, stays, moves);

            // When
            long created = splitLast(id);
            String afterSplit = visibility(stays, moves);
            acted(created, "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(afterSplit + " / " + visibility(stays, moves)).isEqualTo("가림 가림 / 가림 공개");
            assertThat(view(id).get("status")
                    .asString() + " "
                    + view(created).get("status")
                            .asString())
                    .isEqualTo("OPEN CLOSED");
        }

        @Test
        @DisplayName("나눈 요청은 문서번호, 접수 번호, 받은 날을 그대로 갖고 서로의 글과 번호를 보인다")
        void split_agencyRequest_keepsDocumentAndLinksBoth() {
            // Given
            long stays = posts.create();
            long moves = posts.create();
            long id = create(ORDER, stays, moves);

            // When
            long created = splitLast(id);

            // Then
            JsonNode original = view(id);
            JsonNode split = view(created);
            for (String field : List.of("documentNo", "intakeNo", "receivedOn", "createdAt")) {
                assertThat(split.get(field)).as(field)
                        .isEqualTo(original.get(field));
            }
            assertThat(original.at("/siblings/0/targets/0/targetId")
                    .asLong() + " "
                    + split.at("/siblings/0/targets/0/targetId")
                            .asLong())
                    .isEqualTo(moves + " " + stays);
        }

        @Test
        @DisplayName("이의신청을 기다리는 선관위 요청을 나누면 기한이 같고, 이의신청을 적은 쪽만 남고 다른 쪽은 기한 뒤에 지워진다")
        void split_electionWaiting_eachKeepsOwnDeadline() {
            // Given
            long stays = posts.create();
            long moves = posts.create();
            long id = create(ELECTION, stays, moves);
            String stageOn = view(id).get("stageOn")
                    .asString();

            // When
            long created = splitLast(id);
            acted(created, "\"action\":\"AUTHOR_OBJECTION\",\"channel\":\"전화\"");
            String splitStageOn = view(id).get("stageOn")
                    .asString();
            clock.set(Instant.parse("2026-04-10T01:00:00Z"));
            requests.runScheduled();

            // Then
            assertThat(splitStageOn).isEqualTo(stageOn);
            assertThat(visibility(stays, moves)).isEqualTo("삭제 가림");
        }

        @Test
        @DisplayName("백업에서 복원해 이의신청 기간을 새로 재는 요청을 나누면 새 기간도 함께 옮긴다")
        void split_restartedWaiting_copiesNewPeriod() {
            // Given
            long id = create(ELECTION, posts.create(), posts.create());
            clock.set(Instant.parse("2026-04-13T00:00:00Z"));
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
            requests.runScheduled();

            // When
            long created = splitLast(id);
            requests.runScheduled();

            // Then
            assertThat(view(created).get("stageOn")
                    .asString() + " "
                    + view(id).get("stageOn")
                            .asString())
                    .isEqualTo("2026-04-16 2026-04-16");
        }

        @Test
        @DisplayName("나누고 일부를 철회한 뒤 나누기 전의 백업으로 돌아가도 글은 모두 가려져 있고, 다시 나눠 철회할 수 있다")
        void split_restoredBeforeSplit_canSplitAgain() {
            // Given: 나누기 전의 백업으로 돌아간 상태는 요청 하나에 글 둘이 모두 가려진 것이다
            long stays = posts.create();
            long moves = posts.create();
            long id = create(ORDER, stays, moves);
            replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));

            // When
            String restored = visibility(stays, moves);
            acted(splitLast(id), "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(restored + " / " + visibility(stays, moves)).isEqualTo("가림 가림 / 가림 공개");
        }

        @Test
        @DisplayName("확정되어 끝난 긴급차단도 가린 글이 남아 있으면 나눠 일부만 다시 공개한다")
        void split_closedEmergency_restoresOnlyMoved() {
            // Given
            long stays = posts.create();
            long moves = posts.create();
            long id = create(EMERGENCY, stays, moves);
            acted(id, "\"action\":\"CONFIRMED\"");
            JsonNode closedAt = view(id).get("closedAt");

            // When
            long created = splitLast(id);
            JsonNode copiedClosedAt = view(created).get("closedAt");
            acted(created, "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(copiedClosedAt).as("보관 기간을 세는 날도 같습니다")
                    .isEqualTo(closedAt);
            assertThat(visibility(stays, moves)).isEqualTo("가림 공개");
        }

        @Test
        @DisplayName("글이 하나이거나 가린 글 없이 끝난 요청은 나눌 수 있다고 보이지 않는다")
        void split_nothingToSplit_isNotOffered() {
            // Given
            long single = create(ORDER, posts.create());
            long withdrawn = create(ORDER, posts.create(), posts.create());
            long open = create(ORDER, posts.create(), posts.create());
            acted(withdrawn, "\"action\":\"WITHDRAWN\"");

            // When
            List<Boolean> splittable = Stream.of(single, withdrawn, open)
                    .map(id -> view(id).get("splittable")
                            .asBoolean())
                    .toList();

            // Then
            assertThat(splittable).containsExactly(false, false, true);
        }

        @Test
        @DisplayName("받은 서류는 나눈 요청에서도 보이고, 게시자에게 다시 알리지 않는다")
        void split_withDocuments_sharesFilesWithoutNotice() {
            // Given
            long first = posts.create();
            long second = posts.create();
            posts.noticeTo(first, "first@example.com");
            posts.noticeTo(second, "second@example.com");
            AdminBrowser admin = reportAdmin();
            long id = firstId(admin, admin.perform(MockMvcRequestBuilders.multipart(ADMIN + "/with-files")
                    .file(new MockMultipartFile("request", "", "application/json", body(ELECTION, List.of(first,
                            second)).getBytes(StandardCharsets.UTF_8)))
                    .file(new MockMultipartFile("requestDocuments", "요청서.pdf", "application/octet-stream",
                            "%PDF-1.4 시험".getBytes(StandardCharsets.UTF_8)))));
            outbox.deliverPending();
            int before = mails.to("second@example.com")
                    .size();

            // When
            long created = splitLast(id);

            // Then
            outbox.deliverPending();
            assertThat(view(created).at("/files/0/name")
                    .asString()).isEqualTo("요청서.pdf");
            assertThat(before + " " + mails.to("second@example.com")
                    .size()).isEqualTo("1 1");
        }

        @Test
        @DisplayName("감사 로그에 근거와 새 요청의 번호를 남긴다")
        void split_agencyRequest_isAudited() {
            // Given
            long id = create(ORDER, posts.create(), posts.create());

            // When
            long created = splitLast(id);

            // Then
            assertThat(db().sql("""
                    SELECT target_id || ' ' || (detail->>'basis') || ' ' || (detail->>'newRequest')
                      FROM kasl_audit.audit_log WHERE action = 'legal-request.split'
                    """)
                    .query(String.class)
                    .list()).containsExactly(id + " KCC_ORDER " + created);
        }
    }

    @Nested
    @DisplayName("act 테스트")
    class ActTest {

        @Test
        @DisplayName("한 요청에 결과 통보를 적으면 같은 문서에서 나눈 요청에도 같은 날이 적히고 다시 적으라고 하지 않는다")
        void act_resultReported_recordsForWholeDocument() {
            // Given
            long id = create(CORRECTION, posts.create(), posts.create());
            long created = splitLast(id);

            // When
            acted(created, "\"action\":\"RESULT_REPORTED\",\"on\":\"2026-04-06\"");

            // Then
            JsonNode original = view(id);
            assertThat(original.get("resultReportedOn")
                    .asString()).isEqualTo("2026-04-06");
            assertThat(kinds(original)).containsOnlyOnce("RESULT_REPORTED");
            assertThat(original.get("actions")
                    .toString()).doesNotContain("RESULT_REPORTED");
        }

        @Test
        @DisplayName("나눈 요청을 철회로 끝내도 남은 요청의 결과 통보 기한은 사라지지 않는다")
        void act_splitWithdrawn_keepsReportDuty() {
            // Given
            long id = create(CORRECTION, posts.create(), posts.create());

            // When
            acted(splitLast(id), "\"action\":\"WITHDRAWN\"");

            // Then
            assertThat(view(id).get("actions")
                    .toString()).contains("RESULT_REPORTED");
        }

        @ParameterizedTest(name = "함께 제출함: {0}")
        @ValueSource(booleans = {true, false})
        @DisplayName("정보 제공서는 함께 냈다고 선택했을 때만 나눈 요청에도 적고 그 작성자에게 알린다")
        void act_infoSubmitted_recordsSiblingOnlyWhenChosen(boolean together) {
            // Given
            long stays = posts.create();
            long moves = posts.create();
            posts.noticeTo(stays, "stays@example.com");
            posts.noticeTo(moves, "moves@example.com");
            long id = create(INFO_ORDER, stays, moves);
            long created = splitLast(id);

            // When
            acted(id, "\"action\":\"RESULT_REPORTED\",\"alsoSiblings\":" + together);

            // Then
            outbox.deliverPending();
            assertThat(view(created).get("resultReportedOn")
                    .isNull()).isEqualTo(!together);
            assertThat(mails.to("stays@example.com")
                    .size() + " "
                    + mails.to("moves@example.com")
                            .size())
                    .isEqualTo(together ? "1 1" : "1 0");
        }

        @Test
        @DisplayName("이의신청이 일부 글만 받아들여지면 그 글만 다시 공개한다")
        void act_objectionAcceptedForSplit_restoresOnlyThat() {
            // Given
            long stays = posts.create();
            long moves = posts.create();
            long id = create(CORRECTION, stays, moves);
            acted(id, "\"action\":\"SITE_OBJECTION\"");
            long created = splitLast(id);

            // When
            acted(created, "\"action\":\"OBJECTION_RESULT\",\"objectionResult\":\"ACCEPTED\"");
            acted(id, "\"action\":\"OBJECTION_RESULT\",\"objectionResult\":\"DISMISSED\"");

            // Then
            assertThat(visibility(stays, moves)).isEqualTo("가림 공개");
        }
    }

    @Nested
    @DisplayName("alerts 테스트")
    class AlertsTest {

        @Test
        @DisplayName("한 문서에서 나눈 요청의 결과 통보 기한은 한 번만 센다")
        void alerts_splitRequests_countReportOnce() {
            // Given
            long id = create(CORRECTION, posts.create(), posts.create());
            int before = requests.alerts()
                    .due()
                    .count();

            // When
            splitLast(id);

            // Then
            assertThat(before + " " + requests.alerts()
                    .due()
                    .count()).isEqualTo("1 1");
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("사이트 설정이 막은 글의 제목을 숨기면 까닭만 보이고, 허용하면 제목을 보인다")
        void get_blockedTarget_titleFollowsSetting() {
            // Given
            long post = posts.create();
            long id = create(ORDER, post);

            // When
            JsonNode hidden = view(id).at("/targets/0");
            settings.set(ReportSettings.SHOW_BLOCKED_TITLES, true, SettingChange.because("시험"));
            JsonNode shown = view(id).at("/targets/0");
            settings.set(ReportSettings.SHOW_BLOCKED_TITLES, false, SettingChange.because("시험"));

            // Then
            assertThat(hidden.get("title")
                    .isNull() + " "
                    + hidden.get("titleHidden")
                            .asString())
                    .isEqualTo("true BLOCKED");
            assertThat(shown.get("title")
                    .asString()).isEqualTo("시험 글 " + post + "의 제목");
        }

        @Test
        @DisplayName("불법촬영물로 신고된 글의 제목은 설정과 관계없이 숨긴다")
        void get_illegalFilmingTarget_titleAlwaysHidden() {
            // Given
            long post = posts.create();
            assertThat(admins.newBrowser()
                    .postJson("/api/public/reports", "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post
                            + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}")
                    .getStatus()).isEqualTo(201);
            long id = create(ORDER, post);
            settings.set(ReportSettings.SHOW_BLOCKED_TITLES, true, SettingChange.because("시험"));

            // When
            JsonNode target = view(id).at("/targets/0");
            settings.set(ReportSettings.SHOW_BLOCKED_TITLES, false, SettingChange.because("시험"));

            // Then
            assertThat(target.get("titleHidden")
                    .asString()).isEqualTo("ILLEGAL_FILMING");
        }
    }
}
