package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 첫 주문의 결제 결과 화면이 표시할 등록의 실패. 등록하지 못했거나 사이트가 거부하면 결제 시도가 만들어지지 않으므로, 결제 시도만 조회하면 구매자에게 이유를 표시할 수 없다.
 */
public interface EnrollmentResults {

    /**
     * 등록이 실패한 이유.
     *
     * @param category
     *            종류
     * @param code
     *            구분하는 이름. 사이트가 결제를 거부했으면 {@code site-refused}다
     * @param text
     *            구매자에게 표시할 수 있는 설명
     */
    record Failure(@Nullable PaymentFailureCategory category, @Nullable String code, @Nullable String text) {
    }

    /** 마지막 등록이 실패했으면 그 이유. */
    Optional<Failure> lastFailure(long orderId);
}
