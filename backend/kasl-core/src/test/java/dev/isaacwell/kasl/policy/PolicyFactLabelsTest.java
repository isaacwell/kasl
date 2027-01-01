package dev.isaacwell.kasl.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.StaticMessageSource;

/**
 * 설정 요약의 이름표: 사실의 이름과 값을 관리자가 읽는 말로 바꾸고, 바꿀 말이 없는 값(운영 주체가 적은 글)은 그대로 둔다.
 */
class PolicyFactLabelsTest {

    private static PolicyFactLabels createLabels() {
        StaticMessageSource site = new StaticMessageSource();
        site.addMessage("site.form.contact.label", KaslLocales.ADMIN_LOCALE, "문의");
        site.addMessage("site.form.contact.name", KaslLocales.ADMIN_LOCALE, "이름");
        site.addMessage("site.form.contact.phone", KaslLocales.ADMIN_LOCALE, "전화번호");
        KaslMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        messages.setParentMessageSource(site);
        return new PolicyFactLabels(messages, new PolicyTemplates(messages));
    }

    @Nested
    @DisplayName("label 테스트")
    class LabelTest {

        @Test
        @DisplayName("이름이 정해진 사실은 사전의 이름표로 보인다")
        void label_fixedKey_returnsMessage() {
            // Given
            PolicyFactLabels labels = createLabels();

            // When
            String label = labels.label("retention.audit-log", Map.of());

            // Then
            assertThat(label).isEqualTo("관리자 접속기록의 보관 기간");
        }

        @ParameterizedTest
        @CsvSource({"name, 기능의 이름", "basis, 기능에서 개인정보를 처리하는 법적 근거", "law, 기능의 근거 법령",
                "subjects, 기능에서 개인정보를 처리하는 사람", "emails, 기능에서 정보주체에게 이메일을 보내는지", "purpose, 기능의 처리 목적",
                "items, 기능의 처리 항목", "retention, 기능의 보유 기간", "nickname-audience, 기능에서 회원의 닉네임을 볼 수 있는 사람",
                "nickname-shown, 기능에서 회원의 닉네임과 함께 표시되는 정보", "child-purpose, 기능의 처리 목적(아동용 안내)",
                "child-items, 기능의 처리 항목(아동용 안내)", "child-retention, 기능의 보유 기간(아동용 안내)"})
        @DisplayName("사이트 기능의 처리 선언은 부분마다 기능의 이름을 넣은 이름표로 보인다")
        void label_processingKey_usesFeatureName(String part, String expected) {
            // Given
            PolicyFactLabels labels = createLabels();

            // When
            String label = labels.label("processing.counsel." + part, Map.of("processing.counsel.name", "상담 신청"));

            // Then
            assertThat(label).isEqualTo("\"상담 신청\" " + expected);
        }

        @Test
        @DisplayName("폼의 사실은 폼의 이름을 넣은 이름표로 보인다")
        void label_formKey_usesFormLabel() {
            // Given
            PolicyFactLabels labels = createLabels();

            // When
            String label = labels.label("form.contact.retention",
                    Map.of("form.contact.label-key", "site.form.contact.label"));

            // Then
            assertThat(label).isEqualTo("\"문의\" 폼의 보관 기간");
        }

        @Test
        @DisplayName("이름표가 없는 사실은 이름 그대로 보인다")
        void label_unknownKey_returnsKey() {
            // Given
            PolicyFactLabels labels = createLabels();

            // When
            String label = labels.label("site.unknown", Map.of());

            // Then
            assertThat(label).isEqualTo("site.unknown");
        }
    }

    @Nested
    @DisplayName("value 테스트")
    class ValueTest {

        @ParameterizedTest(name = "{0} = {1}")
        @CsvSource(delimiter = '|', textBlock = """
                retention.audit-log | P3Y | 3년
                retention.backup-days | 30 | 30일
                retention.backup-days | 0 | 백업하지 않음
                retention.replay-days | 60 | 60일
                form.contact.personal-data | true | 예
                form.contact.items | site.form.contact.name:required,site.form.contact.phone:optional | 이름(필수), 전화번호(선택)
                form.contact.label-key | site.form.contact.label | 문의
                retention.privacy-records-reason | 다툼이 생기면, 경위를 확인 | 다툼이 생기면, 경위를 확인
                """)
        @DisplayName("기간, 정해진 값, 폼의 항목은 말로 바꾸고 운영 주체가 적은 글은 그대로 둔다")
        void value_knownValues_areReadable(String key, String value, String expected) {
            // Given
            PolicyFactLabels labels = createLabels();

            // When
            String text = labels.value(key, value);

            // Then
            assertThat(text).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("unlabeled 테스트")
    class UnlabeledTest {

        @Test
        @DisplayName("이름표가 없는 사실의 이름만 모은다")
        void unlabeled_mixed_returnsOnlyMissing() {
            // Given
            PolicyFactLabels labels = createLabels();

            // When, Then
            assertThat(labels.unlabeled(Map.of("retention.audit-log", "P3Y", "site.unknown", "1")))
                    .containsExactly("site.unknown");
        }
    }
}
