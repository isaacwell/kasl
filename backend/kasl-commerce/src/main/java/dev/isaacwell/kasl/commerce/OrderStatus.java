package dev.isaacwell.kasl.commerce;

/**
 * 주문의 상태. 값이 추가될 수 있다.
 */
public enum OrderStatus {

    /** 구매자의 확인(대금이 있으면 결제까지)을 기다린다. */
    PENDING,

    /** 구매자가 확인했고 대금이 있으면 결제되었다. 계약이 성립한 상태다. */
    CONFIRMED,

    /** 공급이 끝났다. */
    COMPLETED,

    /** 확인되기 전에 끝났다. 이유의 종류는 {@link VoidCause}다. */
    VOID,

    /** 확인된 뒤에 계약이 해소되었다(주문 전체의 청약철회, 전액 환급). */
    CANCELLED;

    /** 주문의 대상({@link OrderSubject})에 유효한 주문인지. 유효한 주문이 있으면 그 대상에 새 주문을 만들 수 없다. */
    public boolean active() {
        return this == PENDING || this == CONFIRMED || this == COMPLETED;
    }
}
