package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionParts;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.retention.RetentionSettings;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 처리방침·내부 관리계획 테스트가 함께 쓰는 도구: 관리 API로 초안을 만들고 채우고 시행한다(인증을 우회하지 않는다).
 */
public final class PolicyTestSupport {

    static final String BASE = "/api/admin/policy-documents";

    /** 테스트 시계의 처음 날짜(한국 시간). {@code MutableClock.INITIAL}은 2026-01-01 09:00 KST다. */
    static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private PolicyTestSupport() {
    }

    static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    static String json(Map<String, @Nullable Object> body) {
        return JSON.writeValueAsString(body);
    }

    /**
     * 초안을 만들고 응답의 상세를 돌려준다. 처리방침과 아동용 안내이면 답하지 않은 국외 이전 질문에 먼저 "아니요"로 답한다: 이 답이 없으면 처리방침을 시행할 수 없고, 아동용 안내는 다른 나라로 가는
     * 정보를 적지 못한다.
     */
    static JsonNode createDraft(AdminBrowser browser, PolicyKind kind) {
        if (kind == PolicyKind.PRIVACY_POLICY || kind == PolicyKind.CHILD_PRIVACY) {
            answerNoOverseas(browser);
        }
        return createDraftOnly(browser, kind);
    }

    /** 국외 이전 질문에 답하지 않고 초안만 만든다. */
    static JsonNode createDraftOnly(AdminBrowser browser, PolicyKind kind) {
        MockHttpServletResponse response = browser.postJson(BASE, "{\"kind\":\"" + kind.name() + "\"}");
        assertThat(response.getStatus()).as("초안 만들기 응답")
                .isEqualTo(201);
        return browser.json(response);
    }

    /**
     * 초안을 만들고 초안 작성 도우미로 본문을 채운다: 지금의 답과 사실로 만든 본문이 들어간다. 처음 만드는 초안은 빈 본문이다.
     */
    static JsonNode createComposed(AdminBrowser browser, PolicyKind kind) {
        JsonNode draft = createDraft(browser, kind);
        fillMissing(browser, kind);
        return compose(browser, draft);
    }

    /** 초안에 지금의 답과 사실로 넣을 본문. 답하지 않은 질문과 비어 있는 설정은 작성할 자리로 남는다(항목 다시 만들기가 쓰는 본문이다). */
    static String templateHtml(AdminBrowser browser, JsonNode draft) {
        return browser.json(browser.get(BASE + "/" + draft.get("id")
                .asLong() + "/sections"))
                .get("regeneratedHtml")
                .asString();
    }

    /** 본문의 제목(h2)들. */
    static List<String> headings(String html) {
        return Pattern.compile("<h2[^>]*>(.*?)</h2>")
                .matcher(html)
                .results()
                .map(found -> found.group(1))
                .toList();
    }

    /**
     * 초안을 만들기 전에 채워야 하는 것을 모두 채운다: 비어 있는 사이트 설정의 값과, 답하지 않은 질문. 이미 적은 값과 답은 그대로 둔다. 없다고 답할 수 있는 질문은 "없음"으로 답한다.
     */
    public static void fillMissing(AdminBrowser browser, PolicyKind kind) {
        fillSettings(browser);
        fillAnswers(browser, kind);
    }

    /** 처리방침에 적는 정보 가운데 그 종류의 문서에 꼭 적는데 빈 것과 열람 요구에 답변할 때 넣는 안내 문구를 채운다. */
    static void fillSettings(AdminBrowser browser) {
        assertThat(browser.reauthenticate()
                .putJson(ACCESS_NOTICE, "{\"choice\":\"INCLUDE\"}")
                .getStatus()).as("안내 문구 정하기 응답")
                .isEqualTo(200);
        JsonNode view = browser.json(browser.get(CONTACTS));
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("processorName", "데모재단");
        defaults.put("officerName", "윤정호");
        defaults.put("officerPhone", "02-0000-0000");
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        for (String field : List.of("processorName", "officerName", "officerTitle", "officerPhone", "officerEmail",
                "officerDepartment", "accessDepartment", "accessContact")) {
            String value = view.path(field)
                    .asString("");
            body.put(field, value.isBlank() ? defaults.getOrDefault(field, "") : value);
        }
        body.put("noDepartment", view.path("noDepartment")
                .asBoolean(false));
        body.put("version", view.get("version")
                .asString());
        assertThat(browser.putJson(CONTACTS, json(body))
                .getStatus()).as("처리방침에 적는 값 채우기 응답")
                .isEqualTo(200);
    }

