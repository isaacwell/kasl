package dev.isaacwell.kasl.review;

import java.util.List;
import java.util.function.Supplier;

/**
 * 점검 알림을 내놓는 자리. 코어의 각 점검과 다른 영역·선택 모듈이 빈으로 등록하면 {@link ReviewAlerts}가 모아 "점검 알림" 창 하나에 보여 준다.
 *
 * <pre>
 * &#64;Bean
 * ReviewAlertProvider aiCrawlerReviewAlerts(AiCrawlerSync sync) {
 *     return ReviewAlertProvider.of(MyAlertType.class, () -&gt; sync.pending()
 *             ? List.of(ReviewAlert.of(MyAlertType.EDGE_PENDING, "pending"))
 *             : List.of());
 * }
 * </pre>
 *
 * <p>
 * 대시보드를 열 때마다 불리므로 가볍게 만든다(작은 조회 한두 번). 알릴 것이 없으면 빈 목록을 준다. "나중에"로 숨기는 일은 화면이 이번 로그인 동안만 하고 서버에는 상태가 없다.
 *
 * <p>
 * 알림은 조건이 맞을 때만 나오므로 종류를 잘못 만들어도 그날까지 드러나지 않는다. 그래서 내놓을 종류를 함께 받아 웹 앱이 시작할 때 본다: 이름이 겹치거나 규칙에 맞지 않거나, 표시 이름의 문구가 없거나,
 * 없는 메뉴를 적었으면 시작하지 않는다.
 */
public interface ReviewAlertProvider {

    /**
     * 이 제공자가 내놓을 수 있는 종류 전부. 지금 알릴 것이 없는 종류도 넣는다. 늘 같은 값을 돌려준다.
     */
    List<ReviewAlertType> types();

    /**
     * 지금 필요한 점검들.
     */
    List<ReviewAlert> reviewAlerts();

    /**
     * 종류를 모아 둔 enum과 알림을 만드는 방법으로 제공자를 만든다. enum에 종류를 더하면 시작할 때의 검사에도 저절로 들어간다.
     *
     * @param types
     *            이 제공자가 내놓는 종류의 enum. 제공자 여럿이 같은 enum을 써도 된다
     * @param alerts
     *            지금 필요한 점검들을 돌려주는 방법
     */
    static <T extends Enum<T> & ReviewAlertType> ReviewAlertProvider of(Class<T> types,
            Supplier<List<ReviewAlert>> alerts) {
        List<ReviewAlertType> declared = List.of(types.getEnumConstants());
        return new ReviewAlertProvider() {

            @Override
            public List<ReviewAlertType> types() {
                return declared;
            }

            @Override
            public List<ReviewAlert> reviewAlerts() {
                return alerts.get();
            }

            // 로그에서 어느 설정 클래스의 제공자인지 알아보게 한다.
            @Override
            public String toString() {
                return alerts.getClass()
                        .getName();
            }
        };
    }
}
