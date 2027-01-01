package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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

    @Test
    @DisplayName("날짜와 수의 제약도 라이브러리의 기본 문구가 아니라 문구 사전의 글로 답한다")
    void message_dateAndNumber_usesDictionary() {
        // Given
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        Limits limits = new Limits(today.plusDays(1), today.plusDays(2), today.minusDays(1), today.minusDays(2), 0,
                2000, -1);

        // When
        List<String> korean = describe(limits, Locale.KOREAN);
        List<String> english = describe(limits, Locale.ENGLISH);

        // Then
        assertThat(korean).containsExactlyInAnyOrder("오늘보다 앞선 날짜를 입력해 주세요.", "오늘이나 오늘보다 앞선 날짜를 입력해 주세요.",
                "오늘보다 뒤의 날짜를 입력해 주세요.", "오늘이나 오늘보다 뒤의 날짜를 입력해 주세요.", "1 이상의 수를 입력해 주세요.",
                "1,000 이하의 수를 입력해 주세요.", "0 이상의 수를 입력해 주세요.");
        assertThat(english).containsExactlyInAnyOrder("Enter a date before today.", "Enter today or an earlier date.",
                "Enter a date after today.", "Enter today or a later date.", "Enter a number that is 1 or greater.",
                "Enter a number that is 1,000 or less.", "Enter a number that is 0 or greater.");
    }

    @Test
    @DisplayName("시각이 있는 값의 제약과 따로 정한 문구가 없는 제약은 값을 확인하라고만 답한다")
    void message_otherConstraints_usesGenericText() {
        // When & Then
        assertThat(describe(new Others(Instant.now()
                .plusSeconds(3600), "가"), Locale.KOREAN)).containsExactly("값을 확인해 주세요.", "값을 확인해 주세요.");
    }

    private static List<String> describe(Object form, Locale locale) {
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

    private record Limits(@Past LocalDate past, @PastOrPresent LocalDate pastOrPresent, @Future LocalDate future,
            @FutureOrPresent LocalDate futureOrPresent, @Min(1) int min, @Max(1000) int max,
            @PositiveOrZero int positiveOrZero) {
    }

    private record Others(@Past Instant time, @Pattern(regexp = "[a-z]+") String code) {
    }
}
