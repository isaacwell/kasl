package dev.isaacwell.kasl.forms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/**
 * 공개 폼의 정의 규칙: 국외 이전 근거, 계약 체결 과정 폼의 보유 기간 경고, 관리자 메뉴, 접수 목록에 보일 항목, 도움말, 문구 사전 검사.
 */
class PublicFormTest {

    private static PublicForm.Builder createBuilder() {
        return PublicForm.builder("inquiry", "site.form.inquiry.label")
                .field(FormField.text("name", "site.form.name")
                        .asRequired()
                        .asPersonalData())
                .purpose("site.form.inquiry.purpose")
                .retention(Period.ofYears(1));
    }

    @Nested
    @DisplayName("build 테스트")
    class BuildTest {

        @Test
        @DisplayName("근거를 적지 않으면 별도 동의가 기본이다")
        void build_withoutBasis_defaultsToConsent() {
            // Given
            PublicForm.Builder builder = createBuilder()
                    .alternativeContact("site.alternative");

            // When
            PublicForm form = builder.build();

            // Then
            assertThat(List.of(form.transferBasis()
                    .name(), String.valueOf(form.consentRequired()))).containsExactly("CONSENT", "true");
        }

        @Test
        @DisplayName("폼 화면의 경로는 사이트 안의 경로로 받고 정의에 남는다")
        void build_withPage_keepsPath() {
            // Given
            PublicForm.Builder builder = createBuilder()
                    .alternativeContact("site.alternative")
                    .page("/about/contact");

            // When
            PublicForm form = builder.build();

            // Then
            assertThat(form.page()).isEqualTo("/about/contact");
        }

        @Test
        @DisplayName("폼 화면의 경로가 다른 사이트나 사이트 밖을 가리키면 등록할 수 없다")
        void build_pageOutsideSite_fails() {
            // Given
            List<String> pages = List.of("https://evil.example/", "//evil.example", "contact", "/contact/",
                    "/../admin", "/Contact");

            // When
            long rejected = pages.stream()
                    .filter(page -> {
                        try {
                            createBuilder()
                                    .alternativeContact("site.alternative")
                                    .page(page)
                                    .build();
                            return false;
                        } catch (IllegalArgumentException e) {
                            return true;
                        }
                    })
                    .count();

            // Then
            assertThat(rejected).isEqualTo(pages.size());
        }

        @Test
        @DisplayName("동의를 받는 폼에 다른 연락 방법이 없으면 등록할 수 없다")
        void build_consentWithoutAlternativeContact_fails() {
            // Given
            PublicForm.Builder builder = createBuilder();

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("다른 연락 방법");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 사유가 비면 등록할 수 없다")
        void build_contractWithoutReason_fails() {
            // Given
            PublicForm.Builder builder = createBuilder()
                    .contractBasis(ContractCategory.RESERVATION, " ");

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("분류와 사유");
        }

        @Test
        @DisplayName("근거가 계약인 폼은 동의를 받지 않는다")
        void build_contractBasis_needsNoConsent() {
            // Given
            PublicForm.Builder builder = createBuilder()
                    .contractBasis(ContractCategory.RESERVATION, "대관 예약은 계약의 이행이다");

            // When
            PublicForm form = builder.build();

            // Then
            assertThat(form.consentRequired()).isFalse();
        }

        @Test
        @DisplayName("같은 이름의 항목이 둘이면 등록할 수 없다")
        void build_duplicateFieldNames_fails() {
            // Given
            PublicForm.Builder builder = createBuilder().field(FormField.text("name", "site.form.other"))
                    .alternativeContact("site.alternative");

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("같은 이름의 항목");
        }

        @Test
        @DisplayName("목적이나 보유 기간이 없으면 등록할 수 없다")
        void build_withoutPurpose_fails() {
            // Given
            PublicForm.Builder builder = PublicForm.builder("inquiry", "site.form.inquiry.label")
                    .field(FormField.multiline("message", "site.form.message"));

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("목적과 보유 기간");
        }

        @Test
        @DisplayName("답변하는 폼은 하나뿐인 필수 이메일 항목을 답변을 알릴 주소로 쓴다")
        void build_replyableWithRequiredEmail_usesThatField() {
            // Given
            PublicForm.Builder builder = createBuilder().field(FormField.email("email", "site.form.email")
                    .asRequired())
                    .alternativeContact("site.alternative")
                    .replyable();

            // When
            PublicForm form = builder.build();

            // Then
            assertThat(form.replyable() + " " + form.replyEmailField()).isEqualTo("true email");
        }

        @Test
        @DisplayName("답변하는 폼에 필수 이메일 항목이 없으면 등록할 수 없다")
        void build_replyableWithoutRequiredEmail_fails() {
            // Given
            PublicForm.Builder builder = createBuilder().field(FormField.email("email", "site.form.email"))
                    .alternativeContact("site.alternative")
                    .replyable();

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("필수 이메일 항목");
        }

        @Test
        @DisplayName("답변하지 않는 폼에는 답변을 알릴 항목이 없다")
        void build_notReplyable_hasNoReplyField() {
            // Given
            PublicForm.Builder builder = createBuilder().field(FormField.email("email", "site.form.email")
                    .asRequired())
                    .alternativeContact("site.alternative");

            // When
            PublicForm form = builder.build();

            // Then
            assertThat(form.replyEmailField()).isNull();
        }
    }

