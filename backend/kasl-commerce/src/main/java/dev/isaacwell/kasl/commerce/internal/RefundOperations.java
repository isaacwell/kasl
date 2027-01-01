package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 환급의 실행. 환급의 행과 결제의 누적 환급액은 이 구현만 변경한다.
 */
public interface RefundOperations {

    /** 복원한 DB에 다시 추가한 직접 환급의 처리한 사람. 구매자가 이미 받은 환급 완료 이메일을 다시 보내지 않는 데도 사용한다. */
    String REPLAY = "replay";

    /**
     * 모듈이 요청하는 환급.
     *
     * @param orderId
     *            주문
     * @param amountWon
     *            금액. 1원 이상이다
     * @param reason
     *            이유
     * @param reasonText
     *            설명
     * @param withdrawalId
     *            청약철회의 환급이면 그 번호
     * @param due
     *            법정 기한
     * @param delayInterestWon
     *            접수할 때의 지연배상금. 기한이 있으면 환급이 끝난 날까지로 다시 계산해 기록하고, 업체에 요청하는 금액에는 포함하지 않는다
     * @param calculationJson
     *            정기 결제를 바로 종료할 때의 계산 내역(JSON)
     * @param actor
     *            처리한 사람({@link OrderActors}의 형식)
     */
    record Command(long orderId, long amountWon, RefundReason reason, @Nullable String reasonText,
            @Nullable Long withdrawalId, RefundDue due, @Nullable Long delayInterestWon,
            @Nullable String calculationJson, String actor) {
    }

    /**
     * 환급을 접수한다. 호출한 쪽의 트랜잭션에 참여해 환급 행을 만들고, 업체에는 커밋된 뒤에 요청한다. 주문 행을 먼저 잠그고 결제 행을 잠근다. 남은 결제 금액을 넘거나 진행 중인 환급이 있으면 이유를
     * 알리고 거부한다.
     *
     * @return 환급의 번호
     */
    long request(Command command);

    /**
     * "결제됨, 주문 처리 대기"인 주문의 결제를 취소한다: 전액을 환급하고, 환급이 끝나면 주문을 무효로 한다.
     *
     * <p>
     * 호출하는 쪽의 변경을 커밋한 뒤 트랜잭션 밖에서 호출한다: 환급의 접수를 이 안에서 커밋하고 업체에 바로 요청한다. 업체의 거절이나 응답의 유실은 예외로 알리지 않고 환급의 상태로 남는다.
     *
     * @param orderId
     *            주문
     * @param reason
     *            이유
     * @throws IllegalStateException
     *             트랜잭션 안에서 호출했다. 환급을 기록하거나 요청하지 않는다
     */
    void cancelPayment(long orderId, String reason);

    /**
     * 실패한 환급을 다시 요청한다. 업체에 먼저 조회해 이미 처리되었으면 요청하지 않는다. {@link #cancelPayment}처럼 트랜잭션 밖에서 호출한다.
     *
     * @param refundId
     *            환급
     * @throws IllegalStateException
     *             트랜잭션 안에서 호출했다. 아무것도 요청하지 않는다
     */
    void retry(long refundId);

    /**
     * 실패한 환급을 업체를 거치지 않고 직접 환급한 사실을 기록한다. 이유, 청약철회, 환급 기한을 이어받고, 실패한 환급은 같은 트랜잭션에서 다시 시도할 수 없게 한다. 진행 중이거나 결과를 알 수 없는
     * 환급은 거부한다.
     *
     * @param failedId
     *            실패한 환급
     * @param amountWon
     *            환급한 금액. 실패한 환급에서 남은 금액과 같아야 한다. 일부만 기록하면 나머지의 환급 기한과 지연배상금을 잃는다
     * @param refundedOn
     *            환급한 날. 나누어 환급했으면 마지막으로 환급한 날이다
     * @param method
     *            환급한 방법
     * @param delayInterestWon
     *            함께 지급한 지연배상금. {@code null}이면 지급해야 하는 금액을 계산해 기록한다
     * @return 새로 기록한 환급의 번호
     */
    long recordManualReplacement(long failedId, long amountWon, LocalDate refundedOn, String method,
            @Nullable Long delayInterestWon);

    /**
     * 실패한 환급을 환급하지 않기로 하고 끝낸다. 합의가 취소되었거나 금액을 잘못 입력한 환급을 정리한다. 끝낸 환급은 다시 요청할 수 없고, 환급하려면 새로 요청한다. 진행 중이거나 결과를 알 수 없는
     * 환급과 법에 따라 돌려주어야 하는 환급은 거부한다.
     *
     * @param refundId
     *            실패한 환급
     * @param reason
     *            환급하지 않는 이유. 감사 로그에 남으므로 구매자의 연락처나 계좌번호로 보이는 내용이 있으면 거부한다
     */
    void dismiss(long refundId, String reason);

    /**
     * 지연배상금을 구매자에게 따로 지급한 사실을 기록한다. 결제대행 업체에는 요청하지 않는다. 한 번 기록하면 변경하지 않는다.
     *
     * @param refundId
     *            지급해야 하는 지연배상금이 있는 끝난 환급
     * @param paidOn
     *            지급한 날. 오늘보다 뒤일 수 없다
     * @param method
     *            지급한 방법. 계좌번호나 전화번호로 보이는 숫자가 있으면 거부한다
     */
    void recordDelayInterestPayment(long refundId, LocalDate paidOn, String method);

    /** 환급의 목록. 최근 것이 먼저다. query는 주문 번호의 일부다. */
    PageResponse<RefundDtos.AdminRefund> list(RefundDtos.RefundFilter filter, @Nullable String query,
            PageRequestParams page);

    /** 주문의 환급 이력. */
    List<RefundDtos.AdminRefund> ofOrder(long orderId);

    /** 주문에서 청약철회가 아닌 환급의 금액을 정정한 기록. 정정한 순서다. */
    List<WithdrawalDtos.MyRefundCorrection> corrections(long orderId);

    /** 환급 하나. 없으면 404다. */
    RefundDtos.AdminRefund get(long refundId);
}
