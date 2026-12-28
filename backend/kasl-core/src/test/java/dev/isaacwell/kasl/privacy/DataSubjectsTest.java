package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 제공 기록·대장의 대상 정보주체와 정보주체 찾기: 찾기의 권한과 열람 기록, 묶음 명단의 고정과 인원, 파기된 원천의 연결 정리, 감사 로그의 100개 나누기, 열람 요구의 "제3자 제공 현황". 테스트 앱에는
 * 회원·댓글 모듈이 없어 고를 수 있는 종류는 코어의 폼 제출뿐이다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class DataSubjectsTest {

    private static final String SUBJECTS = "/api/admin/data-subjects";

    private static final String PROVISIONS = "/api/admin/privacy-provisions";

    private static final String REQUESTS = "/api/admin/privacy-requests";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ProvisionLedger ledger;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 문의 폼 제출 한 건을 바로 넣는다(제출 화면의 검사는 폼 테스트가 본다). */
    private static long createSubmission(String name, String email) {
        return createValues(TestForms.INQUIRY, "{\"name\":\"" + name + "\",\"email\":\"" + email
                + "\",\"message\":\"문의\"}");
    }

    private static long createValues(String form, String values) {
        return TestArticles.db()
                .sql("""
                        INSERT INTO kasl.form_submission (form_key, field_values, locale, status, purge_at, created_at,
                                version)
                        VALUES (:form, CAST(:values AS jsonb), 'ko', 'RECEIVED', '2027-01-01T00:00:00Z',
                                '2025-12-20T00:00:00Z', 0)
                        RETURNING id
                        """)
                .param("form", form)
                .param("values", values)
                .query((result, row) -> result.getLong(1))
                .single();
    }

    /** 그 기록을 대상으로 한 열람 요구 한 건을 접수하고 id를 돌려준다. */
    private long createRequest(String ref) {
        AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");
        return handler.json(handler.postJson(REQUESTS, PrivacyRequestsTest.ACCESS.replace("\"version\"",
                "\"subjectRefs\":[\"" + ref + "\"],\"version\"")))
                .get("id")
                .asLong();
    }

    private static long count(String sql) {
        return TestArticles.db()
                .sql(sql)
                .query((result, row) -> result.getLong(1))
                .single();
    }

    /** 대장 행의 입력. 대상 구역은 그대로 넣는다. */
    private static String provision(String useType, String visibility, String scopes) {
        return "{\"useType\":\"" + useType + "\",\"status\":\"PROVIDED\",\"recipientOrg\":\"가상 행사 대행사 "
                + visibility
                + "\",\"purpose\":\"행사 운영\",\"basisArticle\":\"A18_2\",\"basisItem\":1,\"items\":\"이름, 이메일\","
                + "\"providedOn\":\"" + PrivacyRequestsTest.TODAY + "\",\"limitationRequest\":\"행사 뒤 파기\","
                + "\"visibility\":\"" + visibility + "\""
                + ("HIDDEN".equals(visibility) ? ",\"hiddenBasis\":\"가상법 제3조\"" : "")
                + ",\"choiceReason\":\"시험\",\"scopes\":" + scopes + ",\"version\":0}";
    }

    private static String picked(List<Long> ids) {
        return "[{\"method\":\"PICKED\",\"subjectType\":\"form-submission\",\"subjectRefs\":[" + ids.stream()
                .map(id -> "\"form-submission:" + id + "\"")
                .collect(Collectors.joining(",")) + "]}]";
    }

    @Nested
    @DisplayName("찾기 테스트")
    class SearchTest {

        @Test
        @DisplayName("회원 모듈이 없는 사이트의 종류 목록에는 폼 제출만 있고, 묶음은 제공 대장에서만 쓴다")
        void kinds_withoutMemberModule_listsFormSubmissionOnly() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode provisions = admin.json(admin.get(SUBJECTS + "/kinds?context=provisions"));
            JsonNode audit = admin.json(admin.get(SUBJECTS + "/kinds?context=audit"));

            // Then
            assertThat(provisions.get("items")
                    .size() + " "
                    + provisions.at("/items/0/type")
                            .asString()
                    + " " + provisions.at("/items/0/canGroup")
                            .asBoolean()
                    + " " + provisions.at("/items/0/groupFields/0/kind")
                            .asString()
                    + " " + audit.at("/items/0/canGroup")
                            .asBoolean())
                    .isEqualTo("1 form-submission true select false");
        }

        @Test
        @DisplayName("찾은 결과는 이메일을 가려 보이고 열람 기록에 참조를 남기며 찾은 말은 남기지 않는다")
        void search_byEmail_masksAndRecordsAccessWithoutQuery() {
            // Given
            long id = createSubmission("김가상", "visitor-77@example.com");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode found = admin.json(admin.get(SUBJECTS
                    + "/search?context=provisions&type=form-submission&q=visitor-77@example.com"));

            // Then
            String audit = TestArticles.db()
                    .sql("""
                            SELECT subject_ref || ' ' || detail::text FROM kasl_audit.audit_log
                             WHERE action = 'personal-data.list' ORDER BY id DESC LIMIT 1
                            """)
                    .query(String.class)
                    .single();
            assertThat(found.at("/items/0/ref")
                    .asString() + " "
                    + found.at("/items/0/secondary")
                            .asString()
                    + " " + found.get("totalItems")
                            .asInt()
                    + " " + audit.startsWith("form-submission:" + id + " ") + " " + audit.contains("visitor"))
                    .isEqualTo("form-submission:" + id + " vi***@example.com 1 true false");
        }

        @ParameterizedTest(name = "{0} → {1}건")
        @CsvSource({"김가, 0", "김가상, 1", "김 가상, 1", "비밀스러운, 0", "비공개 제목, 0", "press, 0", "hong-01, 0", "example.com, 0",
                "HONG-0199@Example.com, 1", "010-0000-1234, 1", "01000001234, 1", "0000-1234, 0", "0000, 0"})
        @DisplayName("폼 제출은 이름·이메일·전화번호의 전체로만 찾고 본문·제목·고르는 칸으로는 찾지 않는다")
        void search_formSubmission_matchesWholeValuesOnly(String query, int expected) {
            // Given
            createValues(TestForms.INQUIRY, "{\"name\":\"김가상\",\"email\":\"hong-0199@example.com\","
                    + "\"phone\":\"010-0000-1234\",\"topic\":\"press\",\"subject\":\"비공개 제목\","
                    + "\"message\":\"비밀스러운 사정\"}");
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            JsonNode found = handler.json(handler.get(SUBJECTS
                    + "/search?context=privacy-requests&type=form-submission&q=" + query));

            // Then
            assertThat(found.get("items")
                    .size()).isEqualTo(expected);
        }

        @Test
        @DisplayName("코드에서 없어진 폼의 제출은 번호로만 찾는다")
        void search_removedForm_matchesNumberOnly() {
            // Given
            long id = createValues("removed-form", "{\"name\":\"김가상\"}");
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");
            String query = "/search?context=privacy-requests&type=form-submission&q=";

            // When
            int byName = handler.json(handler.get(SUBJECTS + query + "김가상"))
                    .get("items")
                    .size();
            int byNumber = handler.json(handler.get(SUBJECTS + query + "%06d".formatted(id)))
                    .get("items")
                    .size();

            // Then
            assertThat(List.of(byName, byNumber)).containsExactly(0, 1);
        }

        @Test
        @DisplayName("찾은 것이 없어도 열람 기록을 남긴다: 건수 0과 종류만 있고 찾은 말은 없다")
        void search_noResult_recordsAttemptWithoutQuery() {
            // Given
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            handler.get(SUBJECTS + "/search?context=privacy-requests&type=form-submission&q=nobody@example.com");

            // Then
            String audit = TestArticles.db()
                    .sql("""
                            SELECT count(*) || ' ' || min(detail ->> 'count') || ' ' || min(detail ->> 'type') || ' '
                                   || bool_or(audit_log::text LIKE '%nobody%')
                              FROM kasl_audit.audit_log WHERE action = 'personal-data.list'
                            """)
                    .query(String.class)
                    .single();
            assertThat(audit).isEqualTo("1 0 form-submission false");
        }

        @Test
        @DisplayName("조회 권한만 있으면 어느 요구의 기록인지 꼭 적고, 그 요구에 이어지지 않은 기록은 없는 기록과 같은 답을 받는다")
        void describe_requestViewer_seesOnlySubjectsOfThatRequest() {
            // Given
            long own = createSubmission("김가상", "own@example.com");
            long other = createSubmission("이가상", "other@example.com");
            long requestId = createRequest("form-submission:" + own);
            AdminBrowser viewer = admins.loginWith("privacy-requests:VIEW");
            String refs = "\"refs\":[\"form-submission:" + own + "\",\"form-submission:" + other
                    + "\",\"test-article:5\"]}";

            // When
            MockHttpServletResponse withoutRequest = viewer.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"privacy-requests\"," + refs);
            JsonNode described = viewer.json(viewer.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"privacy-requests\",\"requestId\":" + requestId + "," + refs));

            // Then
            assertThat(PrivacyRequestsTest.errorField(viewer, withoutRequest) + " " + described.get("items")
                    .size() + " "
                    + described.at("/items/0/ref")
                            .asString()
                    + " " + described.get("missing"))
                    .isEqualTo("400 requestId 1 form-submission:" + own + " [\"form-submission:" + other
                            + "\",\"test-article:5\"]");
        }

        @Test
        @DisplayName("정보주체 요구의 자리에서 한 번에 다시 보이는 기록은 요구 하나의 상한까지이고, 제공 대장은 그대로다")
        void describe_requestContext_limitsRefs() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String refs = IntStream.rangeClosed(1, 101)
                    .mapToObj(id -> "\"form-submission:" + id + "\"")
                    .collect(Collectors.joining(","));

            // When
            MockHttpServletResponse requests = admin.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"privacy-requests\",\"refs\":[" + refs + "]}");
            int provisions = admin.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"provisions\",\"refs\":[" + refs + "]}")
                    .getStatus();

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, requests) + " " + provisions).isEqualTo("400 refs 200");
        }

        @Test
        @DisplayName("찾는 말이 2자보다 짧으면 400이다")
        void search_shortQuery_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin
                    .get(SUBJECTS + "/search?context=provisions&type=form-submission&q=a");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 q");
        }

        @Test
        @DisplayName("제공 대장의 찾기는 최고관리자의 재인증이 필요하고, 정보주체 요구의 찾기는 그 메뉴의 등록 권한으로 쓴다")
        void search_permissions_followTheScreen() {
            // Given
            createSubmission("김가상", "visitor@example.com");
            AdminBrowser notReauthenticated = admins.loginAsSuperAdmin();
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");
            AdminBrowser viewer = admins.loginWith("privacy-requests:VIEW");
            String query = "&type=form-submission&q=visitor";

            // When
            int superWithoutReauth = notReauthenticated.get(SUBJECTS + "/search?context=provisions" + query)
                    .getStatus();
            int handlerRequests = handler.get(SUBJECTS + "/search?context=privacy-requests" + query)
                    .getStatus();
            int handlerProvisions = handler.get(SUBJECTS + "/search?context=provisions" + query)
                    .getStatus();
            int viewerRequests = viewer.get(SUBJECTS + "/search?context=privacy-requests" + query)
                    .getStatus();

            // Then
            assertThat(List.of(superWithoutReauth, handlerRequests, handlerProvisions, viewerRequests))
                    .containsExactly(403, 200, 403, 403);
        }

        @Test
        @DisplayName("정보주체 요구의 조회 권한만 있어도 상세에서 고른 기록의 이름(종류 목록, describe)은 본다")
        void describe_requestViewer_seesNamesButCannotSearch() {
            // Given
            long submission = createSubmission("김가상", "visitor@example.com");
            long requestId = createRequest("form-submission:" + submission);
            AdminBrowser viewer = admins.loginWith("privacy-requests:VIEW");
            AdminBrowser stranger = admins.loginWith();

            // When
            int kinds = viewer.get(SUBJECTS + "/kinds?context=privacy-requests")
                    .getStatus();
            int described = viewer.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"privacy-requests\",\"requestId\":" + requestId + ",\"refs\":[\"form-submission:"
                            + submission + "\"]}")
                    .getStatus();
            int strangerDescribed = stranger.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"privacy-requests\",\"refs\":[\"form-submission:" + submission + "\"]}")
                    .getStatus();

            // Then
            assertThat(List.of(kinds, described, strangerDescribed)).containsExactly(200, 200, 403);
        }

        @Test
        @DisplayName("폼 제출을 다시 보이면 그 폼의 키가 함께 와 관리 화면이 상세로 가는 링크를 만든다")
        void describe_formSubmission_carriesFormKey() {
            // Given
            long id = createSubmission("김가상", "visitor@example.com");
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode described = admin.json(admin.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"privacy-requests\",\"refs\":[\"form-submission:" + id + "\"]}"));

            // Then
            assertThat(described.at("/items/0/parent")
                    .asString()).isEqualTo(TestForms.INQUIRY);
        }

        @Test
        @DisplayName("고른 기록을 다시 보이면 파기된 것은 missing에 담긴다")
        void describe_deletedSubmission_isMissing() {
            // Given
            long kept = createSubmission("김가상", "kept@example.com");
            long gone = createSubmission("이가상", "gone@example.com");
            TestArticles.db()
                    .sql("DELETE FROM kasl.form_submission WHERE id = :id")
                    .param("id", gone)
                    .update();
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode described = admin.json(admin.postJson(SUBJECTS + "/describe",
                    "{\"context\":\"provisions\",\"refs\":[\"form-submission:" + kept + "\",\"form-submission:" + gone
                            + "\"]}"));

            // Then
            assertThat(described.get("items")
                    .size() + " "
                    + described.at("/missing/0")
                            .asString())
                    .isEqualTo("1 form-submission:" + gone);
        }
    }

    @Nested
    @DisplayName("대상 구역 테스트")
    class ScopeTest {

        @Test
        @DisplayName("대상 구역이 없으면 대장에 적지 않는다")
        void record_withoutScopes_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", "[]"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 scopes");
        }

        @Test
        @DisplayName("묶음은 기준일의 명단을 고정한다: 등록 뒤 들어온 제출은 명단에 들지 않고 등록 때 인원이 남는다")
        void record_group_freezesListAndCount() {
            // Given
            createSubmission("김가상", "a@example.com");
            createSubmission("이가상", "b@example.com");
            AdminBrowser admin = createSuperAdmin();
            String group = "[{\"method\":\"GROUP\",\"subjectType\":\"form-submission\",\"condition\":{\"form\":\""
                    + TestForms.INQUIRY + "\"},\"asOf\":\"" + PrivacyRequestsTest.TODAY + "\",\"confirmedCount\":2}]";

            // When
            JsonNode preview = admin.json(admin.postJson(SUBJECTS + "/group-preview",
                    "{\"context\":\"provisions\",\"type\":\"form-submission\",\"condition\":{\"form\":\""
                            + TestForms.INQUIRY + "\"},\"asOf\":\"" + PrivacyRequestsTest.TODAY + "\"}"));
            JsonNode created = admin.json(admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", group)));
            long later = createSubmission("박가상", "c@example.com");
            JsonNode detail = admin.json(admin.get(PROVISIONS + "/" + created.get("id")
                    .asLong()));

            // Then
            long linkedLater = count("SELECT count(*) FROM kasl.privacy_provision_subject WHERE subject_id = " + later);
            assertThat(preview.get("count")
                    .asInt() + " "
                    + detail.at("/scopes/0/countAtRecord")
                            .asInt()
                    + " " + detail.at("/scopes/0/countNow")
                            .asInt()
                    + " " + linkedLater + " " + detail.at("/scopes/0/conditionSummary")
                            .asString()
                            .startsWith("폼 제출"))
                    .isEqualTo("2 2 2 0 true");
        }

        @Test
        @DisplayName("묶음의 확인한 인원이 지금 명단과 다르면 409로 다시 확인하게 한다")
        void record_groupCountChanged_isConflict() {
            // Given
            createSubmission("김가상", "a@example.com");
            AdminBrowser admin = createSuperAdmin();
            String group = "[{\"method\":\"GROUP\",\"subjectType\":\"form-submission\",\"asOf\":\""
                    + PrivacyRequestsTest.TODAY + "\",\"confirmedCount\":5}]";

            // When
            MockHttpServletResponse response = admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", group));

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("code")
                    .asString()).isEqualTo("409 group-count-changed");
        }

        @Test
        @DisplayName("대상이 100명을 넘으면 감사 로그의 첫 행에 100개, 이어지는 행에 나머지를 남긴다")
        void record_manySubjects_splitsAuditByHundred() {
            // Given
            List<Long> ids = new ArrayList<>();
            for (int i = 0; i < 150; i++) {
                ids.add(createSubmission("가상" + i, "v" + i + "@example.com"));
            }
            AdminBrowser admin = createSuperAdmin();

            // When
            int status = admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", picked(ids)))
                    .getStatus();

            // Then
            String refs = TestArticles.db()
                    .sql("""
                            SELECT string_agg(cardinality(string_to_array(subject_ref, ','))::text, ' ' ORDER BY id)
                              FROM kasl_audit.audit_log
                             WHERE action IN ('privacy.provision.register', 'privacy.provision.subjects')
                            """)
                    .query(String.class)
                    .single();
            assertThat(status + " " + refs).isEqualTo("201 100 50");
        }

        @Test
        @DisplayName("밤 작업은 원천이 파기된 연결을 지우고 건수만 감사 로그에 남긴다. 등록 때 인원은 남는다")
        void purgeMissingSubjects_deletedSource_removesLink() {
            // Given
            long kept = createSubmission("김가상", "a@example.com");
            long gone = createSubmission("이가상", "b@example.com");
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", picked(List.of(kept,
                    gone)))))
                    .get("id")
                    .asLong();
            TestArticles.db()
                    .sql("DELETE FROM kasl.form_submission WHERE id = :id")
                    .param("id", gone)
                    .update();

            // When
            long removed = ledger.purgeMissingSubjects();

            // Then
            PrivacyProvision.Scope scope = ledger.find(id)
                    .orElseThrow()
                    .scopes()
                    .get(0);
            String audit = TestArticles.db()
                    .sql("""
                            SELECT coalesce(subject_ref, '-') || ' ' || (detail ->> 'count') FROM kasl_audit.audit_log
                             WHERE action = 'privacy.provision.subject-purge'
                            """)
                    .query(String.class)
                    .single();
            assertThat(removed + " " + scope.countAtRecord() + " " + scope.countNow() + " " + scope.subjectRefs()
                    + " " + audit).isEqualTo("1 2 1 [form-submission:" + kept + "] - 1");
        }

        @Test
        @DisplayName("묶음의 명단을 새 기준일로 다시 만들면 그 사이 더해진 사람까지 이어진다")
        void rebuild_groupScope_includesLaterSubmission() {
            // Given
            createSubmission("김가상", "a@example.com");
            AdminBrowser admin = createSuperAdmin();
            JsonNode created = admin.json(admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN",
                    "[{\"method\":\"GROUP\",\"subjectType\":\"form-submission\",\"asOf\":\"" + PrivacyRequestsTest.TODAY
                            + "\",\"confirmedCount\":1}]")));
            createSubmission("이가상", "b@example.com");

            // When
            MockHttpServletResponse response = admin.postJson(PROVISIONS + "/" + created.get("id")
                    .asLong() + "/scopes/"
                    + created.at("/scopes/0/id")
                            .asLong()
                    + "/rebuild",
                    "{\"asOf\":\"" + PrivacyRequestsTest.TODAY
                            + "\",\"confirmedCount\":2,\"reason\":\"늦게 들어온 신청 포함\",\"version\":" + created.get(
                                    "version")
                                    .asLong()
                            + "}");

            // Then
            JsonNode scope = admin.json(admin.get(PROVISIONS + "/" + created.get("id")
                    .asLong()))
                    .at("/scopes/0");
            assertThat(response.getStatus() + " " + scope.get("countAtRecord")
                    .asInt() + " "
                    + scope.get("countNow")
                            .asInt())
                    .isEqualTo("200 2 2");
        }

        @Test
        @DisplayName("고친 대상은 사유가 꼭 있고, 더한 사람과 뺀 사람이 감사 로그에 남는다")
        void update_pickedScope_requiresReasonAndAuditsChange() {
            // Given
            long first = createSubmission("김가상", "a@example.com");
            long second = createSubmission("이가상", "b@example.com");
            AdminBrowser admin = createSuperAdmin();
            JsonNode created = admin.json(admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", picked(List
                    .of(first)))));
            long id = created.get("id")
                    .asLong();
            long scopeId = created.at("/scopes/0/id")
                    .asLong();
            String changed = provision("THIRD_PARTY", "SHOWN", "[{\"id\":" + scopeId
                    + ",\"method\":\"PICKED\",\"subjectRefs\":[\"form-submission:" + second + "\"]}]");

            // When
            int withoutReason = admin.putJson(PROVISIONS + "/" + id, changed)
                    .getStatus();
            JsonNode updated = admin.json(admin.putJson(PROVISIONS + "/" + id, changed.replace("\"version\":0",
                    "\"reason\":\"대상 정정\",\"version\":0")));

            // Then
            String audit = TestArticles.db()
                    .sql("""
                            SELECT subject_ref FROM kasl_audit.audit_log WHERE action = 'privacy.provision.update'
                            """)
                    .query(String.class)
                    .single();
            assertThat(withoutReason + " " + updated.at("/scopes/0/subjectRefs/0")
                    .asString() + " " + audit).isEqualTo("400 form-submission:" + second + " form-submission:" + second
                            + ",form-submission:" + first);
        }

        @Test
        @DisplayName("다음 회차 적기는 대상 구역을 복사하고 제공한 날을 비우며 첫 회차로 잇는다")
        void next_copiesScopesAndLinksSeries() {
            // Given
            long first = createSubmission("김가상", "a@example.com");
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", picked(List.of(
                    first)))))
                    .get("id")
                    .asLong();

            // When
            JsonNode draft = admin.json(admin.get(PROVISIONS + "/" + id + "/next"));

            // Then
            assertThat(draft.get("seriesOf")
                    .asLong() + " "
                    + draft.get("providedOn")
                            .isNull()
                    + " " + draft.at("/scopes/0/subjectRefs/0")
                            .asString())
                    .isEqualTo(id + " true form-submission:" + first);
        }
    }

    @Nested
    @DisplayName("열람 요구의 제3자 제공 현황 테스트")
    class AccessTest {

        @Test
        @DisplayName("요구의 기록에 이어진 보임 행만 제3자 제공과 목적 외 이용으로 나눠 보이고, 숨김 행은 보이지 않는다")
        void provisions_splitByUseType_hidesHiddenRows() {
            // Given
            long submission = createSubmission("김가상", "a@example.com");
            AdminBrowser superAdmin = createSuperAdmin();
            String scope = picked(List.of(submission));
            superAdmin.postJson(PROVISIONS, provision("THIRD_PARTY", "SHOWN", scope));
            superAdmin.postJson(PROVISIONS, provision("THIRD_PARTY", "HIDDEN", scope));
            superAdmin.postJson(PROVISIONS, provision("PURPOSE_OUT_USE", "SHOWN", scope));
            // 제공하지 않은 요청은 제공 현황이 아니다
            assertThat(superAdmin.postJson(PROVISIONS, ProvisionLedgerTest.notProvided("REFUSED", "")
                    .replace(ProvisionLedgerTest.UNLISTED, "\"scopes\":" + scope))
                    .getStatus()).as("거절한 요청의 기록")
                    .isEqualTo(201);
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");
            long requestId = handler.json(handler.postJson(REQUESTS, PrivacyRequestsTest.ACCESS.replace(
                    "\"version\":0", "\"subjectRefs\":[\"form-submission:" + submission + "\"],\"version\":0")))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = handler.get(REQUESTS + "/" + requestId + "/provisions");

            // Then
            JsonNode view = handler.json(response);
            assertThat(view.get("thirdParty")
                    .size() + " "
                    + view.get("additionalUses")
                            .size()
                    + " " + view.get("unlisted")
                            .size()
                    + " " + view.toString()
                            .contains("HIDDEN"))
                    .isEqualTo("1 1 0 false");
        }

        @Test
        @DisplayName("사이트 기록 밖의 사람 보임 행이 있으면 열람 요구를 결정할 때 행마다 원본 명단 확인 결과가 꼭 있다")
        void decide_withUnlisted_requiresCheckPerRow() {
            // Given
            AdminBrowser superAdmin = createSuperAdmin();
            long provisionId = superAdmin.json(superAdmin.postJson(PROVISIONS, ProvisionLedgerTest.SPECIAL_LAW))
                    .get("id")
                    .asLong();
            AdminBrowser handler = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long requestId = handler.json(handler.postJson(REQUESTS, PrivacyRequestsTest.ACCESS))
                    .get("id")
                    .asLong();
            String decision = "{\"identityCheck\":\"신분증 확인\",\"outcome\":\"DONE\",\"version\":0";

            // When
            MockHttpServletResponse without = handler.postJson(REQUESTS + "/" + requestId + "/decision", decision
                    + "}");
            MockHttpServletResponse with = handler.postJson(REQUESTS + "/" + requestId + "/decision", decision
                    + ",\"unlistedChecks\":[{\"provisionId\":" + provisionId + ",\"included\":false}]}");

            // Then
            JsonNode view = handler.json(handler.get(REQUESTS + "/" + requestId + "/provisions"));
            assertThat(PrivacyRequestsTest.errorField(handler, without) + " " + with.getStatus() + " " + view.at(
                    "/unlisted/0/sources/0/sourceLocation")
                    .asString()
                    + " " + view.at("/unlisted/0/check/included")
                            .asBoolean())
                    .isEqualTo("400 unlistedChecks 200 총무팀 종이 명부 false");
        }
    }
}
