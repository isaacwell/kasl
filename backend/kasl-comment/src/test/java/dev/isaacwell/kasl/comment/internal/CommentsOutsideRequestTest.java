package dev.isaacwell.kasl.comment.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.comment.internal.CommentDtos.DeleteLinkRequest;
import dev.isaacwell.kasl.web.ReservedNames;
import dev.isaacwell.kasl.moderation.ReportEdits;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.security.IpHasher;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.Sealer;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 삭제 확인 링크를 요청할 때 주소가 맞을 때만 하는 일을 요청 안에서 하지 않는다: 응답 시간으로 그 댓글에 남긴 주소가 맞는지 드러나지 않게 한다.
 */
class CommentsOutsideRequestTest {

    @Nested
    @DisplayName("requestDeleteLink 테스트")
    class RequestDeleteLinkTest {

        @Test
        @DisplayName("요청 밖의 일이 아직 돌지 않았으면 댓글을 찾지도 주소를 비교하지도 않았다")
        void requestDeleteLink_beforeOutsideTask_touchesNoComment() {
            // Given: 넘겨받은 일을 돌리지 않는 메일
            CommentRepository repository = mock(CommentRepository.class);
            CommentKeys keys = mock(CommentKeys.class);
            when(keys.addressKey(anyString())).thenReturn("address");
            RateLimiter rateLimiter = mock(RateLimiter.class);
            RateLimitResult allowed = new RateLimitResult(true, 1, 3, Duration.ZERO);
            when(rateLimiter.peek(any(), anyString())).thenReturn(allowed);
            when(rateLimiter.hit(any(), anyString())).thenReturn(allowed);
            CommentProperties properties = new CommentProperties(Duration.ofDays(7), 1000, 2, Duration.ofSeconds(3),
                    "운영자", true, List.of(), 3, 10, 3);
            Comments comments = new Comments(mock(CommentSettings.class), repository, () -> CommentMemberLinks.NONE,
                    mock(CommentGuards.class), keys, mock(IpHasher.class), mock(Sealer.class), mock(
                            ReportLookup.class),
                    mock(ReportEdits.class), mock(ReportTarget.class), rateLimiter, mock(CommentMails.class), mock(
                            CommentNotices.class),
                    mock(CommentEmailCodes.class), mock(ReplayLog.class), properties, mock(JdbcClient.class), mock(
                            TransactionTemplate.class),
                    Clock.systemUTC(), mock(ReservedNames.class), () -> null, () -> true, () -> null);

            // When
            comments.requestDeleteLink(1, new DeleteLinkRequest("guest-0199@example.com", null));

            // Then
            verifyNoInteractions(repository);
        }
    }
}
