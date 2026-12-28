package org.example.demo.memberpost;

import static org.example.demo.memberpost.MemberPostFixtures.bodyOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import dev.isaacwell.kasl.exposure.ExposureFeature;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.TestImages;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * 회원 글과 개인정보 노출 예방 (보호법 제34조의2 ①): 쓸 때 노출 후보가 있으면 422로 경고하고 확인 헤더로 다시 보내면 저장해 점검 목록에 올린다. 밤마다의 점검이 회원 글을 보고 [숨김]이 글을
 * 목록에서 뺀다. 회원 업로드는 데모의 기본 설정에서는 꺼져 있어 이 테스트에서만 켠다. 번호는 형식만 맞춰 지어낸 것이고, 이메일과 비밀번호도 지어낸 값이다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "kasl.member.upload.enabled=true")
class MemberPostExposureTest {

    private static final String BASE = MemberPostController.BASE;

    private static final String PASSWORD = "Maple-Harbor-Lantern-27";

    /** 지어낸 주민등록번호(하이픈 표기). */
    private static final String RESIDENT = "900101-1234560";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Exposures exposures;

    @Autowired
    private List<ReviewAlertProvider> alertProviders;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        // 처리방침을 시행하기 전에는 가입·문의를 받지 않는다
        admins.enforceRequiredDocuments();
        LogLeakMarkers.register(RESIDENT);
    }

    /** 지금 뜨는 점검 알림 전부. */
    private Stream<ReviewAlert> reviewAlerts() {
        return alertProviders.stream()
                .flatMap(provider -> provider.reviewAlerts()
                        .stream());
    }

    /** 코드로 이메일을 확인하고 가입한 뒤 로그인한 브라우저. */
    private AdminBrowser createMember(String name) {
        String local = "demo-exposure-" + name + "-0199";
        LogLeakMarkers.register(local, PASSWORD);
        String email = local + "@example.org";
        AdminBrowser browser = admins.newBrowser();
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + email + "\"}");
        String code = mails.codeOf(mails.lastTo(email));
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + code + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD + "\",\"nickname\":\"회원 " + name
                + "\",\"ageOver14\":true,\"termsVersion\":1}");
        browser.postJson("/api/member/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        return browser;
    }

    /** 세션이 끝난 뒤(시계를 앞당긴 뒤) 같은 회원으로 다시 로그인한 브라우저. */
    private AdminBrowser loginAgain(String name) {
        AdminBrowser browser = admins.newBrowser();
        browser.postJson("/api/member/auth/login", "{\"email\":\"demo-exposure-" + name
                + "-0199@example.org\",\"password\":\"" + PASSWORD + "\"}");
        return browser;
    }

    private static MockHttpServletResponse write(AdminBrowser member, String body, boolean confirmed) {
        MockHttpServletRequestBuilder request = post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"모임 명단\",\"body\":" + bodyOf(member, body) + "}");
        if (confirmed) {
            request.header(ExposureFeature.CONFIRM_HEADER, "true");
        }
        return member.perform(request);
    }

    private static JsonNode findings(AdminBrowser admin) {
        return admin.json(admin.get("/api/admin/exposure/findings"))
                .get("items");
    }

    private static long auditCount(String action) {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    /** 자기 글을 고친다. */
    private static MockHttpServletResponse edit(AdminBrowser member, long id, String body, boolean confirmed) {
        MockHttpServletRequestBuilder request = put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"모임 명단\",\"body\":" + bodyOf(member, body) + ",\"version\":"
                        + MemberPostFixtures.versionInDb(id) + "}");
        if (confirmed) {
            request.header(ExposureFeature.CONFIRM_HEADER, "true");
        }
        return member.perform(request);
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("고친 글에 주민등록번호로 보이는 값이 있으면 확인 없이 보내면 422로 경고하고 고치기 전 내용 그대로 둔다")
        void update_residentNumberUnconfirmed_warnsAndKeepsContent() {
            // Given
            AdminBrowser member = createMember("edit-warn");
            long id = member.json(write(member, "다음 모임 명단입니다", false))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = edit(member, id, "제 번호는 " + RESIDENT + " 입니다", false);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), member.json(member.get(BASE + "/" + id))
                    .get("renderedHtml")
                    .asString())).containsExactly("422", "<p>다음 모임 명단입니다</p>");
        }

        @Test
        @DisplayName("경고를 보고 확인 헤더로 다시 보내면 고치고 관리자의 노출 점검 목록에 올린다")
        void update_residentNumberConfirmed_savesAndLists() {
            // Given
            AdminBrowser member = createMember("edit-confirm");
            long id = member.json(write(member, "다음 모임 명단입니다", false))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = edit(member, id, "제 번호는 " + RESIDENT + " 입니다", true);

            // Then
            JsonNode items = findings(admins.loginWith("exposure:VIEW"));
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(items.size()), String.valueOf(items
                    .get(0)
                    .get("targetId")
                    .asLong()))).containsExactly("200", "1", String.valueOf(id));
        }
    }

    @Nested
    @DisplayName("가린 글을 작성자가 고치기 테스트")
    class AuthorEditTest {

        /** 노출 후보가 든 글을 쓰고 관리자가 [숨김]을 누른다. 글의 id를 돌려준다. */
        private long writeAndHide(AdminBrowser member, AdminBrowser admin) {
            long id = member.json(write(member, "제 번호는 " + RESIDENT + " 입니다", true))
                    .get("id")
                    .asLong();
            JsonNode row = findings(admin).get(0);
            assertThat(admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}")
                    .getStatus()).as("가리기")
                    .isEqualTo(200);
            return id;
        }

        private AdminBrowser exposureAdmin() {
            return admins.loginWith("exposure:VIEW", "exposure:UPDATE");
        }

        @Test
        @DisplayName("가린 글은 글쓴이에게만 가릴 때 찾은 것과 함께 보인다")
        void get_hiddenPost_showsReasonToAuthor() {
            // Given
            AdminBrowser writer = createMember("author-view");
            long id = writeAndHide(writer, exposureAdmin());

            // When
            JsonNode own = writer.json(writer.get(BASE + "/" + id));

            // Then
            JsonNode found = own.get("exposureHidden")
                    .get("found")
                    .get(0);
            assertThat(List.of(own.get("renderedHtml")
                    .asString(),
                    found.get("field")
                            .asString(),
                    found.get("kind")
                            .asString(),
                    String.valueOf(own.get("exposureHidden")
                            .get("authorEditedAt")
                            .isNull()),
                    String.valueOf(own.get("measure")
                            .isNull())))
                    .containsExactly("<p>제 번호는 " + RESIDENT + " 입니다</p>", "body",
                            "RESIDENT_NUMBER", "true", "true");
        }

        @Test
        @DisplayName("다른 회원에게는 가린 글의 자리에 숨긴 사실만 알리고 제목, 내용, 글쓴이, 가린 이유는 보내지 않는다")
        void get_hiddenPostOfOther_tellsOnlyThatItIsHidden() {
            // Given
            AdminBrowser writer = createMember("author-place");
            AdminBrowser other = createMember("other-place");
            long id = writeAndHide(writer, exposureAdmin());

            // When
            MockHttpServletResponse response = other.get(BASE + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertHiddenPlace(other.json(response), id);
        }

        @Test
        @DisplayName("모든 글 목록은 다른 회원에게 가린 글의 자리만 남기고, 글쓴이에게는 제목과 가린 표시를 보인다")
        void list_hiddenPost_leavesPlaceForOthers() {
            // Given
            AdminBrowser writer = createMember("author-all");
            AdminBrowser other = createMember("other-all");
            long id = writeAndHide(writer, exposureAdmin());

            // When
            JsonNode others = other.json(other.get(BASE));
            JsonNode own = writer.json(writer.get(BASE))
                    .get("items");

            // Then
            assertThat(others.get("totalItems")
                    .asInt()).isEqualTo(1);
            assertHiddenPlace(others.get("items")
                    .get(0), id);
            assertThat(List.of(own.get(0)
                    .get("title")
                    .asString(),
                    own.get(0)
                            .get("exposureHidden")
                            .asBoolean()))
                    .containsExactly("모임 명단", true);
        }

        @Test
        @DisplayName("신고로 임시조치한 글을 개인정보 노출로도 가렸으면 다른 회원에게는 임시조치한 사실을 알린다")
        void get_hiddenAndBlockedPost_tellsReportMeasure() {
            // Given
            AdminBrowser writer = createMember("author-both");
            AdminBrowser other = createMember("other-both");
            long id = writeAndHide(writer, exposureAdmin());
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("UPDATE site.member_post SET measure = 'BLOCKED' WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            JsonNode post = other.json(other.get(BASE + "/" + id));

            // Then
            assertThat(List.of(post.get("measure")
                    .asString(),
                    post.get("authorName")
                            .isNull()))
                    .containsExactly("BLOCKED", true);
        }

        /** 다른 회원이 받는 가린 글의 자리: 숨긴 사실과 쓴 때만 있다. */
        private static void assertHiddenPlace(JsonNode post, long id) {
            assertThat(List.of(post.get("id")
                    .asLong(),
                    post.path("measure")
                            .asString("")))
                    .containsExactly(id, "HIDDEN");
            // "개인정보 노출로 가렸다"는 이유도, 글쓴이가 고쳤다는 사실도 보내지 않는다
            assertThat(post.toString()).doesNotContain("모임 명단", RESIDENT, "회원 author", "RESIDENT_NUMBER",
                    "\"exposureHidden\":true", "\"exposureEdited\":true", "\"mine\":true");
        }

        @Test
        @DisplayName("가린 글은 글쓴이의 \"내가 쓴 글\" 목록에만 가린 표시와 함께 나온다")
        void mine_hiddenPost_isListedWithMarkForAuthorOnly() {
            // Given
            AdminBrowser writer = createMember("author-list");
            AdminBrowser other = createMember("other-list");
            long id = writeAndHide(writer, exposureAdmin());

            // When
            JsonNode mine = writer.json(writer.get(BASE + "/mine"))
                    .get("items");
            JsonNode others = other.json(other.get(BASE + "/mine"))
                    .get("items");

            // Then
            assertThat(List.of(others.size(), mine.size(), mine.get(0)
                    .get("id")
                    .asLong(),
                    mine.get(0)
                            .get("exposureHidden")
                            .asBoolean()))
                    .containsExactly(0, 1, id, true);
        }

        @Test
        @DisplayName("글쓴이가 가린 글을 고치면 \"내가 쓴 글\" 목록이 확인을 기다리는 글로 알리고, 관리자가 가린 채로 두면 다시 고칠 글로 알린다")
        void mine_hiddenPostEdited_isMarkedUntilKeptHidden() {
            // Given
            AdminBrowser writer = createMember("author-waiting");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);

            // When
            boolean before = editedMark(writer);
            edit(writer, id, "번호를 지웠습니다", false);
            boolean edited = editedMark(writer);
            JsonNode row = findings(admin).get(0);
            MockHttpServletResponse kept = admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/keep-hidden",
                    "{\"version\":" + row.get("version")
                            .asLong() + "}");

            // Then
            assertThat(List.of(before, edited, kept.getStatus(), editedMark(writer)))
                    .containsExactly(false, true, 200, false);
        }

        private static boolean editedMark(AdminBrowser writer) {
            return writer.json(writer.get(BASE + "/mine"))
                    .get("items")
                    .get(0)
                    .get("exposureEdited")
                    .asBoolean();
        }

        @Test
        @DisplayName("관리자는 노출 점검에서 회원 글의 내용을 열어 확인한다")
        void content_memberPost_showsBodyToAdmin() {
            // Given
            AdminBrowser writer = createMember("author-content");
            AdminBrowser admin = exposureAdmin();
            writeAndHide(writer, admin);

            // When
            JsonNode content = admin.json(admin.get("/api/admin/exposure/findings/" + findings(admin).get(0)
                    .get("id")
                    .asLong() + "/content"));

            // Then
            assertThat(content.get("title")
                    .asString() + " | "
                    + content.get("body")
                            .asString())
                    .isEqualTo("모임 명단 | 제 번호는 " + RESIDENT + " 입니다");
        }

        @ParameterizedTest
        @ValueSource(strings = {"measure = 'BLOCKED'", "measure = 'REMOVED'", "author_hidden = true"})
        @DisplayName("신고로 조치했거나 보호자 동의를 기다리는 글은 관리자에게도 열리지 않고, 목록이 열 수 없는 글임을 알린다")
        void content_postClosedForOtherReason_isNotFound(String closing) {
            // Given
            AdminBrowser writer = createMember("author-closed");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("UPDATE site.member_post SET " + closing + " WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            JsonNode row = findings(admin).get(0);
            int status = admin.get("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/content")
                    .getStatus();

            // Then
            assertThat(List.of(status, row.get("contentViewable")
                    .asBoolean(),
                    row.get("contentClosed")
                            .asBoolean()))
                    .containsExactly(404, false, true);
        }

        @Test
        @DisplayName("글쓴이가 가린 글을 고치면 저장하고 바로 다시 검사해 \"작성자가 고침\"으로 올리며 글은 관리자가 확인할 때까지 가린 채로 둔다")
        void update_hiddenPost_marksAuthorEditedAndStaysHidden() {
            // Given
            AdminBrowser writer = createMember("author-edit");
            AdminBrowser other = createMember("other-edit");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);

            // When
            MockHttpServletResponse response = edit(writer, id, "번호를 지웠습니다", false);

            // Then
            JsonNode row = findings(admin).get(0);
            assertThat(List.of(String.valueOf(response.getStatus()), writer.json(response)
                    .get("exposureHidden")
                    .get("authorEditedAt")
                    .isNull() ? "고친 때 없음" : "고친 때 있음",
                    row.get("status")
                            .asString(),
                    row.get("findings")
                            .get(0)
                            .get("kind")
                            .asString(),
                    String.valueOf(row.get("recheck")
                            .size()),
                    String.valueOf(row.get("handledByName")
                            .isNull()),
                    other.json(other.get(BASE + "/" + id))
                            .path("measure")
                            .asString(""),
                    String.valueOf(auditCount("exposure.author-edit")))).containsExactly("200", "고친 때 있음",
                            "AUTHOR_EDITED", "RESIDENT_NUMBER", "0", "false", "HIDDEN", "1");
        }

        @Test
        @DisplayName("고친 글에 아직 노출 후보가 있으면 확인 없이 보내면 422로 경고하고, 확인하면 저장해 다시 검사한 결과에 남긴다")
        void update_hiddenPostStillExposed_warnsThenRecordsRecheck() {
            // Given
            AdminBrowser writer = createMember("author-still");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);

            // When
            int warned = edit(writer, id, "다시 " + RESIDENT, false).getStatus();
            int saved = edit(writer, id, "다시 " + RESIDENT, true).getStatus();

            // Then
            JsonNode row = findings(admin).get(0);
            assertThat(List.of(String.valueOf(warned), String.valueOf(saved), row.get("status")
                    .asString(),
                    row.get("recheck")
                            .get(0)
                            .get("kind")
                            .asString()))
                    .containsExactly("422", "200", "AUTHOR_EDITED", "RESIDENT_NUMBER");
        }

        @Test
        @DisplayName("작성자가 고친 글은 점검 알림에 건수로 오르고 관리자가 숨김을 해제하면 다시 보이며 알림과 점검 행이 사라진다")
        void unhide_authorEdited_showsPostAndClearsAlert() {
            // Given
            AdminBrowser writer = createMember("author-unhide");
            AdminBrowser other = createMember("other-unhide");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            edit(writer, id, "번호를 지웠습니다", false);
            boolean alerted = reviewAlerts()
                    .anyMatch(alert -> alert.type()
                            .code()
                            .equals("exposure-author-edited"));
            JsonNode row = findings(admin).get(0);

            // When
            int status = admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/unhide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}")
                    .getStatus();

            // Then
            boolean alertedAfter = reviewAlerts()
                    .anyMatch(alert -> alert.type()
                            .code()
                            .equals("exposure-author-edited"));
            assertThat(List.of(String.valueOf(alerted), String.valueOf(status), other.json(other.get(BASE + "/" + id))
                    .get("renderedHtml")
                    .asString(), String.valueOf(alertedAfter), String.valueOf(findings(admin).size()))).containsExactly(
                            "true", "200", "<p>번호를 지웠습니다</p>", "false", "0");
        }

        @Test
        @DisplayName("다른 까닭으로 아직 보이지 않는 글은 숨김을 해제해도 다시 검사할 수 없으므로 처리 전으로 남긴다")
        void unhide_postClosedForOtherReason_staysOpen() {
            // Given
            AdminBrowser writer = createMember("author-unchecked");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            edit(writer, id, "번호를 지웠습니다", false);
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("UPDATE site.member_post SET author_hidden = true WHERE id = :id")
                    .param("id", id)
                    .update();
            JsonNode row = findings(admin).get(0);

            // When
            JsonNode result = admin.json(admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/unhide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}"));

            // Then
            assertThat(List.of(result.get("outcome")
                    .asString(),
                    findings(admin).get(0)
                            .get("status")
                            .asString()))
                    .containsExactly("NOT_CHECKED", "OPEN");
        }

        @Test
        @DisplayName("관리자가 작성자가 고친 글을 가린 채로 두면 숨김 상태로 돌아가고 글은 계속 가려진다")
        void keepHidden_authorEdited_returnsToHidden() {
            // Given
            AdminBrowser writer = createMember("author-keep");
            AdminBrowser other = createMember("other-keep");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            edit(writer, id, "번호를 지웠습니다", false);
            JsonNode row = findings(admin).get(0);

            // When
            JsonNode kept = admin.json(admin.postJson("/api/admin/exposure/findings/" + row.get("id")
                    .asLong() + "/keep-hidden", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}"));

            // Then
            assertThat(List.of(kept.get("status")
                    .asString(),
                    String.valueOf(kept.get("authorEditedAt")
                            .isNull()),
                    other.json(other.get(BASE + "/" + id))
                            .path("measure")
                            .asString("")))
                    .containsExactly("HIDDEN", "true", "HIDDEN");
        }

        @Test
        @DisplayName("가린 글은 가려져 있는 동안 31일이 지나 점검이 돌아도 행이 남아 글쓴이가 이유를 본다")
        void scan_hiddenLong_keepsRowAndReason() {
            // Given
            AdminBrowser writer = createMember("author-long");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            clock.advance(Duration.ofDays(31));

            // When
            exposures.scan();

            // Then
            AdminBrowser returned = loginAgain("author-long");
            assertThat(List.of(findings(exposureAdmin()).get(0)
                    .get("status")
                    .asString(),
                    returned.json(returned.get(BASE + "/" + id))
                            .get("exposureHidden")
                            .get("found")
                            .get(0)
                            .get("kind")
                            .asString()))
                    .containsExactly("HIDDEN", "RESIDENT_NUMBER");
        }

        @Test
        @DisplayName("글쓴이가 고친 가린 글을 지우면 그 자리에서 점검 행이 지워지고 알림이 사라진다")
        void delete_authorEditedPost_deletesRowAndAlert() {
            // Given
            AdminBrowser writer = createMember("author-delete");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            edit(writer, id, "번호를 지웠습니다", false);
            int alertsBefore = authorEditedAlerts();

            // When
            int status = writer.delete(BASE + "/" + id)
                    .getStatus();

            // Then
            assertThat(List.of(alertsBefore, status / 100, findings(admin).size(), authorEditedAlerts()))
                    .containsExactly(1, 2, 0, 0);
        }

        @Test
        @DisplayName("처리 기한이 지난 숨긴 회원 글을 글쓴이가 지우면 그 자리에서 행과 기한 지남 알림이 사라진다. 이 글은 관리 화면이 없고 관리자가 고칠 수 없다")
        void delete_overduePost_deletesRowAndOverdueAlert() {
            // Given
            AdminBrowser writer = createMember("author-due");
            long id = writeAndHide(writer, exposureAdmin());
            clock.advance(Duration.ofDays(30));
            AdminBrowser admin = exposureAdmin();
            JsonNode row = findings(admin).get(0);
            int alertsBefore = overdueAlerts();
            AdminBrowser returned = loginAgain("author-due");

            // When
            int status = returned.delete(BASE + "/" + id)
                    .getStatus();

            // Then
            assertThat(List.of(alertsBefore, row.get("overdueDays")
                    .asInt(),
                    row.get("adminEditable")
                            .asBoolean(),
                    row.get("adminPath")
                            .isNull(),
                    status / 100, findings(admin).size(), overdueAlerts()))
                    .containsExactly(1, 1, false, true, 2, 0, 0);
        }

        @Test
        @DisplayName("다른 경로로 지운 가린 글의 행은 밤마다의 점검이 지운다")
        void scan_postDeletedElsewhere_deletesRow() {
            // Given
            AdminBrowser writer = createMember("author-gone");
            AdminBrowser admin = exposureAdmin();
            long id = writeAndHide(writer, admin);
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("DELETE FROM site.member_post WHERE id = :id")
                    .param("id", id)
                    .update();
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(findings(exposureAdmin()).size()).isZero();
        }

        private int overdueAlerts() {
            return reviewAlerts()
                    .filter(alert -> alert.type()
                            .code()
                            .equals("exposure-hide-overdue"))
                    .mapToInt(ReviewAlert::count)
                    .sum();
        }

        private int authorEditedAlerts() {
            return reviewAlerts()
                    .filter(alert -> alert.type()
                            .code()
                            .equals("exposure-author-edited"))
                    .mapToInt(ReviewAlert::count)
                    .sum();
        }
    }

    @Nested
    @DisplayName("숨긴 회원 글을 노출 점검 화면에서 지우기 테스트")
    class DeleteFromFindingsTest {

        private static final String FINDINGS = "/api/admin/exposure/findings/";

        /** 숨긴 글과 그 점검 행. */
        private record Hidden(long postId, JsonNode row) {
        }

        /** 이미지를 붙인 글을 쓰고 점검에서 숨긴다. */
        private Hidden createHidden(AdminBrowser writer) {
            String fileId = writer.json(writer.perform(multipart("/api/member/uploads/images")
                    .file(new MockMultipartFile("file", "명단.jpg", "image/jpeg", TestImages.jpeg(320, 240)))
                    .param("slot", "content")))
                    .get("fileId")
                    .asString();
            long id = writer.json(writer.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                    .header(ExposureFeature.CONFIRM_HEADER, "true")
                    .content("{\"title\":\"모임 명단\",\"body\":" + bodyOf(writer, RESIDENT, fileId) + "}")))
                    .get("id")
                    .asLong();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = findings(admin).get(0);
            return new Hidden(id, admin.json(admin.postJson(FINDINGS + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}")));
        }

        private static MockHttpServletResponse delete(AdminBrowser admin, JsonNode row) {
            return admin.postJson(FINDINGS + row.get("id")
                    .asLong() + "/delete", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + ",\"reason\":\"작성자가 고치지 않음\"}");
        }

        private static long count(String sql) {
            return JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql(sql)
                    .query(Long.class)
                    .single();
        }

        private static long posts() {
            return count("SELECT count(*) FROM site.member_post");
        }

        private static void report(AdminBrowser reporter, String type, long id) {
            assertThat(reporter.postJson("/api/public/reports", "{\"targetType\":\"" + type + "\",\"targetId\":" + id
                    + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}")
                    .getStatus()).as("신고 접수")
                    .isEqualTo(201);
        }

        private int overdueAlerts() {
            return reviewAlerts()
                    .filter(alert -> alert.type()
                            .code()
                            .equals("exposure-hide-overdue"))
                    .mapToInt(ReviewAlert::count)
                    .sum();
        }

        @Test
        @DisplayName("기한이 지난 글을 최고관리자가 지우면 글, 이미지 연결, 점검 행, 기한 지남 알림이 그 자리에서 사라진다")
        void delete_overdueBySuperAdmin_removesPostFilesRowAndAlert() {
            // Given
            Hidden hidden = createHidden(createMember("super-delete"));
            clock.advance(Duration.ofDays(30));
            List<Long> before = List.of(posts(), count("SELECT count(*) FROM kasl.file_link WHERE owner_type = "
                    + "'member-post'"), (long) overdueAlerts());

            // When
            int status = delete(admins.loginAsSuperAdmin(), hidden.row()).getStatus();

            // Then
            assertThat(List.of(before, status, posts(), count("SELECT count(*) FROM kasl.file_link WHERE owner_type = "
                    + "'member-post'"), count("SELECT count(*) FROM kasl.exposure_finding"), overdueAlerts()))
                    .containsExactly(List.of(1L, 1L, 1L), 204, 0L, 0L, 0L, 0);
        }

        @Test
        @DisplayName("지운 관리자의 사유가 감사 로그에 한 번 남는다")
        void delete_bySuperAdmin_recordsAudit() {
            // Given
            Hidden hidden = createHidden(createMember("super-audit"));

            // When
            delete(admins.loginAsSuperAdmin(), hidden.row());

            // Then
            assertThat(count("""
                    SELECT count(*) FROM kasl_audit.audit_log
                     WHERE action = 'exposure.delete' AND target_type = 'member-post'
                       AND detail ->> 'reason' = '작성자가 고치지 않음'
                    """)).isEqualTo(1);
        }

        @Test
        @DisplayName("쓴 회원에게 글의 종류와 쓴 시각을 이메일로 알리고, 글의 내용과 관리자가 적은 사유는 싣지 않는다")
        void delete_memberPost_mailsAuthorWithoutContentOrReason() {
            // Given
            Hidden hidden = createHidden(createMember("notice"));
            String writtenAt = KstTime.format(clock.instant(), Locale.KOREAN);

            // When
            delete(admins.loginAsSuperAdmin(), hidden.row());

            // Then
            outbox.deliverPending();
            MailMessage mail = mails.lastTo("demo-exposure-notice-0199@example.org");
            assertThat(mail.text()).contains(writtenAt + "에 작성하신 동호회 게시글을 운영자가 삭제했습니다.", "/terms")
                    .doesNotContain(RESIDENT, "모임 명단", "작성자가 고치지 않음");
        }

        @Test
        @DisplayName("쓴 회원이 탈퇴하고 남은 글을 지우면 이메일을 보내지 않는다")
        void delete_withdrawnMembersPost_sendsNoMail() {
            // Given
            Hidden hidden = createHidden(createMember("gone"));
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("UPDATE site.member_post SET member_id = NULL WHERE id = :id")
                    .param("id", hidden.postId())
                    .update();
            mails.clear();

            // When
            int status = delete(admins.loginAsSuperAdmin(), hidden.row()).getStatus();

            // Then
            assertThat(List.of(status, count("SELECT count(*) FROM kasl.mail_outbox"
                    + " WHERE kind = 'member.exposure-deleted'"))).containsExactly(204, 0L);
        }

        @Test
        @DisplayName("관리 메뉴가 없는 글이라 노출 점검의 권한만 가진 관리자는 지우지 못한다(403)")
        void delete_withoutSuperAdmin_forbidden() {
            // Given
            Hidden hidden = createHidden(createMember("super-forbidden"));

            // When
            int status = delete(admins.loginWith("exposure:VIEW", "exposure:UPDATE"), hidden.row()).getStatus();

            // Then
            assertThat(List.of((long) status, posts())).containsExactly(403L, 1L);
        }

        @Test
        @DisplayName("삭제 안내는 최고관리자만 지울 수 있음, 되돌릴 수 없음, 함께 지워지는 것을 알린다")
        void findings_hiddenPost_describesDeletion() {
            // Given
            Hidden hidden = createHidden(createMember("super-notice"));

            // When
            JsonNode deletion = hidden.row()
                    .get("deletion");

            // Then
            assertThat(List.of(String.valueOf(deletion.get("menu")
                    .isNull()),
                    deletion.get("restorable")
                            .asString(),
                    deletion.get("notice")
                            .asString(),
                    String.valueOf(deletion.get("locked")
                            .isNull())))
                    .containsExactly("true", "false", "붙인 이미지와 이 글에 달린 댓글도 함께 삭제됩니다.", "true");
        }

        @Test
        @DisplayName("처리 중인 신고가 있는 글은 지울 수 없는 이유를 알리고 409로 거부하며 글, 이미지, 점검 행이 그대로다")
        void delete_reportedPost_conflictsAndKeepsEverything() {
            // Given
            AdminBrowser reporter = createMember("super-reporter");
            AdminBrowser writer = createMember("super-reported");
            Hidden hidden = createHidden(writer);
            unhideInDb(hidden.postId());
            report(reporter, MemberPostFeature.TYPE, hidden.postId());
            hideInDb(hidden.postId());
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode row = findings(admin).get(0);
            int status = delete(admin, row).getStatus();

            // Then
            assertThat(List.of(row.get("deletion")
                    .get("locked")
                    .asString()
                    .contains("처리 중인 신고"), status, posts(),
                    count("SELECT count(*) FROM kasl.file_link WHERE owner_type = "
                            + "'member-post'"),
                    count("SELECT count(*) FROM kasl.exposure_finding"), count(
                            "SELECT count(*) FROM kasl.report WHERE delete_requested_at IS NOT NULL")))
                    .containsExactly(true, 409, 1L, 1L, 1L, 0L);
        }

        @Test
        @DisplayName("글의 댓글에 처리 중인 신고가 있어도 409로 거부하고 글과 댓글이 그대로다")
        void delete_postWithReportedComment_conflicts() {
            // Given
            AdminBrowser commenter = createMember("super-commenter");
            AdminBrowser writer = createMember("super-commented");
            Hidden hidden = createHidden(writer);
            unhideInDb(hidden.postId());
            long commentId = commenter.json(commenter.postJson("/api/member/comments", "{\"type\":\""
                    + MemberPostFeature.TYPE + "\",\"id\":" + hidden.postId()
                    + ",\"parentId\":null,\"body\":\"댓글\",\"writerId\":"
                    + MemberPostFixtures.memberIdOf(commenter) + "}"))
                    .get("id")
                    .asLong();
            report(writer, "comment", commentId);
            hideInDb(hidden.postId());
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode row = findings(admin).get(0);
            int status = delete(admin, row).getStatus();

            // Then
            assertThat(List.of(row.get("deletion")
                    .get("locked")
                    .isNull(), status, posts(), count("SELECT count(*) FROM kasl.comment")))
                    .containsExactly(false, 409, 1L, 1L);
        }

        @Test
        @DisplayName("쓴 회원에 근거가 기타인 보류가 걸려 있으면 미리 알리고, 지우면 사유가 보류의 감사 기록에도 남는다")
        void delete_memberOnOtherHold_recordsReasonOnHold() {
            // Given
            createHidden(createMember("super-hold"));
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long memberId = count("SELECT member_id FROM site.member_post");
            assertThat(admin
                    .postJson("/api/admin/retention-holds", "{\"targetType\":\"member\",\"targetId\":" + memberId
                            + ",\"basis\":\"OTHER\",\"reason\":\"분쟁 자료\",\"reference\":\"시험-1\",\"expiresOn\":\""
                            + KstTime.today(clock)
                                    .plusDays(60)
                            + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}")
                    .getStatus()).as("보류 등록")
                    .isEqualTo(201);

            // When
            JsonNode row = findings(admin).get(0);
            int status = delete(admin, row).getStatus();

            // Then
            assertThat(List.of(row.get("deletion")
                    .get("purgeCheck")
                    .asString(), String.valueOf(status), String.valueOf(auditCount("retention.hold.admin-delete"))))
                    .containsExactly("REASON_REQUIRED", "204", "1");
        }

        /** 숨긴 글은 신고도 댓글도 받지 않으므로, 숨기기 전에 받은 것처럼 잠깐 표시를 지운다. */
        private static void unhideInDb(long id) {
            setHiddenInDb(id, false);
        }

        private static void hideInDb(long id) {
            setHiddenInDb(id, true);
        }

        private static void setHiddenInDb(long id, boolean hidden) {
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("UPDATE site.member_post SET exposure_hidden = :hidden WHERE id = :id")
                    .param("hidden", hidden)
                    .param("id", id)
                    .update();
        }
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("주민등록번호로 보이는 값이 든 글은 확인 없이 보내면 422로 경고하고 저장하지 않는다")
        void create_residentNumberUnconfirmed_warnsAndDoesNotSave() {
            // Given
            AdminBrowser member = createMember("warn");

            // When
            MockHttpServletResponse response = write(member, "제 번호는 " + RESIDENT + " 입니다", false);

            // Then
            assertThat(List.of(response.getStatus(), member.json(member.get(BASE))
                    .get("totalItems")
                    .asInt())).containsExactly(422, 0);
        }

        @Test
        @DisplayName("경고를 보고 확인 헤더로 다시 보내면 저장하고 관리자의 노출 점검 목록에 올린다")
        void create_residentNumberConfirmed_savesAndLists() {
            // Given
            AdminBrowser member = createMember("confirm");

            // When
            MockHttpServletResponse response = write(member, "제 번호는 " + RESIDENT + " 입니다", true);

            // Then
            AdminBrowser admin = admins.loginWith("exposure:VIEW");
            JsonNode items = findings(admin);
            assertThat(List.of(response.getStatus(), items.size(), items.get(0)
                    .get("targetType")
                    .asString(),
                    items.get(0)
                            .get("origin")
                            .asString()))
                    .containsExactly(201, 1, MemberPostFeature.TYPE, "WRITE_CONFIRM");
        }

        @Test
        @DisplayName("노출 후보가 없는 글은 확인 없이도 저장한다")
        void create_plainBody_saves() {
            // Given
            AdminBrowser member = createMember("plain");

            // When
            MockHttpServletResponse response = write(member, "토요일 모임은 오후 2시에 시작합니다", false);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        @Test
        @DisplayName("[숨김]한 회원 글은 다른 회원의 목록에 자리만 남고 [숨김 해제]로 다시 보인다")
        void hideAndUnhide_memberPost_togglesVisibility() {
            // Given
            AdminBrowser member = createMember("hide");
            AdminBrowser other = createMember("hide-other");
            write(member, "제 번호는 " + RESIDENT + " 입니다", true);
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = findings(admin).get(0);
            String path = "/api/admin/exposure/findings/" + row.get("id")
                    .asLong();
            admin.postJson(path + "/hide", "{\"version\":" + row.get("version")
                    .asLong() + "}");
            String whileHidden = firstPlace(other);
            JsonNode hidden = findings(admin).get(0);

            // When
            admin.postJson(path + "/unhide", "{\"version\":" + hidden.get("version")
                    .asLong() + "}");

            // Then
            assertThat(List.of(whileHidden, firstPlace(other))).containsExactly("제목 없음 HIDDEN", "모임 명단 조치 없음");
        }

        /** 목록 첫 줄의 제목과 조치. */
        private static String firstPlace(AdminBrowser reader) {
            JsonNode item = reader.json(reader.get(BASE))
                    .get("items")
                    .get(0);
            return item.get("title")
                    .asString("제목 없음") + " "
                    + item.get("measure")
                            .asString("조치 없음");
        }

        @Test
        @DisplayName("밤마다의 점검은 저장 때 검사를 거치지 않은 회원 글(검사 전에 쓴 글)도 찾아 목록에 올린다")
        void scan_uncheckedMemberPost_isListed() {
            // Given
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("""
                            INSERT INTO site.member_post (title, body, html_sanitizer_version, created_at)
                            VALUES ('옛 글', :body, 1, now())
                            """)
                    .param("body", "연락처 대신 " + RESIDENT)
                    .update();

            // When
            exposures.scan();

            // Then
            JsonNode items = findings(admins.loginWith("exposure:VIEW"));
            assertThat(List.of(items.size(), items.get(0)
                    .get("targetType")
                    .asString(),
                    items.get(0)
                            .get("hideable")
                            .asBoolean()))
                    .containsExactly(1, MemberPostFeature.TYPE, true);
        }
    }
}
