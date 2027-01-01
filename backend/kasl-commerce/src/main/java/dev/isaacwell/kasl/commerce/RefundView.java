package dev.isaacwell.kasl.commerce;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 환급. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface RefundView {

    /** 번호. */
    long id();

    /** 주문. */
    OrderView order();

    /** 환급의 금액(원). */
    long amountWon();

    /** 상태. */
    RefundStatus status();

    /** 이유의 종류. */
    RefundReason reason();

    /** 이유의 설명. */
    Optional<String> reasonText();

    /** 출처. */
    RefundOrigin origin();

    /** 환급의 이유가 된 청약철회. */
    Optional<Long> withdrawalId();

    /** 환급해야 하는 기한. */
    Optional<LocalDate> dueOn();

    /** 등록한 때. */
    Instant requestedAt();

    /** 환급한 때. */
    Optional<Instant> completedAt();
}
