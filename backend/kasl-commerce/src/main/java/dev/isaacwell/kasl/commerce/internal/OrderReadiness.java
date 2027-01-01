package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.sales.BusinessInfoLookup;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 주문을 받을 준비가 되었는지 검사한다. 판매자의 주소가 없는 계약 문서를 받은 구매자의 청약철회 기간은 시작하지 않고(전자상거래법 제17조 제1항 제2호), 토요일의 처리를 선택하지 않으면 환급 기한을 정할 수
 * 없다. 시행 중인 이용약관이 없으면 계약 문서에 거래에 관한 약관과 그 약관을 확인하는 방법(제13조 제2항 제9호)을 기재할 수 없다. 운영 환경에서만 거부한다: 개발 환경에서는 값을 입력하지 않고도 주문해
 * 볼 수 있어야 한다.
 */
public class OrderReadiness {

    private static final Logger log = LoggerFactory.getLogger(OrderReadiness.class);

    private final boolean production;

    private final Supplier<@Nullable BusinessInfoLookup> businessInfo;

    private final Supplier<@Nullable SalesBusinessDays> businessDays;

    private final Supplier<@Nullable OrderTerms> terms;

    private final RecurringRefundSettings recurringRefund;

    /**
     * @param production
     *            운영 환경인지
     * @param businessInfo
     *            사업자 정보
     * @param businessDays
     *            운영 주체가 선택한 토요일의 처리
     * @param terms
     *            지금 시행 중인 이용약관. 없으면 {@code null}을 돌려준다
     * @param recurringRefund
     *            정기 결제의 환급액 계산에서 운영 주체가 선택하는 것
     */
    public OrderReadiness(boolean production, Supplier<@Nullable BusinessInfoLookup> businessInfo,
            Supplier<@Nullable SalesBusinessDays> businessDays, Supplier<@Nullable OrderTerms> terms,
            RecurringRefundSettings recurringRefund) {
        this.production = production;
        this.businessInfo = businessInfo;
        this.businessDays = businessDays;
        this.terms = terms;
        this.recurringRefund = recurringRefund;
    }

    /**
     * 준비되지 않았으면 이유를 알리고 거부한다. 개발 환경에서는 거부하지 않고, 시행 중인 이용약관이 없으면 로그에 경고한다.
     *
     * @param recurring
     *            정기 결제 주문인지
     */
    public void require(boolean recurring) {
        if (!production) {
            if (terms.get() == null) {
                log.warn("시행 중인 이용약관이 없는 상태에서 주문을 진행합니다. 운영 환경에서는 주문을 거부합니다. 관리자 화면 \"이용약관\"에서 이용약관을 시행해 주세요.");
            }
            return;
        }
        BusinessInfoLookup info = businessInfo.get();
        if (info == null || !info.complete()) {
            throw CommerceErrors.conflict("business-info-incomplete");
        }
        SalesBusinessDays days = businessDays.get();
        if (days == null || days.saturday()
                .isEmpty()) {
            throw CommerceErrors.conflict("saturday-undecided");
        }
        if (terms.get() == null) {
            throw CommerceErrors.conflict("terms-missing");
        }
        if (recurring && !recurringRefund.decided()) {
            throw CommerceErrors.conflict("recurring-refund-undecided");
        }
    }
}
