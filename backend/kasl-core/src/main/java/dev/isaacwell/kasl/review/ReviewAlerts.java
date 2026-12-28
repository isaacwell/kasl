package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.review.internal.AdminReviewAlertProvider;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 등록된 {@link ReviewAlertProvider}의 알림을 모은다.
 *
 * <p>
 * 제공자 하나가 실패해도 나머지 알림은 보여 준다. 실패는 오류 로그로 남긴다(알림 하나 때문에 대시보드 전체가 비면 다른 점검까지 놓친다).
 */
public class ReviewAlerts {

    private static final Logger log = LoggerFactory.getLogger(ReviewAlerts.class);

    private final List<ReviewAlertProvider> providers;

    private final List<AdminReviewAlertProvider> adminProviders;

    /**
     * @param providers
     *            알림 제공자(보여 줄 순서대로)
     */
    public ReviewAlerts(List<ReviewAlertProvider> providers) {
        this(providers, List.of());
    }

    /**
     * @param providers
     *            알림 제공자(보여 줄 순서대로)
     * @param adminProviders
     *            관리자 한 사람에게만 해당하는 알림의 제공자
     */
    public ReviewAlerts(List<ReviewAlertProvider> providers, List<AdminReviewAlertProvider> adminProviders) {
        this.providers = List.copyOf(providers);
        this.adminProviders = List.copyOf(adminProviders);
    }

    /**
     * 그 관리자 한 사람에게만 해당하는 알림. 역할과 메뉴로 거르지 않는다.
     */
    public List<ReviewAlert> forAdmin(AdminPrincipal admin) {
        List<ReviewAlert> alerts = new ArrayList<>();
        for (AdminReviewAlertProvider provider : adminProviders) {
            try {
                alerts.addAll(provider.reviewAlerts(admin));
            } catch (RuntimeException e) {
                log.error("관리자의 점검 알림을 만들지 못했습니다: {}", provider.getClass()
                        .getName(), e);
            }
        }
        return List.copyOf(alerts);
    }

    /**
     * 지금 필요한 점검 전부(제공자 순서대로).
     */
    public List<ReviewAlert> current() {
        List<ReviewAlert> alerts = new ArrayList<>();
        for (ReviewAlertProvider provider : providers) {
            try {
                List<ReviewAlert> found = provider.reviewAlerts();
                found.forEach(alert -> requireDeclared(provider, alert));
                alerts.addAll(found);
            } catch (RuntimeException e) {
                log.error("점검 알림을 만들지 못했습니다: {}", provider, e);
            }
        }
        return List.copyOf(alerts);
    }

    /** 알리지 않은 종류는 시작할 때의 검사를 받지 않았다. 할 일을 놓치지 않게 알림은 그대로 보이고 로그로 개발자에게 알린다. */
    private static void requireDeclared(ReviewAlertProvider provider, ReviewAlert alert) {
        if (!provider.types()
                .contains(alert.type())) {
            log.error("점검 알림의 종류 {}가 제공자 {}의 types()에 없습니다. ReviewAlertProvider.of에 이 종류의 enum을 넘기세요", alert.type()
                    .code(), provider);
        }
    }
}
