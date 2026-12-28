package dev.isaacwell.kasl.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class KaslLocalesTest {

    private static KaslLocales createLocales() {
        return new KaslLocales("ko", List.of("ko", "en", "zh-Hans"));
    }

    private static MockHttpServletRequest createRequest(String path) {
        return new MockHttpServletRequest("GET", path);
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("기본 언어가 언어 목록에 없으면 시작을 거부한다")
        void constructor_defaultNotInList_throws() {
            // Given
            List<String> tags = List.of("en", "ja");

            // When & Then
            assertThatThrownBy(() -> new KaslLocales("ko", tags)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("BCP 47이 아닌 언어 표기는 시작을 거부한다")
        void constructor_malformedTag_throws() {
            // Given
            List<String> tags = List.of("ko", "zh_Hans!");

            // When & Then
            assertThatThrownBy(() -> new KaslLocales("ko", tags)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("접두어가 없는 화면 주소는 기본 언어다")
        void resolve_pageWithoutPrefix_isDefaultLocale() {
            // Given
            MockHttpServletRequest request = createRequest("/notices/12");

            // When
            Locale locale = createLocales().resolve(request);

            // Then
            assertThat(locale).isEqualTo(Locale.KOREAN);
        }

        @Test
        @DisplayName("화면 주소의 소문자 접두어가 그 언어를 정한다(/zh-hans → zh-Hans)")
        void resolve_pageWithPrefix_isThatLocale() {
            // Given
            MockHttpServletRequest request = createRequest("/zh-hans/notices/12");

            // When
            Locale locale = createLocales().resolve(request);

            // Then
            assertThat(locale.toLanguageTag()).isEqualTo("zh-Hans");
        }

        @Test
        @DisplayName("브라우저의 Accept-Language는 보지 않는다(자동으로 언어를 바꾸지 않는다)")
        void resolve_acceptLanguageHeader_isIgnored() {
            // Given
            MockHttpServletRequest request = createRequest("/api/public/notices");
            request.addHeader("Accept-Language", "en-US,en;q=0.9");

            // When
            Locale locale = createLocales().resolve(request);

            // Then
            assertThat(locale).isEqualTo(Locale.KOREAN);
        }

        @Test
        @DisplayName("공개 API는 쿼리 locale이 켠 언어이면 그 언어다")
        void resolve_apiWithLocaleParameter_isThatLocale() {
            // Given
            MockHttpServletRequest request = createRequest("/api/public/notices");
            request.setParameter("locale", "en");

            // When
            Locale locale = createLocales().resolve(request);

            // Then
            assertThat(locale).isEqualTo(Locale.ENGLISH);
        }

        @Test
        @DisplayName("켜지 않은 언어를 요청하면 기본 언어로 답한다")
        void resolve_apiWithUnknownLocale_isDefaultLocale() {
            // Given
            MockHttpServletRequest request = createRequest("/api/public/notices");
            request.setParameter("locale", "fr");

            // When
            Locale locale = createLocales().resolve(request);

            // Then
            assertThat(locale).isEqualTo(Locale.KOREAN);
        }

        @Test
        @DisplayName("관리자 API는 요청이 무엇을 보내든 한국어다")
        void resolve_adminApi_isKorean() {
            // Given
            MockHttpServletRequest request = createRequest("/api/admin/notices");
            request.setParameter("locale", "en");

            // When
            Locale locale = createLocales().resolve(request);

            // Then
            assertThat(locale).isEqualTo(Locale.KOREAN);
        }
    }

    @Nested
    @DisplayName("KstTime 테스트")
    class KstTimeTest {

        @Test
        @DisplayName("UTC로 전날 저녁인 시각도 한국 날짜로는 다음 날이다")
        void toDate_utcEvening_isNextDayInKorea() {
            // Given
            Instant instant = Instant.parse("2026-11-26T15:30:00Z");

            // When
            LocalDate date = KstTime.toDate(instant);

            // Then
            assertThat(date).isEqualTo(LocalDate.of(2026, 11, 27));
        }

        @Test
        @DisplayName("한국어가 아닌 글의 시각에는 KST를 붙인다")
        void format_english_appendsKst() {
            // Given
            Instant instant = Instant.parse("2026-11-27T06:00:00Z");

            // When
            String text = KstTime.format(instant, Locale.ENGLISH);

            // Then
            assertThat(text).contains("3:00")
                    .endsWith(" KST");
        }

        @Test
        @DisplayName("한국어 글의 시각에는 시간대를 붙이지 않는다")
        void format_korean_noZone() {
            // Given
            Instant instant = Instant.parse("2026-11-27T06:00:00Z");

            // When
            String text = KstTime.format(instant, Locale.KOREAN);

            // Then
            assertThat(text).contains("3:00")
                    .doesNotContain("KST");
        }

        @Test
        @DisplayName("법적 통지의 시각은 한국어에도 KST를 붙인다")
        void formatWithZone_korean_appendsKst() {
            // Given
            Instant instant = Instant.parse("2026-11-27T06:00:00Z");

            // When
            String text = KstTime.formatWithZone(instant, Locale.KOREAN);

            // Then
            assertThat(text).contains("3:00")
                    .endsWith(" KST");
        }
    }
}
