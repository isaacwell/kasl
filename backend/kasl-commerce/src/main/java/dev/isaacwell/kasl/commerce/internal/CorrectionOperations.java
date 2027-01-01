package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.RefundDtos.AdminRefund;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionOptions;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionResult;

/** 실패한 환급의 금액을 정정하거나, 업체의 관리 화면에서 이미 환급한 것으로 확인한다. */
public interface CorrectionOperations {

    /** 정정하기 전에 확인할 금액과 선택할 수 있는 근거. 정정할 수 없는 환급이면 이유를 알리고 거부한다. */
    CorrectionOptions options(long refundId);

    /**
     * 실패한 환급을 닫고, 더 환급할 금액이 있으면 새 환급을 만든다. 실패한 환급의 금액과 요청 키는 변경하지 않는다. 진행 중이거나 결과를 알 수 없는 환급이 있으면 거부한다.
     *
     * @param refundId
     *            실패한 환급
     * @param request
     *            정정한 금액과 근거, 처리 방법
     */
    CorrectionResult correct(long refundId, CorrectionRequest request);

    /**
     * 업체의 관리 화면에서 한 환급이 실패한 환급과 같은 것임을 관리자가 확인했다. 그 금액을 실패한 환급에서 제외하고, 남은 금액이 없으면 청약철회를 끝낸다. 업체에는 요청하지 않는다.
     *
     * @param refundId
     *            실패한 환급. 확인할 수 있는 금액({@code confirmableWon})이 없으면 거부한다
     */
    AdminRefund confirmProviderRefund(long refundId);
}
