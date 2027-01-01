package dev.isaacwell.kasl.commerce;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 정기 결제. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface SubscriptionView {

    /** 번호. */
    long id();

    /** 상태. */
    SubscriptionStatus status();

    /** 첫 주문. */
    long firstOrderId();

    /** 이용하는 회원. 회원이 탈퇴했으면 비어 있다. */
    Optional<Long> memberId();

    /** 지금 적용되는 한 회차의 금액(원). */
    long amountWon();

    /** 주기의 단위. */
    CycleUnit cycleUnit();

    /** 주기의 개수. */
    int cycleCount();

    /** 지금 회차. 1부터다. */
    int currentCycleNo();

    /** 결제한 기간의 첫날. */
    LocalDate currentPeriodStart();

    /** 결제한 기간의 마지막 날. */
    LocalDate currentPeriodEnd();

    /** 다음 회차의 결제일. 무료 회차이면 그날 결제되는 대금은 없다. 더 결제하지 않으면 비어 있다. */
    Optional<LocalDate> nextChargeOn();

    /** 선택한 해지 방법. */
    Optional<CancellationChoice> cancelChoice();

    /** 종료된 때. */
    Optional<Instant> endedAt();

    /** 종료된 이유. */
    Optional<EndReason> endReason();
}