    @Nested
    @DisplayName("complianceChecks 테스트")
    class ComplianceChecksTest {

        @Test
        @DisplayName("계약 체결 과정 폼의 보유 기간이 30일보다 길면 깎지 않고 권장 값보다 느슨한 설정으로 알린다")
        void complianceChecks_longPreContractRetention_isLooseRecommendation() {
            // Given
            PublicForm form = createBuilder()
                    .contractBasis(ContractCategory.CONSULTATION, "견적 상담")
                    .preContract()
                    .build();
            PublicForms forms = new PublicForms(List.of(form));

            // When
            List<ComplianceCheck> loose = ComplianceValidator.looseRecommendations(forms.complianceChecks());

            // Then
            assertThat(List.of(form.retention()
                    .toString(),
                    loose.stream()
                            .map(ComplianceCheck::property)
                            .toList()
                            .toString()))
                    .containsExactly("P1Y", "[form.inquiry.retention]");
        }

        @Test
        @DisplayName("보통의 폼은 보유 기간을 검사하지 않는다")
        void complianceChecks_regularForm_hasNoCheck() {
            // Given
            PublicForms forms = new PublicForms(List.of(createBuilder()
                    .alternativeContact("site.alternative")
                    .build()));

            // When
            List<ComplianceCheck> checks = forms.complianceChecks();

            // Then
            assertThat(checks).isEmpty();
        }
    }

    @Nested
    @DisplayName("adminMenus 테스트")
    class AdminMenusTest {

        @Test
        @DisplayName("폼마다 조회·수정·삭제 동작의 메뉴가 하나씩 생기고 내려받기는 없다")
        void adminMenus_forms_haveViewUpdateDeleteOnly() {
            // Given
            PublicForms forms = new PublicForms(List.of(createBuilder()
                    .alternativeContact("site.alternative")
                    .build()));

            // When
            String menu = forms.adminMenus()
                    .get(0)
                    .key() + " "
                    + forms.adminMenus()
                            .get(0)
                            .actions();

            // Then
            assertThat(menu).isEqualTo("form-inquiry [VIEW, UPDATE, DELETE]");
        }

