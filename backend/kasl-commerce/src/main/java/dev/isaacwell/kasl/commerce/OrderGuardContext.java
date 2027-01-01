package dev.isaacwell.kasl.commerce;

/**
 * {@link OrderGuard}가 확인할 주문과 단계. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface OrderGuardContext {

    /** 주문. */
    OrderView order();

    /** 단계. */
    OrderGuardStage stage();
}