    /** 그 종류의 질문 가운데 비어 있는 필수 칸에 모두 답한다. */
    static void fillAnswers(AdminBrowser browser, PolicyKind kind) {
        JsonNode view = browser.json(browser.get(QUESTIONS + "?kind=" + kind.name()));
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        for (JsonNode question : view.path("questions")) {
            JsonNode saved = question.path("answer");
            answers.put(question.get("id")
                    .asString(),
                    saved.isObject() ? JSON.treeToValue(saved, PolicyAnswer.class) : PolicyAnswer.of(Map.of()));
        }
        for (String id : List.copyOf(answers.keySet())) {
            answers.put(id, completed(PolicyQuestions.definition(id), Objects.requireNonNull(answers.get(id)),
                    answers));
        }
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("kind", kind.name());
        body.put("answers", answers);
        body.put("version", view.get("version")
                .asLong());
        MockHttpServletResponse response = browser.putJson(QUESTIONS, json(body));
        assertThat(response.getStatus()).as("모든 질문에 답하기 응답")
                .isEqualTo(200);
    }

    /** 빈 필수 칸을 채운 답. 칸을 채우면 새로 보이는 칸이 있어 빈 칸이 없을 때까지 되풀이한다. */
    static PolicyAnswer completed(PolicyQuestions.Definition definition, PolicyAnswer answer,
            Map<String, PolicyAnswer> context) {
        Map<String, Object> fields = new LinkedHashMap<>(answer.fields());
        String reason = definition.lawGap() && answer.reason() == null ? "담당 부서와 협의함" : answer.reason();
        while (true) {
            List<String> missing = PolicyQuestions.missing(definition,
                    new PolicyAnswer(fields, reason), context);
            if (missing.isEmpty()) {
                break;
            }
            String name = missing.getFirst();
            PolicyQuestions.Field field = definition.field(name);
            fields.put(name, field == null ? "직접 적은 내용" : value(field));
        }
        return new PolicyAnswer(fields, reason);
    }

    private static Object value(PolicyQuestions.Field field) {
        return switch (field.kind()) {
            case PolicyQuestionParts.KIND_CHECKS -> List.of(field.options()
                    .getFirst());
            case PolicyQuestionParts.KIND_ROWS -> {
                Map<String, Object> row = new LinkedHashMap<>();
                for (PolicyQuestions.Field column : field.columns()) {
                    row.put(column.id(), value(column));
                }
                yield List.of(row);
            }
            case PolicyQuestionParts.KIND_TEXT -> "정한 내용";
            default -> field.options()
                    .contains(PolicyQuestionParts.NONE)
                            ? PolicyQuestionParts.NONE
                            : field.options()
                                    .getFirst();
        };
    }

    /** 답하지 않은 국외 이전 질문에 "아니요"로 답한다. */
    public static void answerNoOverseas(AdminBrowser browser) {
        JsonNode view = browser.json(browser.get(QUESTIONS + "?kind=" + PolicyKind.PRIVACY_POLICY.name()));
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        for (JsonNode question : view.get("questions")) {
            String id = question.get("id")
                    .asString();
            if (PolicyOverseas.QUESTIONS.contains(id) && question.get("answer")
                    .isNull()) {
                answers.put(id, noOverseas(id));
            }
        }
        if (!answers.isEmpty()) {
            answerOverseas(browser, answers);
        }
    }

    /** 그 국외 이전 질문의 모든 선택에 "아니요". */
    static PolicyAnswer noOverseas(String id) {
        return PolicyAnswer.of(id.equals(PolicyOverseas.BACKUP)
                ? Map.of(PolicyQuestionParts.CHOICE, PolicyQuestionParts.NONE, PolicyOverseas.RECORDS,
                        PolicyQuestionParts.NONE)
                : Map.of(PolicyQuestionParts.CHOICE, PolicyQuestionParts.NONE));
    }

    /** 처리방침의 질문에 답을 저장한다. */
    public static void answerOverseas(AdminBrowser browser, Map<String, PolicyAnswer> answers) {
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("kind", PolicyKind.PRIVACY_POLICY.name());
        body.put("answers", answers);
        body.put("version", browser.json(browser.get(QUESTIONS + "?kind=" + PolicyKind.PRIVACY_POLICY.name()))
                .get("version")
                .asLong());
        MockHttpServletResponse response = browser.putJson(QUESTIONS, json(body));
        assertThat(response.getStatus()).as("국외 이전 질문에 답하기 응답")
                .isEqualTo(200);
    }