        @Test
        @DisplayName("같은 이름의 폼이 둘이면 시작을 막는다")
        void constructor_duplicateKeys_fails() {
            // Given
            PublicForm form = createBuilder()
                    .alternativeContact("site.alternative")
                    .build();

            // When & Then
            assertThatThrownBy(() -> new PublicForms(List.of(form, form))).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("asListColumn 테스트")
    class ListColumnTest {

        @Test
        @DisplayName("개인정보 항목은 목록에 보일 항목으로 지정할 수 없다")
        void asListColumn_personalData_fails() {
            // Given
            FormField field = FormField.text("name", "site.form.name")
                    .asPersonalData();

            // When & Then
            assertThatThrownBy(field::asListColumn).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("개인정보 항목·이메일·전화번호·여러 줄 글은 지정할 수 없습니다");
        }

        @Test
        @DisplayName("목록에 보일 항목으로 지정한 뒤 개인정보로 표시해도 막힌다")
        void asPersonalData_afterListColumn_fails() {
            // Given
            FormField field = FormField.text("name", "site.form.name")
                    .asListColumn();

            // When & Then
            assertThatThrownBy(field::asPersonalData).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("개인정보 항목·이메일·전화번호·여러 줄 글은 지정할 수 없습니다");
        }

        @Test
        @DisplayName("이메일·전화번호·여러 줄 글은 목록에 보일 항목으로 지정할 수 없다")
        void asListColumn_emailPhoneMultiline_fail() {
            // Given
            List<FormField> fields = List.of(FormField.email("email", "site.form.email"),
                    FormField.phone("phone", "site.form.phone"), FormField.multiline("message", "site.form.message"));

            // When
            List<String> failed = fields.stream()
                    .filter(field -> {
                        try {
                            field.asListColumn();
                            return false;
                        } catch (IllegalArgumentException e) {
                            return true;
                        }
                    })
                    .map(FormField::name)
                    .toList();

            // Then
            assertThat(failed).containsExactly("email", "phone", "message");
        }

        @Test
        @DisplayName("한 줄 글·선택·예/아니요 항목은 목록에 보이고 가릴 수 있는 것은 한 줄 글뿐이다")
        void listColumns_textSelect_areListedAndOnlyTextIsHideable() {
            // Given
            PublicForm.Builder builder = PublicForm.builder("feedback", "site.form.feedback.label")
                    .field(FormField.select("topic", "site.form.topic",
                            List.of(new FormField.FormOption("a", "site.form.topic.a")))
                            .asListColumn())
                    .field(FormField.text("title", "site.form.title")
                            .asRequired()
                            .asListColumn())
                    .field(FormField.multiline("message", "site.form.message"))
                    .purpose("site.form.feedback.purpose")
                    .retention(Period.ofYears(1));

            // When
            PublicForm form = builder.build();

            // Then
            assertThat(List.of(form.listColumns()
                    .stream()
                    .map(FormField::name)
                    .toList()
                    .toString(),
                    form.hideableListColumns()
                            .stream()
                            .map(FormField::name)
                            .toList()
                            .toString()))
                    .containsExactly("[topic, title]", "[title]");
        }

        @Test
        @DisplayName("목록에 보일 항목이 셋이면 등록할 수 없다")
        void build_threeListColumns_fails() {
            // Given
            PublicForm.Builder builder = PublicForm.builder("feedback", "site.form.feedback.label")
                    .field(FormField.text("a", "site.form.a")
                            .asListColumn())
                    .field(FormField.text("b", "site.form.b")
                            .asListColumn())
                    .field(FormField.checkbox("c", "site.form.c")
                            .asListColumn())
                    .purpose("site.form.feedback.purpose")
                    .retention(Period.ofYears(1));

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("2개까지");
        }
    }

    @Nested
    @DisplayName("withHelp 테스트")
    class WithHelpTest {

        @Test
        @DisplayName("도움말을 붙여도 다른 성질(필수, 글자 수, 목록 항목)은 그대로이고, 붙인 뒤 다른 성질을 바꿔도 도움말이 남는다")
        void withHelp_keepsOtherProperties() {
            // Given
            FormField field = FormField.text("title", "site.form.title")
                    .withHelp("site.form.title.help")
                    .asRequired()
                    .withMaxLength(100)
                    .asListColumn();

            // When
            List<Object> properties = List.of(String.valueOf(field.helpKey()), field.required(), field.maxLength(),
                    field.listColumn());

            // Then
            assertThat(properties).containsExactly("site.form.title.help", true, 100, true);
        }

        @Test
        @DisplayName("빈 도움말 키는 받지 않는다")
        void withHelp_blankKey_fails() {
            // Given
            FormField field = FormField.text("title", "site.form.title");

            // When & Then
            assertThatThrownBy(() -> field.withHelp(" ")).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("도움말을 붙이지 않은 항목은 도움말 키가 없다")
        void text_withoutHelp_hasNoHelpKey() {
            // Given
            FormField field = FormField.text("title", "site.form.title");

            // When
            String helpKey = field.helpKey();

            // Then
            assertThat(helpKey).isNull();
        }
    }

    @Nested
    @DisplayName("requireMessages 테스트")
    class RequireMessagesTest {

        private static PublicForms createForms() {
            return new PublicForms(List.of(createBuilder()
                    .alternativeContact("site.alternative")
                    .field(FormField.text("title", "site.form.title")
                            .withHelp("site.form.title.help"))
                    .field(FormField.select("kind", "site.form.kind",
                            List.of(new FormField.FormOption("a", "site.form.kind.a"))))
                    .build()));
        }

        private static StaticMessageSource createMessagesWithout(String omitted) {
            StaticMessageSource messages = new StaticMessageSource();
            for (String key : List.of("site.form.inquiry.label", "site.form.inquiry.purpose",
                    "site.alternative", "site.form.name", "site.form.title", "site.form.title.help",
                    "site.form.kind", "site.form.kind.a")) {
                if (!key.equals(omitted)) {
                    messages.addMessage(key, Locale.KOREAN, "문구");
                }
            }
            return messages;
        }

        @Test
        @DisplayName("기본 언어의 사전에 도움말 키가 없으면 폼과 항목, 키를 알리며 시작을 막는다")
        void requireMessages_missingHelp_fails() {
            // Given
            PublicForms forms = createForms();
            StaticMessageSource messages = createMessagesWithout("site.form.title.help");

            // When & Then
            assertThatThrownBy(() -> forms.requireMessages(messages, Locale.KOREAN))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("inquiry.title 도움말(withHelp) → site.form.title.help");
        }

        @Test
        @DisplayName("폼 이름, 목적, 다른 연락 방법, 항목 레이블, 선택지 레이블의 키가 없으면 모두 알리며 시작을 막는다")
        void requireMessages_missingLabels_listsEveryKey() {
            // Given
            PublicForms forms = createForms();
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage("site.form.title.help", Locale.KOREAN, "개인정보는 적지 마세요.");

            // When & Then
            assertThatThrownBy(() -> forms.requireMessages(messages, Locale.KOREAN))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("inquiry 이름 → site.form.inquiry.label")
                    .hasMessageContaining("inquiry 목적(purpose) → site.form.inquiry.purpose")
                    .hasMessageContaining("inquiry 다른 연락 방법(alternativeContact) → site.alternative")
                    .hasMessageContaining("inquiry.name 레이블 → site.form.name")
                    .hasMessageContaining("inquiry.kind 선택지 a → site.form.kind.a");
        }

        @Test
        @DisplayName("폼 정의의 키가 모두 사전에 있으면 통과한다")
        void requireMessages_allPresent_passes() {
            // Given
            PublicForms forms = createForms();
            StaticMessageSource messages = createMessagesWithout("");

            // When & Then
            assertThatCode(() -> forms.requireMessages(messages, Locale.KOREAN)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("날짜·수 항목의 범위 테스트")
    class RangeTest {

        @Test
        @DisplayName("범위의 값은 제출 값과 같은 모양의 글로 두고, 다른 설정을 이어서 더해도 남는다")
        void range_isKeptByLaterSettings() {
            // Given & When
            FormField date = FormField.date("day", "site.form.day")
                    .withMin(LocalDate.of(2027, 3, 1))
                    .asRequired()
                    .asPersonalData();
            FormField number = FormField.number("people", "site.form.people")
                    .withMin(1)
                    .withMax(20)
                    .asListColumn()
                    .withHelp("site.form.people.help");

            // Then
            assertThat(date.min() + " " + date.max() + " " + number.min() + " " + number.max())
                    .isEqualTo("2027-03-01 null 1 20");
        }

        @Test
        @DisplayName("종류와 맞지 않는 범위, 받을 수 있는 값이 없는 범위, 15자리를 넘는 범위, 글자 수 상한은 만들 때 거절한다")
        void range_invalid_isRejected() {
            // Given
            FormField text = FormField.text("name", "site.form.name");
            FormField date = FormField.date("day", "site.form.day");
            FormField number = FormField.number("people", "site.form.people");

            // When & Then
            for (ThrowingCallable invalid : List.<ThrowingCallable>of(() -> text.withMin(1), () -> date.withMin(1),
                    () -> number.withMin(LocalDate.of(2027, 3, 1)), () -> number.withMax(-1),
                    () -> number.withMin(5)
                            .withMax(4),
                    () -> date.withMin(LocalDate.of(2027, 3, 2))
                            .withMax(LocalDate.of(2027, 3, 1)),
                    () -> number.withMax(1_000_000_000_000_000L), () -> number.withMin(Long.MIN_VALUE),
                    () -> date.withMaxLength(8), () -> number.withMaxLength(3))) {
                assertThatThrownBy(invalid).isInstanceOf(IllegalArgumentException.class);
            }
        }
    }
}
