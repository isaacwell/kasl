package dev.isaacwell.kasl.core.internal;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

@DisplayName("ConstraintMessages 테스트")
class ConstraintMessagesTest {

    @Test
    @DisplayName("영어로 답할 때는 영어 문구를 쓴다")
    void message_english_usesEnglish() {
        // Given
        Form form = new Form("", "owner@", "too-long", List.of());

        // When
        List<String> messages = describe(form, Locale.ENGLISH);

        // Then
        assertThat(messages).containsExactlyInAnyOrder("Enter a value.",
                "Check the email address. Example: name@example.org", "Enter up to 5 characters.",
                "Add at least 2 items.");
    }

    private static List<String> describe(Form form, Locale locale) {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages/kasl/error");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        ConstraintMessages messages = new ConstraintMessages(source);
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            return validator.validate(form)
                    .stream()
                    .map(violation -> messages.message(violation, locale))
                    .toList();
        }
    }

    private record Form(@NotBlank String title, @Email String email, @Size(max = 5) String code,
            @Size(min = 2) List<String> tags) {
    }
}
