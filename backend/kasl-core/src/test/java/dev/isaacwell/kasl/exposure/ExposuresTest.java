package dev.isaacwell.kasl.exposure;

import dev.isaacwell.kasl.exposure.internal.ExposureService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.exposure.internal.ExposureRepository;
import dev.isaacwell.kasl.exposure.internal.ExposureReviewAlertType;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestExposureSources;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 개인정보 노출 예방: 관리자 본문 저장의 경고(막지 않고 확인을 받는다), 밤마다의 점검과 "노출 점검" 목록, 가리기·문제없음·허용 값. 번호는 형식만 맞춰 지어낸 것이다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ExposuresTest {

    /** 지어낸 주민등록번호(하이픈 표기라 확실). */
    private static final String RESIDENT = "900101-1234560";

    private static final String BASE = "/api/admin/exposure";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private TestArticles articles;

    @Autowired
    private Publishing publishing;

    @Autowired
    private ExposureService exposures;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        TestArticles.db()
                .sql("DELETE FROM kasl.exposure_scan_cursor")
                .update();
        TestExposureSources.FAILING.set(false);
        TestExposureSources.Notes.STATES.clear();
        TestExposureSources.Notes.AUTHORS.clear();
        TestExposureSources.NOTIFIED.clear();
        TestExposureSources.Notes.DELETE_NOTHING.set(false);
        clock.reset();
        LogLeakMarkers.register(RESIDENT);
    }

    private static MockHttpServletResponse act(AdminBrowser admin, JsonNode row, String action) {
        return admin.postJson(BASE + "/findings/" + row.get("id")
                .asLong() + "/" + action, "{\"version\":"
                        + row.get("version")
                                .asLong()
                        + "}");
    }

    private static String auditDetail(String action) {
        return TestArticles.db()
                .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action ORDER BY id DESC LIMIT 1")
                .param("action", action)
                .query(String.class)
                .single();
    }

    private static String bodyJson(String html) {
        return "{\"html\":\"" + html + "\",\"images\":[]}";
    }

    private static MockHttpServletResponse saveBody(AdminBrowser admin, long id, String html, boolean confirmed) {
        MockHttpServletRequestBuilder request = put("/api/admin/test/articles/" + id + "/body")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyJson(html));
        if (confirmed) {
            request.header(ExposureFeature.CONFIRM_HEADER, "true");
        }
        return admin.perform(request);
    }

    private long createPublished(String title, String html) {
        long id = articles.create(title);
        articles.with(id, article -> {
            article.changeBody(html, 1);
            publishing.change(article, PublishStatus.PUBLISHED);
        });
        return id;
    }

    private static int findingCount(String status) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl.exposure_finding WHERE status = :status")
                .param("status", status)
                .query(Integer.class)
                .single();
    }

    private static int auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Integer.class)
                .single();
    }

    /** 하나뿐인 행의 상태와 처리 기록. */
    private static String handling() {
        return TestArticles.db()
                .sql("""
                        SELECT status || ', ' || COALESCE(handled_by_name, '처리자 없음') || ', '
                               || COALESCE(handled_at::text, '처리 시각 없음')
                          FROM kasl.exposure_finding
                        """)
                .query(String.class)
                .single();
    }

    private JsonNode firstFinding(AdminBrowser admin) {
        return admin.json(admin.get(BASE + "/findings"))
                .get("items")
                .get(0);
    }

    @Nested
    @DisplayName("checkWrite 테스트")
    class CheckWriteTest {

        @Test
        @DisplayName("본문에 주민등록번호가 있는데 확인하지 않은 저장은 422 exposure-warning으로 종류·등급·건수만 돌려준다")
        void checkWrite_unconfirmed_returnsWarning() throws Exception {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW", "test:UPDATE");
            long id = articles.create("공지");

            // When
            MockHttpServletResponse response = saveBody(admin, id, "<p>신청자 " + RESIDENT + "</p>", false);

            // Then
            JsonNode problem = admin.json(response);
            assertThat(List.of(response.getStatus(), problem.get("code")
                    .asString(),
                    problem.get("findings")
                            .get(0)
                            .get("kind")
                            .asString(),
                    response.getContentAsString()
                            .contains(RESIDENT)))
                    .containsExactly(422, "exposure-warning", "RESIDENT_NUMBER", false);
        }

        @Test
        @DisplayName("확인하지 않은 저장은 본문을 바꾸지 않는다")
        void checkWrite_unconfirmed_doesNotSave() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW", "test:UPDATE");
            long id = articles.create("공지");

            // When
            saveBody(admin, id, "<p>신청자 " + RESIDENT + "</p>", false);

            // Then
            assertThat(articles.get(id)
                    .getBody()).isEmpty();
        }

        @Test
        @DisplayName("제목에 든 번호도 찾는다")
        void checkWrite_titleWithNumber_returnsWarning() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW", "test:UPDATE");
            long id = articles.create("명단 " + RESIDENT);

            // When
            MockHttpServletResponse response = saveBody(admin, id, "<p>본문</p>", false);

            // Then
            assertThat(admin.json(response)
                    .get("findings")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("title");
        }

        @Test
        @DisplayName("확인 헤더와 함께 다시 보내면 저장하고 감사 기록과 점검 목록에 남긴다")
        void checkWrite_confirmed_savesAndRecords() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW", "test:UPDATE");
            long id = articles.create("공지");

            // When
            MockHttpServletResponse response = saveBody(admin, id, "<p>신청자 " + RESIDENT + "</p>", true);

            // Then
            assertThat(List.of(response.getStatus(), auditCount("exposure.write-confirm"), findingCount("OPEN")))
                    .containsExactly(200, 1, 1);
        }

        @Test
        @DisplayName("개인정보가 없는 본문은 경고 없이 저장한다")
        void checkWrite_clean_saves() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW", "test:UPDATE");
            long id = articles.create("공지");

            // When
            MockHttpServletResponse response = saveBody(admin, id, "<p>문의 02-2183-4567, 2026-12-10 행사</p>", false);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        @Test
        @DisplayName("공개 글만 목록에 올리고 임시 글은 올리지 않는다")
        void scan_publishedAndDraft_listsPublishedOnly() {
            // Given
            long published = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            long draft = articles.create("임시 글");
            articles.with(draft, article -> article.changeBody("<p>" + RESIDENT + "</p>", 1));

            // When
            exposures.scan();

            // Then
            AdminBrowser admin = admins.loginWith("exposure:VIEW");
            JsonNode items = admin.json(admin.get(BASE + "/findings"))
                    .get("items");
            assertThat(List.of(items.size(), items.get(0)
                    .get("targetId")
                    .asLong())).containsExactly(1, published);
        }

        @Test
        @DisplayName("목록의 제목은 개인정보 패턴을 가려 둔다")
        void scan_titleWithNumber_masksLabel() {
            // Given
            createPublished("명단 " + RESIDENT, "<p>본문</p>");

            // When
            exposures.scan();

            // Then
            AdminBrowser admin = admins.loginWith("exposure:VIEW");
            assertThat(firstFinding(admin).get("label")
                    .asString()).isEqualTo("명단 ******-*******");
        }

        @ParameterizedTest(name = "[{index}]")
        @CsvSource(delimiter = '|', value = {"신청 900101-1234560|900101-1234560", "여권번호 M70412893|M70412893",
                "운전면허 11-23-456789-01|11-23-456789-01", "카드 4532-0151-1283-0366|4532-0151-1283-0366",
                "후원 신한은행 110-482-937164|110-482-937164"})
        @DisplayName("제목의 주민등록번호·여권·운전면허·카드·계좌번호는 목록의 제목에 원문이 남지 않는다")
        void scan_titleWithEachKind_labelHasNoValue(String title, String value) {
            // Given
            createPublished(title, "<p>본문</p>");

            // When
            exposures.scan();

            // Then
            String label = TestArticles.db()
                    .sql("SELECT label FROM kasl.exposure_finding")
                    .query(String.class)
                    .single();
            assertThat(label.replaceAll("[^0-9A-Z]", "")).doesNotContain(value.replaceAll("[^0-9A-Z]", ""));
        }

        @Test
        @DisplayName("한 종류의 점검이 오류로 멈춰도 다른 종류는 보고, 점검 알림으로 알린다")
        void scan_oneTypeFails_othersContinueAndAlerts() {
            // Given
            createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            act(admin, firstFinding(admin), "hide");
            createPublished("다른 글", "<p>" + RESIDENT + "</p>");
            clock.advance(Duration.ofDays(1));
            TestExposureSources.FAILING.set(true);

            // When
            exposures.scan();

            // Then
            assertThat(List.of(findingCount("HIDDEN"), findingCount("OPEN"), exposures.reviewAlerts()
                    .stream()
                    .filter(alert -> alert.type() == ExposureReviewAlertType.SCAN_FAILED)
                    .mapToInt(ReviewAlert::count)
                    .sum())).containsExactly(1, 1, 1);
        }

        @Test
        @DisplayName("가린 글은 가려져 있는 동안 31일이 지나도 행과 작성자에게 보일 이유가 남는다")
        void scan_hiddenLong_keepsRowAndNotice() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            act(admin, firstFinding(admin), "hide");
            clock.advance(Duration.ofDays(31));

            // When
            exposures.scan();

            // Then
            assertThat(List.of(findingCount("HIDDEN"), exposures.hiddenNotice(TestArticles.owner(id))
                    .isPresent())).containsExactly(1, true);
        }

        @Test
        @DisplayName("가린 글이 지워졌으면 밤마다의 점검이 그 행을 지운다")
        void scan_hiddenTargetDeleted_deletesRow() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            act(admin, firstFinding(admin), "hide");
            TestArticles.db()
                    .sql("DELETE FROM site.test_article WHERE id = :id")
                    .param("id", id)
                    .update();
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.exposure_finding")
                    .query(Integer.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("가린 글을 다른 경로로 다시 공개하면 행을 처리 전으로 돌리고 처리 기록을 비운다")
        void scan_hiddenTargetPublishedElsewhere_reopens() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            act(admin, firstFinding(admin), "hide");
            articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(handling()).isEqualTo("OPEN, 처리자 없음, 처리 시각 없음");
        }

        @Test
        @DisplayName("가린 글이 공중에 보이지 않는 다른 상태(예약)로 바뀌면 행을 처리 전으로 돌리고 처리 기록을 비운다")
        void scan_hiddenTargetScheduled_reopens() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            act(admin, firstFinding(admin), "hide");
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofDays(7))));
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(handling()).isEqualTo("OPEN, 처리자 없음, 처리 시각 없음");
        }

        @Test
        @DisplayName("작성자가 고친 가린 글을 휴지통에서 영구 삭제하면 그 자리에서 행이 지워지고 알림 건수가 0이 된다")
        void purge_authorEditedTarget_deletesRowAndAlert() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            act(admin, firstFinding(admin), "hide");
            transactions.executeWithoutResult(status -> exposures.recordAuthorEdit(TestArticles.owner(id),
                    Map.of("body", "<p>고쳤습니다</p>")));
            int editedBefore = findingCount("AUTHOR_EDITED");
            articles.with(id, article -> trash.moveToTrash(article));
            clock.advance(trash.retention()
                    .plus(Duration.ofDays(1)));

            // When
            trash.purgeExpired();

            // Then
            assertThat(List.of(editedBefore, TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.exposure_finding")
                    .query(Integer.class)
                    .single(),
                    exposures.reviewAlerts()
                            .stream()
                            .filter(alert -> alert.type() == ExposureReviewAlertType.AUTHOR_EDITED)
                            .mapToInt(ReviewAlert::count)
                            .sum()))
                    .containsExactly(1, 0, 0);
        }

        @Test
        @DisplayName("문제없음으로 둔 글은 내용이 그대로이면 다시 올리지 않는다")
        void scan_dismissedUnchanged_staysDismissed() {
            // Given
            createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = firstFinding(admin);
            admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/dismiss", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + ",\"note\":\"견본 번호\"}");
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(findingCount("DISMISSED")).isEqualTo(1);
        }

        @Test
        @DisplayName("문제없음으로 둔 글의 내용이 바뀌면 처리 전으로 다시 올린다")
        void scan_dismissedChanged_reopens() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = firstFinding(admin);
            admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/dismiss", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + ",\"note\":\"견본 번호\"}");
            articles.with(id, article -> article.changeBody("<p>바뀜 " + RESIDENT + "</p>", 1));
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(findingCount("OPEN")).isEqualTo(1);
        }

        @Test
        @DisplayName("고쳐서 개인정보가 없어진 글은 목록에서 빠진다")
        void scan_fixedContent_removesRow() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            articles.with(id, article -> article.changeBody("<p>고쳤습니다</p>", 1));
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(findingCount("OPEN")).isZero();
        }

        @Test
        @DisplayName("공개에서 내린 글의 행은 다음 바퀴에서 지운다")
        void scan_unpublished_removesRow() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            articles.with(id, article -> publishing.change(article, PublishStatus.HIDDEN));
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            assertThat(findingCount("OPEN")).isZero();
        }

        @Test
        @DisplayName("허용 값으로 등록한 계좌는 올리지 않는다")
        void scan_allowedValue_notListed() {
            // Given
            createPublished("후원 안내", "<p>후원 계좌: 신한은행 110-482-937164</p>");
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            admin.postJson(BASE + "/allowed-values", "{\"value\":\"110-482-937164\",\"description\":\"후원 계좌\"}");

            // When
            exposures.scan();

            // Then
            assertThat(findingCount("OPEN")).isZero();
        }
    }

    @Nested
    @DisplayName("insert 테스트")
    class InsertTest {

        @Test
        @DisplayName("같은 대상의 행이 이미 있으면(밤마다의 점검과 저장 확인이 동시에 넣을 때) 오류 없이 넣지 않는다")
        void insert_sameTarget_returnsEmpty() {
            // Given
            ExposureRepository repository = new ExposureRepository(TestArticles.db());
            List<ExposureFinding> findings = List.of(new ExposureFinding("body", ExposureKind.RESIDENT_NUMBER,
                    ExposureGrade.CERTAIN, 1, false));
            repository.insert("test-article", 1, null, findings, "h", "SCAN", Instant.now());

            // When
            boolean inserted = repository.insert("test-article", 1, null, findings, "h", "WRITE_CONFIRM", Instant.now())
                    .isPresent();

            // Then
            assertThat(List.of(inserted, findingCount("OPEN"))).containsExactly(false, 1);
        }
    }

    @Nested
    @DisplayName("checkWrite 가린 글 테스트")
    class CheckWriteHiddenTest {

        @Test
        @DisplayName("가린 글을 고쳐 그대로 올려도 행은 가린 채로 두고 찾은 것만 고친다")
        void checkWrite_hiddenTarget_staysHidden() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE", "test:VIEW", "test:UPDATE");
            act(admin, firstFinding(admin), "hide");

            // When
            saveBody(admin, id, "<p>고침 " + RESIDENT + "</p>", true);

            // Then
            assertThat(List.of(findingCount("HIDDEN"), findingCount("OPEN"))).containsExactly(1, 0);
        }
    }

    @Nested
    @DisplayName("dismiss 테스트")
    class DismissTest {

        @Test
        @DisplayName("판단한 이유 없이 문제없음으로 두면 400이다")
        void dismiss_withoutNote_returnsBadRequest() {
            // Given
            createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");

            // When
            MockHttpServletResponse response = act(admin, firstFinding(admin), "dismiss");

            // Then
            assertThat(List.of(response.getStatus(), findingCount("OPEN"))).containsExactly(400, 1);
        }

        @Test
        @DisplayName("문제없음의 이유는 감사 로그에 그대로 남는다")
        void dismiss_withNote_recordsNoteInAudit() {
            // Given
            createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = firstFinding(admin);

            // When
            admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/dismiss", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + ",\"note\":\"기관의 공개 후원 계좌\"}");

            // Then
            assertThat(auditDetail("exposure.dismiss")).contains("기관의 공개 후원 계좌");
        }
    }

    @Nested
    @DisplayName("addAllowedValue 테스트")
    class AddAllowedValueTest {

        @Test
        @DisplayName("주민등록번호로 보이는 값은 허용 값으로 받지 않는다")
        void addAllowedValue_residentNumber_returnsBadRequest() {
            // Given
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/allowed-values", "{\"value\":\"" + RESIDENT
                    + "\",\"description\":\"견본\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("허용 값의 원문은 표와 감사 로그에 남지 않고 가린 형태와 암호화한 값만 남는다")
        void addAllowedValue_account_storesNoRawValue() {
            // Given
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");

            // When
            admin.postJson(BASE + "/allowed-values", "{\"value\":\"110-482-937164\",\"description\":\"후원 계좌\"}");

            // Then
            String stored = TestArticles.db()
                    .sql("SELECT display || ' ' || value_sealed FROM kasl.exposure_allow_value")
                    .query(String.class)
                    .single();
            assertThat(List.of(stored.startsWith("********7164 "), stored.contains("110482937164"), auditDetail(
                    "exposure.allow.add").contains("110482937164"))).containsExactly(true, false, false);
        }
    }

    @Nested
    @DisplayName("hide 테스트")
    class HideTest {

        @Test
        @DisplayName("가리면 콘텐츠의 공개를 내린다")
        void hide_publishedContent_hidesIt() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = firstFinding(admin);

            // When
            admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}");

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("HIDDEN");
        }

        @Test
        @DisplayName("조회 권한만 있으면 가릴 수 없다")
        void hide_viewOnly_forbidden() {
            // Given
            createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW");
            JsonNode row = firstFinding(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("unhide 테스트")
    class UnhideTest {

        @Test
        @DisplayName("가린 글을 되돌리면 다시 공개하고 처리 전으로 돌린다")
        void unhide_hidden_republishes() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode row = firstFinding(admin);
            JsonNode hidden = admin.json(admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/hide", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + "}"));

            // When
            admin.postJson(BASE + "/findings/" + hidden.get("id")
                    .asLong() + "/unhide", "{\"version\":"
                            + hidden.get("version")
                                    .asLong()
                            + "}");

            // Then
            assertThat(List.of(TestArticles.statusInDb(id), String.valueOf(findingCount("OPEN"))))
                    .containsExactly("PUBLISHED", "1");
        }

        /** 공개 글을 만들어 점검에서 숨긴다. */
        private long createHidden(AdminBrowser admin, String html) {
            long id = createPublished("공개 글", html);
            exposures.scan();
            act(admin, firstFinding(admin), "hide");
            return id;
        }

        private AdminBrowser createHandler() {
            return admins.loginWith("exposure:VIEW", "exposure:UPDATE");
        }

        /** 작성자가 본문을 고쳐 저장한다. */
        private void editByAuthor(long id, String html) {
            articles.with(id, article -> {
                article.changeBody(html, 1);
                exposures.recordAuthorEdit(TestArticles.owner(id), Map.of("title", "공개 글", "body", html));
            });
        }

        /** 행마다 상태와 찾은 것의 종류·건수. */
        private static List<@Nullable String> rows() {
            return TestArticles.db()
                    .sql("""
                            SELECT f.status || ' ' || string_agg(i.kind || ' ' || i.item_count, ', ' ORDER BY i.kind)
                              FROM kasl.exposure_finding f
                              JOIN kasl.exposure_finding_item i ON i.finding_id = f.id
                             GROUP BY f.id
                            """)
                    .query(String.class)
                    .list();
        }

        @Test
        @DisplayName("작성자가 개인정보를 지운 글을 다시 공개하면 처리를 마쳐 목록과 할 일에서 빠지고, 밤 점검도 다시 올리지 않는다")
        void unhide_authorFixed_finishesRow() {
            // Given
            AdminBrowser admin = createHandler();
            long id = createHidden(admin, "<p>" + RESIDENT + "</p>");
            editByAuthor(id, "<p>번호를 지웠습니다</p>");

            // When
            act(admin, firstFinding(admin), "unhide");

            // Then
            List<@Nullable String> finished = rows();
            exposures.scan();
            assertThat(List.of(TestArticles.statusInDb(id), finished, exposures.reviewAlerts(), rows()))
                    .containsExactly("PUBLISHED", List.of(), List.of(), List.of());
        }

        @Test
        @DisplayName("작성자가 고친 뒤에도 남은 것이 있으면 처리 전으로 돌리고 지금 남은 종류와 건수를 보인다")
        void unhide_authorFixedPartly_reopensWithCurrentFindings() {
            // Given
            AdminBrowser admin = createHandler();
            long id = createHidden(admin, "<p>" + RESIDENT + "</p><p>850505-2345678</p>");
            editByAuthor(id, "<p>" + RESIDENT + "</p>");

            // When
            act(admin, firstFinding(admin), "unhide");

            // Then
            assertThat(rows()).containsExactly("OPEN RESIDENT_NUMBER 1");
        }

        @Test
        @DisplayName("다시 검사한 뒤에 글이 또 바뀌어 개인정보가 남았으면, 앞 검사에서 찾은 것이 없었어도 처리 전으로 돌린다")
        void unhide_changedAfterRecheck_reopens() {
            // Given
            AdminBrowser admin = createHandler();
            long id = createHidden(admin, "<p>" + RESIDENT + "</p>");
            editByAuthor(id, "<p>번호를 지웠습니다</p>");
            articles.with(id, article -> article.changeBody("<p>" + RESIDENT + "</p>", 1));

            // When
            act(admin, firstFinding(admin), "unhide");

            // Then
            assertThat(rows()).containsExactly("OPEN RESIDENT_NUMBER 1");
        }

        @Test
        @DisplayName("숨김을 해제하면 지금 내용을 다시 검사한 결과가 감사 로그에 남는다")
        void unhide_authorFixed_auditsOutcome() {
            // Given
            AdminBrowser admin = createHandler();
            long id = createHidden(admin, "<p>" + RESIDENT + "</p>");
            editByAuthor(id, "<p>번호를 지웠습니다</p>");

            // When
            act(admin, firstFinding(admin), "unhide");

            // Then
            assertThat(auditDetail("exposure.unhide")).contains("\"outcome\": \"FINISHED\"", "\"recheck\": []",
                    "\"author_edited\": true");
        }

        @Test
        @DisplayName("관리자가 관리 화면에서 고친 숨긴 글도 점검에서 숨김을 해제하면 지금 내용으로 다시 검사해 처리를 마친다")
        void unhide_fixedByAdmin_finishesRow() {
            // Given
            AdminBrowser admin = createHandler();
            long id = createHidden(admin, "<p>" + RESIDENT + "</p>");
            articles.with(id, article -> article.changeBody("<p>번호를 지웠습니다</p>", 1));

            // When
            act(admin, firstFinding(admin), "unhide");

            // Then
            assertThat(rows()).isEmpty();
        }

        @Test
        @DisplayName("가린 뒤 다른 관리자가 공개 상태를 바꿨으면 되돌리지 않고 409로 알린다")
        void unhide_statusChangedAfterHide_conflicts() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode hidden = admin.json(act(admin, firstFinding(admin), "hide"));
            articles.with(id, article -> publishing.change(article, PublishStatus.DRAFT));

            // When
            MockHttpServletResponse response = act(admin, hidden, "unhide");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), TestArticles.statusInDb(id)))
                    .containsExactly("409", "DRAFT");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("처리하지 않은 확실 행이 있으면 건수를 알린다")
        void reviewAlerts_openCertain_returnsCount() {
            // Given
            createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();

            // When
            List<ReviewAlert> alerts = exposures.reviewAlerts();

            // Then
            assertThat(alerts).extracting(ReviewAlert::count)
                    .containsExactly(1);
        }
    }

    @Nested
    @DisplayName("findings 테스트")
    class FindingsTest {

        @Test
        @DisplayName("노출 점검 메뉴의 권한이 없으면 목록을 볼 수 없다")
        void findings_withoutPermission_forbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = admin.get(BASE + "/findings");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("숨긴 글의 처리 기한 테스트")
    class HideDeadlineTest {

        private static final String MENU_ALERTS = "/api/admin/dashboard/menu-alerts";

        private static final Duration MAX = Duration.ofDays(ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS);

        private static final Duration ALERT = Duration.ofDays(ExposureFeature.HIDE_DEADLINE_ALERT_DAYS);

        /** 기한 바로 앞을 볼 때 빼는 시간. */
        private static final Duration MOMENT = Duration.ofMinutes(1);

        private AdminBrowser handler() {
            return admins.loginWith("exposure:VIEW", "exposure:UPDATE");
        }

        /** 공개 글 하나를 만들어 점검에서 숨기고 그 글의 id를 돌려준다. */
        private long hideOne(String title) {
            long id = createPublished(title, "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = handler();
            act(admin, findingOf(admin, id), "hide");
            return id;
        }

        private JsonNode findingOf(AdminBrowser admin, long targetId) {
            for (JsonNode item : admin.json(admin.get(BASE + "/findings?size=100"))
                    .get("items")) {
                if (item.get("targetId")
                        .asLong() == targetId) {
                    return item;
                }
            }
            throw new AssertionError("점검 행이 없습니다: " + targetId);
        }

        private void editByAuthor(long id, String html) {
            transactions.executeWithoutResult(status -> exposures.recordAuthorEdit(TestArticles.owner(id), Map.of(
                    "body", html)));
        }

        private int alertCount(ExposureReviewAlertType type) {
            return exposures.reviewAlerts()
                    .stream()
                    .filter(alert -> alert.type() == type)
                    .mapToInt(alert -> alert.count() == null ? 0 : alert.count())
                    .sum();
        }

        /** 기한 임박과 기한 지남의 건수. */
        private List<Integer> deadlineAlerts() {
            return List.of(alertCount(ExposureReviewAlertType.HIDE_DEADLINE_SOON),
                    alertCount(ExposureReviewAlertType.HIDE_OVERDUE));
        }

        /** 남은 날 수와 지난 날 수. 없으면 "없음". */
        private static List<String> days(JsonNode row) {
            return List.of(row.get("remainingDays")
                    .isNull()
                            ? "없음"
                            : String.valueOf(row.get("remainingDays")
                                    .asInt()),
                    row.get("overdueDays")
                            .isNull()
                                    ? "없음"
                                    : String.valueOf(row.get("overdueDays")
                                            .asInt()));
        }

        private static Instant deadline(JsonNode row) {
            return Instant.parse(row.get("hideDeadline")
                    .asString());
        }

        private static List<String> menuAlertKinds(AdminBrowser admin) {
            List<String> kinds = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get(MENU_ALERTS))) {
                kinds.add(alert.get("kind")
                        .asString());
            }
            return kinds;
        }

        @Test
        @DisplayName("숨기면 30일 뒤를 기한으로 보이고 남은 날이 30일이다")
        void hide_published_startsThirtyDayDeadline() {
            // Given
            long id = hideOne("공개 글");

            // When
            JsonNode row = findingOf(handler(), id);

            // Then
            assertThat(List.of(Duration.between(Instant.parse(row.get("handledAt")
                    .asString()), deadline(row)), days(row)))
                    .containsExactly(Duration.ofDays(30), List.of("30", "없음"));
        }

        @Test
        @DisplayName("처리 전인 글에는 기한이 없다")
        void findings_open_noDeadline() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();

            // When
            JsonNode row = findingOf(handler(), id);

            // Then
            assertThat(List.of(row.get("hideDeadline")
                    .isNull(), days(row))).containsExactly(true, List.of("없음", "없음"));
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({
                "알리기 시작하기 바로 앞, 22, 1439, 0, 0, 8, 없음",
                "알리기 시작하는 때, 23, 0, 1, 0, 7, 없음",
                "기한 바로 앞, 29, 1439, 1, 0, 1, 없음",
                "기한, 30, 0, 0, 1, 없음, 1",
                "기한 다음 날, 31, 1, 0, 1, 없음, 2"})
        @DisplayName("기한의 경계에서 알림과 남은 날·지난 날이 바뀐다")
        void reviewAlerts_deadlineBoundary_switches(String name, int days, int minutes, int soon, int overdue,
                String remaining, String past) {
            // Given
            long id = hideOne("공개 글");

            // When
            clock.advance(Duration.ofDays(days)
                    .plusMinutes(minutes));

            // Then
            assertThat(List.of(deadlineAlerts(), days(findingOf(handler(), id))))
                    .containsExactly(List.of(soon, overdue), List.of(remaining, past));
        }

        @Test
        @DisplayName("작성자가 고쳐도 기한이 그대로이고, 고친 글도 기한 알림에 든다")
        void recordAuthorEdit_hidden_keepsDeadline() {
            // Given
            long id = hideOne("공개 글");
            Instant before = deadline(findingOf(handler(), id));
            clock.advance(MAX.minus(ALERT));

            // When
            editByAuthor(id, "<p>고쳤습니다</p>");

            // Then
            JsonNode row = findingOf(handler(), id);
            assertThat(List.of(row.get("status")
                    .asString(), deadline(row), deadlineAlerts()))
                    .containsExactly("AUTHOR_EDITED", before, List.of(1, 0));
        }

        @Test
        @DisplayName("작성자가 고친 글의 숨김을 유지해도 기한이 늘지 않는다")
        void keepHidden_beforeDeadline_keepsDeadline() {
            // Given
            long id = hideOne("공개 글");
            Instant before = deadline(findingOf(handler(), id));
            editByAuthor(id, "<p>" + RESIDENT + "</p>");
            clock.advance(MAX.minus(MOMENT));
            AdminBrowser admin = handler();

            // When
            JsonNode kept = admin.json(act(admin, findingOf(admin, id), "keep-hidden"));

            // Then
            assertThat(List.of(kept.get("status")
                    .asString(), deadline(kept), days(kept), auditCount("exposure.keep-hidden")))
                    .containsExactly("HIDDEN", before, List.of("1", "없음"), 1);
        }

        @Test
        @DisplayName("기한이 지나면 숨김을 유지할 수 없고(409) 작성자가 고친 상태로 남는다")
        void keepHidden_overdue_conflicts() {
            // Given
            long id = hideOne("공개 글");
            editByAuthor(id, "<p>" + RESIDENT + "</p>");
            clock.advance(MAX);
            AdminBrowser admin = handler();

            // When
            MockHttpServletResponse response = act(admin, findingOf(admin, id), "keep-hidden");

            // Then
            assertThat(List.of(response.getStatus(), findingCount("AUTHOR_EDITED"), auditCount(
                    "exposure.keep-hidden"))).containsExactly(409, 1, 0);
        }

        @Test
        @DisplayName("조회 권한만 있으면 숨김을 유지할 수 없다")
        void keepHidden_viewOnly_forbidden() {
            // Given
            long id = hideOne("공개 글");
            editByAuthor(id, "<p>" + RESIDENT + "</p>");
            AdminBrowser viewer = admins.loginWith("exposure:VIEW");

            // When
            MockHttpServletResponse response = act(viewer, findingOf(viewer, id), "keep-hidden");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("기한이 지난 뒤에도 숨김을 해제할 수 있고, 다시 숨기면 새 기한을 센다")
        void hide_afterUnhide_startsNewDeadline() {
            // Given
            long id = hideOne("공개 글");
            Instant first = deadline(findingOf(handler(), id));
            clock.advance(MAX.plusDays(1));
            exposures.scan();
            AdminBrowser admin = handler();
            JsonNode restored = admin.json(act(admin, findingOf(admin, id), "unhide"))
                    .get("finding");

            // When
            JsonNode hidden = admin.json(act(admin, restored, "hide"));

            // Then
            assertThat(List.of(Duration.between(first, deadline(hidden)), days(hidden), deadlineAlerts()))
                    .containsExactly(MAX.plusDays(1), List.of("30", "없음"), List.of(0, 0));
        }

        @Test
        @DisplayName("기한이 지나도 글을 공개하거나 지우지 않고 숨긴 채로 둔다")
        void scan_overdue_leavesTargetHidden() {
            // Given
            long id = hideOne("공개 글");
            clock.advance(MAX.plusDays(10));

            // When
            exposures.scan();

            // Then
            assertThat(List.of(TestArticles.statusInDb(id), String.valueOf(findingCount("HIDDEN"))))
                    .containsExactly("HIDDEN", "1");
        }

        @Test
        @DisplayName("기한 바로 앞의 점검은 기한 넘김을 남기지 않는다")
        void scan_beforeDeadline_recordsNothing() {
            // Given
            hideOne("공개 글");
            clock.advance(MAX.minus(MOMENT));

            // When
            exposures.scan();

            // Then
            assertThat(auditCount("exposure.hide-overdue")).isZero();
        }

        @Test
        @DisplayName("기한을 넘기면 감사 로그에 숨긴 때와 기한을 한 번만 남긴다. 그 뒤 작성자가 고쳐도 다시 남기지 않는다")
        void scan_overdueRepeatedly_recordsOnce() {
            // Given
            long id = hideOne("공개 글");
            Instant deadline = deadline(findingOf(handler(), id));
            clock.advance(MAX);
            exposures.scan();
            clock.advance(Duration.ofDays(1));
            exposures.scan();
            editByAuthor(id, "<p>고쳤습니다</p>");
            clock.advance(Duration.ofDays(1));

            // When
            exposures.scan();

            // Then
            JsonNode detail = JsonMapper.builder()
                    .build()
                    .readTree(auditDetail("exposure.hide-overdue"));
            assertThat(List.of(auditCount("exposure.hide-overdue"), Instant.parse(detail.get("deadline")
                    .asString()), Instant.parse(
                            detail.get("hidden_at")
                                    .asString())))
                    .containsExactly(1, deadline, deadline.minus(MAX));
        }

        @Test
        @DisplayName("작성자가 고쳐 확인을 기다리는 글도 기한을 넘기면 감사 로그에 남긴다")
        void scan_authorEditedOverdue_records() {
            // Given
            long id = hideOne("공개 글");
            editByAuthor(id, "<p>고쳤습니다</p>");
            clock.advance(MAX);

            // When
            exposures.scan();

            // Then
            assertThat(auditCount("exposure.hide-overdue")).isEqualTo(1);
        }

        @Test
        @DisplayName("해제했다가 다시 숨긴 글이 새 기한을 또 넘기면 다시 한 번 남긴다")
        void scan_hiddenAgainOverdue_recordsAgain() {
            // Given
            long id = hideOne("공개 글");
            clock.advance(MAX);
            exposures.scan();
            AdminBrowser admin = handler();
            JsonNode restored = admin.json(act(admin, findingOf(admin, id), "unhide"))
                    .get("finding");
            act(admin, restored, "hide");
            clock.advance(MAX);

            // When
            exposures.scan();

            // Then
            assertThat(auditCount("exposure.hide-overdue")).isEqualTo(2);
        }

        @Test
        @DisplayName("기한 임박과 기한 지남 알림은 노출 점검 메뉴 담당자에게도 뜬다")
        void menuAlerts_deadline_showsToHandler() {
            // Given
            hideOne("먼저 숨긴 글");
            clock.advance(ALERT);
            hideOne("나중에 숨긴 글");
            clock.advance(MAX.minus(ALERT));

            // When
            List<String> kinds = menuAlertKinds(admins.loginWith("exposure:VIEW"));

            // Then
            assertThat(kinds).contains("exposure-hide-deadline-soon", "exposure-hide-overdue");
        }

        @Test
        @DisplayName("점검 화면의 머리에 기한의 날 수, 알리기 시작하는 날 수, 임박·지남 건수를 준다")
        void overview_deadlines_returnsCounts() {
            // Given
            hideOne("먼저 숨긴 글");
            clock.advance(ALERT);
            hideOne("나중에 숨긴 글");
            clock.advance(MAX.minus(ALERT));
            AdminBrowser admin = admins.loginWith("exposure:VIEW");

            // When
            JsonNode overview = admin.json(admin.get(BASE));

            // Then
            assertThat(List.of(overview.get("hiddenCount")
                    .asInt(),
                    overview.get("hideMaxDays")
                            .asInt(),
                    overview.get("hideDeadlineAlertDays")
                            .asInt(),
                    overview.get("hideDeadlineSoonCount")
                            .asInt(),
                    overview.get("hideOverdueCount")
                            .asInt()))
                    .containsExactly(2, 30, 7, 1, 1);
        }

        @Test
        @DisplayName("작성자가 고쳐 다시 확인할 글의 건수를 숨긴 글과 따로 준다")
        void overview_authorEdited_countsSeparately() {
            // Given
            hideOne("그대로 숨긴 글");
            long edited = hideOne("작성자가 고친 글");
            articles.with(edited, article -> {
                article.changeBody("<p>번호를 지웠습니다</p>", 1);
                exposures.recordAuthorEdit(TestArticles.owner(edited), Map.of("title", "작성자가 고친 글", "body",
                        "<p>번호를 지웠습니다</p>"));
            });

            // When
            AdminBrowser admin = admins.loginWith("exposure:VIEW");
            JsonNode overview = admin.json(admin.get(BASE));

            // Then
            assertThat(overview.get("hiddenCount") + " " + overview.get("authorEditedCount")).isEqualTo("1 1");
        }

        @ParameterizedTest
        @CsvSource({"SOON, 나중에 숨긴 글", "OVERDUE, 먼저 숨긴 글"})
        @DisplayName("기한으로 거르면 목록과 전체 건수가 그 글만 센다")
        void findings_hideDeadline_listsMatchingOnly(String filter, String label) {
            // Given
            hideOne("먼저 숨긴 글");
            clock.advance(ALERT);
            hideOne("나중에 숨긴 글");
            clock.advance(MAX.minus(ALERT));
            hideOne("방금 숨긴 글");
            createPublished("처리 전 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW");

            // When
            JsonNode page = admin.json(admin.get(BASE + "/findings?hideDeadline=" + filter));

            // Then
            assertThat(List.of(page.get("totalItems")
                    .asInt(),
                    page.get("items")
                            .size(),
                    page.get("items")
                            .get(0)
                            .get("label")
                            .asString()))
                    .containsExactly(1, 1, label);
        }

        @Test
        @DisplayName("휴지통으로 옮긴 숨긴 글은 기한 알림·목록·감사 로그에서 빠지고 휴지통에 있다고 보인다")
        void trash_hiddenOverdue_excluded() {
            // Given
            long id = hideOne("공개 글");
            articles.with(id, article -> trash.moveToTrash(article));
            clock.advance(MAX);

            // When
            exposures.scan();

            // Then
            AdminBrowser admin = handler();
            JsonNode row = findingOf(admin, id);
            assertThat(List.of(deadlineAlerts(), admin.json(admin.get(BASE + "/findings?hideDeadline=OVERDUE"))
                    .get("totalItems")
                    .asInt(), auditCount("exposure.hide-overdue"),
                    row.get("trashed")
                            .asBoolean(),
                    row.get("hideDeadline")
                            .isNull(),
                    days(row)))
                    .containsExactly(List.of(0, 0), 0, 0, true, true, List.of("없음", "없음"));
        }

        @Test
        @DisplayName("휴지통에서 되살리면 처음 숨긴 때부터 센 기한으로 다시 든다")
        void trash_restored_countsFromFirstHide() {
            // Given
            long id = hideOne("공개 글");
            articles.with(id, article -> trash.moveToTrash(article));
            clock.advance(MAX);
            List<Integer> trashed = deadlineAlerts();

            // When
            trash.restore(TestArticles.owner(id)
                    .type(), id);

            // Then
            assertThat(List.of(trashed, deadlineAlerts())).containsExactly(List.of(0, 0), List.of(0, 1));
        }

        @Test
        @DisplayName("관리자가 글의 관리 화면에서 개인정보를 고친 뒤 공개하면 그 자리에서 점검 행과 기한 알림이 사라진다")
        void publish_fixedHidden_deletesRowAtOnce() {
            // Given
            long id = hideOne("공개 글");
            clock.advance(MAX);
            articles.with(id, article -> article.changeBody("<p>고쳤습니다</p>", 1));
            List<Integer> before = deadlineAlerts();

            // When
            articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));

            // Then
            assertThat(List.of(before, deadlineAlerts(), findingCount("HIDDEN") + findingCount("OPEN")))
                    .containsExactly(List.of(0, 1), List.of(0, 0), 0);
        }

        @Test
        @DisplayName("고치지 않고 글의 관리 화면에서 다시 공개하면 그 자리에서 처리 전으로 돌아가 다시 처리를 기다린다")
        void publish_unfixedHidden_reopensAtOnce() {
            // Given
            long id = hideOne("공개 글");

            // When
            articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));

            // Then
            assertThat(handling()).isEqualTo("OPEN, 처리자 없음, 처리 시각 없음");
        }

        @Test
        @DisplayName("고치는 것과 공개를 한 트랜잭션에서 하면 고친 내용으로 다시 검사해 그 자리에서 행과 알림이 사라진다")
        void publish_fixedInSameTransaction_deletesRowAtOnce() {
            // Given
            long id = hideOne("공개 글");
            clock.advance(MAX);
            List<Integer> before = deadlineAlerts();

            // When
            articles.with(id, article -> {
                article.changeBody("<p>고쳤습니다</p>", 1);
                publishing.change(article, PublishStatus.PUBLISHED);
            });

            // Then
            assertThat(List.of(before, deadlineAlerts(), findingCount("HIDDEN") + findingCount("OPEN")))
                    .containsExactly(List.of(0, 1), List.of(0, 0), 0);
        }

        @Test
        @DisplayName("한 트랜잭션에서 공개한 뒤에 고쳐도 마지막 내용으로 다시 검사해 행이 사라진다")
        void publish_fixedAfterPublishInSameTransaction_deletesRowAtOnce() {
            // Given
            long id = hideOne("공개 글");

            // When
            articles.with(id, article -> {
                publishing.change(article, PublishStatus.PUBLISHED);
                article.changeBody("<p>고쳤습니다</p>", 1);
            });

            // Then
            assertThat(findingCount("HIDDEN") + findingCount("OPEN")).isZero();
        }

        @Test
        @DisplayName("한 트랜잭션에서 공개했다가 다시 숨기면 숨긴 행과 처음 숨긴 때를 그대로 둔다")
        void publish_hiddenAgainInSameTransaction_keepsRow() {
            // Given
            long id = hideOne("공개 글");
            String before = handling();

            // When
            articles.with(id, article -> {
                publishing.change(article, PublishStatus.PUBLISHED);
                publishing.change(article, PublishStatus.HIDDEN);
            });

            // Then
            assertThat(handling()).isEqualTo(before)
                    .startsWith("HIDDEN");
        }

        @Test
        @DisplayName("콘텐츠 종류의 글은 관리자가 고칠 수 있다고 알린다")
        void findings_content_adminEditable() {
            // Given
            long id = hideOne("공개 글");

            // When
            JsonNode row = findingOf(handler(), id);

            // Then
            assertThat(row.get("adminEditable")
                    .asBoolean()).isTrue();
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        /** 글을 쓴 회원과 쓴 때. */
        private static final ExposureDeletion.Author AUTHOR = new ExposureDeletion.Author(7, Instant.parse(
                "2026-11-01T00:00:00Z"));

        /** 관리 화면이 없는 종류의 글 하나를 점검에서 숨기고 그 행을 돌려준다. */
        private JsonNode hideNote() {
            TestExposureSources.Notes.STATES.put(1L, ExposureSource.TargetState.VISIBLE);
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            return admin.json(act(admin, firstFinding(admin), "hide"));
        }

        private static MockHttpServletResponse delete(AdminBrowser admin, JsonNode row, String reason) {
            return admin.postJson(BASE + "/findings/" + row.get("id")
                    .asLong() + "/delete", "{\"version\":"
                            + row.get("version")
                                    .asLong()
                            + ",\"reason\":\"" + reason + "\"}");
        }

        private AdminBrowser deleter() {
            return admins.loginWith("exposure:VIEW", "exposure:UPDATE", "test:VIEW", "test:DELETE");
        }

        @Test
        @DisplayName("숨긴 행은 삭제에 필요한 메뉴, 되돌릴 수 있는지, 안내를 알린다")
        void findings_hiddenNote_describesDeletion() {
            // Given
            JsonNode row = hideNote();

            // When
            JsonNode deletion = row.get("deletion");

            // Then
            assertThat(List.of(deletion.get("menu")
                    .asString(),
                    deletion.get("restorable")
                            .asString(),
                    String.valueOf(deletion.get("notice")
                            .asString()
                            .isBlank()),
                    String.valueOf(deletion.get("locked")
                            .isNull()),
                    deletion.get("purgeCheck")
                            .asString()))
                    .containsExactly("test", "true", "false", "true", "FREE");
        }

        @Test
        @DisplayName("관리 화면이 없는 글은 조회 권한만 있어도 점검에서 내용을 열어 보고, 열어 본 것이 접속기록에 남는다")
        void content_noteWithoutAdminScreen_returnsBodyAndRecordsView() {
            // Given
            JsonNode row = hideNote();
            AdminBrowser viewer = admins.loginWith("exposure:VIEW");

            // When
            JsonNode content = viewer.json(viewer.get(BASE + "/findings/" + row.get("id")
                    .asLong() + "/content"));

            // Then
            assertThat(List.of(row.get("contentViewable")
                    .asBoolean(),
                    content.get("title")
                            .asString(),
                    content.get("body")
                            .asString(),
                    auditCount("personal-data.view")))
                    .containsExactly(true, "메모", "번호는 " + RESIDENT, 1);
        }

        private static int contentStatus(AdminBrowser admin, JsonNode row) {
            return admin.get(BASE + "/findings/" + row.get("id")
                    .asLong() + "/content")
                    .getStatus();
        }

        @Test
        @DisplayName("노출 점검의 조회 권한이 없으면 글의 내용을 열 수 없다")
        void content_withoutViewPermission_forbidden() {
            // Given
            JsonNode row = hideNote();

            // When
            int status = contentStatus(admins.loginWith("test:VIEW", "test:DELETE"), row);

            // Then
            assertThat(status).isEqualTo(403);
        }

        @Test
        @DisplayName("처리 전인 글은 열리고, \"문제없음\"으로 닫으면 처리할 일이 없으므로 더는 열리지 않는다")
        void content_dismissedNote_isNotFound() {
            // Given
            TestExposureSources.Notes.STATES.put(1L, ExposureSource.TargetState.VISIBLE);
            exposures.scan();
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            JsonNode open = firstFinding(admin);
            int before = contentStatus(admin, open);

            // When
            JsonNode closed = admin.json(admin.postJson(BASE + "/findings/" + open.get("id")
                    .asLong() + "/dismiss", "{\"version\":"
                            + open.get("version")
                                    .asLong()
                            + ",\"note\":\"지어낸 번호\"}"));

            // Then
            assertThat(List.of(before, contentStatus(admin, closed), closed.get("contentViewable")
                    .asBoolean(),
                    closed.get("contentClosed")
                            .asBoolean()))
                    .containsExactly(200, 404, false, false);
        }

        @Test
        @DisplayName("점검에서 지운 글은 더는 열리지 않는다")
        void content_deletedNote_isNotFound() {
            // Given
            JsonNode row = hideNote();
            delete(deleter(), row, "노출된 번호");

            // When
            int status = contentStatus(admins.loginWith("exposure:VIEW"), row);

            // Then
            assertThat(status).isEqualTo(404);
        }

        @Test
        @DisplayName("관리 화면이 있는 글은 그 화면에서 보므로 점검에서 내용을 열지 않는다")
        void content_articleWithAdminScreen_isNotFound() {
            // Given
            createPublished("공지", "<p>신청자 " + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser viewer = admins.loginWith("exposure:VIEW");
            JsonNode row = firstFinding(viewer);

            // When
            MockHttpServletResponse response = viewer.get(BASE + "/findings/" + row.get("id")
                    .asLong() + "/content");

            // Then
            assertThat(row.get("contentViewable")
                    .asBoolean() + " " + response.getStatus()).isEqualTo("false 404");
        }

        @Test
        @DisplayName("그 글을 다루는 메뉴의 삭제 권한이 있으면 지우고 점검 행도 그 자리에서 사라진다")
        void delete_withMenuPermission_deletesTargetAndRow() {
            // Given
            JsonNode row = hideNote();

            // When
            MockHttpServletResponse response = delete(deleter(), row, "노출된 번호");

            // Then
            assertThat(List.of(response.getStatus(), TestExposureSources.Notes.STATES.size(), findingCount("HIDDEN")))
                    .containsExactly(204, 0, 0);
        }

        @Test
        @DisplayName("지운 사유가 감사 로그에 남는다")
        void delete_withReason_recordsReasonInAudit() {
            // Given
            JsonNode row = hideNote();

            // When
            delete(deleter(), row, "노출된 번호");

            // Then
            assertThat(auditDetail("exposure.delete")).contains("\"reason\": \"노출된 번호\"");
        }

        @Test
        @DisplayName("회원이 쓴 글을 지우면 그 회원에게 종류와 쓴 때를 한 번 알린다")
        void delete_memberNote_notifiesAuthorOnce() {
            // Given
            TestExposureSources.Notes.AUTHORS.put(1L, AUTHOR);
            JsonNode row = hideNote();

            // When
            delete(deleter(), row, "노출된 번호");

            // Then
            assertThat(TestExposureSources.NOTIFIED).containsExactly(
                    "7 test.exposure-note.delete-notice 2026-11-01T00:00:00Z");
        }

        @Test
        @DisplayName("쓴 회원이 없는 글(탈퇴한 회원이 남긴 글)을 지우면 아무에게도 알리지 않는다")
        void delete_noteWithoutAuthor_notifiesNobody() {
            // Given
            JsonNode row = hideNote();

            // When
            int status = delete(deleter(), row, "노출된 번호").getStatus();

            // Then
            assertThat(List.of(status, TestExposureSources.NOTIFIED.size())).containsExactly(204, 0);
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        @DisplayName("작성자에게 알리는지를 삭제하기 전의 안내와 감사 로그에서 같게 볼 수 있다")
        void delete_note_showsAndRecordsWhetherAuthorIsNotified(boolean written) {
            // Given
            if (written) {
                TestExposureSources.Notes.AUTHORS.put(1L, AUTHOR);
            }
            JsonNode row = hideNote();

            // When
            delete(deleter(), row, "노출된 번호");

            // Then
            assertThat(List.of(row.get("deletion")
                    .get("notifiesAuthor")
                    .asBoolean(),
                    auditDetail("exposure.delete").contains("\"authorNotified\": " + written)))
                    .containsExactly(written, true);
        }

        @Test
        @DisplayName("삭제가 실패하면 작성자에게 알리지 않는다")
        void delete_targetRemains_notifiesNobody() {
            // Given
            TestExposureSources.Notes.AUTHORS.put(1L, AUTHOR);
            JsonNode row = hideNote();
            AdminPrincipal admin = new AdminPrincipal(1, "root", "최고관리자", 1, "최고관리자", true, Set.of(), null);
            TestExposureSources.Notes.DELETE_NOTHING.set(true);

            // When
            Throwable thrown = catchThrowable(() -> exposures.delete(admin, row.get("id")
                    .asLong(),
                    row.get("version")
                            .asLong(),
                    "노출된 번호"));

            // Then
            assertThat(thrown).isInstanceOf(IllegalStateException.class)
                    .satisfies(error -> assertThat(TestExposureSources.NOTIFIED).isEmpty());
        }

        @Test
        @DisplayName("노출 점검의 수정 권한만 있으면 403이고 글과 행이 그대로다")
        void delete_updateOnly_forbidden() {
            // Given
            JsonNode row = hideNote();

            // When
            MockHttpServletResponse response = delete(admins.loginWith("exposure:VIEW", "exposure:UPDATE"), row,
                    "노출된 번호");

            // Then
            assertThat(List.of(response.getStatus(), TestExposureSources.Notes.STATES.size(), findingCount("HIDDEN")))
                    .containsExactly(403, 1, 1);
        }

        @Test
        @DisplayName("노출 점검의 수정 권한이 없으면 그 글의 삭제 권한이 있어도 403이다")
        void delete_viewOnlyWithMenuDelete_forbidden() {
            // Given
            JsonNode row = hideNote();

            // When
            MockHttpServletResponse response = delete(admins.loginWith("exposure:VIEW", "test:VIEW", "test:DELETE"),
                    row, "노출된 번호");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("사유가 비었으면 400이다")
        void delete_blankReason_badRequest() {
            // Given
            JsonNode row = hideNote();

            // When
            MockHttpServletResponse response = delete(deleter(), row, "  ");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("읽은 뒤 행이 바뀌었으면(작성자가 고침 등) 409이고 지우지 않는다")
        void delete_staleVersion_conflicts() {
            // Given
            JsonNode row = hideNote();
            transactions.executeWithoutResult(status -> exposures.recordAuthorEdit(Owner.of(
                    TestExposureSources.Notes.TYPE, 1), Map.of("body", "고쳤습니다")));

            // When
            MockHttpServletResponse response = delete(deleter(), row, "노출된 번호");

            // Then
            assertThat(List.of(response.getStatus(), TestExposureSources.Notes.STATES.size())).containsExactly(409, 1);
        }

        @Test
        @DisplayName("숨기지 않은(처리 전) 글은 여기서 지울 수 없다(409)")
        void delete_openFinding_conflicts() {
            // Given
            TestExposureSources.Notes.STATES.put(1L, ExposureSource.TargetState.VISIBLE);
            exposures.scan();
            AdminBrowser admin = deleter();

            // When
            MockHttpServletResponse response = delete(admin, firstFinding(admin), "노출된 번호");

            // Then
            assertThat(List.of(response.getStatus(), TestExposureSources.Notes.STATES.size())).containsExactly(409, 1);
        }

        @Test
        @DisplayName("관리 화면이 있는 콘텐츠 글은 여기서 지울 수 없고(409) 삭제 안내가 없다")
        void delete_contentWithScreen_conflicts() {
            // Given
            long id = createPublished("공개 글", "<p>" + RESIDENT + "</p>");
            exposures.scan();
            AdminBrowser admin = deleter();
            JsonNode row = admin.json(act(admin, firstFinding(admin), "hide"));

            // When
            MockHttpServletResponse response = delete(admin, row, "노출된 번호");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(row.get("deletion")
                    .isNull()), String.valueOf(TestArticles.statusInDb(id)))).containsExactly("409", "true", "HIDDEN");
        }

        @Test
        @DisplayName("기능이 글을 지우지 않고 돌아오면 실패로 보고 점검 행을 되돌린다")
        void delete_targetRemains_rollsBack() {
            // Given
            JsonNode row = hideNote();
            AdminPrincipal admin = new AdminPrincipal(1, "root", "최고관리자", 1, "최고관리자", true, Set.of(), null);
            TestExposureSources.Notes.DELETE_NOTHING.set(true);

            // When
            Throwable thrown = catchThrowable(() -> exposures.delete(admin, row.get("id")
                    .asLong(),
                    row.get("version")
                            .asLong(),
                    "노출된 번호"));

            // Then
            assertThat(thrown).isInstanceOf(IllegalStateException.class)
                    .satisfies(error -> assertThat(findingCount("HIDDEN")).isEqualTo(1));
        }
    }

    @Nested
    @DisplayName("requireDeletions 테스트")
    class RequireDeletionsTest {

        @Test
        @DisplayName("삭제 권한을 볼 메뉴가 등록되지 않았으면 앱이 시작하지 않는다")
        void requireDeletions_unknownMenu_throws() {
            // Given
            AdminMenus menus = new AdminMenus(List.of());

            // When
            Throwable thrown = catchThrowable(() -> exposures.requireDeletions(menus));

            // Then
            assertThat(thrown).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(TestExposureSources.Notes.TYPE);
        }

        @Test
        @DisplayName("메뉴에 삭제 동작이 없으면 앱이 시작하지 않는다")
        void requireDeletions_menuWithoutDelete_throws() {
            // Given
            AdminMenus menus = new AdminMenus(List.of(AdminMenu.site("test", "test.menu", AdminMenuGroup.CONTENT,
                    PermissionAction.VIEW)));

            // When
            Throwable thrown = catchThrowable(() -> exposures.requireDeletions(menus));

            // Then
            assertThat(thrown).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("removeAllowedValue 테스트")
    class RemoveAllowedValueTest {

        @Test
        @DisplayName("허용 값을 지우면 목록에서 사라지고 다음 점검이 그 값을 다시 찾는다")
        void removeAllowedValue_existing_isFoundAgain() {
            // Given
            createPublished("후원 안내", "<p>후원 계좌: 신한은행 110-482-937164</p>");
            AdminBrowser admin = admins.loginWith("exposure:VIEW", "exposure:UPDATE");
            long id = admin.json(admin.postJson(BASE + "/allowed-values",
                    "{\"value\":\"110-482-937164\",\"description\":\"후원 계좌\"}"))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.delete(BASE + "/allowed-values/" + id);

            // Then
            exposures.scan();
            assertThat(response.getStatus() + " " + admin.json(admin.get(BASE + "/allowed-values"))
                    .size() + " " + findingCount("OPEN")).isEqualTo("204 0 1");
        }
    }
}
