package dev.isaacwell.kasl.i18n.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * 켠 언어의 백엔드 문구 사전이 갖춰졌는지 보는 시작 검사. 사전은 테스트 자원 {@code messages/coverage/}에 있다.
 */
class MessageCoverageTest {

    private static final String DIRECTORY = "messages/coverage/";

    private static final List<String> SITE = List.of(DIRECTORY + "site-a", DIRECTORY + "site-b");

    private static final List<String> KASL = List.of(DIRECTORY + "kasl-x", DIRECTORY + "kasl-y",
            DIRECTORY + "kasl-admin");

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("한국어만 켠 사이트는 볼 것이 없다")
        void problems_koreanOnly_none() {
            // Given
            List<Locale> locales = List.of(Locale.KOREAN);

            // When
            List<String> problems = MessageCoverage.problems(SITE, KASL, locales, Locale.KOREAN,
                    new DefaultResourceLoader());

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("영어를 켜면 영어 파일이 없는 사이트 사전만 알린다(KASL 사전은 영어 번역이 있거나 관리자 화면 전용이다)")
        void problems_english_reportsSiteDictionaryWithoutEnglish() {
            // Given
            List<Locale> locales = List.of(Locale.KOREAN, Locale.ENGLISH);

            // When
            List<String> problems = MessageCoverage.problems(SITE, KASL, locales, Locale.KOREAN,
                    new DefaultResourceLoader());

            // Then
            assertThat(problems).containsExactly("en: 사이트 사전 messages/coverage/site-b_en.properties 파일이 없습니다");
        }

        @Test
        @DisplayName("KASL이 사전을 주지 않는 언어는 영어로 옮긴 KASL 키가 그 언어의 어느 사전에도 없으면 알린다")
        void problems_japanese_reportsUntranslatedKaslKeys() {
            // Given
            List<Locale> locales = List.of(Locale.KOREAN, Locale.JAPANESE);

            // When
            List<String> problems = MessageCoverage.problems(SITE, KASL, locales, Locale.KOREAN,
                    new DefaultResourceLoader());

            // Then
            assertThat(problems).containsExactly("ja: 사이트 사전 messages/coverage/site-b_ja.properties 파일이 없습니다",
                    "ja: messages/coverage/kasl-x의 키 1개를 옮긴 사전이 없습니다(예: coverage.kasl-x.error). "
                            + "사이트의 site_ja.properties에 그 언어의 글을 두세요");
        }
    }
}
