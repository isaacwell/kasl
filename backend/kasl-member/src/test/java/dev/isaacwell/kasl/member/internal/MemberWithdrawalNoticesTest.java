package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.WithdrawalNotice;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberWithdrawalNotice;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/**
 * 탈퇴 안내의 선언을 시작할 때와 조회할 때 확인하는 규칙.
 */
class MemberWithdrawalNoticesTest {

    private static final String KEY = "site.club.withdrawal";

    private static StaticMessageSource createMessages(Locale... locales) {
        StaticMessageSource messages = new StaticMessageSource();
        for (Locale locale : locales) {
            messages.addMessage(KEY, locale, "남습니다");
        }
        return messages;
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("활성화한 언어 가운데 하나라도 안내 문구가 없으면 시작하지 않는다")
        void constructor_missingTextInOneLocale_throws() {
            // Given
            MemberContentHandler handler = mock(MemberContentHandler.class);
            when(handler.key()).thenReturn("club");
            when(handler.withdrawalNoticeKeys()).thenReturn(Set.of(KEY));

            // When, Then
            assertThatIllegalStateException().isThrownBy(() -> new MemberWithdrawalNotices(List.of(handler),
                    createMessages(Locale.KOREAN), List.of(Locale.KOREAN, Locale.ENGLISH)))
                    .withMessageContainingAll("club", "(en)", KEY);
            assertThatCode(() -> new MemberWithdrawalNotices(List.of(handler), createMessages(Locale.KOREAN,
                    Locale.ENGLISH), List.of(Locale.KOREAN, Locale.ENGLISH))).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("시작할 때 확인하지 못한 문구의 안내는 추가할 곳을 알리며 거부한다")
        void list_undeclaredKey_throws() {
            // Given
            MemberContentHandler handler = mock(MemberContentHandler.class);
            when(handler.key()).thenReturn("club");
            when(handler.withdrawalNoticeKeys()).thenReturn(Set.of());
            when(handler.withdrawalNotices(anyLong())).thenReturn(List.of(WithdrawalNotice.info(KEY)));
            MemberWithdrawalNotices notices = new MemberWithdrawalNotices(List.of(handler), createMessages(
                    Locale.KOREAN), List.of(Locale.KOREAN));

            // When, Then
            assertThatIllegalStateException().isThrownBy(() -> notices.list(1, Locale.KOREAN))
                    .withMessageContaining("withdrawalNoticeKeys()");
        }

        @Test
        @DisplayName("값을 넣은 안내는 문구에 값을 표시하고, 값이 없는 안내는 문구를 그대로 표시한다")
        void list_arguments_fillsTextOnlyWhenGiven() {
            // Given
            String amount = "site.club.fee";
            StaticMessageSource messages = createMessages();
            messages.addMessage(KEY, Locale.ENGLISH, "You won't be refunded");
            messages.addMessage(amount, Locale.ENGLISH, "{0} fees, {1} won");
            messages.addMessage("site.club.name", Locale.ENGLISH, "Club");
            MemberContentHandler handler = mock(MemberContentHandler.class);
            when(handler.key()).thenReturn("club");
            when(handler.ownContentNameKey()).thenReturn("site.club.name");
            when(handler.withdrawalNoticeKeys()).thenReturn(Set.of(KEY, amount));
            when(handler.withdrawalNotices(anyLong())).thenReturn(List.of(WithdrawalNotice.info(KEY), WithdrawalNotice
                    .info(amount, 2, 14_900)));
            MemberWithdrawalNotices notices = new MemberWithdrawalNotices(List.of(handler), messages, List.of(
                    Locale.ENGLISH));

            // When & Then
            assertThat(notices.list(1, Locale.ENGLISH)).extracting(MemberWithdrawalNotice::text)
                    .containsExactly("You won't be refunded", "2 fees, 14,900 won");
        }
    }
}
