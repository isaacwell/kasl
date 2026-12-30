package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.internal.LocalFileStore;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.review.internal.AccessAnomalyQueries;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.testapp.TestForms;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 법적 보류: 최고관리자가 재인증 뒤 등록·연장·해제하고 모두 감사 로그에 남는다. 보류가 살아 있는 동안 휴지통의 영구 삭제와 폼 제출의 야간 파기가 그 대상을 건너뛰고, 해제하거나 만료되면 다음 실행이
 * 지운다. 만료 7일 전부터 점검 알림과 운영 알림 메일로 알린다. 메일은 테스트용 발송기가 받는다(실제로 보내지 않는다).
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients="
        + RetentionHoldsTest.OPS_EMAIL)
class RetentionHoldsTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

    private static final String BASE = "/api/admin/retention-holds";

    private static final String ARTICLE = TestContentFeatures.ARTICLE;

    /** 영장·법원 명령과 법령상 보존 의무에서 꼭 받는, 수사기관과 맞춘 것. */
    private static final String INVESTIGATION = "\"scope\":\"게시글과 작성 기록\",\"accessHandling\":\"수사관에게 먼저 연락\","
            + "\"noticePlan\":\"수사 종결 뒤\",\"releaseContactRequested\":true";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private ContentPurges purges;

    @Autowired
    private TestArticles articles;

    @Autowired
    private FormSubmissionService submissions;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MessageSource messages;

    @Autowired
    private TypeNames typeNames;

    @Autowired
    private AccessAnomalyQueries destructionQueries;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FileStore fileStore;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    /** 재인증까지 마친 최고관리자. 시계를 돌린 뒤에는 새로 로그인한다(세션과 재인증이 만료된다). */
    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    private static String createBody(String type, long id, LocalDate expiresOn) {
        return createBody(type, id, expiresOn, "OTHER");
    }

    /**
     * 근거마다 꼭 받는 것을 넣은 등록 요청. 기타: 사유 유형. 영장·법원 명령: 비밀유지 요청과 수사기관과 맞춘 것. 법령상 보존 의무: 수사기관과 맞춘 것과 본인에게 드러낼지, 그 까닭.
     */
    private static String createBody(String type, long id, LocalDate expiresOn, String basis) {
        String investigation = INVESTIGATION;
        String legal = switch (basis) {
            case "OTHER" -> "\"reasonType\":\"INVESTIGATION\"";
            case "COURT_ORDER" -> "\"secrecy\":true," + investigation;
            default -> investigation + ",\"disclosure\":\"HIDE_WHILE_HELD\",\"choiceReason\":\"수사기관이 비밀유지를 요청함\"";
        };
        return "{\"targetType\":\"" + type + "\",\"targetId\":" + id
                + ",\"basis\":\"" + basis + "\",\"reason\":\"보전 요청 공문에 따른 보류\","
                + "\"reference\":\"시험-2026-0199\",\"expiresOn\":\"" + expiresOn + "\"," + legal + "}";
    }

    /** 비밀유지 요청이 없는 영장 보류를 등록하고 그 id를 돌려준다. */
    private long createOpenCourtOrderHold(long id, boolean permitted) {
        AdminBrowser admin = createSuperAdmin();
        MockHttpServletResponse response = admin.postJson(BASE, "{\"targetType\":\"" + ARTICLE + "\",\"targetId\":"
                + id + ",\"basis\":\"COURT_ORDER\",\"reason\":\"압수·수색 영장\",\"issuedOn\":\"" + today()
                        .minusDays(2)
                + "\",\"expiresOn\":\"" + today().plusDays(30) + "\",\"secrecy\":false,\"noticePermitted\":"
                + permitted + "," + INVESTIGATION + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    /** 응답의 상태와 오류 문구(전체 문구와 필드마다의 문구). */
    private String errorKey(MockHttpServletResponse response) {
        JsonNode body = admins.newBrowser()
                .json(response);
        StringBuilder text = new StringBuilder(response.getStatus() + " " + body.path("detail")
                .asString(""));
        for (JsonNode error : body.path("errors")) {
            text.append(" ")
                    .append(error.path("message")
                            .asString(""));
        }
        return text.toString();
    }

    private String message(String key) {
        return messages.getMessage(key, null, Locale.KOREAN);
    }

    /** 보류를 API로 등록하고 그 id를 돌려준다. */
    private long createHold(String type, long id, LocalDate expiresOn) {
        return createHold(type, id, expiresOn, "OTHER");
    }

    private long createHold(String type, long id, LocalDate expiresOn, String basis) {
        AdminBrowser admin = createSuperAdmin();
        MockHttpServletResponse response = admin.postJson(BASE, createBody(type, id, expiresOn, basis));
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private int release(long holdId) {
        AdminBrowser admin = createSuperAdmin();
        long version = TestArticles.db()
                .sql("SELECT version FROM kasl.retention_hold WHERE id = :id")
                .param("id", holdId)
                .query(Long.class)
                .single();
        return admin.postJson(BASE + "/" + holdId + "/release", "{\"reason\":\"요청 기관의 종결 통보\",\"version\":" + version
                + "}")
                .getStatus();
    }

    private long createTrashed(String title) {
        long id = articles.create(title);
        articles.with(id, trash::moveToTrash);
        return id;
    }

    /** 보유 기간이 1년인 문의 폼에 제출 하나를 넣는다. 제출의 id를 돌려준다. */
    private long createSubmission() {
        // 처리방침을 시행하기 전에는 받지 않는다
        admins.enforceRequiredDocuments();
        MockHttpServletResponse response = admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                        "{\"values\":{\"name\":\"김가상\",\"email\":\"visitor@example.com\","
                                + "\"message\":\"견학 일정을 문의합니다.\"},\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}");
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    private static long submissionCount() {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl.form_submission")
                .query(Long.class)
                .single();
    }

    /** 그 보류의 사본마다 첫 칸(제목)의 값. 사본이 없으면 빈 글자다. */
    private String snapshotTitles(long holdId) {
        return holds.snapshots(holdId)
                .stream()
                .map(snapshot -> holds.openSnapshot(holdId, snapshot.id())
                        .fields()
                        .get(0)
                        .value())
                .collect(Collectors.joining(", "));
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private String alertMessage() {
        return alertMessage("retention-hold-expiring");
    }

    /** 그 종류의 점검 알림의 링크와 글. 없으면 빈 글. */
    private String alertMessage(String kind) {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            if (kind.equals(alert.get("kind")
                    .asString())) {
                return alert.get("link")
                        .asString() + " "
                        + alert.get("message")
                                .asString();
            }
        }
        return "";
    }

    private long opsMails() {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .map(MailMessage::subject)
                .filter(subject -> subject.contains("법적 보류의 만료 예정"))
                .count();
    }

    @Nested
    @DisplayName("searchTargets 테스트")
    class SearchTargetsTest {

        private String targets(String type, String query) {
            return BASE + "/targets/" + type + "?q=" + query;
        }

        private List<@Nullable String> personalDataRecords() {
            return TestArticles.db()
                    .sql("SELECT action || '|' || target_type || '|' || coalesce(subject_ref, '') FROM kasl_audit.audit_log"
                            + " WHERE action LIKE 'personal-data.%' ORDER BY id")
                    .query(String.class)
                    .list();
        }

        @Test
        @DisplayName("코어 종류의 찾기 결과는 한국 날짜와 상태의 이름을 칸으로 나눠 준다")
        void searchTargets_coreTypes_giveDateAndStatus() {
            // Given
            TestArticles.db()
                    .sql("""
                            INSERT INTO kasl.privacy_incident (title, kind, known_at, known_how, affected_groups,
                                    sensitive_or_unique, external_intrusion, report_status, status, created_by_name,
                                    created_at)
                            VALUES ('날짜 시험 사고', 'BREACH', '2025-12-31T15:00:00Z', '시험용 경위', '{OTHER}', 'NO', 'NO',
                                    'PENDING', 'OPEN', '시험', '2026-01-01T00:00:00Z')
                            """)
                    .update();
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode found = admin.json(admin.get(targets("privacy-incident", "날짜 시험")));

            // Then
            assertThat(found.at("/items/0/date")
                    .asString() + " "
                    + found.at("/items/0/status")
                            .asString())
                    .isEqualTo("2026-01-01 처리 중");
        }

        @Test
        @DisplayName("콘텐츠 종류는 제목으로 찾아 최근 것부터 돌려주고, 숫자만 적으면 번호로도 찾는다")
        void searchTargets_contentByTitleOrId_returnsMatches() {
            // Given
            long first = articles.create("보전할 여름 행사 안내");
            articles.create("관계없는 글");
            long second = articles.create("여름 행사 후기");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode byTitle = admin.json(admin.get(targets(ARTICLE, "여름 행사")));
            JsonNode byId = admin.json(admin.get(targets(ARTICLE, String.valueOf(first))));

            // Then
            assertThat(List.of(byTitle.get("items")
                    .valueStream()
                    .map(item -> item.get("id") + " " + item.get("label")
                            .asString() + " "
                            + item.get("status")
                                    .asString()
                            + " " + item.get("author") + " " + item.get("date")
                                    .asString()
                                    .matches("20\\d\\d-\\d\\d-\\d\\d"))
                    .toList(), List.of(byId.path("totalItems") + " " + byId.at("/items/0/id")))).containsExactly(
                            List.of(second + " 여름 행사 후기 작성 중 null true", first
                                    + " 보전할 여름 행사 안내 작성 중 null true"),
                            List.of("1 " + first));
        }

        @Test
        @DisplayName("페이지를 옮기면 이어지는 결과와 전체 건수를 주고, 같은 날의 글은 번호가 큰 것부터라 겹치거나 빠지지 않는다")
        void searchTargets_pages_coverEachRowOnce() {
            // Given
            List<Long> ids = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                ids.add(articles.create("페이지 시험 " + i));
            }
            AdminBrowser admin = createSuperAdmin();

            // When
            List<Long> seen = new ArrayList<>();
            List<String> totals = new ArrayList<>();
            for (int page = 1; page <= 4; page++) {
                JsonNode found = admin.json(admin.get(targets(ARTICLE, "페이지 시험") + "&size=2&page=" + page));
                totals.add(found.path("totalItems") + "/" + found.path("totalPages"));
                found.get("items")
                        .forEach(item -> seen.add(item.get("id")
                                .asLong()));
            }

            // Then
            assertThat(seen).containsExactlyElementsOf(ids.reversed());
            assertThat(totals).containsOnly("5/3");
            assertThat(personalDataRecords()).as("보인 페이지마다 열람 기록이 남습니다")
                    .hasSize(4)
                    .contains("personal-data.list|retention-hold|" + ARTICLE + ":" + ids.get(4) + "," + ARTICLE + ":"
                            + ids.get(3));
        }

        @Test
        @DisplayName("한 페이지의 행 수는 100까지다")
        void searchTargets_hugeSize_isCapped() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode found = admin.json(admin.get(targets(ARTICLE, "글") + "&size=100000"));

            // Then
            assertThat(found.path("size")
                    .asInt()).isEqualTo(100);
        }

        @Test
        @DisplayName("검색어의 %와 _는 글자 그대로 찾는다")
        void searchTargets_wildcards_areLiteral() {
            // Given
            long percent = articles.create("할인 50% 안내");
            articles.create("할인 500원 안내");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode byPercent = admin.json(admin.get(targets(ARTICLE, "50%")));
            JsonNode byUnderscore = admin.json(admin.get(targets(ARTICLE, "할인_50")));

            // Then
            assertThat(byPercent.path("totalItems") + " " + byPercent.at("/items/0/id") + " " + byUnderscore.path(
                    "totalItems")).isEqualTo("1 " + percent + " 0");
        }

        @Test
        @DisplayName("번호로 들어온 대상 하나를 다시 보이고 열람 기록을 남긴다. 없는 번호는 404다")
        void target_byId_returnsOne() {
            // Given
            long id = articles.create("상세에서 온 글");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode found = admin.json(admin.get(BASE + "/targets/" + ARTICLE + "/" + id));
            int missing = admin.get(BASE + "/targets/" + ARTICLE + "/999999")
                    .getStatus();

            // Then
            assertThat(found.get("label")
                    .asString() + " " + missing + " " + personalDataRecords()).isEqualTo(
                            "상세에서 온 글 404 [personal-data.view|retention-hold|" + ARTICLE + ":" + id + "]");
        }

        @Test
        @DisplayName("찾은 결과를 보면 대상의 참조와 함께 열람 기록이 남고, 찾은 말은 남지 않는다")
        void searchTargets_recordsPersonalDataListWithoutQuery() {
            // Given
            long id = createSubmission();
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(targets(FormSubmissionService.TARGET, "visitor@example"));

            // Then
            String stored = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE detail::text LIKE '%visitor@%'")
                    .query(Long.class)
                    .single() + "";
            assertThat(List.of(String.valueOf(response.getStatus()), String.join(";", personalDataRecords()),
                    stored)).containsExactly("200", "personal-data.list|retention-hold|form-submission:" + id, "0");
        }

        @Test
        @DisplayName("종류 목록의 모든 종류(접속 로그 말고)는 찾을 수 있다: 번호를 직접 받는 종류가 없다")
        void searchTargets_everyListedType_isSearchable() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode types = admin.json(admin.get(BASE + "/types"));

            // When
            List<String> statuses = new ArrayList<>();
            types.forEach(type -> {
                String name = type.get("type")
                        .asString();
                if (!RetentionHoldOperations.ACCESS_LOG_TYPE.equals(name)) {
                    statuses.add(name + "=" + admin.get(targets(name, "보전"))
                            .getStatus());
                }
            });

            // Then
            assertThat(statuses)
                    .contains(ARTICLE + "=200", FormSubmissionService.TARGET + "=200", "privacy-request=200")
                    .allMatch(status -> status.endsWith("=200"));
        }

        @Test
        @DisplayName("찾는 말이 비었으면 받지 않고, 보류를 걸 수 없는 종류는 404다")
        void searchTargets_blankQueryOrUnknownType_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            int blank = admin.get(targets(ARTICLE, " "))
                    .getStatus();
            int unknown = admin.get(targets("no-such-type", "글"))
                    .getStatus();

            // Then
            assertThat(List.of(blank, unknown)).containsExactly(400, 404);
        }

        @Test
        @DisplayName("재인증하지 않은 최고관리자는 찾을 수 없고 열람 기록도 남지 않는다")
        void searchTargets_withoutReauth_isRejected() {
            // Given
            articles.create("보전할 글");
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(targets(ARTICLE, "보전"));

            // Then
            assertThat(List.of(admin.json(response)
                    .get("code")
                    .asString(), String.valueOf(personalDataRecords().size()))).containsExactly("reauth-required",
                            "0");
        }
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("최고관리자가 재인증 뒤 등록하면 살아 있는 보류가 생기고 감사 로그에 남는다")
        void register_superAdminAfterReauth_createsActiveHoldAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createBody(ARTICLE, 7, today().plusDays(30)));

            // Then
            JsonNode body = admin.json(response);
            assertThat(response.getStatus() + " " + body.get("active")
                    .asBoolean() + " "
                    + body.get("reference")
                            .asString()
                    + " " + holds.holds(ARTICLE, 7) + " " + auditCount("retention.hold.register"))
                    .isEqualTo("201 true 시험-2026-0199 true 1");
        }

        @Test
        @DisplayName("근거를 고르지 않으면 등록할 수 없다")
        void register_withoutBasis_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30)).replace("\"basis\":\"OTHER\",", "");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(response.getStatus() + " " + holds.holds(ARTICLE, 7)).isEqualTo("400 false");
        }

        @Test
        @DisplayName("재인증하지 않은 최고관리자는 등록할 수 없다")
        void register_withoutReauth_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createBody(ARTICLE, 7, today().plusDays(30)));

            // Then
            assertThat(admin.json(response)
                    .get("code")
                    .asString() + " " + holds.holds(ARTICLE, 7)).isEqualTo("reauth-required false");
        }

        @Test
        @DisplayName("최고관리자가 아니면 목록도 볼 수 없다")
        void register_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            int list = admin.get(BASE)
                    .getStatus();
            int register = admin.postJson(BASE, createBody(ARTICLE, 7, today().plusDays(30)))
                    .getStatus();

            // Then
            assertThat(list + " " + register).isEqualTo("403 403");
        }

        @Test
        @DisplayName("자동 삭제 작업이 지키지 않는 종류에는 보류를 걸 수 없다")
        void register_unknownType_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.postJson(BASE, createBody("no-such-type", 7, today().plusDays(30)))
                    .getStatus();

            // Then
            assertThat(status + " " + holds.holds("no-such-type", 7)).isEqualTo("400 false");
        }

        @Test
        @DisplayName("만료일이 없거나 지났거나 1년보다 멀면 등록하지 않는다")
        void register_invalidExpiry_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            int missing = admin
                    .postJson(BASE,
                            "{\"targetType\":\"" + ARTICLE + "\",\"targetId\":7,\"basis\":\"OTHER\",\"reason\":\"시험\"}")
                    .getStatus();
            int past = admin.postJson(BASE, createBody(ARTICLE, 7, today().minusDays(1)))
                    .getStatus();
            int tooFar = admin.postJson(BASE, createBody(ARTICLE, 7, today().plusYears(1)
                    .plusDays(1)))
                    .getStatus();

            // Then
            assertThat(missing + " " + past + " " + tooFar + " " + holds.holds(ARTICLE, 7)).isEqualTo(
                    "400 400 400 false");
        }

        @Test
        @DisplayName("회원이 아닌 대상에는 기간을 둘 수 없다")
        void register_periodOnNonMemberType_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin
                    .postJson(BASE,
                            "{\"targetType\":\"" + ARTICLE + "\",\"targetId\":7,\"basis\":\"OTHER\",\"reason\":\"시험\","
                                    + "\"reasonType\":\"LITIGATION\",\"periodFrom\":\"2026-01-01\",\"expiresOn\":\""
                                    + today().plusDays(30) + "\"}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(400);
        }

        @Test
        @DisplayName("목록은 보류할 수 있는 종류의 표시 이름과 함께 살아 있는 보류를 낸다")
        void register_thenList_showsActiveHoldWithTypeLabel() {
            // Given
            createHold(FormSubmissionService.TARGET, 3, today().plusDays(30));
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode item = admin.json(admin.get(BASE))
                    .get("items")
                    .get(0);

            // Then
            assertThat(item.get("targetTypeLabel")
                    .asString() + " "
                    + item.get("targetId")
                            .asLong()
                    + " " + item.get("active")
                            .asBoolean())
                    .isEqualTo("폼 제출(문의) 3 true");
        }

        @Test
        @DisplayName("보류 하나는 목록의 행과 같은 내용으로 주고, 없는 번호는 404다")
        void retentionHold_existingAndMissing_returnsListRowOrNotFound() {
            // Given
            long id = createHold(FormSubmissionService.TARGET, 3, today().plusDays(30));
            AdminBrowser admin = createSuperAdmin();
            JsonNode row = admin.json(admin.get(BASE))
                    .get("items")
                    .get(0);

            // When
            JsonNode found = admin.json(admin.get(BASE + "/" + id));
            int missing = admin.get(BASE + "/" + (id + 1000))
                    .getStatus();

            // Then
            assertThat(found.equals(row) + " " + missing).isEqualTo("true 404");
        }

        @Test
        @DisplayName("해제한 보류도 번호로 볼 수 있다")
        void retentionHold_released_isStillReturned() {
            // Given
            long id = createHold(FormSubmissionService.TARGET, 3, today().plusDays(30));
            release(id);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + id);

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("active")
                    .asBoolean()).isEqualTo("200 false");
        }

        @Test
        @DisplayName("재인증하지 않았거나 최고관리자가 아니면 보류 하나도 볼 수 없다")
        void retentionHold_withoutReauthOrSuperAdmin_isRejected() {
            // Given
            long id = createHold(FormSubmissionService.TARGET, 3, today().plusDays(30));
            AdminBrowser notReauthenticated = admins.loginAsSuperAdmin();
            AdminBrowser notSuperAdmin = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            String code = notReauthenticated.json(notReauthenticated.get(BASE + "/" + id))
                    .get("code")
                    .asString();
            int forbidden = notSuperAdmin.get(BASE + "/" + id)
                    .getStatus();

            // Then
            assertThat(code + " " + forbidden).isEqualTo("reauth-required 403");
        }

        @Test
        @DisplayName("근거가 기타인데 사유 유형(수사·조사, 소송, 조정·민원, 권리침해 신고)을 고르지 않으면 등록하지 않는다")
        void register_otherWithoutReasonType_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30)).replace(",\"reasonType\":\"INVESTIGATION\"", "");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.reason-type"));
        }

        @Test
        @DisplayName("근거가 기타이면 사유 유형을 남기고, 비밀유지 요청은 받지 않는다")
        void register_otherWithSecrecy_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30)).replace("}", ",\"secrecy\":true}");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.other-extra"));
        }

        @Test
        @DisplayName("영장·법원 명령은 비밀유지 요청이 있는지 골라야 등록한다")
        void register_courtOrderWithoutSecrecy_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30), "COURT_ORDER").replace("\"secrecy\":true,", "");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.secrecy"));
        }

        @Test
        @DisplayName("영장·법원 명령은 영장 번호나 발부일 가운데 하나가 없으면 등록하지 않는다")
        void register_courtOrderWithoutNumberOrIssueDate_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30), "COURT_ORDER").replace(
                    "\"reference\":\"시험-2026-0199\",", "");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.court-order-issued"));
        }

        @Test
        @DisplayName("동의로 받은 항목의 포함 표시는 회원이 아닌 대상에 넣을 수 없다")
        void register_consentItemsOnNonMember_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30), "COURT_ORDER").replace("}",
                    ",\"consentItems\":[\"SENSITIVE\"]}");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.consent-items-not-allowed"));
        }

        @Test
        @DisplayName("법령상 보존 의무는 본인에게 드러낼지를 고르지 않으면 등록하지 않는다(기본값이 없다)")
        void register_statutoryWithoutDisclosure_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30), "STATUTORY").replace(
                    ",\"disclosure\":\"HIDE_WHILE_HELD\"", "");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.disclosure"));
        }

        @Test
        @DisplayName("영장·법원 명령과 법령상 보존 의무는 끝나면 알려 달라고 수사기관에 요청했다고 표시해야 등록한다")
        void register_withoutReleaseContact_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30), "COURT_ORDER").replace(
                    "\"releaseContactRequested\":true", "\"releaseContactRequested\":false");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.release-contact"));
        }

        @Test
        @DisplayName("법령상 보존 의무를 본인에게 알림으로 고르면 비밀유지 요청이 없는 것으로 적고 고른 값과 까닭을 감사 로그에 남긴다")
        void register_statutoryNotify_recordsChoiceAndReason() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, articles.create("보전할 글"), today().plusDays(30), "STATUTORY").replace(
                    "HIDE_WHILE_HELD", "NOTIFY");

            // When
            JsonNode view = admin.json(admin.postJson(BASE, body));

            // Then
            String detail = TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'retention.hold.register'")
                    .query(String.class)
                    .single();
            assertThat(view.get("secrecy")
                    .asBoolean() + " "
                    + view.get("investigation")
                            .get("disclosure")
                            .asString()
                    + " " + detail).contains("false NOTIFY", "\"disclosure\": \"NOTIFY\"",
                            "수사기관이 비밀유지를 요청함");
        }

        @Test
        @DisplayName("접속 로그 보전을 쓰지 않는 사이트에서는 접속 기간을 넣을 수 없고 종류 목록에도 없다")
        void register_logScopeWithoutAccessLog_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String body = createBody(ARTICLE, 7, today().plusDays(30)).replace("}",
                    ",\"logFrom\":\"2026-01-01T00:00:00Z\",\"logTo\":\"2026-01-02T00:00:00Z\"}");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, body);
            String types = admin.json(admin.get(BASE + "/types"))
                    .toString();

            // Then
            assertThat(errorKey(response) + " " + types.contains("access-log")).contains(
                    message("kasl.retention.error.log-not-allowed"), "false");
        }

        @Test
        @DisplayName("비밀유지 요청이 없는 보류에 본인 통지를 적지 않았으면 목록이 표시한다")
        void register_openHoldWithoutNoticeRecord_isFlagged() {
            // Given
            createOpenCourtOrderHold(articles.create("보류할 글"), false);
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode item = admin.json(admin.get(BASE))
                    .get("items")
                    .get(0);

            // Then
            assertThat(item.get("noticeMissing")
                    .asBoolean() + " "
                    + item.get("secrecy")
                            .asBoolean())
                    .isEqualTo("true false");
        }
    }

    @Nested
    @DisplayName("profile 테스트")
    class ProfileTest {

        @Test
        @DisplayName("영리 목적의 운영 주체면 보전요청 경고를 끄고, 기타 근거의 만료일 기본값은 90일 뒤다")
        void profile_commercialOperator_doesNotWarnAndDefaultsOtherToNinetyDays() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(profile.get("operatorKind")
                    .asString() + " "
                    + profile.get("preservationRequestWarning")
                            .asBoolean()
                    + " " + profile.get("otherDefaultExpiresOn")
                            .asString())
                    .isEqualTo("COMMERCIAL false " + today().plusDays(90));
        }
    }

    @Nested
    @DisplayName("notice 테스트")
    class NoticeTest {

        @Test
        @DisplayName("비밀유지 요청이 없는 보류에 수사기관의 답과 통지 기록을 적으면 표시가 풀리고 감사 로그에 남는다")
        void notice_openHold_recordsAndAudits() {
            // Given
            long holdId = createOpenCourtOrderHold(articles.create("보류할 글"), false);
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode view = admin.json(admin.postJson(BASE + "/" + holdId + "/notice",
                    "{\"answer\":\"담당 수사관이 통지해도 된다고 답함\",\"permitted\":true,"
                            + "\"record\":\"본인에게 알리지 않기로 함: 연락처 없음\",\"version\":0}"));

            // Then
            assertThat(view.get("noticeMissing")
                    .asBoolean() + " "
                    + view.get("noticePermitted")
                            .asBoolean()
                    + " " + auditCount("retention.hold.notice-record"))
                    .isEqualTo("false true 1");
        }

        @Test
        @DisplayName("비밀유지 요청이 없는 살아 있는 보류에 통지 기록이 없으면 점검 알림이 뜨고, 통지 기록을 적으면 사라진다")
        void notice_openActiveHold_alertsUntilRecorded() {
            // Given
            long holdId = createOpenCourtOrderHold(articles.create("보류할 글"), false);
            String before = alertMessage("retention-notice-missing");
            AdminBrowser admin = createSuperAdmin();

            // When
            admin.postJson(BASE + "/" + holdId + "/notice",
                    "{\"permitted\":false,\"record\":\"수사기관에 물은 뒤 알리기로 함\",\"version\":0}");

            // Then
            assertThat(List.of(before.startsWith("retention-holds "), before.contains("1건"),
                    alertMessage("retention-notice-missing").isEmpty())).containsExactly(true, true, true);
        }

        @Test
        @DisplayName("비밀유지 요청이 있는 살아 있는 보류는 통지 기록이 없어도 알리지 않는다")
        void notice_secretActiveHold_isNotAlerted() {
            // Given
            createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");

            // When
            String message = alertMessage("retention-notice-missing");

            // Then
            assertThat(message).isEmpty();
        }

        @Test
        @DisplayName("비밀유지 요청이 있는 보류에는 본인 통지를 적을 수 없다")
        void notice_secrecyHold_isConflict() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/notice",
                    "{\"answer\":\"알려도 된다고 함\",\"permitted\":true,\"version\":0}");

            // Then
            assertThat(errorKey(response)).contains("409", message("kasl.retention.error.notice-secrecy"));
        }

        @Test
        @DisplayName("숨김(보전 중만)으로 고른 보류를 해제하면 통지 기록이 없다는 점검 알림이 뜨고, 해제 뒤에 통지 기록을 적으면 사라진다")
        void notice_afterReleaseOfHideWhileHeld_alertsUntilRecorded() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            release(holdId);
            String before = alertMessage("retention-notice-after-end");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode view = admin.json(admin.postJson(BASE + "/" + holdId + "/notice",
                    "{\"permitted\":false,\"record\":\"해제 뒤 메일로 알림\",\"version\":1}"));

            // Then
            assertThat(List.of(before.startsWith("retention-holds "), view.get("noticeExpectedAfterEnd")
                    .asBoolean(),
                    view.get("noticeMissing")
                            .asBoolean(),
                    alertMessage("retention-notice-after-end").isEmpty()))
                    .containsExactly(true, true, false, true);
        }

        @Test
        @DisplayName("비밀유지 요청이 있는 영장 보류는 해제해도 통지 기록을 받지 않고 알림도 없다")
        void notice_afterReleaseOfSecretCourtOrder_isConflict() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");
            release(holdId);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/notice",
                    "{\"permitted\":false,\"record\":\"알림\",\"version\":1}");

            // Then
            assertThat(response.getStatus() + " " + alertMessage("retention-notice-after-end").isEmpty()).isEqualTo(
                    "409 true");
        }

        @Test
        @DisplayName("수사기관이 통지해도 된다고 확인하지 않았으면 통지 메일을 보낼 수 없다")
        void noticeSend_notPermitted_isConflict() {
            // Given
            long holdId = createOpenCourtOrderHold(articles.create("보류할 글"), false);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/notice/send",
                    "{\"version\":0}");

            // Then
            assertThat(errorKey(response) + " " + auditCount("retention.hold.notice-send")).contains("409",
                    message("kasl.retention.error.notice-not-allowed"), " 0");
        }

        @Test
        @DisplayName("받는 사람을 찾는 쪽이 없는 종류(글)에는 통지 단추가 없고 보내면 찾지 못한다")
        void noticeSend_typeWithoutRecipient_isNotFound() {
            // Given
            long holdId = createOpenCourtOrderHold(articles.create("보류할 글"), true);
            AdminBrowser admin = createSuperAdmin();

            // When
            boolean sendable = admin.json(admin.get(BASE))
                    .get("items")
                    .get(0)
                    .get("noticeSendable")
                    .asBoolean();
            int status = admin.postJson(BASE + "/" + holdId + "/notice/send", "{\"version\":0}")
                    .getStatus();

            // Then
            assertThat(sendable + " " + status).isEqualTo("false 404");
        }
    }

    @Nested
    @DisplayName("agency-notice 테스트")
    class AgencyNoticeTest {

        @Test
        @DisplayName("법령상 보존 의무의 보류에 보전조치 결과를 통보한 날과 메모를 적으면 보류에 보이고 감사 로그에는 메모의 글 없이 남는다")
        void agencyNotice_statutoryHold_recordsAndAudits() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode view = admin.json(admin.postJson(BASE + "/" + holdId + "/agency-notice",
                    "{\"agencyNotifiedOn\":\"" + today() + "\",\"agencyNote\":\"요청 공문의 담당 부서에 회신 공문으로 통보\","
                            + "\"version\":0}"));

            // Then
            String noteRecorded = TestArticles.db()
                    .sql("SELECT detail ->> 'note_recorded' FROM kasl_audit.audit_log"
                            + " WHERE action = 'retention.hold.agency-notice'")
                    .query(String.class)
                    .single();
            String detail = TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'retention.hold.agency-notice'")
                    .query(String.class)
                    .single();
            assertThat(List.of(view.get("agencyNotifiedOn")
                    .asString(),
                    view.get("agencyNoticeNote")
                            .asString(),
                    String.valueOf(view.get("version")
                            .asLong()),
                    noteRecorded,
                    String.valueOf(detail.contains("회신 공문"))))
                    .containsExactly(today().toString(), "요청 공문의 담당 부서에 회신 공문으로 통보", "1", "true", "false");
        }

        @Test
        @DisplayName("근거가 법령상 보존 의무가 아닌 보류(영장)에는 통보를 적을 수 없다")
        void agencyNotice_courtOrderHold_isConflict() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/agency-notice",
                    "{\"agencyNotifiedOn\":\"" + today() + "\",\"version\":0}");

            // Then
            assertThat(errorKey(response) + " " + auditCount("retention.hold.agency-notice")).contains("409",
                    message("kasl.retention.error.agency-notice-basis"), " 0");
        }

        @Test
        @DisplayName("다른 사람이 먼저 바꾼 보류는 버전이 맞지 않아 통보를 적지 못한다")
        void agencyNotice_staleVersion_isConflict() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.postJson(BASE + "/" + holdId + "/agency-notice", "{\"agencyNotifiedOn\":\"" + today()
                    + "\",\"version\":5}")
                    .getStatus();

            // Then
            assertThat(status + " " + auditCount("retention.hold.agency-notice")).isEqualTo("409 0");
        }

        @Test
        @DisplayName("메모가 500자를 넘으면 받지 않는다")
        void agencyNotice_tooLongNote_isRejected() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.postJson(BASE + "/" + holdId + "/agency-notice", "{\"agencyNotifiedOn\":\"" + today()
                    + "\",\"agencyNote\":\"" + "가".repeat(501) + "\",\"version\":0}")
                    .getStatus();

            // Then
            assertThat(status + " " + auditCount("retention.hold.agency-notice")).isEqualTo("400 0");
        }

        @Test
        @DisplayName("통보한 날이 오늘보다 뒤면 받지 않는다")
        void agencyNotice_futureDate_isRejected() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/agency-notice",
                    "{\"agencyNotifiedOn\":\"" + today().plusDays(1) + "\",\"version\":0}");

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.agency-notified-on"));
        }

        @Test
        @DisplayName("해제한 법령상 보존 의무의 보류에도 지난 통보를 적을 수 있다")
        void agencyNotice_afterRelease_isRecorded() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            release(holdId);
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/agency-notice",
                    "{\"agencyNotifiedOn\":\"" + today() + "\",\"version\":1}");

            // Then
            assertThat(response.getStatus() + " " + auditCount("retention.hold.agency-notice")).isEqualTo("200 1");
        }
    }

    @Nested
    @DisplayName("provision 테스트")
    class ProvisionTest {

        @Test
        @DisplayName("임의제출로 넘긴 기록은 개인정보 보호법 제18조 제2항의 근거(호)가 없으면 제공 대장에 적지 않는다")
        void provision_voluntaryWithoutBasis_isRejected() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/provisions", "{\"providedOn\":\""
                    + today() + "\",\"recipient\":\"가상경찰서 사이버팀\",\"purpose\":\"범죄 수사\","
                    + "\"items\":\"게시글 1건\",\"requestType\":\"VOLUNTARY\",\"visibility\":\"SHOWN\","
                    + "\"choiceReason\":\"요청서에 따름\"}");

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.privacy.error.basisItem"));
        }

        @Test
        @DisplayName("글 같은 콘텐츠 보류에서 넘긴 기록은 글이 정보주체가 아니므로 대상 구역이 없으면 적지 않는다")
        void provision_contentHoldWithoutScopes_isRejected() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/provisions", "{\"providedOn\":\""
                    + today() + "\",\"recipient\":\"가상경찰서 사이버팀\",\"purpose\":\"범죄 수사\","
                    + "\"items\":\"게시글 1건\",\"requestType\":\"WARRANT\",\"visibility\":\"SHOWN\","
                    + "\"choiceReason\":\"비밀유지 요청 없음\"}");

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.privacy.error.scopes"));
        }

        @Test
        @DisplayName("보류 대상을 저절로 앞에 넣어도 대상 구역의 오류는 요청에 적은 구역의 번호로 답한다")
        void provision_scopeErrorWithPrependedSubject_pointsAtRequestIndex() {
            // Given
            long holdId = createHold(FormSubmissionService.TARGET, createSubmission(), today().plusDays(30),
                    "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/provisions", "{\"providedOn\":\""
                    + today() + "\",\"recipient\":\"가상경찰서 사이버팀\",\"purpose\":\"범죄 수사\","
                    + "\"items\":\"문의 1건\",\"requestType\":\"WARRANT\",\"visibility\":\"SHOWN\","
                    + "\"choiceReason\":\"비밀유지 요청 없음\","
                    + "\"scopes\":[{\"method\":\"UNLISTED\",\"description\":\"첨부에 나온 사람\","
                    + "\"sourceLocation\":\"첨부파일\"},{\"description\":\"방법을 고르지 않은 구역\"}]}");

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("400 scopes[1].method");
        }

        @Test
        @DisplayName("열람에서 숨기기로 한 제공 기록은 숨기는 근거와 함께 제공 대장에 적혀 보류에 보이고 감사 로그에 남는다")
        void provision_hiddenWithBasis_recordsAndAudits() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/provisions", "{\"providedOn\":\""
                    + today() + "\",\"recipient\":\"가상경찰서 사이버팀\",\"purpose\":\"범죄 수사\","
                    + "\"items\":\"게시글 1건\",\"requestType\":\"WARRANT\",\"visibility\":\"HIDDEN\","
                    + "\"hiddenBasis\":\"통신비밀보호법 제11조\","
                    + "\"choiceReason\":\"영장에 비밀유지 요청이 있음\","
                    + "\"scopes\":[{\"method\":\"UNLISTED\",\"description\":\"게시글 작성자\","
                    + "\"sourceLocation\":\"게시판 관리 화면\"}]}");

            // Then
            JsonNode provision = admin.json(response)
                    .get("provisions")
                    .get(0);
            assertThat(response.getStatus() + " " + provision.get("visibility")
                    .asString() + " "
                    + provision.get("hiddenBasis")
                            .asString()
                    + " " + auditCount("privacy.provision.register")).isEqualTo("201 HIDDEN 통신비밀보호법 제11조 1");
        }
    }

    @Nested
    @DisplayName("accessResponseNotice 테스트")
    class AccessResponseNoticeTest {

        @Autowired
        private Settings settings;

        @BeforeEach
        @AfterEach
        void clearNotice() {
            settings.reset(RetentionSettings.ACCESS_RESPONSE_NOTICE, SettingChange.withoutReason());
            settings.reset(RetentionSettings.ACCESS_RESPONSE_NOTICE_TEXT, SettingChange.withoutReason());
        }

        @Test
        @DisplayName("안내 문구는 처음에 정하지 않은 상태이고 기본 문구를 보인다")
        void accessResponseNotice_initially_isUndecided() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode view = admin.json(admin.get(BASE + "/access-response-notice"));

            // Then
            assertThat(view.get("choice")
                    .asString() + " "
                    + view.get("text")
                            .asString())
                    .isEqualTo("UNDECIDED " + message(
                            "kasl.retention.access-response-notice.default"));
        }

        @Test
        @DisplayName("누구에게나 보이기로 고르면 사유 없이 고친 글이 저장되고, 감사 로그에 고른 값과 바꾼 사람이 남는다")
        void accessResponseNotice_includeWithoutReason_savesAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode view = admin.json(admin.putJson(BASE + "/access-response-notice",
                    "{\"choice\":\"INCLUDE\",\"text\":\"법률이 제한하는 정보는 포함되지 않을 수 있습니다.\"}"));

            // Then
            List<@Nullable String> audited = TestArticles.db()
                    .sql("SELECT target_id || ' ' || actor_type || ' ' || actor_id || ' ' || (detail ->> 'after')"
                            + " FROM kasl_audit.audit_log WHERE action = 'setting.change' AND actor_id = :admin ORDER BY id")
                    .param("admin", admin.admin()
                            .id())
                    .query(String.class)
                    .list();
            String actor = " ADMIN " + admin.admin()
                    .id() + " ";
            assertThat(view.get("choice")
                    .asString() + " "
                    + view.get("customized")
                            .asBoolean())
                    .isEqualTo("INCLUDE true");
            assertThat(audited).containsExactly("kasl.retention.access-response-notice" + actor + "INCLUDE",
                    "kasl.retention.access-response-notice-text" + actor + "법률이 제한하는 정보는 포함되지 않을 수 있습니다.");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"INCLUDE", "OMIT"})
        @DisplayName("기본 글 그대로 저장하면 고른 값이 저장되고 고친 글이 없는 상태다")
        void accessResponseNotice_defaultText_savesChoice(String choice) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = saveNotice(admin, choice, message(
                    "kasl.retention.access-response-notice.default"));

            // Then
            assertThat(noticeState(response, admin)).isEqualTo("200 " + choice + " false");
        }

        @Test
        @DisplayName("글 없이 저장하면 기본 글을 쓴다")
        void accessResponseNotice_withoutText_usesDefault() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/access-response-notice",
                    "{\"choice\":\"OMIT\"}");

            // Then
            assertThat(noticeState(response, admin)).isEqualTo("200 OMIT false");
        }

        @Test
        @DisplayName("고친 글을 저장한 뒤 기본 글로 되돌려 저장하면 고친 글이 지워진다")
        void accessResponseNotice_backToDefaultText_clearsCustomText() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String customized = noticeState(saveNotice(admin, "INCLUDE", "고친 안내입니다."), admin);

            // When
            MockHttpServletResponse response = saveNotice(admin, "INCLUDE", message(
                    "kasl.retention.access-response-notice.default"));

            // Then
            assertThat(customized + " / " + noticeState(response, admin))
                    .isEqualTo("200 INCLUDE true / 200 INCLUDE false");
        }

        @Test
        @DisplayName("글을 저장하지 못하면 고른 값도 저장하지 않는다")
        void accessResponseNotice_textFails_keepsChoice() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            // 고른 값을 쓴 뒤 글을 쓰다 실패하게 글의 행만 DB가 거절하게 한다
            TestArticles.db()
                    .sql("ALTER TABLE kasl.setting ADD CONSTRAINT test_reject_notice_text"
                            + " CHECK (key <> 'kasl.retention.access-response-notice-text')")
                    .update();

            // When
            int status;
            try {
                status = saveNotice(admin, "INCLUDE", "고친 안내입니다.").getStatus();
            } finally {
                TestArticles.db()
                        .sql("ALTER TABLE kasl.setting DROP CONSTRAINT test_reject_notice_text")
                        .update();
            }

            // Then
            JsonNode view = admin.json(admin.get(BASE + "/access-response-notice"));
            assertThat((status >= 400) + " " + view.get("choice")
                    .asString()).isEqualTo("true UNDECIDED");
        }

        private MockHttpServletResponse saveNotice(AdminBrowser admin, String choice, String text) {
            return admin.putJson(BASE + "/access-response-notice",
                    "{\"choice\":\"" + choice + "\",\"text\":\"" + text + "\"}");
        }

        /** 저장의 상태 코드와 그 뒤에 다시 읽은 값. */
        private String noticeState(MockHttpServletResponse response, AdminBrowser admin) {
            JsonNode view = admin.json(admin.get(BASE + "/access-response-notice"));
            return response.getStatus() + " " + view.get("choice")
                    .asString() + " "
                    + view.get("customized")
                            .asBoolean();
        }

        @Test
        @DisplayName("정하지 않음으로는 되돌릴 수 없다")
        void accessResponseNotice_undecided_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/access-response-notice",
                    "{\"choice\":\"UNDECIDED\"}");

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.access-response-choice"));
        }
    }

    @Nested
    @DisplayName("accessRequest 테스트")
    class AccessRequestTest {

        @Test
        @DisplayName("본인의 열람 요구를 받은 날을 적으면 정보주체 요구 기록에 적혀 그날부터 10일 뒤를 기한으로 보이고 감사 로그에 남는다")
        void accessRequest_recorded_showsTenDayDeadline() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();
            LocalDate received = today().minusDays(1);

            // When
            JsonNode view = admin.json(admin.postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\""
                    + received + "\",\"note\":\"보전 범위 밖은 보여 줌\"}"));

            // Then
            assertThat(view.get("accessRequests")
                    .get(0)
                    .get("deadline")
                    .asString() + " " + auditCount("privacy.request.register")).isEqualTo(received.plusDays(10)
                            + " 1");
        }

        @Test
        @DisplayName("보류에 이어진 요구를 요구 기록 담당자가 고치면 409와 code super-admin-required를 받고, 문구는 보류를 드러내지 않는다")
        void accessRequest_linkedRequest_needsSuperAdmin() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser superAdmin = createSuperAdmin();
            JsonNode view = superAdmin.json(superAdmin.postJson(BASE + "/" + holdId
                    + "/access-request", "{\"requestedOn\":\"" + today().minusDays(1) + "\",\"channel\":\"EMAIL\"}"));
            long requestId = view.get("accessRequests")
                    .get(0)
                    .get("id")
                    .asLong();
            AdminBrowser staff = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE");

            // When
            MockHttpServletResponse response = staff.postJson("/api/admin/privacy-requests/" + requestId
                    + "/decision", "{\"identityCheck\":\"회신 메일로 확인\",\"outcome\":\"DONE\",\"version\":0}");
            JsonNode problem = staff.json(response);

            // Then
            assertThat(response.getStatus() + " " + problem.path("code")
                    .asString() + " "
                    + problem.path("detail")
                            .asString()
                            .contains("보류"))
                    .isEqualTo("409 super-admin-required false");
        }

        /** 글의 보류에서 열람 요구를 적고 그 요구의 id를 돌려준다. */
        private long createLinkedRequest(AdminBrowser admin, long articleId) {
            long holdId = createHold(ARTICLE, articleId, today().plusDays(30), "STATUTORY");
            return admin.json(admin.postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\"" + today()
                    + "\",\"channel\":\"EMAIL\",\"note\":\"보전 범위 확인\"}"))
                    .get("accessRequests")
                    .get(0)
                    .get("id")
                    .asLong();
        }

        /** 접수 내용 수정 화면이 보내는 본문. */
        private String createEdit(String subjectRefs) {
            return "{\"receivedOn\":\"" + today() + "\",\"channel\":\"EMAIL\",\"kinds\":[\"ACCESS\"],"
                    + "\"relation\":\"SELF\",\"requestDetail\":\"고친 요구 내용\",\"memberId\":null,\"subjectRefs\":["
                    + subjectRefs + "],\"version\":0}";
        }

        @Test
        @DisplayName("글의 보류에서 만든 요구는 화면이 보인 대상을 그대로 보내면 접수 내용이 고쳐지고 대상 기록이 남는다")
        void accessRequest_editWithHeldTarget_savesAndKeepsTarget() {
            // Given
            long articleId = articles.create("보류할 글");
            AdminBrowser admin = createSuperAdmin();
            long requestId = createLinkedRequest(admin, articleId);

            // When
            MockHttpServletResponse response = admin.putJson("/api/admin/privacy-requests/" + requestId, createEdit(
                    "\"" + ARTICLE + ":" + articleId + "\""));

            // Then
            JsonNode saved = admin.json(response);
            assertThat(response.getStatus() + " " + saved.path("requestDetail")
                    .asString() + " "
                    + saved.path("subject")
                            .asString())
                    .isEqualTo("200 고친 요구 내용 " + ARTICLE + ":" + articleId);
        }

        @Test
        @DisplayName("관리자가 고른 대상에서 보류의 대상을 빼고 저장하면 그 대상이 다시 나타나지 않는다")
        void accessRequest_editWithoutHeldTarget_removesTarget() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long requestId = createLinkedRequest(admin, articles.create("보류할 글"));

            // When
            MockHttpServletResponse response = admin.putJson("/api/admin/privacy-requests/" + requestId, createEdit(
                    ""));

            // Then
            JsonNode saved = admin.json(response);
            assertThat(response.getStatus() + " " + saved.path("subject")
                    .isNull() + " "
                    + saved.path("subjectRefs")
                            .size())
                    .isEqualTo("200 true 0");
        }

        @Test
        @DisplayName("보류에서 만든 요구라도 대상이 아니던 글을 새로 더하면 받지 않는다")
        void accessRequest_editWithNewContent_isRejected() {
            // Given
            long articleId = articles.create("보류할 글");
            AdminBrowser admin = createSuperAdmin();
            long requestId = createLinkedRequest(admin, articleId);

            // When
            MockHttpServletResponse response = admin.putJson("/api/admin/privacy-requests/" + requestId, createEdit(
                    "\"" + ARTICLE + ":" + articleId + "\",\"" + ARTICLE + ":" + articles.create("다른 글") + "\""));

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.privacy.error.subject-type"));
        }

        @Test
        @DisplayName("보류한 글을 대상으로 한 요구의 이름은 종류의 이름과 번호로 보이고 파기된 것으로 보이지 않는다")
        void accessRequest_describeHeldTarget_showsTypeNameAndId() {
            // Given
            long articleId = articles.create("보류할 글");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson("/api/admin/data-subjects/describe",
                    "{\"context\":\"privacy-requests\",\"refs\":[\"" + ARTICLE + ":" + articleId + "\"]}");

            // Then
            JsonNode described = admin.json(response);
            assertThat(response.getStatus() + " " + described.path("missing")
                    .size() + " "
                    + described.at("/items/0/label")
                            .asString())
                    .isEqualTo("200 0 " + typeNames.name(ARTICLE) + " " + articleId + "번");
        }

        @Test
        @DisplayName("답하지 않은 열람 요구의 기한이 3일 안으로 다가오면 대시보드 점검 알림에 뜨고 답한 날을 적으면 사라진다")
        void accessRequest_nearDeadline_showsAlertUntilAnswered() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();
            LocalDate received = today().minusDays(8);
            admin.postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\"" + received + "\"}");
            String before = alertMessage("privacy-request-due");

            // When
            MockHttpServletResponse answered = createSuperAdmin().postJson(BASE + "/" + holdId + "/access-request",
                    "{\"requestedOn\":\"" + received + "\",\"answeredOn\":\"" + today() + "\"}");

            // Then
            assertThat(
                    List.of(before.startsWith("privacy-requests ")
                            && before.contains(KstTime.formatDate(received.plusDays(
                                    10), Locale.KOREAN)),
                            answered.getStatus() == 200, alertMessage("privacy-request-due")
                                    .isEmpty()))
                    .containsExactly(true, true, true);
        }

        @Test
        @DisplayName("해제한 보류에서도 보류 중에 받은 열람 요구의 기한이 지나면 알리고, 해제 뒤에도 답한 날을 적을 수 있다")
        void accessRequest_overdueAfterRelease_alertsAndAcceptsAnswer() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            LocalDate received = today().minusDays(12);
            createSuperAdmin().postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\"" + received
                    + "\"}");
            release(holdId);
            String overdue = alertMessage("privacy-request-due");

            // When
            int status = createSuperAdmin().postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\""
                    + received + "\",\"answeredOn\":\"" + today() + "\"}")
                    .getStatus();

            // Then
            assertThat(List.of(overdue.contains("지난 정보주체 요구가 1건"), status == 200, alertMessage(
                    "privacy-request-due").isEmpty())).containsExactly(true, true, true);
        }

        @Test
        @DisplayName("답한 날은 받은 날보다 앞설 수 없다")
        void accessRequest_answeredBeforeReceived_isRejected() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/access-request",
                    "{\"requestedOn\":\"" + today() + "\",\"answeredOn\":\"" + today().minusDays(1)
                            + "\"}");

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.access-answered"));
        }

        @Test
        @DisplayName("열람 요구를 받은 날은 앞날일 수 없다")
        void accessRequest_futureDate_isRejected() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(30), "STATUTORY");
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/access-request",
                    "{\"requestedOn\":\"" + today().plusDays(1) + "\"}");

            // Then
            assertThat(errorKey(response)).contains("400", message("kasl.retention.error.access-future"));
        }
    }

    @Nested
    @DisplayName("extend 테스트")
    class ExtendTest {

        @Test
        @DisplayName("만료일을 늘리면 그날까지 보류가 이어지고 감사 로그에 남는다")
        void extend_activeHold_movesExpiryAndAudits() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(10));
            AdminBrowser admin = createSuperAdmin();
            LocalDate later = today().plusDays(90);

            // When
            int status = admin.postJson(BASE + "/" + holdId + "/extend", "{\"expiresOn\":\"" + later
                    + "\",\"reason\":\"수사가 이어짐\",\"version\":0}")
                    .getStatus();
            clock.advance(Duration.ofDays(60));

            // Then
            assertThat(status + " " + holds.holds(ARTICLE, 7) + " " + auditCount("retention.hold.extend")).isEqualTo(
                    "200 true 1");
        }

        @Test
        @DisplayName("다른 사람이 먼저 바꾼 보류는 버전이 맞지 않아 바꾸지 못한다")
        void extend_staleVersion_isConflict() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(10));
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.postJson(BASE + "/" + holdId + "/extend", "{\"expiresOn\":\"" + today().plusDays(20)
                    + "\",\"reason\":\"시험\",\"version\":5}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(409);
        }

        @Test
        @DisplayName("만료된 기타 근거의 보류는 연장해 다시 살릴 수 있다")
        void extend_expiredOtherHold_revives() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(1));
            clock.advance(Duration.ofDays(3));
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.postJson(BASE + "/" + holdId + "/extend", "{\"expiresOn\":\"" + today().plusDays(30)
                    + "\",\"reason\":\"조사가 다시 열림\",\"version\":0}")
                    .getStatus();

            // Then
            assertThat(status + " " + holds.holds(ARTICLE, 7)).isEqualTo("200 true");
        }

        @Test
        @DisplayName("만료된 영장 보류는 연장으로 되살리지 못하고(사본을 파기했다) 새로 등록해야 한다")
        void extend_expiredCourtOrderHold_isConflict() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("만료된 영장의 글"), today().plusDays(1), "COURT_ORDER");
            clock.advance(Duration.ofDays(3));
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + holdId + "/extend", "{\"expiresOn\":\""
                    + today().plusDays(30) + "\",\"reason\":\"수사가 이어짐\",\"version\":0}");

            // Then
            assertThat(errorKey(response)).contains("409", message("kasl.retention.error.expired-snapshot"));
        }
    }

    @Nested
    @DisplayName("보류 시점 사본 테스트")
    class SnapshotTest {

        @Test
        @DisplayName("영장 보류를 등록하면 글의 그때 제목과 행이 사본에 남고, 등록 감사 기록에 종류별 건수가 남는다")
        void register_courtOrder_capturesSnapshotAndAuditsCounts() {
            // Given
            long id = articles.create("영장이 가리킨 글");

            // When
            long holdId = createHold(ARTICLE, id, today().plusDays(30), "COURT_ORDER");

            // Then
            List<RetainedSnapshot> snapshots = holds.snapshots(holdId);
            List<RetainedField> fields = holds.openSnapshot(holdId, snapshots.get(0)
                    .id())
                    .fields();
            String detail = TestArticles.db()
                    .sql("SELECT detail ->> 'snapshots' FROM kasl_audit.audit_log WHERE action = 'retention.hold.register'")
                    .query(String.class)
                    .single();
            assertThat(fields).extracting(RetainedField::labelKey)
                    .containsExactly("kasl.retention.field.title", "kasl.retention.field.record");
            assertThat(fields.get(0)
                    .value() + " / " + detail + " / " + auditCount("retention.hold.view-snapshot"))
                    .isEqualTo("영장이 가리킨 글 / {\"" + ARTICLE + "\": 1} / 1");
        }

        @Test
        @DisplayName("근거가 기타인 보류는 대상이 없어도 등록되고 사본을 뜨지 않는다")
        void register_otherBasis_noSnapshot() {
            // When
            long holdId = createHold(ARTICLE, 7, today().plusDays(30));

            // Then
            assertThat(holds.snapshots(holdId)).isEmpty();
        }

        @Test
        @DisplayName("없는 글에 영장 보류를 걸면 400이고 보류를 만들지 않는다")
        void register_courtOrderMissingTarget_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createBody(ARTICLE, 7, today().plusDays(30),
                    "COURT_ORDER"));

            // Then
            assertThat(errorKey(response) + " " + holds.count(true)).contains("400", message(
                    "kasl.retention.error.target-not-found"))
                    .endsWith(" 0");
        }

        @Test
        @DisplayName("첨부의 원본을 읽지 못하면 보류 등록 전체가 되돌려지고 암호문도 남지 않는다")
        void register_unreadableFile_rollsBack() throws IOException {
            // Given
            long id = articles.create("첨부가 사라진 글");
            StoredFile file = testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            fileStore.delete(file.storageKey());
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, createBody(ARTICLE, id, today().plusDays(30),
                    "COURT_ORDER"));

            // Then
            long rows = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl_retained.hold_snapshot")
                    .query(Long.class)
                    .single();
            assertThat(response.getStatus() + " " + holds.count(true) + " " + rows + " " + vaultFileCount())
                    .isEqualTo("500 0 0 0");
        }

        @Test
        @DisplayName("보류가 만료되면 매시 작업이 사본과 암호문을 지우고 시스템 행위자로 파기 기록을 남긴다")
        void destroyEndedSnapshots_expiredHold_destroysAndAudits() throws IOException {
            // Given
            long id = articles.create("만료될 보류의 글");
            testFiles.uploadAndLink(Owner.of(ARTICLE, id), "attachment");
            long holdId = createHold(ARTICLE, id, today().plusDays(1), "COURT_ORDER");
            long active = holds.destroyEndedSnapshots();
            int filesBefore = vaultFileCount();
            clock.advance(Duration.ofDays(3));

            // When
            int destroyed = holds.destroyEndedSnapshots();

            // Then
            String audit = TestArticles.db()
                    .sql("""
                            SELECT actor_type || ' ' || (detail ->> 'reason') || ' ' || (detail ->> 'count') || ' '
                                   || (detail ->> 'files_destroyed') || ' ' || (detail ->> 'files_missing')
                              FROM kasl_audit.audit_log WHERE action = 'retention.hold.snapshot-destroy'
                            """)
                    .query(String.class)
                    .single();
            assertThat(active + " " + filesBefore + " " + destroyed + " " + holds.snapshots(holdId)
                    .size() + " " + vaultFileCount() + " " + audit)
                    .isEqualTo("0 1 1 0 0 SYSTEM snapshot-expired 1 1 0");
        }

        @Test
        @DisplayName("같은 글에 걸린 두 보류는 사본을 따로 갖고, 하나를 해제해도 다른 보류의 사본은 남는다")
        void release_oneOfTwoHolds_keepsOtherSnapshot() {
            // Given
            long id = articles.create("두 번 보류된 글");
            long first = createHold(ARTICLE, id, today().plusDays(30), "COURT_ORDER");
            long second = createHold(ARTICLE, id, today().plusDays(30), "STATUTORY");

            // When
            release(first);

            // Then
            assertThat(holds.snapshots(first)
                    .size() + " "
                    + holds.snapshots(second)
                            .size())
                    .isEqualTo("0 1");
        }

        private int vaultFileCount() throws IOException {
            Path directory = ((LocalFileStore) fileStore).root()
                    .resolve(LocalFileStore.VAULT_DIRECTORY);
            if (!Files.isDirectory(directory)) {
                return 0;
            }
            try (Stream<Path> entries = Files.list(directory)) {
                return (int) entries.filter(path -> path.getFileName()
                        .toString()
                        .endsWith(".kv"))
                        .count();
            }
        }
    }

    @Nested
    @DisplayName("purgeEnded 테스트")
    class PurgeEndedTest {

        private String notice(long holdId, String record, long version) {
            AdminBrowser admin = createSuperAdmin();
            return String.valueOf(admin.postJson(BASE + "/" + holdId + "/notice",
                    "{\"permitted\":true,\"answer\":\"종결 뒤 알려도 된다고 함\",\"record\":\"" + record + "\",\"version\":"
                            + version + "}")
                    .getStatus());
        }

        private String afterDays(long holdId, int days) {
            clock.advance(Duration.ofDays(days));
            holds.purgeEnded();
            return holds.find(holdId)
                    .isPresent() ? "남음" : "삭제";
        }

        @Test
        @DisplayName("해제한 보류의 기록은 6일째에는 남고 8일째 실행에서 지워지며 시스템 행위자의 파기 기록이 한 건 남는다")
        void purgeEnded_releasedHold_deletesAfterSevenDays() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(60));
            release(holdId);

            // When
            List<String> states = List.of(afterDays(holdId, 6), afterDays(holdId, 2));

            // Then
            String audit = TestArticles.db()
                    .sql("""
                            SELECT string_agg(actor_type || ' ' || target_label || ' ' || (detail ->> 'reason') || ' '
                                   || (detail ->> 'basis') || ' ' || (detail ->> 'reference'), '|')
                              FROM kasl_audit.audit_log WHERE action = 'retention.hold.purge'
                            """)
                    .query(String.class)
                    .single();
            assertThat(states + " " + audit).isEqualTo("[남음, 삭제] SYSTEM " + ARTICLE
                    + ":7 hold-record-released OTHER 시험-2026-0199");
        }

        @Test
        @DisplayName("만료된 보류는 만료일 다음 날부터 7일 뒤에 지우고 살아 있는 보류는 지우지 않는다")
        void purgeEnded_expiredHold_countsFromDayAfterExpiry() {
            // Given
            long expiring = createHold(ARTICLE, 7, today().plusDays(1));
            long active = createHold(ARTICLE, 8, today().plusDays(60));

            // When
            List<String> states = List.of(afterDays(expiring, 8), afterDays(expiring, 2), afterDays(active, 0));

            // Then
            assertThat(states).containsExactly("남음", "삭제", "남음");
        }

        @Test
        @DisplayName("본인에게 알리기로 정한 보류는 통지 기록이 없으면 계속 남고, 30일 뒤에 적으면 그때부터 7일이 지나 지워진다")
        void purgeEnded_noticeMissing_keepsUntilRecordedAndSevenDays() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(60), "STATUTORY");
            release(holdId);
            String before = afterDays(holdId, 30);

            // When
            String recorded = notice(holdId, "해제 뒤 메일로 알림", 1);
            List<String> after = List.of(afterDays(holdId, 6), afterDays(holdId, 2));

            // Then
            assertThat(before + " " + recorded + " " + after).isEqualTo("남음 200 [남음, 삭제]");
        }

        @Test
        @DisplayName("지울 때 행에만 있던 수사기관의 답·통지 기록·통보 메모를 감사 로그의 마감 기록 한 건으로 옮긴다")
        void purgeEnded_statutoryHold_movesNotesIntoAudit() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(60), "STATUTORY");
            createSuperAdmin().postJson(BASE + "/" + holdId + "/agency-notice", "{\"agencyNotifiedOn\":\"" + today()
                    + "\",\"agencyNote\":\"회신 공문으로 통보\",\"version\":0}");
            release(holdId);
            notice(holdId, "해제 뒤 메일로 알림", 2);

            // When
            afterDays(holdId, 8);

            // Then
            String detail = TestArticles.db()
                    .sql("""
                            SELECT (detail ->> 'notice_permitted') || '|' || (detail ->> 'notice_answer') || '|'
                                   || (detail ->> 'notice_record') || '|' || (detail ->> 'agency_notified_on') || '|'
                                   || (detail ->> 'agency_notice_note')
                              FROM kasl_audit.audit_log WHERE action = 'retention.hold.purge' AND target_id = :id
                            """)
                    .param("id", String.valueOf(holdId))
                    .query(String.class)
                    .single();
            assertThat(detail).isEqualTo("true|종결 뒤 알려도 된다고 함|해제 뒤 메일로 알림|2026-01-01|회신 공문으로 통보");
        }

        @Test
        @DisplayName("답하지 않은 열람 요구가 이어져 있으면 남고, 종결하면 지워지며 요구의 연결만 비워진다")
        void purgeEnded_openAccessRequest_keepsUntilClosed() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(60));
            LocalDate received = today();
            createSuperAdmin().postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\"" + received
                    + "\",\"channel\":\"EMAIL\"}");
            release(holdId);
            String open = afterDays(holdId, 8);
            createSuperAdmin().postJson(BASE + "/" + holdId + "/access-request", "{\"requestedOn\":\"" + received
                    + "\",\"answeredOn\":\"" + today() + "\"}");

            // When
            String closed = afterDays(holdId, 0);

            // Then
            String link = TestArticles.db()
                    .sql("SELECT count(*) || ' ' || count(hold_id) FROM kasl.privacy_request")
                    .query(String.class)
                    .single();
            assertThat(open + " " + closed + " " + link).isEqualTo("남음 삭제 1 0");
        }

        @Test
        @DisplayName("보류를 지워도 수사기관에 제공한 자료의 대장은 남고 보류와의 연결만 비워진다")
        void purgeEnded_provision_keepsLedgerRow() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(60));
            createSuperAdmin().postJson(BASE + "/" + holdId + "/provisions", "{\"providedOn\":\"" + today()
                    + "\",\"recipient\":\"가상경찰서 사이버팀\",\"purpose\":\"범죄 수사\",\"items\":\"게시글\","
                    + "\"requestType\":\"WARRANT\",\"visibility\":\"SHOWN\",\"choiceReason\":\"비밀유지 요청 없음\","
                    + "\"scopes\":[{\"method\":\"UNLISTED\",\"description\":\"게시글 작성자\","
                    + "\"sourceLocation\":\"게시판 관리 화면\"}]}");
            release(holdId);

            // When
            String state = afterDays(holdId, 8);

            // Then
            String ledger = TestArticles.db()
                    .sql("SELECT count(*) || ' ' || count(hold_id) FROM kasl.privacy_provision")
                    .query(String.class)
                    .single();
            assertThat(state + " " + ledger).isEqualTo("삭제 1 0");
        }

        @Test
        @DisplayName("사본이 아직 남아 있는 보류는 지우지 않고, 사본을 지운 뒤에 지운다")
        void purgeEnded_snapshotLeft_waitsForDestruction() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(1), "COURT_ORDER");
            String withSnapshot = afterDays(holdId, 20);

            // When
            holds.destroyEndedSnapshots();
            String afterDestruction = afterDays(holdId, 0);

            // Then
            assertThat(withSnapshot + " " + afterDestruction).isEqualTo("남음 삭제");
        }

        @Test
        @DisplayName("매시 작업을 여러 번 돌려도 끝난 보류의 마지막 수정 시각은 그대로라 삭제가 밀리지 않는다")
        void purgeEnded_scheduledJobs_doNotTouchUpdatedAt() {
            // Given
            long holdId = createHold(ARTICLE, articles.create("보류할 글"), today().plusDays(1), "COURT_ORDER");
            String sql = "SELECT updated_at::text FROM kasl.retention_hold WHERE id = " + holdId;
            String before = TestArticles.db()
                    .sql(sql)
                    .query(String.class)
                    .single();
            clock.advance(Duration.ofDays(3));

            // When
            for (int run = 0; run < 3; run++) {
                holds.destroyEndedSnapshots();
                holds.purgeEnded();
                holds.alert();
                holds.writeAccessLogRequests();
            }

            // Then
            assertThat(TestArticles.db()
                    .sql(sql)
                    .query(String.class)
                    .single()).isEqualTo(before);
        }
    }

    @Nested
    @DisplayName("release 테스트")
    class ReleaseTest {

        @Test
        @DisplayName("해제하면 보류가 끝나고 감사 로그에 남으며 다시 해제할 수 없다")
        void release_activeHold_endsHoldAndAudits() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(30));

            // When
            int first = release(holdId);
            int second = release(holdId);

            // Then
            assertThat(first + " " + second + " " + holds.holds(ARTICLE, 7) + " " + auditCount(
                    "retention.hold.release")).isEqualTo("200 409 false 1");
        }

        @Test
        @DisplayName("영장 보류가 걸린 휴지통 글은 보관 기간이 지나 평소대로 지워지고, 보류를 해제하면 사본의 파기가 파기 기록에 한 번 담긴다")
        void release_courtOrderAfterTrashExpiry_countsSnapshotDestructionOnce() {
            // Given
            long id = createTrashed("보류 중에 지워질 글");
            long holdId = createHold(ARTICLE, id, today().plusDays(90), "COURT_ORDER");
            clock.advance(Duration.ofDays(31));
            trash.purgeExpired();
            String beforeRelease = TestArticles.statusInDb(id) + " " + snapshotTitles(holdId);

            // When
            release(holdId);

            // Then
            List<String> register = destructionQueries
                    .destructions(Instant.EPOCH, Instant.parse("2999-01-01T00:00:00Z"))
                    .stream()
                    .map(entry -> entry.action() + " " + entry.count() + " " + entry.basis())
                    .toList();
            assertThat(beforeRelease + " / " + String.join(", ", register) + " / " + holds.snapshots(holdId)
                    .size())
                    .isEqualTo("null 보류 중에 지워질 글 / content.purge 1 expired, "
                            + "retention.hold.snapshot-destroy 1 snapshot-released / 0");
        }

        @Test
        @DisplayName("등록하고 해제한 사람은 로그인 아이디가 아니라 그때의 관리자 표시 이름으로 남는다")
        void release_admin_recordsDisplayName() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long holdId = admin.json(admin.postJson(BASE, createBody(ARTICLE, 7, today().plusDays(30))))
                    .get("id")
                    .asLong();
            String displayName = "테스트 " + admin.admin()
                    .username();

            // When
            JsonNode view = admin.json(admin.postJson(BASE + "/" + holdId + "/release",
                    "{\"reason\":\"요청 기관의 종결 통보\",\"version\":0}"));

            // Then
            assertThat(List.of(view.get("createdByName")
                    .asString(),
                    view.get("releasedByName")
                            .asString()))
                    .containsExactly(displayName, displayName);
        }
    }

    @Nested
    @DisplayName("holdsPurge 테스트")
    class HoldsPurgeTest {

        @Test
        @DisplayName("보류가 걸린 휴지통 글은 보관 기간이 지나도 지워지지 않고 해제하면 다음 실행이 지운다")
        void holdsPurge_trashedPostUnderHold_survivesUntilReleased() {
            // Given
            long id = createTrashed("보전할 글");
            long holdId = createHold(ARTICLE, id, today().plusDays(90));
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();
            String held = TestArticles.statusInDb(id);
            release(holdId);
            purges.releaseSettled();

            // Then
            assertThat(held + " " + TestArticles.statusInDb(id)).isEqualTo("DRAFT null");
        }

        @Test
        @DisplayName("영구 삭제를 요청해 남겨 둔 글은 백업에서 복원해 휴지통의 보관 기간을 새로 재도, 보류를 해제하면 바로 지운다")
        void holdsPurge_retentionRestarted_purgesOnceReleased() {
            // Given
            long id = createTrashed("보전할 글");
            long holdId = createHold(ARTICLE, id, today().plusDays(90));
            clock.advance(Duration.ofDays(31));
            trash.purgeExpired();

            // When
            trash.restartRetention();
            release(holdId);
            purges.releaseSettled();

            // Then
            assertThat(TestArticles.statusInDb(id)).isNull();
        }

        @Test
        @DisplayName("보류가 만료되면 따로 해제하지 않아도 다음 실행이 지운다")
        void holdsPurge_holdExpired_purgesOnNextRun() {
            // Given
            long id = createTrashed("기한이 있는 보류의 글");
            createHold(ARTICLE, id, today().plusDays(40));
            clock.advance(Duration.ofDays(31));
            trash.purgeExpired();
            String held = TestArticles.statusInDb(id);
            clock.advance(Duration.ofDays(10));

            // When
            purges.releaseSettled();

            // Then
            assertThat(held + " " + TestArticles.statusInDb(id)).isEqualTo("DRAFT null");
        }

        @Test
        @DisplayName("보류가 걸리지 않은 글은 평소처럼 지운다")
        void holdsPurge_otherPost_isPurged() {
            // Given
            long held = createTrashed("보전할 글");
            long plain = createTrashed("그냥 지울 글");
            createHold(ARTICLE, held, today().plusDays(90));
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.statusInDb(held) + " " + TestArticles.statusInDb(plain)).isEqualTo("DRAFT null");
        }

        @Test
        @DisplayName("기타 근거의 보류는 본인의 삭제를 막지 않는다: 남겨 두지 않고 바로 지우게 한다")
        void holdsPurge_otherBasisAuthorDeletion_isPurged() {
            // Given
            long id = createTrashed("본인이 지울 글");
            createHold(ARTICLE, id, today().plusDays(90), "OTHER");

            // When
            boolean held = purges.hold(Owner.of(ARTICLE, id), ContentPurgeCause.AUTHOR);

            // Then
            assertThat(held + " " + purges.isHeld(Owner.of(ARTICLE, id))).isEqualTo("false false");
        }

        @Test
        @DisplayName("기타 근거의 보류는 보관 기간 만료를 막는다")
        void holdsPurge_otherBasisTrashExpiry_keeps() {
            // Given
            long expiring = createTrashed("기간이 지날 글");
            createHold(ARTICLE, expiring, today().plusDays(90), "OTHER");

            // When
            clock.advance(Duration.ofDays(31));
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.statusInDb(expiring)).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("영장 근거의 보류가 걸린 글도 본인의 삭제는 남기지 않는다(기타 근거가 함께 걸려도): 바로 지우게 하고, 보류를 걸 때 뜬 사본은 남는다")
        void holdsPurge_courtOrderAuthorDeletion_isPurgedAndSnapshotKept() {
            // Given
            long id = createTrashed("영장으로 보전할 글");
            long courtHold = createHold(ARTICLE, id, today().plusDays(90), "COURT_ORDER");
            createHold(ARTICLE, id, today().plusDays(90), "OTHER");

            // When
            boolean held = purges.hold(Owner.of(ARTICLE, id), ContentPurgeCause.AUTHOR);

            // Then
            assertThat(held + " " + purges.isHeld(Owner.of(ARTICLE, id)) + " / " + snapshotTitles(courtHold))
                    .isEqualTo("false false / 영장으로 보전할 글");
        }

        @Test
        @DisplayName("영장·법령 근거의 보류가 걸린 휴지통 글은 보관 기간이 지나면 평소대로 지워지고, 두 보류의 사본은 그대로 남는다")
        void holdsPurge_legalHoldTrashExpiry_purgesAndKeepsSnapshot() {
            // Given
            long id = createTrashed("기간이 지날 영장 글");
            long courtHold = createHold(ARTICLE, id, today().plusDays(90), "COURT_ORDER");
            long statutoryHold = createHold(ARTICLE, id, today().plusDays(90), "STATUTORY");
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.statusInDb(id) + " " + purges.isHeld(Owner.of(ARTICLE, id)) + " / "
                    + snapshotTitles(courtHold) + " / " + snapshotTitles(statutoryHold))
                    .isEqualTo("null false / 기간이 지날 영장 글 / 기간이 지날 영장 글");
        }
    }

    @Nested
    @DisplayName("heldIds 테스트")
    class HeldIdsTest {

        @Test
        @DisplayName("보류가 걸린 폼 제출은 보유 기간이 지나도 야간 파기가 건너뛰고 해제하면 다음 실행이 지운다")
        void heldIds_formSubmissionUnderHold_survivesUntilReleased() {
            // Given
            long heldSubmission = createSubmission();
            createSubmission();
            clock.advance(Duration.ofDays(300));
            long holdId = createHold(FormSubmissionService.TARGET, heldSubmission, today().plusDays(200));
            clock.advance(Duration.ofDays(70));

            // When
            submissions.purgeExpired();
            long afterFirst = submissionCount();
            release(holdId);
            submissions.purgeExpired();

            // Then
            assertThat(afterFirst + " " + submissionCount()).isEqualTo("1 0");
        }

        @Test
        @DisplayName("영장 근거의 보류가 걸린 폼 제출은 보유 기간이 지나면 야간 파기가 평소대로 지우고, 보류를 걸 때 뜬 사본에 답이 남는다")
        void heldIds_formSubmissionUnderCourtOrder_purgesAndKeepsSnapshot() {
            // Given
            long heldSubmission = createSubmission();
            clock.advance(Duration.ofDays(300));
            long holdId = createHold(FormSubmissionService.TARGET, heldSubmission, today().plusDays(200),
                    "COURT_ORDER");
            clock.advance(Duration.ofDays(70));

            // When
            submissions.purgeExpired();

            // Then
            List<RetainedSnapshot> snapshots = holds.snapshots(holdId);
            String answers = holds.openSnapshot(holdId, snapshots.get(0)
                    .id())
                    .fields()
                    .stream()
                    .filter(field -> field.labelKey()
                            .equals("kasl.retention.field.answers"))
                    .map(RetainedField::value)
                    .findFirst()
                    .orElse("");
            assertThat(submissionCount() + " " + snapshots.size() + " " + holds.heldIds(FormSubmissionService.TARGET))
                    .isEqualTo("0 1 []");
            assertThat(answers).contains("견학 일정을 문의합니다.");
        }
    }

    @Nested
    @DisplayName("alert 테스트")
    class AlertTest {

        @Test
        @DisplayName("만료가 7일 안으로 다가오면 점검 알림이 보류 화면을 가리키며 뜨고 운영 알림 메일을 3일에 한 번 보낸다")
        void alert_expiringWithinSevenDays_showsAlertAndMailsEveryThreeDays() {
            // Given
            createHold(ARTICLE, 7, today().plusDays(12));
            clock.advance(Duration.ofDays(4));
            boolean early = holds.alert();
            clock.advance(Duration.ofDays(2));
            boolean first = holds.alert();
            clock.advance(Duration.ofDays(1));
            boolean sameWindow = holds.alert();
            clock.advance(Duration.ofDays(2));

            // When
            boolean second = holds.alert();

            // Then
            assertThat(early + " " + first + " " + sameWindow + " " + second + " " + opsMails() + " " + alertMessage())
                    .startsWith("false true false true 2 retention-holds ")
                    .contains("1건");
        }

        @Test
        @DisplayName("해제한 보류와 만료가 먼 보류는 알리지 않는다")
        void alert_releasedOrFarHold_sendsNothing() {
            // Given
            long holdId = createHold(ARTICLE, 7, today().plusDays(3));
            createHold(ARTICLE, 8, today().plusDays(60));
            release(holdId);

            // When
            boolean alerted = holds.alert();

            // Then
            assertThat(alerted + " " + opsMails() + " " + alertMessage()).isEqualTo("false 0 ");
        }
    }

    @Nested
    @DisplayName("confirmAdminDeletion 테스트")
    class ConfirmAdminDeletionTest {

        private static final String TRASH = "/api/admin/trash";

        @Test
        @DisplayName("영장·법원 명령의 보류가 걸린 글은 휴지통 목록에서 막히지 않고, 관리자가 까닭 없이 영구 삭제하면 지워지며 보류를 걸 때 뜬 사본은 남는다")
        void purge_courtOrderHold_purgesAndKeepsSnapshot() {
            // Given
            long id = createTrashed("영장으로 보전할 휴지통 글");
            long holdId = createHold(ARTICLE, id, today().plusDays(60), "COURT_ORDER");
            AdminBrowser admin = createSuperAdmin();
            String listed = admin.json(admin.get(TRASH))
                    .get("items")
                    .valueStream()
                    .filter(item -> item.get("id")
                            .asLong() == id)
                    .map(item -> item.get("purgeCheck")
                            .asString())
                    .findFirst()
                    .orElse("");

            // When
            int status = admin.delete(TRASH + "/" + ARTICLE + "/" + id)
                    .getStatus();

            // Then
            assertThat(listed + " " + status + " " + TestArticles.statusInDb(id) + " " + auditCount(
                    "retention.hold.admin-delete") + " / " + snapshotTitles(holdId))
                    .isEqualTo("FREE 204 null 0 / 영장으로 보전할 휴지통 글");
        }

        @Test
        @DisplayName("기타 근거의 보류만 걸린 글은 까닭이 없으면 400으로 거부하고, 까닭을 적으면 지우고 감사 로그에 남긴다")
        void purge_otherHold_requiresReasonAndAudits() {
            // Given
            long id = createTrashed("분쟁 중인 휴지통 글");
            createHold(ARTICLE, id, today().plusDays(90), "OTHER");
            AdminBrowser admin = createSuperAdmin();

            // When
            int withoutReason = admin.delete(TRASH + "/" + ARTICLE + "/" + id)
                    .getStatus();
            int withReason = admin.deleteJson(TRASH + "/" + ARTICLE + "/" + id, "{\"reason\":\"분쟁이 취하됨\"}")
                    .getStatus();

            // Then
            assertThat(withoutReason + " " + withReason + " " + TestArticles.statusInDb(id) + " " + auditCount(
                    "retention.hold.admin-delete")).isEqualTo("400 204 null 1");
        }

        @Test
        @DisplayName("보류가 없는 글은 까닭 없이 영구 삭제한다")
        void purge_noHold_purgesWithoutReason() {
            // Given
            long id = createTrashed("보류 없는 휴지통 글");
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.delete(TRASH + "/" + ARTICLE + "/" + id)
                    .getStatus();

            // Then
            assertThat(status + " " + TestArticles.statusInDb(id)).isEqualTo("204 null");
        }
    }
}
