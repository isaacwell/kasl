package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingMethod;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingSettingKeys;
import dev.isaacwell.kasl.settings.SettingSummary;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class PrivacyTrainingSettingKeysTest {

    private static String summarize(List<PrivacyTrainingMethod> methods) {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        SettingSummary summary = Objects.requireNonNull(PrivacyTrainingSettingKeys.METHODS.summarize(methods));
        return messages.getMessage(summary.messageKey(), summary.arguments()
                .toArray(), Locale.KOREAN);
    }

    @Nested
    @DisplayName("METHODS 테스트")
    class MethodsTest {

        @Test
        @DisplayName("사이트 설정 화면에는 선택한 교육 방법의 수가 아니라 이름을 모두 보인다")
        void summarize_methods_listsNames() {
            // Given
            List<PrivacyTrainingMethod> all = List.of(PrivacyTrainingMethod.values());

            // When
            String one = summarize(all.subList(0, 1));
            String every = summarize(all);

            // Then
            assertThat(one).doesNotContain("kasl.", "{", ",");
            assertThat(every).startsWith(one + ", ")
                    .doesNotContain("kasl.", "{");
            assertThat(every.split(", ")).hasSize(all.size());
        }
    }
}
