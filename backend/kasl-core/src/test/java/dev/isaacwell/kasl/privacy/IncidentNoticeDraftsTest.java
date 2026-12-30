package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.INCIDENTS;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.OTHER_TEXT;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.answers;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.confirmed;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.createDraft;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.draftPath;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.leaked;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.ok;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.privacy.internal.IncidentNoticeDraftController;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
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
 * 유출 통지문 (개인정보 보호법 제34조): 관리자가 미리보기로 확인한 글과 받는 사람의 메일, 남는 기록이 같은지와, 확인하지 않은 글이나 빠진 글이 나가지 않는지를 실제 DB와 발송 대기로 본다.
 */
// 언어 둘을 켠 설정이 필요하다. 앱을 하나 더 띄우지 않게 첫 HTML 테스트와 같은 설정(같은 앱 컨텍스트)을 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class IncidentNoticeDraftsTest {

    private static final String VISITOR = "visitor-0199@example.com";

    private static final String ENGLISH_VISITOR = "visitor-en-0199@example.com";

    private static final String ADMIN_EMAIL = "admin-0199@example.org";

    private static final String TARGET = "{\"forms\":[{\"formKey\":\"" + TestForms.INQUIRY
            + "\"}],\"from\":\"2025-12-01T00:00:00Z\",\"until\":\"2026-01-02T00:00:00Z\"}";

    private static final String HOW = ",\"whenAndHow\":\"시험용 경위입니다\",\"measures\":[\"BLOCKED\"]";

    private static final String KOREAN_ONLY = "{\"en\":\"DEFAULT\"}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static long openIncident(AdminBrowser admin, String kind, String... groups) {
        return ok201(admin, admin.postJson(INCIDENTS, "{\"title\":\"시험 사고\",\"kind\":\"" + kind
                + "\",\"knownAt\":\"2026-01-01T00:00:00Z\",\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"" + String
                        .join("\",\"", groups)
                + "\"],\"subjectEstimate\":2,\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"NO\","
                + "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"2026-01-01T00:00:00Z\",\"version\":0}"))
                .get("id")
                .asLong();
    }

    private static JsonNode ok201(AdminBrowser admin, MockHttpServletResponse response) {
        assertThat(response.getStatus()).isEqualTo(201);
        return admin.json(response);
    }

    /** 문의 폼의 제출 하나. 접수 안내 메일은 비운다. */
    private void createSubmission(String email, String language) {
        admins.enforceRequiredDocuments();
        assertThat(admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                        "{\"values\":{\"name\":\"김가상\",\"email\":\"" + email
                                + "\",\"message\":\"문의합니다.\"},\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}")
                .getStatus()).as("제출 응답")
                .isEqualTo(201);
        TestArticles.db()
                .sql("UPDATE kasl.form_submission SET locale = :locale WHERE id = (SELECT max(id) FROM kasl.form_submission)")
                .param("locale", language)
                .update();
        outbox.deliverPending();
        mails.clear();
    }

    private static String notice(String confirmed) {
        return "{\"target\":" + TARGET + "," + confirmed + ",\"version\":0}";
    }

    private static MockHttpServletResponse send(AdminBrowser admin, long id, String body) {
        return admin.postJson(INCIDENTS + "/" + id + "/form-notices", body);
    }

    /** 메일이 나갔는지와 통지가 기록됐는지: "상태 코드 메일 수 통지 수". */
    private String outcome(AdminBrowser admin, long id, MockHttpServletResponse response) {
        outbox.deliverPending();
        return response.getStatus() + " " + mails.all()
                .size() + " "
                + admin.json(admin.get(INCIDENTS + "/" + id))
                        .get("notices")
                        .size();
    }

    private static String texts(String variant, String locale, String blocks, long version) {
        return "{\"variant\":\"" + variant + "\",\"locale\":\"" + locale + "\",\"blocks\":{" + blocks
                + "},\"version\":" + version + "}";
    }

    private void createAdminEmail() {
        TestArticles.db()
                .sql("UPDATE kasl.admin_user SET email = :email, email_verified_at = now()")
                .param("email", ADMIN_EMAIL)
                .update();
    }

    @Nested
    @DisplayName("forSend 테스트")
    class ForSendTest {

        @Test
        @DisplayName("미리보기의 제목·본문, 받는 사람의 메일, 통지 기록에 남는 글이 글자 단위로 같다")
        void forSend_previewMailAndRecord_areSame() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            ok(admin, admin.putJson(draftPath(id) + "/texts", "{\"variant\":\"ALL\",\"locale\":\"ko\","
                    + "\"subject\":\"직접 고친 제목\",\"blocks\":{\"closing\":\"첫 줄\\n둘째 줄\"},\"version\":" + version
                    + "}"));
            JsonNode preview = ok(admin, admin.postJson(draftPath(id) + "/preview",
                    "{\"variant\":\"ALL\",\"locale\":\"ko\"}")).get("preview");

            // When
            JsonNode incident = ok(admin, send(admin, id, notice(confirmed(admin, id, TARGET))));
            outbox.deliverPending();

            // Then
            MailMessage sent = mails.lastTo(VISITOR);
            assertThat(List.of(sent.subject() + "\n" + sent.text(), incident.at("/notices/0/contents/ko/subject")
                    .asString() + "\n"
                    + incident.at("/notices/0/contents/ko/text")
                            .asString()))
                    .containsOnly(preview.get("subject")
                            .asString() + "\n"
                            + preview.get("text")
                                    .asString());
            assertThat(sent.subject()).endsWith("] 직접 고친 제목");
        }

        @Test
        @DisplayName("경로 화면을 연 뒤 통지문이 수정됐으면 옛 버전도, 버전만 새로 맞춘 옛 해시도 409이고 메일과 기록이 없다")
        void forSend_staleVersionOrHash_sendsNothing() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            String old = confirmed(admin, id, TARGET);
            ok(admin, admin.putJson(draftPath(id) + "/texts", texts("ALL", "ko", "\"closing\":\"다른 창에서 고침\"",
                    version)));

            // When
            MockHttpServletResponse oldVersion = send(admin, id, notice(old));
            MockHttpServletResponse oldHash = send(admin, id, notice(old.replace("\"draftVersion\":" + version,
                    "\"draftVersion\":" + (version + 1))));

            // Then
            assertThat(List.of(outcome(admin, id, oldVersion), outcome(admin, id, oldHash), admin.json(oldHash)
                    .path("code")
                    .asString())).containsExactly("409 0 0", "409 0 0", "preview-stale");
        }

        @Test
        @DisplayName("통지문은 그대로여도 사이트 이름이 바뀌어 나갈 메일이 미리보기와 달라졌으면 보내지 않는다")
        void forSend_siteNameChanged_sendsNothing() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            String old = confirmed(admin, id, TARGET);
            settings.set(SiteSettings.SITE_NAME, "ko", "바뀐 이름", SettingChange.withoutReason());

            // When
            MockHttpServletResponse response = send(admin, id, notice(old));

            // Then
            assertThat(outcome(admin, id, response)).isEqualTo("409 0 0");
        }

        @Test
        @DisplayName("[통지 보내기]를 동시에 두 번 눌러도 받는 사람마다 한 통, 기록은 하나다")
        void forSend_concurrentRequests_sendOnce() throws Exception {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            AdminBrowser second = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            String body = notice(confirmed(admin, id, TARGET));
            CyclicBarrier barrier = new CyclicBarrier(2);

            // When
            List<Integer> statuses = new ArrayList<>();
            try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
                List<Future<Integer>> results = new ArrayList<>();
                for (AdminBrowser browser : List.of(admin, second)) {
                    results.add(executor.submit(() -> {
                        barrier.await();
                        return send(browser, id, body).getStatus();
                    }));
                }
                for (Future<Integer> result : results) {
                    statuses.add(result.get());
                }
            }
            outbox.deliverPending();

            // Then
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            assertThat(mails.to(VISITOR)).hasSize(1);
        }

        @Test
        @DisplayName("보내는 동안 다른 관리자가 통지문을 고쳐도, 나간 메일은 미리보기로 확인한 글이거나 아예 나가지 않는다")
        void forSend_concurrentEdit_neverSendsUnseenText() throws Exception {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            AdminBrowser editor = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            String body = notice(confirmed(admin, id, TARGET));
            CyclicBarrier barrier = new CyclicBarrier(2);

            // When
            int status;
            try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
                Future<Integer> sending = executor.submit(() -> {
                    barrier.await();
                    return send(admin, id, body).getStatus();
                });
                executor.submit(() -> {
                    barrier.await();
                    return editor.putJson(draftPath(id) + "/texts", texts("ALL", "ko",
                            "\"closing\":\"확인하지 않은 글\"", version))
                            .getStatus();
                })
                        .get();
                status = sending.get();
            }
            outbox.deliverPending();

            // Then
            assertThat(mails.to(VISITOR)).hasSize(status == 200 ? 1 : 0)
                    .allSatisfy(mail -> assertThat(mail.text()).doesNotContain("확인하지 않은 글"));
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource(delimiter = '|', value = {
                "대응조치에 답하지 않음 | \"NAME\" | ,\"whenAndHow\":\"시험용 경위입니다\" | {\"en\":\"DEFAULT\"} | [\"missing\"]",
                "영어를 받을 사람에게 보낼 글을 정하지 않음 | \"NAME\" | ,\"measures\":[\"BLOCKED\"] | {} | [\"language\"]",
                "번역하지 않은 칸이 남음 | \"NAME\" | ,\"whenAndHow\":\"시험용 경위입니다\",\"measures\":[\"BLOCKED\"] | {\"en\":\"WRITE\"} | [\"missing\"]",
                "주민등록번호가 유출됐는데 사고 기록은 아니요 | \"RRN\" | ,\"measures\":[\"BLOCKED\"] | {\"en\":\"DEFAULT\"} | [\"sensitive\"]"})
        @DisplayName("통지문이 완성되지 않았으면 저장은 되지만 발송은 400이고 메일과 기록이 없다")
        void forSend_incompleteDraft_sendsNothing(String reason, String item, String more, String languages,
                String problems) {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));
            JsonNode view = ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("FORM_SUBMITTERS", item
                    .replace("\"", "")), more, languages, 1)));

            // When
            MockHttpServletResponse response = send(admin, id, notice(confirmed(admin, id, TARGET)));

            // Then
            assertThat(List.of(view.get("problems")
                    .toString(), PrivacyRequestsTest.errorField(admin, response), outcome(admin, id, response)))
                    .containsExactly(problems, "400 draft", "400 0 0");
        }

        @Test
        @DisplayName("이 경로의 유출 대상에게 보낼 통지문이 없거나 유출 대상이 바뀌었으면 발송은 400이고 메일이 없다")
        void forSend_groupsChanged_sendsNothing() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS", "MEMBERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));
            ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("FORM_SUBMITTERS", "NAME") + ","
                    + leaked("MEMBERS", "EMAIL"), HOW, KOREAN_ONLY, 1)));
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_incident SET affected_groups = '{FORM_SUBMITTERS}'")
                    .update();

            // When
            MockHttpServletResponse response = send(admin, id, notice(confirmed(admin, id, TARGET)));

            // Then
            assertThat(outcome(admin, id, response)).isEqualTo("400 0 0");
        }

        @Test
        @DisplayName("유출된 항목이 유출 대상마다 다르면 폼 제출자에게는 폼 제출자의 통지문이 간다")
        void forSend_differentItems_sendsGroupText() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "MEMBERS", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));
            ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("MEMBERS", "NICKNAME") + "," + leaked(
                    "FORM_SUBMITTERS", "NAME", "INQUIRY"), HOW, KOREAN_ONLY, 1)));

            // When
            JsonNode incident = ok(admin, send(admin, id, notice(confirmed(admin, id, TARGET))));
            outbox.deliverPending();

            // Then
            assertThat(incident.at("/notices/0/variant")
                    .asString()).isEqualTo("FORM_SUBMITTERS");
            assertThat(mails.lastTo(VISITOR)
                    .text()).contains("이름, 문의·신청에 적은 내용 총 2개 항목")
                    .doesNotContain("닉네임");
        }

        @Test
        @DisplayName("영어 통지문을 작성하면 영어로 제출한 사람에게 제목까지 영어로, 한국어로 제출한 사람에게 한국어로 간다")
        void forSend_twoLanguages_sendsEachLanguage() {
            // Given
            createSubmission(VISITOR, "ko");
            createSubmission(ENGLISH_VISITOR, "en");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));
            ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("FORM_SUBMITTERS", "NAME"), HOW,
                    "{\"en\":\"WRITE\"}", 1)));
            ok(admin, admin.putJson(draftPath(id) + "/texts", texts("ALL", "en",
                    "\"whenAndHow\":\"We learned of this on January 1, 2026.\"", 2)));

            // When
            JsonNode incident = ok(admin, send(admin, id, notice(confirmed(admin, id, TARGET))));
            outbox.deliverPending();

            // Then
            assertThat(List.of(mails.lastTo(VISITOR)
                    .subject(),
                    mails.lastTo(ENGLISH_VISITOR)
                            .subject(),
                    String.valueOf(incident.at("/notices/0/contents")
                            .size())))
                    .satisfiesExactly(korean -> assertThat(korean).endsWith("개인정보 유출 사실을 알려 드립니다"),
                            english -> assertThat(english).endsWith("Notice of a personal information leak"),
                            languages -> assertThat(languages).isEqualTo("2"));
            assertThat(mails.lastTo(ENGLISH_VISITOR)
                    .text()).contains("We learned of this on January 1, 2026.")
                    .doesNotContain("시험용 경위입니다");
        }

        @Test
        @DisplayName("영어 통지문을 작성하지 않기로 하면 영어로 제출한 사람에게도 한국어 통지문이 가고, 한국어 글만 기록된다")
        void forSend_defaultLanguageOnly_sendsKorean() {
            // Given
            createSubmission(ENGLISH_VISITOR, "en");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);

            // When
            JsonNode incident = ok(admin, send(admin, id, notice(confirmed(admin, id, TARGET))));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(ENGLISH_VISITOR)
                    .subject()).endsWith("개인정보 유출 사실을 알려 드립니다");
            assertThat(incident.at("/notices/0/contents")
                    .propertyNames()).containsExactly("ko");
        }
    }

    @Nested
    @DisplayName("saveAnswers 테스트")
    class SaveAnswersTest {

        @Test
        @DisplayName("직접 고친 칸은 답이 바뀌어도 그대로이고 고치지 않은 칸만 새 답을 따르며, 다시 작성하면 고친 글이 사라진다")
        void saveAnswers_editedBlock_isKeptUntilRegenerated() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            ok(admin, admin.putJson(draftPath(id) + "/texts", texts("ALL", "ko", "\"response\":\"직접 고친 조치\"",
                    version)));

            // When
            JsonNode changed = ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("FORM_SUBMITTERS",
                    "MOBILE"), ",\"measures\":[\"POLICE\"]", KOREAN_ONLY, version + 1)));
            JsonNode regenerated = ok(admin, admin.postJson(draftPath(id) + "/regenerate",
                    "{\"variant\":\"ALL\",\"locale\":\"ko\",\"block\":\"response\",\"version\":" + (version + 2)
                            + "}"));

            // Then
            assertThat(changed.at("/draft/texts/ALL/ko/blocks/response")
                    .asString()).isEqualTo("직접 고친 조치");
            assertThat(changed.at("/draft/texts/ALL/ko/blocks/leakedItems")
                    .asString()).contains("개인정보 항목은 휴대전화번호입니다.");
            assertThat(regenerated.at("/draft/texts/ALL/ko/blocks/response")
                    .asString()).startsWith("수사기관에 신고하였습니다.");
        }

        @Test
        @DisplayName("답과 글의 내용은 감사 로그에 남지 않고 바뀐 것의 이름만 남는다")
        void saveAnswers_audit_hasNamesOnly() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");

            // When
            long version = createDraft(admin, id);
            ok(admin, admin.putJson(draftPath(id) + "/texts", texts("ALL", "ko", "\"closing\":\"직접 고친 맺음말\"",
                    version)));

            // Then
            List<String> details = TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log"
                            + " WHERE action = 'privacy.incident.notice-draft.save' ORDER BY id")
                    .query((result, row) -> String.valueOf(result.getString(1)))
                    .list();
            assertThat(details).hasSize(2)
                    .noneMatch(detail -> detail.contains("시험용 경위") || detail.contains("직접 고친"));
            assertThat(details.getFirst()).contains("whenAndHow", "leakedItems");
            assertThat(details.getLast()).contains("ALL/ko/closing");
        }

        @ParameterizedTest(name = "{1}")
        @CsvSource(delimiter = '|', value = {",\"whenAndHow\":\"900101-1234560\" | 400 answers.whenAndHow",
                ",\"remedy\":\"https://example.org 에서 신청\" | 400 answers.remedy",
                ",\"measures\":[\"BLOCKED\",\"NONE_YET\"] | 400 answers.measures"})
        @DisplayName("주민등록번호나 인터넷 주소가 든 답, 함께 선택할 수 없는 답은 그 칸의 오류다")
        void saveAnswers_wrongAnswer_isRejected(String more, String expected) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));

            // When
            MockHttpServletResponse response = admin.putJson(draftPath(id) + "/answers", answers(leaked(
                    "FORM_SUBMITTERS", "NAME"), more, KOREAN_ONLY, 1));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo(expected);
        }

        @Test
        @DisplayName("다른 관리자가 먼저 고친 통지문은 옛 버전으로 저장할 수 없다")
        void saveAnswers_oldVersion_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);

            // When
            List<Integer> statuses = List.of(admin.putJson(draftPath(id) + "/answers", answers("", "", KOREAN_ONLY,
                    version - 1))
                    .getStatus(),
                    admin.putJson(draftPath(id) + "/texts", texts("ALL", "ko", "\"closing\":\"가\"", version - 1))
                            .getStatus(),
                    admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}")
                            .getStatus());

            // Then
            assertThat(statuses).containsOnly(409);
        }
    }

    @Nested
    @DisplayName("saveTexts 테스트")
    class SaveTextsTest {

        @Test
        @DisplayName("이메일 통지문의 칸에는 인터넷 주소와 주민등록번호를 넣을 수 없고, 게시문에는 인터넷 주소를 넣을 수 있다")
        void saveTexts_linkOrNumber_isRejectedInMail() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            ok(admin, admin.postJson(draftPath(id) + "/posting", "{\"version\":" + version + "}"));

            // When
            List<String> results = Stream.of(texts("ALL", "ko", "\"closing\":\"https://example.org\"", version + 1),
                    texts("ALL", "ko", "\"closing\":\"900101-1234560\"", version + 1), texts("POSTING", "ko",
                            "\"closing\":\"https://example.org\"", version + 1))
                    .map(body -> PrivacyRequestsTest.errorField(admin, admin.putJson(draftPath(id) + "/texts", body))
                            .strip())
                    .toList();

            // Then
            assertThat(results).containsExactly("400 blocks.closing", "400 blocks.closing", "200");
        }

        @Test
        @DisplayName("다른 유출 대상에게도 같은 글로 저장하면 공통 칸만 옮겨지고 유출된 항목은 대상마다 그대로다")
        void saveTexts_alsoOtherGroups_copiesSharedBlocksOnly() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "MEMBERS", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));
            ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("MEMBERS", "NICKNAME") + "," + leaked(
                    "FORM_SUBMITTERS", "NAME"), HOW, KOREAN_ONLY, 1)));

            // When
            JsonNode view = ok(admin, admin.putJson(draftPath(id) + "/texts", texts("MEMBERS", "ko",
                    "\"closing\":\"함께 쓰는 맺음말\",\"leakedItems\":\"회원만의 항목\"", 2).replace("\"version\"",
                            "\"alsoOtherGroups\":[\"closing\",\"leakedItems\"],\"version\"")));

            // Then
            assertThat(List.of(view.at("/draft/texts/FORM_SUBMITTERS/ko/blocks/closing")
                    .asString(),
                    view.at("/draft/texts/FORM_SUBMITTERS/ko/blocks/leakedItems")
                            .asString()))
                    .containsExactly("함께 쓰는 맺음말", "유출된 개인정보 항목은 이름입니다.");
        }
    }

    @Nested
    @DisplayName("testSend 테스트")
    class TestSendTest {

        private static String body(long version) {
            return "{\"variant\":\"ALL\",\"locale\":\"ko\",\"version\":" + version + "}";
        }

        @Test
        @DisplayName("테스트 발송은 로그인한 관리자에게만 한 통 가고, 유출된 사람에게 가지 않으며 통지로 기록되지 않는다")
        void testSend_goesOnlyToAdmin() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            createAdminEmail();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            String before = ok(admin, admin.get(INCIDENTS + "/" + id)).toString();

            // When
            MockHttpServletResponse response = admin.postJson(draftPath(id) + "/test-send", body(version));

            // Then
            assertThat(outcome(admin, id, response)).isEqualTo("204 1 0");
            assertThat(mails.lastTo(ADMIN_EMAIL)
                    .subject()).startsWith("[테스트 발송] [")
                    .endsWith("개인정보 유출 사실을 알려 드립니다");
            assertThat(ok(admin, admin.get(INCIDENTS + "/" + id)).toString()).as("사고의 버전과 통지 기한은 그대로")
                    .isEqualTo(before);
        }

        @Test
        @DisplayName("테스트 발송의 감사 로그에는 관리자의 주소와 통지문의 글이 남지 않는다")
        void testSend_audit_hasNoAddress() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            createAdminEmail();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);

            // When
            admin.postJson(draftPath(id) + "/test-send", body(version));

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log"
                            + " WHERE action = 'privacy.incident.notice.test-send'")
                    .query(String.class)
                    .single()).contains("content_hash")
                    .doesNotContain(ADMIN_EMAIL, "유출");
        }

        @Test
        @DisplayName("관리자 계정에 확인된 이메일이 없으면 409이고 메일이 없다")
        void testSend_withoutVerifiedEmail_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            TestArticles.db()
                    .sql("UPDATE kasl.admin_user SET email = :email, email_verified_at = NULL")
                    .param("email", ADMIN_EMAIL)
                    .update();

            // When
            MockHttpServletResponse response = admin.postJson(draftPath(id) + "/test-send", body(version));

            // Then
            assertThat(outcome(admin, id, response)).isEqualTo("409 0 0");
        }

        @Test
        @DisplayName("한 시간에 20통, 하루에 60통까지 보내고, 막히면 다시 보낼 수 있는 시각을 알려 준다")
        void testSend_overHourlyAndDailyLimit_isLimited() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            createAdminEmail();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);

            // When
            List<String> limited = new ArrayList<>();
            int sent = 0;
            for (int hour = 0; hour < 4; hour++) {
                for (int count = 0; count < 21; count++) {
                    MockHttpServletResponse response = admin.postJson(draftPath(id) + "/test-send", body(version));
                    if (response.getStatus() == 204) {
                        sent++;
                        continue;
                    }
                    limited.add(sent + " " + response.getStatus() + " " + admin.json(response)
                            .get("detail")
                            .asString());
                    break;
                }
                // 세션이 끝나지 않게 나눠서 한 시간을 보낸다
                for (int part = 0; part < 6; part++) {
                    clock.advance(Duration.ofMinutes(10));
                    admin.reauthenticate();
                }
            }

            // Then
            assertThat(limited).hasSize(4)
                    .satisfiesExactly(first -> assertThat(first).startsWith("20 429 테스트 발송은 한 시간에 20통, 하루에 60통까지")
                            .contains("10:00부터 다시 보낼 수 있습니다", "화면의 미리보기가 전송되는 글과 같습니다"),
                            second -> assertThat(second).startsWith("40 429"), third -> assertThat(third).startsWith(
                                    "60 429"),
                            daily -> assertThat(daily).startsWith("60 429"));
        }

        @Test
        @DisplayName("테스트 발송 요청에는 받는 주소를 넣을 자리가 없다")
        void testSendRequest_hasNoAddress() {
            // Given
            RecordComponent[] components = IncidentNoticeDraftController.TestSendRequest.class.getRecordComponents();

            // When
            List<String> names = Stream.of(components)
                    .map(RecordComponent::getName)
                    .toList();

            // Then
            assertThat(names).containsExactly("variant", "locale", "version");
        }
    }

    @Nested
    @DisplayName("recordManual 테스트")
    class RecordManualTest {

        private static final String MANUAL = "{\"channel\":\"MANUAL\",\"noticedAt\":\"2026-01-01T00:00:00Z\","
                + "\"manualMethod\":\"전화\",\"version\":0,";

        private static final String POSTING = "{\"channel\":\"POSTING\",\"noticedAt\":\"2026-01-01T00:00:00Z\","
                + "\"postingLocation\":\"공지사항\",\"postingUntil\":\"2026-01-31\",\"version\":0,";

        @Test
        @DisplayName("이 통지문으로 직접 알렸다고 적으면 통지문의 글이, 다른 글이면 붙여 넣은 글이 기록에 남는다")
        void recordManual_draftAndOther_keepText() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "OTHER");
            long version = createDraft(admin, id);
            String path = INCIDENTS + "/" + id + "/notices";

            // When
            JsonNode draft = ok(admin, admin.postJson(path, MANUAL + "\"source\":\"DRAFT\",\"variant\":\"ALL\","
                    + "\"draftVersion\":" + version + "}"));
            JsonNode other = ok(admin, admin.postJson(path, MANUAL.replace("\"version\":0", "\"version\":1")
                    + "\"kind\":\"BREACH\"," + OTHER_TEXT + "}"));

            // Then
            assertThat(draft.at("/notices/0/contents/ko/text")
                    .asString()).contains("이름, 이메일 주소 총 2개 항목", "■ 유출된 개인정보 항목");
            assertThat(other.at("/notices")
                    .toString()).contains("이름과 이메일 주소가 유출되었습니다. 담당 부서로 연락해 주십시오.");
        }

        @Test
        @DisplayName("홈페이지 게시는 게시문을 만든 뒤에 그 글로 기록되고, 게시문에는 대상과 대상마다의 항목이 있다")
        void recordManual_posting_keepsPostingText() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "MEMBERS", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"BREACH\"}"));
            ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("MEMBERS", "NICKNAME") + "," + leaked(
                    "FORM_SUBMITTERS", "NAME"), HOW, KOREAN_ONLY, 1)));
            String path = INCIDENTS + "/" + id + "/notices";
            int before = admin.postJson(path, POSTING + "\"source\":\"DRAFT\",\"draftVersion\":2}")
                    .getStatus();
            ok(admin, admin.postJson(draftPath(id) + "/posting", "{\"version\":2}"));

            // When
            JsonNode incident = ok(admin, admin.postJson(path, POSTING + "\"source\":\"DRAFT\",\"draftVersion\":3}"));

            // Then
            assertThat(before).isEqualTo(400);
            assertThat(incident.at("/notices/0/contents/ko/text")
                    .asString()).contains("대상: 회원, 문의·신청 폼을 제출하신 분", "회원: 닉네임\n",
                            "문의·신청 폼을 제출하신 분: 이름\n");
        }

        @Test
        @DisplayName("화면이 읽은 뒤 바뀐 통지문으로는 적지 않는다")
        void recordManual_staleDraft_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "OTHER");
            long version = createDraft(admin, id);

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/notices", MANUAL
                    + "\"source\":\"DRAFT\",\"variant\":\"ALL\",\"draftVersion\":" + (version - 1) + "}");

            // Then
            assertThat(outcome(admin, id, response)).isEqualTo("409 0 0");
        }
    }

    @Nested
    @DisplayName("start 테스트")
    class StartTest {

        @Test
        @DisplayName("추가 통지는 앞선 통지를 만든 답과 비교해 문장이 달라진 칸만 넣는다")
        void start_followUp_hasOnlyChangedBlocks() {
            // Given
            createSubmission(VISITOR, "ko");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            ok(admin, send(admin, id, notice(confirmed(admin, id, TARGET))));

            // When
            ok(admin, admin.postJson(draftPath(id) + "/start", "{\"kind\":\"FOLLOW_UP\",\"purpose\":\"UPDATE\","
                    + "\"version\":" + version + "}"));
            JsonNode view = ok(admin, admin.putJson(draftPath(id) + "/answers", answers(leaked("FORM_SUBMITTERS",
                    "NAME", "EMAIL", "MOBILE"), HOW + ",\"update\":\"휴대전화번호도 유출된 것을 확인했습니다\"", KOREAN_ONLY,
                    version + 1)));

            // Then
            assertThat(view.at("/draft/texts/ALL/ko/blocks")
                    .propertyNames()).containsExactlyInAnyOrder("intro", "update", "leakedItems", "mitigation",
                            "contact", "closing");
        }

        @ParameterizedTest(name = "{0} 사고에서 {1}")
        @CsvSource({"BREACH, POSSIBILITY", "BREACH, NOT_LEAKED", "POSSIBILITY, BREACH"})
        @DisplayName("처음 하는 통지는 사고의 종류를 따르고, 유출 가능성을 알린 적이 없으면 유출이 아니라는 통지를 만들 수 없다")
        void start_kindNotAvailable_isRejected(String incident, String kind) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, incident, "FORM_SUBMITTERS");

            // When
            MockHttpServletResponse response = admin.postJson(draftPath(id) + "/start", "{\"kind\":\"" + kind + "\"}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 kind");
        }

        @Test
        @DisplayName("종결한 사고의 통지문은 읽을 수만 있고 고치거나 테스트 발송할 수 없다")
        void change_closedIncident_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            createAdminEmail();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_incident SET status = 'CLOSED', closed_at = now(), mitigation = '조치'")
                    .update();

            // When
            List<Integer> statuses = List.of(admin.get(draftPath(id))
                    .getStatus(),
                    admin.putJson(draftPath(id) + "/texts", texts("ALL", "ko", "\"closing\":\"가\"", version))
                            .getStatus(),
                    admin.postJson(draftPath(id) + "/test-send", TestSendTest.body(version))
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(200, 409, 409);
        }

        @Test
        @DisplayName("사고 기록이 지워지면 통지문도 함께 지워진다")
        void delete_incident_removesDraft() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            createDraft(admin, openIncident(admin, "BREACH", "FORM_SUBMITTERS"));

            // When
            TestArticles.db()
                    .sql("DELETE FROM kasl.privacy_incident")
                    .update();

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.privacy_incident_notice_draft")
                    .query(Long.class)
                    .single()).isZero();
        }
    }

    @Nested
    @DisplayName("권한 테스트")
    class PermissionTest {

        @ParameterizedTest(name = "{0} {1}")
        @CsvSource({"GET, ''", "POST, /start", "PUT, /answers", "PUT, /texts", "POST, /regenerate", "POST, /posting",
                "POST, /preview", "POST, /test-send"})
        @DisplayName("통지문의 모든 주소는 최고관리자만, 재인증한 뒤에만 쓸 수 있다")
        void draft_withoutSuperAdminOrReauth_isRefused(String method, String path) {
            // Given
            AdminBrowser superAdmin = createSuperAdmin();
            long id = openIncident(superAdmin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(superAdmin, id);
            String body = "{\"kind\":\"BREACH\",\"answers\":{},\"variant\":\"ALL\",\"locale\":\"ko\",\"version\":"
                    + version
                    + "}";

            // When
            List<Integer> statuses = Stream.of(admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE")
                    .reauthenticate(), admins.loginAsSuperAdmin())
                    .map(browser -> switch (method) {
                        case "GET" -> browser.get(draftPath(id) + path);
                        case "PUT" -> browser.putJson(draftPath(id) + path, body);
                        default -> browser.postJson(draftPath(id) + path, body);
                    })
                    .map(MockHttpServletResponse::getStatus)
                    .toList();

            // Then
            assertThat(statuses).containsOnly(403);
        }
    }
}
