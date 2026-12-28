package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.security.KeyedHasher;
import java.time.Clock;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 요청 처리 밖에서 하는 일 ({@link MailOutbox#runOutsideRequest}): 계정이 있을 때만 하는 일을 응답 시간에서 빼낸다.
 */
class MailOutboxRunOutsideRequestTest {

    private static MailOutbox createOutbox(boolean async) {
        return new MailOutbox(mock(JdbcClient.class), mock(PlatformTransactionManager.class), mock(MailSender.class),
                mock(MailHealth.class), mock(AuditLog.class), mock(KeyedHasher.class), Clock.systemUTC(), async);
    }

    @Nested
    @DisplayName("runOutsideRequest 테스트")
    class RunOutsideRequestTest {

        @Test
        @DisplayName("발송 스레드를 쓰는 설정이면 부른 스레드는 일이 끝나기를 기다리지 않고 돌아온다")
        void runOutsideRequest_async_returnsBeforeTaskFinishes() throws Exception {
            // Given
            MailOutbox outbox = createOutbox(true);
            CountDownLatch release = new CountDownLatch(1);
            CompletableFuture<String> ranOn = new CompletableFuture<>();

            // When
            outbox.runOutsideRequest("test", () -> {
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread()
                            .interrupt();
                }
                ranOn.complete(Thread.currentThread()
                        .getName());
            });
            boolean doneBeforeRelease = ranOn.isDone();
            release.countDown();

            // Then
            assertThat(doneBeforeRelease + " " + ranOn.get(5, TimeUnit.SECONDS)).isEqualTo("false kasl-mail");
            outbox.destroy();
        }

        @Test
        @DisplayName("발송 스레드를 쓰지 않는 설정(테스트)이면 부른 스레드에서 바로 한다")
        void runOutsideRequest_sync_runsInCallingThread() {
            // Given
            MailOutbox outbox = createOutbox(false);
            String caller = Thread.currentThread()
                    .getName();
            StringBuilder ranOn = new StringBuilder();

            // When
            outbox.runOutsideRequest("test", () -> ranOn.append(Thread.currentThread()
                    .getName()));

            // Then
            assertThat(ranOn.toString()).isEqualTo(caller);
        }
    }
}
