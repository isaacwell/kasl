package dev.isaacwell.kasl.forms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import dev.isaacwell.kasl.forms.internal.PublicFormHandlers;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공개 폼의 접수 처리기: 부르는 때와 부르지 않는 때, 거절하거나 실패했을 때 접수와 동의가 남지 않는 것, 잘못된 등록.
 */
@KaslIntegrationTest(classes = {TestApplication.class, SeminarFormConfig.class})
class PublicFormHandlerTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private SeminarFormConfig.Handled handled;

    @Autowired
    private PublicForms forms;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        handled.submissions.clear();
        handled.failure = null;
        admins.enforceRequiredDocuments();
    }

    private MockHttpServletResponse submit(Map<String, ?> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("values", Map.of("email", "visitor@example.com", "visitDate", "2027-03-02", "people", "3"));
        body.put("consent", Map.of("fourteenOrOlder", true, "collection", true, "transfer", true, "policyVersion",
                "1"));
        body.putAll(extra);
        return admins.newBrowser()
                .postJson("/api/public/forms/" + SeminarFormConfig.SEMINAR + "/submissions",
                        JSON.writeValueAsString(body));
    }

    private static List<@Nullable Long> storedIds() {
        return TestArticles.db()
                .sql("SELECT id FROM kasl.form_submission")
                .query(Long.class)
                .list();
    }

    private long queuedMails() {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl.mail_outbox")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("저장한 접수의 번호와 종류에 맞게 읽은 값을 준다")
        void handle_acceptedSubmission_givesIdAndTypedValues() {
            // When
            int status = submit(Map.of()).getStatus();

            // Then
            assertThat(status).isEqualTo(201);
            assertThat(handled.submissions).singleElement()
                    .satisfies(submission -> {
                        assertThat(storedIds()).containsExactly(submission.id());
                        assertThat(submission.form()).isEqualTo(SeminarFormConfig.SEMINAR);
                        assertThat(submission.value("email")).isEqualTo("visitor@example.com");
                        assertThat(submission.date("visitDate")).isEqualTo(LocalDate.of(2027, 3, 2));
                        assertThat(submission.number("people")).isEqualTo(3L);
                        assertThat(submission.number("budget")).isNull();
                        assertThatIllegalArgumentException().isThrownBy(() -> submission.value("people"));
                        assertThatIllegalArgumentException().isThrownBy(() -> submission.number("persons"));
                    });
        }

        @Test
        @DisplayName("거절하면 접수와 동의, 담당자 알림이 남지 않고 그 항목의 오류로 알린다")
        void handle_rejected_storesNothingAndReportsField() {
            // Given
            handled.failure = submission -> submission.rejected("people", "kasl.forms.error.number-range.max", 2);

            // When
            MockHttpServletResponse response = submit(Map.of());

            // Then
            AdminBrowser browser = admins.newBrowser();
            JsonNode error = browser.json(response)
                    .path("errors")
                    .path(0);
            assertThat(List.of(String.valueOf(response.getStatus()), error.path("field")
                    .asString(),
                    error.path("message")
                            .asString()))
                    .containsExactly("400", "values.people", "2 이하의 수를 입력해 주세요.");
            assertThat(storedIds()).isEmpty();
            assertThat(queuedMails()).isZero();
        }

        @Test
        @DisplayName("예상하지 못한 오류가 나도 접수와 동의가 남지 않고, 같은 제출을 다시 보내면 받는다")
        void handle_failed_storesNothingAndCanBeSentAgain() {
            // Given
            Map<String, String> key = Map.of("idempotencyKey", UUID.randomUUID()
                    .toString());
            handled.failure = submission -> new IllegalStateException("자리를 잡지 못했습니다");

            // When
            int failed = submit(key).getStatus();
            List<@Nullable Long> storedAfterFailure = storedIds();
            handled.failure = null;
            int retried = submit(key).getStatus();

            // Then
            assertThat(failed).isEqualTo(500);
            assertThat(storedAfterFailure).isEmpty();
            assertThat(retried).isEqualTo(201);
            assertThat(storedIds()).hasSize(1);
        }

        @Test
        @DisplayName("같은 제출을 다시 보내거나, 숨긴 칸을 채우거나, 검사에 걸린 요청에는 부르지 않는다")
        void handle_repeatedHiddenOrInvalid_isNotCalled() {
            // Given
            Map<String, String> key = Map.of("idempotencyKey", UUID.randomUUID()
                    .toString());

            // When
            submit(key);
            int repeated = submit(key).getStatus();
            int hidden = submit(Map.of("website", "https://spam.example")).getStatus();
            int invalid = submit(Map.of("values", Map.of())).getStatus();

            // Then
            assertThat(List.of(repeated, hidden, invalid)).containsExactly(201, 201, 400);
            assertThat(handled.submissions).hasSize(1);
        }
    }

    @Nested
    @DisplayName("등록 검사 테스트")
    class RegistrationTest {

        private void register(PublicFormHandler... handlers) {
            new PublicFormHandlers(forms, () -> List.of(handlers)).afterSingletonsInstantiated();
        }

        @Test
        @DisplayName("등록하지 않은 폼을 가리키거나 한 폼에 둘이면 시작을 막고 폼 이름을 알린다")
        void register_unknownOrDuplicate_fails() {
            // Given
            PublicFormHandler unknown = PublicFormHandler.of("semina", submission -> {
            });
            PublicFormHandler seminar = PublicFormHandler.of(SeminarFormConfig.SEMINAR, submission -> {
            });

            // When & Then
            assertThatIllegalStateException().isThrownBy(() -> register(unknown))
                    .withMessageContaining("semina");
            assertThatIllegalStateException().isThrownBy(() -> register(seminar, seminar))
                    .withMessageContaining(SeminarFormConfig.SEMINAR);
        }
    }
}
