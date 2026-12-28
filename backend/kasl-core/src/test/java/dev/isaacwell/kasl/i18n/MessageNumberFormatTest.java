package dev.isaacwell.kasl.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 버전 번호·쪽 번호처럼 "세는 수가 아닌 수"를 넣는 메시지가 천 단위 구분 기호를 붙이지 않는지 본다. {@code {0}}에 수를 넣으면 1000부터 "1,000"이 되므로 그런 자리는
 * {@code {0,number,#}}로 적는다.
 */
class MessageNumberFormatTest {

    private static String format(String file, Locale locale, String key, Object... arguments) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = MessageNumberFormatTest.class.getResourceAsStream("/messages/kasl/" + file);
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return new MessageFormat(properties.getProperty(key), locale).format(arguments);
    }

    @Nested
    @DisplayName("번호가 들어가는 메시지 테스트")
    class OrdinalMessageTest {

        @ParameterizedTest
        @CsvSource({"policy.properties,ko,kasl.policy.public.version-title",
                "policy.properties,ko,kasl.policy.public.upcoming-title",
                "policy.properties,ko,kasl.policy.public.upcoming-link",
                "policy.properties,ko,kasl.policy.public.previous-link",
                "policy_en.properties,en,kasl.policy.public.version-title",
                "policy_en.properties,en,kasl.policy.public.upcoming-title",
                "policy_en.properties,en,kasl.policy.public.upcoming-link",
                "policy_en.properties,en,kasl.policy.public.previous-link"})
        @DisplayName("처리방침의 버전 번호는 1000을 넘어도 구분 기호 없이 나온다")
        void format_policyVersionOverThousand_hasNoGroupingSeparator(String file, String language, String key)
                throws IOException {
            // Given
            Locale locale = Locale.forLanguageTag(language);

            // When
            String text = format(file, locale, key, 1234, "2026-01-01", "2026-02-01");

            // Then
            assertThat(text).contains("1234");
        }

        @ParameterizedTest
        @CsvSource({"content.properties,ko", "content_en.properties,en"})
        @DisplayName("목록의 쪽 번호는 1000쪽이 넘어도 구분 기호 없이 나온다")
        void format_pageNumberOverThousand_hasNoGroupingSeparator(String file, String language) throws IOException {
            // Given
            Locale locale = Locale.forLanguageTag(language);

            // When
            String text = format(file, locale, "kasl.web.title.page", "공지사항", 1234);

            // Then
            assertThat(text).contains("1234");
        }
    }

    @Nested
    @DisplayName("영어의 단수와 복수 테스트")
    class EnglishPluralTest {

        @ParameterizedTest
        @CsvSource({"years,1,1 year", "years,3,3 years", "months,1,1 month", "months,6,6 months", "days,1,1 day",
                "days,90,90 days"})
        @DisplayName("문의의 보유 기간은 수에 맞는 단수·복수로 나온다")
        void format_retention_agreesWithNumber(String unit, long amount, String expected) throws IOException {
            // Given
            String key = "kasl.forms.retention." + unit;

            // When
            String text = format("forms_en.properties", Locale.ENGLISH, key, amount);

            // Then
            assertThat(text).isEqualTo(expected);
        }
    }
}
