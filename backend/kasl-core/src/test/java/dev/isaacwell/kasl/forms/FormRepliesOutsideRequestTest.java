package dev.isaacwell.kasl.forms;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.forms.internal.FormMails;
import dev.isaacwell.kasl.forms.internal.FormSubmissionRepository;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 답변 링크를 다시 받을 때 문의가 있을 때만 하는 일을 요청 안에서 하지 않는다: 응답 시간으로 그 주소의 문의가 있는지 드러나지 않게 한다.
 */
class FormRepliesOutsideRequestTest {

    @Nested
    @DisplayName("resendLinks 테스트")
    class ResendLinksTest {

        @Test
        @DisplayName("요청 밖의 일이 아직 돌지 않았으면 문의를 찾지도 링크를 만들지도 않았다")
        void resendLinks_beforeOutsideTask_touchesNoSubmission() {
            // Given: 넘겨받은 일을 돌리지 않는 메일
            FormMails mails = mock(FormMails.class);
            FormSubmissionRepository repository = mock(FormSubmissionRepository.class);
            RateLimiter rateLimiter = mock(RateLimiter.class);
            when(rateLimiter.hit(any(), anyString())).thenReturn(new RateLimitResult(true, 1, 3, Duration.ZERO));
            FormReplies replies = new FormReplies(mock(PublicForms.class), repository, mails, mock(MessageSource.class),
                    mock(KaslLocales.class), rateLimiter, 5, () -> null, mock(TransactionTemplate.class), Clock
                            .systemUTC());

            // When
            replies.resendLinks("visitor-0199@example.com", Locale.KOREAN);

            // Then
            verifyNoInteractions(repository);
        }
    }
}
