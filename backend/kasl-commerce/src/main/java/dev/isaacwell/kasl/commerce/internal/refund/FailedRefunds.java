package dev.isaacwell.kasl.commerce.internal.refund;

/**
 * 실패한 환급에서 남은 금액을 구하는 SQL. 환급 화면의 처리, 점검 알림, 주문 목록, 거래 기록의 분리가 모두 이 식을 사용한다: 기준이 서로 다르면 알림에는 없는데 거래 기록을 분리하지 못하는 주문이
 * 생긴다.
 */
public final class FailedRefunds {

    /**
     * 환급 r에서 남은 금액. 결제 p와 주문 o가 필요하다. 실패하지 않았으면 0이다.
     *
     * <ul>
     * <li>직접 환급한 기록으로 대신했거나 환급하지 않기로 했거나 금액을 정정했거나 청약철회가 끝났으면 0이다
     * <li>결제를 취소하지 못했지만 그 뒤에 주문이 확인되었으면 결제를 취소할 이유가 없어졌으므로 0이다
     * <li>이 환급을 대신한 환급을 제외한다: 같은 청약철회의 환급이거나, 둘 다 청약철회가 아니고 법정 기한이 같다. 미성년자의 계약 취소와 "계약 내용과 다름"은 돌려주어야 하는 이유가 다르므로 서로
     * 대신하지 않는다. 진행 중인 환급과, 먼저 실패했지만 다시 요청해 나중에 끝난 환급도 포함한다
     * <li>업체의 관리 화면에서 한 환급도 같은 기준이다. 어느 환급에서 제외할지는 발견해 기록할 때 한 번 정해 저장하므로({@link RefundLedger#reconcile}) 같은 금액을 두 환급에서
     * 제외하지 않는다. 제외할 환급이 없었던 금액은 관리자가 같은 환급으로 확인할 때까지 제외하지 않는다
     * <li>결제에서 더 환급할 수 있는 금액을 넘지 않는다
     * </ul>
     */
    public static final String OWED = """
            CASE WHEN r.status <> 'FAILED' OR r.failure_category IN ('REPLACED_BY_MANUAL', 'DISMISSED', 'CORRECTED')
                      OR (r.reason_kind = 'PAYMENT_CANCEL' AND p.status = 'PAID' AND o.status NOT IN ('PENDING', 'VOID'))
                      OR EXISTS (SELECT 1 FROM kasl.commerce_withdrawal w
                                  WHERE w.id = r.withdrawal_id AND w.closed_at IS NOT NULL) THEN 0
                 ELSE greatest(0, least(r.amount - (
                          SELECT coalesce(sum(s.amount), 0) FROM kasl.commerce_refund s
                           WHERE s.payment_id = r.payment_id AND s.id <> r.id AND s.status <> 'FAILED'
                             AND (s.id > r.id OR s.completed_at IS NULL OR s.completed_at > r.requested_at
                                 OR s.provider_confirmed_for >= r.id)
                             AND s.provider_match IS DISTINCT FROM 'UNMATCHED'
                             AND CASE WHEN r.withdrawal_id IS NULL
                                      THEN s.withdrawal_id IS NULL AND s.due_on IS NOT DISTINCT FROM r.due_on
                                           AND NOT (s.reason_kind <> r.reason_kind
                                               AND s.reason_kind IN ('MISMATCH', 'MINOR_CANCEL')
                                               AND r.reason_kind IN ('MISMATCH', 'MINOR_CANCEL'))
                                      ELSE s.withdrawal_id = r.withdrawal_id END),
                      coalesce(p.captured_amount, p.amount) - p.refunded_amount - p.refund_pending_amount))
            END""";

    /** 환급 r이 결제의 취소인지: 자동 취소나 관리자의 결제 취소다. */
    public static final String CANCEL = "r.reason_kind IN ('AUTO_CANCEL', 'PAYMENT_CANCEL')";

    /** 모듈이 금액을 정한 정기 결제 해지의 환급 r을 이어받은 환급인지. 관리자가 금액을 정정할 수 없다. */
    static final String MODULE_AMOUNT = """
            (r.withdrawal_id IS NULL AND r.due_on IS NOT NULL AND EXISTS (
                SELECT 1 FROM kasl.commerce_refund m
                 WHERE m.payment_id = r.payment_id AND m.withdrawal_id IS NULL AND m.due_on = r.due_on
                   AND m.reason_kind = 'SUBSCRIPTION_CANCEL'))""";

    private FailedRefunds() {
    }
}