    /** 초안의 본문을 초안 작성 도우미로 만든 본문으로 바꾼다. */
    static JsonNode compose(AdminBrowser browser, JsonNode draft) {
        MockHttpServletResponse response = browser.postJson(BASE + "/" + draft.get("id")
                .asLong() + "/compose", "{\"lockVersion\":"
                        + draft.get("lockVersion")
                                .asLong()
                        + "}");
        assertThat(response.getStatus()).as("초안 채우기 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    /**
     * 사이트 설정의 처리방침 값(답과 열람 안내 문구의 선택 포함)을 지운다. 설정 저장소는 읽은 값을 몇 초 캐시하므로 DB만 비우면 다음 테스트가 앞의 값을 볼 수 있다: 설정 저장소로 지워 캐시도
     * 비운다. 값을 바꾼 테스트 클래스가 {@code @AfterEach}에서 부른다.
     */
    public static void clearContacts(Settings settings) {
        for (SettingKey<?> key : PolicyContacts.settingKeys()) {
            settings.reset(key, null, SettingChange.withoutReason());
        }
        settings.reset(PolicyQuestions.ANSWERS, null, SettingChange.withoutReason());
        settings.reset(RetentionSettings.ACCESS_RESPONSE_NOTICE, null, SettingChange.withoutReason());
    }

    /** 처리방침에 적는 사이트의 값의 주소. */
    static final String CONTACTS = "/api/admin/policy-contacts";

    /** 열람 요구에 답변할 때 넣는 안내 문구의 주소. */
    static final String ACCESS_NOTICE = "/api/admin/retention-holds/access-response-notice";

    /** 초안 작성 도우미의 질문과 답의 주소. */
    static final String QUESTIONS = "/api/admin/policy-questions";

    /**
     * 사이트 설정의 "개인정보 처리방침에 기재하는 정보"를 바꾼다. 주지 않은 칸은 비운다.
     *
     * @param fields
     *            JSON 객체의 안쪽(예: {@code "processorName":"데모재단"})
     */
    static JsonNode updateContacts(AdminBrowser browser, String fields) {
        String version = browser.json(browser.get(CONTACTS))
                .get("version")
                .asString();
        MockHttpServletResponse response = browser.putJson(CONTACTS,
                "{" + fields + (fields.isEmpty() ? "" : ",") + "\"version\":\"" + version + "\"}");
        assertThat(response.getStatus()).as("처리방침에 적는 값 바꾸기 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    /** 초안의 본문을 바꾼다. */
    static JsonNode updateBody(AdminBrowser browser, JsonNode draft, String html) {
        MockHttpServletResponse response = browser.putJson(BASE + "/" + draft.get("id")
                .asLong(), updateBody(draft, html));
        assertThat(response.getStatus()).as("초안 수정 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    static String updateBody(JsonNode draft, String html) {
        return json(Map.of("bodyHtml", html, "lockVersion", draft.get("lockVersion")
                .asLong()));
    }

    /** 초안의 시행 화면이 읽는 값. */
    static JsonNode enforcement(AdminBrowser browser, JsonNode draft) {
        MockHttpServletResponse response = browser.get(BASE + "/" + draft.get("id")
                .asLong() + "/enforcement");
        assertThat(response.getStatus()).as("시행 화면 조회 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    /** 시행 화면이 묻는 것의 이름. */
    static List<String> questionIds(JsonNode enforcement) {
        return enforcement.get("questions")
                .valueStream()
                .map(question -> question.get("id")
                        .asString())
                .toList();
    }

    /**
     * 시행 화면을 읽고, 물은 것마다 첫 답을 하고 본문을 확인한 시행 요청. 내부 관리계획이면 승인 기록을 넣고, 이용약관을 바꾸는 버전이면 불리한 변경이 없다고 답한다. 어느 하나를 따로 보는 테스트는
     * 받은 값을 고쳐 {@link #send}로 보낸다.
     */
    static Map<String, @Nullable Object> enforceRequest(AdminBrowser browser, JsonNode draft,
            LocalDate effectiveDate) {
        JsonNode view = enforcement(browser, draft);
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("effectiveDate", effectiveDate.toString());
        if (view.get("approvalRequired")
                .asBoolean()) {
            body.put("approval", Map.of("name", "김가상", "title", "사무국장", "approvedOn", TODAY.toString(), "reference",
                    "결재-2026-001"));
        }
        if (!view.get("adverseEarliestEffectiveDate")
                .isNull()) {
            body.put("adverseChange", false);
        }
        if (view.get("noticeRequired")
                .asBoolean()) {
            body.put("changeReason", "연락처를 바꿉니다.");
        }
        Map<String, String> answers = new LinkedHashMap<>();
        for (JsonNode question : view.get("questions")) {
            answers.put(question.get("id")
                    .asString(),
                    question.get("options")
                            .get(0)
                            .asString());
        }
        body.put("answers", answers);
        body.put("bodyConfirmed", true);
        body.put("reviewToken", view.get("reviewToken")
                .asString());
        body.put("lockVersion", draft.get("lockVersion")
                .asLong());
        return body;
    }

    /** {@link #enforceRequest}에서 물은 것 하나의 답만 바꾼 요청. {@code null}이면 답하지 않는다. */
    static Map<String, @Nullable Object> withAnswer(Map<String, @Nullable Object> request, String question,
            @Nullable String answer) {
        Map<String, @Nullable Object> answers = new LinkedHashMap<>();
        if (request.get("answers") instanceof Map<?, ?> before) {
            before.forEach((id, value) -> answers.put(String.valueOf(id), value));
        }
        if (answer == null) {
            assertThat(answers.remove(question)).as("시행 화면이 물은 것")
                    .isNotNull();
        } else {
            answers.put(question, answer);
        }
        Map<String, @Nullable Object> changed = new LinkedHashMap<>(request);
        changed.put("answers", answers);
        return changed;
    }

    /** 시행 요청을 보낸다. */
    static MockHttpServletResponse send(AdminBrowser browser, JsonNode draft, Map<String, @Nullable Object> request) {
        return browser.postJson(BASE + "/" + draft.get("id")
                .asLong() + "/enforce", json(request));
    }

    /** 재인증한 브라우저로 시행 요청을 보낸다. */
    public static MockHttpServletResponse enforce(AdminBrowser browser, JsonNode draft, LocalDate effectiveDate) {
        return send(browser, draft, enforceRequest(browser, draft, effectiveDate));
    }

    /** 권장 예고 일수보다 이른 시행일로, 사유를 적어 시행 요청을 보낸다. */
    static MockHttpServletResponse enforceEarly(AdminBrowser browser, JsonNode draft, LocalDate effectiveDate,
            String reason) {
        Map<String, @Nullable Object> body = enforceRequest(browser, draft, effectiveDate);
        body.put("earlyReason", reason);
        return send(browser, draft, body);
    }

    /** 처리방침의 중대한 변경인지와 다시 동의를 받아야 하는지를 답해 시행 요청을 보낸다. */
    static MockHttpServletResponse enforceMarked(AdminBrowser browser, JsonNode draft, LocalDate effectiveDate,
            boolean majorChange, boolean reconsentRequired) {
        Map<String, @Nullable Object> body = enforceRequest(browser, draft, effectiveDate);
        body.put("majorChange", majorChange);
        body.put("reconsentRequired", reconsentRequired);
        return send(browser, draft, body);
    }

    /** 거부한 응답이 가리키는 칸들. */
    static List<String> errorFields(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .path("errors")
                .valueStream()
                .map(error -> error.path("field")
                        .asString())
                .toList();
    }

    /** 그 작업의 마지막 감사 기록의 상세(글자). */
    static String lastAuditDetail(String action) {
        return String.valueOf(db()
                .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action ORDER BY id DESC LIMIT 1")
                .param("action", action)
                .query(String.class)
                .optional()
                .orElse(null));
    }

    /**
     * 그 종류의 새 버전을 만들어 본문을 채우고 그 날짜로 시행한다. 날짜가 오늘이면 바로 시행 중이 되고, 뒤면 시행 예정이 된다.
     *
     * @return 시행한 뒤의 상세
     */
    public static JsonNode createEnforced(AdminBrowser browser, PolicyKind kind, String html, LocalDate effectiveDate) {
        JsonNode draft = updateBody(browser, createDraft(browser, kind), html);
        MockHttpServletResponse response = enforce(browser, draft, effectiveDate);
        assertThat(response.getStatus()).as("시행 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    static String statusInDb(long id) {
        return String.valueOf(db().sql("SELECT status FROM kasl.policy_document WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElse(null));
    }

    static long auditCount(String action) {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }
}
