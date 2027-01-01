package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyNotice;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 개인정보 처리방침과, 이용약관을 두는 앱(회원 모듈이 있거나 신고·임시조치를 하는 콘텐츠가 있는 앱)이면 이용약관을 시행해 둔다. 시행하기 전에는 회원 가입과 비회원 댓글 작성(둘 다), 개인정보를 받는 공개
 * 폼 제출(처리방침)을 받지 않으므로, 빈 DB에서 이것들을 하는 테스트는 준비 단계에서 이것을 부른다.
 *
 * <p>
 * 관리 API로 초안을 만들고 본문을 채워 오늘 날짜로 시행한다(최고관리자로 로그인하고 재인증한다. 인증을 우회하지 않는다). 이미 시행 중인 문서는 그대로 둔다.
 *
 * <p>
 * 테스트는 {@link AdminTestClient#enforceRequiredDocuments()}로 부른다.
 */
final class RequiredDocumentsFixture {

    private static final String BASE = "/api/admin/policy-documents";

    private static final String QUESTIONS = "/api/admin/policy-questions";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private RequiredDocumentsFixture() {
    }

    /**
     * 이 앱에 필요한 문서 가운데 시행 중인 버전이 없는 것을 만들어 오늘(한국 시간, {@code clock} 기준) 시행한다.
     *
     * @param admins
     *            관리자 로그인 도구
     * @param clock
     *            앱이 쓰는 시계(시행일을 앱의 오늘로 맞춘다)
     * @param documents
     *            시행일이 된 버전을 시행한다(예약 작업이 부르는 것과 같다)
     */
    static void enforce(AdminTestClient admins, Clock clock, Supplier<PolicyDocuments> documents) {
        AdminBrowser visitor = admins.newBrowser();
        boolean privacy = visitor.get("/api/public/privacy-policy")
                .getStatus() != 200;
        // 회원 모듈도 신고·임시조치를 하는 콘텐츠도 없는 앱에는 이용약관이 없다(404)
        MockHttpServletResponse publicTerms = visitor.get("/api/public/terms");
        boolean terms = publicTerms.getStatus() == 200 && visitor.json(publicTerms)
                .get("current")
                .isNull();
        if (!privacy && !terms) {
            return;
        }
        AdminBrowser browser = admins.loginAsSuperAdmin()
                .reauthenticate();
        if (privacy) {
            enforce(browser, PolicyKind.PRIVACY_POLICY, clock, documents);
        }
        if (terms) {
            enforce(browser, PolicyKind.TERMS, clock, documents);
        }
    }

    /**
     * 그 종류의 새 버전을 만들어 지금 시행한다. 이용약관을 변경하는 버전이면 이용자에게 불리한 변경이 없다고 답한다. 판매하는 사이트의 이용약관처럼 예고 기간보다 이르게 시행할 수 없는 변경이면 가장 이른
     * 시행일로 예약하고, 예약한 시행일을 지금으로 변경해 시행한다.
     *
     * @param browser
     *            최고관리자로 로그인하고 재인증한 브라우저
     * @param documents
     *            시행일이 된 버전을 시행한다(예약 작업이 부르는 것과 같다)
     */
    static void enforce(AdminBrowser browser, PolicyKind kind, Clock clock, Supplier<PolicyDocuments> documents) {
        enforce(browser, kind, clock, documents, false);
    }

    /**
     * 이용자에게 불리한 변경이 있는 이용약관의 새 버전을 30일 뒤로 예약하고, 예약한 시행일을 지금으로 변경해 시행한다.
     *
     * @param browser
     *            최고관리자로 로그인하고 재인증한 브라우저
     * @param documents
     *            시행일이 된 버전을 시행한다(예약 작업이 부르는 것과 같다)
     */
    static void enforceAdverseTerms(AdminBrowser browser, Clock clock, Supplier<PolicyDocuments> documents) {
        enforce(browser, PolicyKind.TERMS, clock, documents, true);
    }

    /** 예약한 버전의 시행일을 지금으로 변경하고, 예약 작업과 같은 방법으로 시행한다. */
    private static void enforceScheduled(long id, Clock clock, PolicyDocuments documents) {
        int moved = JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("UPDATE kasl.policy_document SET effective_from = :now WHERE id = :id AND status = 'SCHEDULED'")
                .param("now", clock.instant()
                        .atOffset(ZoneOffset.UTC))
                .param("id", id)
                .update();
        assertThat(moved).as("시행 예정인 버전")
                .isEqualTo(1);
        assertThat(documents.enforceDue()).as("시행일이 되어 시행한 버전 수")
                .isEqualTo(1);
    }

    private static void enforce(AdminBrowser browser, PolicyKind kind, Clock clock, Supplier<PolicyDocuments> documents,
            boolean adverse) {
        if (kind == PolicyKind.PRIVACY_POLICY) {
            answerNoOverseas(browser);
        }
        String name = kind == PolicyKind.TERMS ? "이용약관" : "개인정보 처리방침";
        MockHttpServletResponse created = browser.postJson(BASE, "{\"kind\":\"" + kind.name() + "\"}");
        assertThat(created.getStatus()).as("%s 초안 만들기 응답", name)
                .isEqualTo(201);
        JsonNode draft = browser.json(created);
        long id = draft.get("id")
                .asLong();
        Map<String, @Nullable Object> update = new LinkedHashMap<>();
        update.put("bodyHtml", "<p>테스트 사이트의 " + name + "입니다.</p>");
        update.put("lockVersion", draft.get("lockVersion")
                .asLong());
        MockHttpServletResponse updated = browser.putJson(BASE + "/" + id, JSON.writeValueAsString(update));
        assertThat(updated.getStatus()).as("%s 본문 저장 응답", name)
                .isEqualTo(200);
        MockHttpServletResponse review = browser.get(BASE + "/" + id + "/enforcement");
        assertThat(review.getStatus()).as("%s 시행 화면 조회 응답", name)
                .isEqualTo(200);
        JsonNode view = browser.json(review);
        Map<String, @Nullable Object> enforce = new LinkedHashMap<>();
        LocalDate today = KstTime.today(clock);
        LocalDate recommended = LocalDate.parse(view.get("recommendedEffectiveDate")
                .asString());
        // 판매하는 사이트의 이용약관을 변경하는 버전: 예고 기간보다 이르게 시행할 수 없고, 변경하는 이유를 알린다
        boolean noticeRequired = view.get("noticeRequired")
                .asBoolean();
        LocalDate effectiveDate = adverse
                ? today.plus(PolicyNotice.TERMS_ADVERSE_CHANGE_NOTICE)
                : noticeRequired ? recommended : today;
        enforce.put("effectiveDate", effectiveDate.toString());
        if (noticeRequired) {
            enforce.put("changeReason", "테스트에서 변경");
        }
        if (!view.get("adverseEarliestEffectiveDate")
                .isNull()) {
            // 이용약관을 바꾸는 버전: 불리한 변경인지 답하고, 오늘 시행하면 권장 예고 일수보다 이르므로 사유를 적는다
            enforce.put("adverseChange", adverse);
            if (!adverse && !noticeRequired) {
                enforce.put("earlyReason", "테스트에서 바로 시행");
            }
        } else if (recommended.isAfter(today)) {
            // 처리방침을 바꾸는 버전: 오늘 시행하면 권장 예고 일수보다 이르다
            enforce.put("earlyReason", "테스트에서 바로 시행");
        }
        // 이 본문은 템플릿이 아니라 직접 쓴 글이라 시스템이 필수 항목을 찾지 못한다: 물은 것마다 첫 답(다른 곳에 적었거나 확인함)을 보낸다
        Map<String, @Nullable Object> answers = new LinkedHashMap<>();
        for (JsonNode question : view.get("questions")) {
            answers.put(question.get("id")
                    .asString(),
                    question.get("options")
                            .get(0)
                            .asString());
        }
        enforce.put("answers", answers);
        enforce.put("bodyConfirmed", true);
        enforce.put("reviewToken", view.get("reviewToken")
                .asString());
        enforce.put("lockVersion", view.get("lockVersion")
                .asLong());
        MockHttpServletResponse enforced = browser.postJson(BASE + "/" + id + "/enforce", JSON.writeValueAsString(
                enforce));
        assertThat(enforced.getStatus()).as("%s 시행 응답: %s", name, browser.json(enforced))
                .isEqualTo(200);
        if (effectiveDate.isAfter(today)) {
            enforceScheduled(id, clock, documents.get());
        }
    }

    /** 답하지 않은 국외 이전 질문에 "아니요"로 답한다. 이 답이 없으면 처리방침을 시행할 수 없다. */
    private static void answerNoOverseas(AdminBrowser browser) {
        JsonNode view = browser.json(browser.get(QUESTIONS + "?kind=" + PolicyKind.PRIVACY_POLICY.name()));
        Map<String, @Nullable Object> answers = new LinkedHashMap<>();
        for (JsonNode question : view.get("questions")) {
            String id = question.get("id")
                    .asString();
            if (id.startsWith("overseas-") && question.get("answer")
                    .isNull()) {
                Map<String, String> fields = new LinkedHashMap<>();
                for (JsonNode field : question.get("fields")) {
                    if (field.get("kind")
                            .asString()
                            .equals("choice")) {
                        fields.put(field.get("id")
                                .asString(), "none");
                    }
                }
                answers.put(id, Map.of("fields", fields));
            }
        }
        if (answers.isEmpty()) {
            return;
        }
        Map<String, @Nullable Object> body = new LinkedHashMap<>();
        body.put("kind", PolicyKind.PRIVACY_POLICY.name());
        body.put("answers", answers);
        body.put("version", view.get("version")
                .asLong());
        assertThat(browser.putJson(QUESTIONS, JSON.writeValueAsString(body))
                .getStatus()).as("국외 이전 질문에 답하기 응답")
                .isEqualTo(200);
    }
}
