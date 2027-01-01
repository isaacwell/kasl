package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.MyRefundCorrection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 환급할 금액을 정정한 기록의 조회. 구매자의 청약철회와 환급 내역이 함께 사용한다. */
public final class RefundCorrectionRecords {

    private RefundCorrectionRecords() {
    }

    /**
     * 정정한 순서의 기록. 한 번의 정정으로 함께 끝낸 환급은 모두 같은 값을 가지므로 하나로 합친다.
     *
     * @param jdbcClient
     *            DB
     * @param orderId
     *            주문
     * @param withdrawalId
     *            청약철회. {@code null}이면 그 주문에서 청약철회가 아닌 환급의 기록이다
     */
    public static List<MyRefundCorrection> find(JdbcClient jdbcClient, long orderId, @Nullable Long withdrawalId) {
        return jdbcClient.sql("""
                SELECT DISTINCT corrected_at, corrected_from, corrected_refunded, corrected_amount, corrected_basis,
                       corrected_reason
                  FROM kasl.commerce_refund
                 WHERE order_id = :order AND withdrawal_id IS NOT DISTINCT FROM CAST(:withdrawal AS bigint)
                   AND corrected_at IS NOT NULL
                 ORDER BY corrected_at, corrected_from DESC
                """)
                .param("order", orderId)
                .param("withdrawal", withdrawalId)
                .query((result, rowNumber) -> {
                    long refunded = result.getLong("corrected_refunded");
                    return new MyRefundCorrection(Rows.instant(result, "corrected_at"), result.getLong(
                            "corrected_from"), refunded + result.getLong("corrected_amount"), refunded,
                            RefundCorrectionBasis.valueOf(result.getString("corrected_basis")), result.getString(
                                    "corrected_reason"));
                })
                .list();
    }
}
