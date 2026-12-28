package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 방문자가 이름으로 쓸 수 없는 낱말. 한글 낱말은 담고 있으면, 영문 낱말은 낱말 단위로 있으면, 사이트 이름은 같으면 막는다.
 */
class ReservedNamesTest {

    private final Settings settings = mock(Settings.class);

    private ReservedNames create(String host, ReservedNameSource... sources) {
        return new ReservedNames(settings, new KaslLocales("ko", List.of("ko", "en")), host, List.of(sources));
    }

    private void siteName(String ko, String en) {
        when(settings.get(eq(SiteSettings.SITE_NAME), eq("ko"))).thenReturn(ko);
        when(settings.get(eq(SiteSettings.SITE_NAME), eq("en"))).thenReturn(en);
    }

    @Nested
    @DisplayName("isReserved 테스트")
    class IsReservedTest {

        @ParameterizedTest
        @ValueSource(strings = {"관리자", "우리 관리자", "운.영.자", "ＡＤＭＩＮ", "Administrator", "system", "탈퇴한 회원",
                "www.example.com", "동호회장입니다", "admin", "Admin", "admin2", "Admin_Kim", "site-admin", "SiteAdmin",
                "ADMINkim", "ADMINKim", "SYSTEMbot", "KimADMIN",
                "a d m i n",
                "a.d.m.i.n", "a.d.m.i.n Kim", "ad\u200Bmin", "admin님", "관리 admin", "우리관리자", "Moderator",
                "WWW Example Com",
                "Team www.example.com"})
        @DisplayName("기본 낱말, 사이트 주소의 호스트, 더한 낱말을 담은 이름은 꾸민 글자라도 쓸 수 없다")
        void isReserved_nameContainingWord_isTrue(String name) {
            // Given
            siteName("한마음", "One Heart");
            ReservedNames names = create("www.example.com", () -> List.of("동호회장", " "));

            // When
            boolean reserved = names.isReserved(name);

            // Then
            assertThat(reserved).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"badminton", "Badminton", "bad minton", "bad\u200Bminton", "ecosystem", "adminton",
                "moderators", "systematic", "siteadmin", "배드민턴 badminton 2", "BADMINTON",
                "BADminton", "ECOSYSTEM"})
        @DisplayName("영문 낱말이 다른 낱말의 일부로만 들어 있는 이름은 쓸 수 있다")
        void isReserved_latinWordInsideAnotherWord_isFalse(String name) {
            // Given
            siteName("한마음", "One Heart");
            ReservedNames names = create("www.example.com");

            // When
            boolean reserved = names.isReserved(name);

            // Then
            assertThat(reserved).isFalse();
        }

        @Test
        @DisplayName("사이트 이름은 켠 모든 언어에서 같은 이름만 막고, 담고 있는 이름은 막지 않는다")
        void isReserved_siteName_blocksOnlyEqualNames() {
            // Given
            siteName("사랑", "Love House");
            ReservedNames names = create("");

            // When
            List<Boolean> results = List.of(names.isReserved("사 랑"), names.isReserved("love-house"),
                    names.isReserved("사랑해"));

            // Then
            assertThat(results).containsExactly(true, true, false);
        }

        @Test
        @DisplayName("사이트 이름은 물을 때마다 읽어 관리자가 바꾸면 바로 따른다")
        void isReserved_siteNameChanged_followsAtOnce() {
            // Given
            siteName("한마음", "One Heart");
            ReservedNames names = create("");
            boolean before = names.isReserved("새이름");
            siteName("새이름", "One Heart");

            // When
            boolean after = names.isReserved("새이름");

            // Then
            assertThat(List.of(before, after)).containsExactly(false, true);
        }

        @Test
        @DisplayName("비었거나 한 글자인 사이트 이름, 빈 호스트와 빈 낱말은 아무 이름도 막지 않는다")
        void isReserved_blankOrSingleCharacterWords_blockNothing() {
            // Given
            siteName("", "A");
            ReservedNames names = create("", () -> List.of("", "-"));

            // When
            List<Boolean> results = List.of(names.isReserved("바람"), names.isReserved("a"));

            // Then
            assertThat(results).containsOnly(false);
        }
    }

    @Nested
    @DisplayName("reservedWord 테스트")
    class ReservedWordTest {

        @ParameterizedTest
        @CsvSource({"우리 관리자,관리자", "admin2,admin", "탈퇴한회원2,탈퇴한 회원", "www example com,www.example.com",
                "우리 클럽 지기,클럽 지기", "one-heart,One Heart", "badminton,"})
        @DisplayName("걸린 낱말을 정한 그대로 돌려주고, 쓸 수 있는 이름이면 null이다")
        void reservedWord_returnsWordAsDefined(String name, @Nullable String expected) {
            // Given
            siteName("한마음", "One Heart");
            ReservedNames names = create("www.example.com", () -> List.of(" 클럽 지기 "));

            // When
            String word = names.reservedWord(name);

            // Then
            assertThat(word).isEqualTo(expected);
        }
    }
}
