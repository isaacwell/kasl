package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import java.util.List;

/**
 * 관리자 한 사람에게만 해당하는 점검 알림을 내놓는 자리. {@link ReviewAlertProvider}의 알림은 사이트 전체의 일이라 최고관리자와 그 메뉴의 담당자가 보지만, 이 알림은 그 관리자가 할
 * 일이라(예: 새로 시행된 내부 관리계획 읽기) 역할과 메뉴에 관계없이 로그인한 그 관리자에게 보인다. 메뉴로 거르지 않는다.
 *
 * <p>
 * 대시보드를 열 때마다 불리므로 가볍게 만든다. 알릴 것이 없으면 빈 목록을 준다.
 */
@FunctionalInterface
public interface AdminReviewAlertProvider {

    /**
     * 그 관리자에게 지금 필요한 점검들.
     */
    List<ReviewAlert> reviewAlerts(AdminPrincipal admin);
}
