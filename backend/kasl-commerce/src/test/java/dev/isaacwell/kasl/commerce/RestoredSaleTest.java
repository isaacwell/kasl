package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.RefundAdminController;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.FileSystemUtils;

/** 정기 결제를 제공하지 않는 사이트의 복원: 정기 결제 화면이 없어도 복원한 것을 감지하고 환급 화면에서 확인한다. */
@PaymentIntegrationTest
@TestPropertySource(properties = {"kasl.legal.sales.recurring=none",
        "kasl.replay.dir=build/tmp/commerce-restored-sale/${random.uuid}"})
@ExtendWith(CommerceBackup.class)
class RestoredSaleTest {

    private static final String NOTICE = RefundAdminController.BASE + "/restore";

    @Autowired
    private ApplicationContext context;

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private Refunds refunds;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private RestoreGuard guard;

    @Autowired
    private AdminTestClient admins;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/commerce-restored-sale"));
    }

    @BeforeEach
    void resetSharedTestState() {
        payments.reset();
    }

    /** 결제와 환급의 점검 알림. */
    static List<String> alerts(ApplicationContext context) {
        return context.getBeansOfType(ReviewAlertProvider.class)
                .values()
                .stream()
                .flatMap(found -> found.reviewAlerts()
                        .stream())
                .filter(alert -> alert.type()
                        .code()
                        .equals("commerce-payment"))
                .map(alert -> alert.reason() + " " + alert.count())
                .toList();
    }

    private void refund(long orderId) {
        refunds.refund(RefundRequest.forOrder(orderId)
                .amountWon(3_000)
                .reason(RefundReason.AGREEMENT, "구매자와 합의함")
                .build());
    }

    @Test
    @DisplayName("표시를 비교하는 주기 작업이 정기 결제의 구성과 관계없이 등록된다")
    void compare_withoutRecurring_isScheduled() {
        // When
        List<String> jobs = Stream.of(context.getBeanNamesForType(Object.class, false, false))
                .map(context::getType)
                .filter(Objects::nonNull)
                .filter(type -> type.getPackageName()
                        .endsWith("commerce.internal.restore"))
                .flatMap(type -> Stream.of(type.getMethods()))
                .filter(method -> method.isAnnotationPresent(Scheduled.class))
                .map(Method::getName)
                .toList();

        // Then
        assertThat(jobs).isNotEmpty();
    }

    @Test
    @DisplayName("다시 적용하지 않고 복원해도 감지해 같은 금액을 두 번 환급하지 않으며, 환급 화면의 안내에서 확인을 끝낸다")
    void refund_restoredWithoutReplay_isNotRequestedTwice() {
        // Given
        PaymentTestSupport.Opened opened = payments.paid(10_000);
        guard.check();
        CommerceBackup.take();
        payments.shared()
                .clock()
                .advance(Duration.ofMinutes(5));
        provider.reportRefundsAt(payments.shared()
                .clock()
                .instant());
        refund(opened.order()
                .id());
        payments.awaitRefunds(opened, "SUCCEEDED module 3000");
        payments.shared()
                .clock()
                .advance(Duration.ofMinutes(5));
        CommerceBackup.restore();

        // When
        guard.check();
        List<String> alerted = alerts(context);
        refund(opened.order()
                .id());
        payments.awaitRefunds(opened, "SUCCEEDED module 3000");
        AdminBrowser admin = admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE");
        String notice = admin.json(admin.get(NOTICE))
                .toString();
        String stale = release(admin, "2026-01-01T00:00:00Z");
        String released = release(admin, String.valueOf(guard.detectedAt()));

        // Then
        assertThat(provider.calls("refund")).isEqualTo(1);
        assertThat(alerted).contains("restored null");
        assertThat(notice).contains("\"held\":true", "\"releasable\":true", "\"source\":\"MARK\"",
                "\"matchedRefunds\":1");
        assertThat(stale).isEqualTo("409 restore-hold-changed");
        assertThat(released).isEqualTo("200");
        assertThat(alerts(context)).doesNotContain("restored null");
    }

    private static String release(AdminBrowser admin, String detectedAt) {
        return CommerceFixtures.result(admin, admin.postJson(NOTICE + "/release",
                "{\"confirmed\":true,\"detectedAt\":\"" + detectedAt + "\"}"));
    }
}
