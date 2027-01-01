package dev.isaacwell.kasl.commerce.payment;

/**
 * 업체가 보낸 통지를 받은 구현이 호출한다. 통지는 "이 결제를 다시 확인하라"는 신호로만 사용한다: 상태와 금액은 모듈이 {@link PaymentProvider#inquire}로 조회한 값만 반영하므로 통지가
 * 중복되거나 순서가 달라도 결과가 같다.
 */
public interface PaymentChecks {

    /**
     * 결제를 다시 확인하도록 등록한다. 호출한 쪽의 트랜잭션에 참여하고, 업체는 커밋된 뒤에 조회한다. 닫힌 시도도 다시 확인한다. 일치하는 결제가 없으면 감사 로그에 남기고 관리자에게 알린다.
     *
     * @param providerKey
     *            구현의 {@link PaymentProvider#key()}
     * @param hint
     *            통지에서 읽은 번호
     */
    void request(String providerKey, PaymentHint hint);
}
