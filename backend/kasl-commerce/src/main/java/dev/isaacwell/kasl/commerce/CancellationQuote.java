package dev.isaacwell.kasl.commerce;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 지금 정기 결제를 해지하면 방법마다 언제 종료되고 얼마를 환급하는지. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface CancellationQuote {

    /** 정기 결제. */
    long subscriptionId();

    /** 선택할 수 있는 방법. */
    List<? extends Option> options();

    /**
     * 방법 하나의 결과.
     */
    interface Option {

        /** 방법. */
        CancellationChoice choice();

        /** 종료일. */
        LocalDate endsOn();

        /** 환급액(원). */
        long refundWon();

        /** 환급액의 계산. 환급하지 않는 방법이면 비어 있다. */
        Optional<? extends Calculation> calculation();
    }

    /**
     * 환급액의 계산: 결제 금액 − 결제 금액 × 이용한 일수 ÷ 기간의 일수 − 이미 환급한 금액.
     */
    interface Calculation {

        /** 이번 회차의 결제 금액(원). */
        long paidWon();

        /** 이미 환급한 금액(원). */
        long refundedWon();

        /** 기간의 일수. */
        int periodDays();

        /** 이용한 일수. */
        int usedDays();

        /** 해지한 날을 이용한 날에 포함했는지. */
        boolean cancelDayUsed();

        /** 1원 미만의 환급액을 올렸는지. 거짓이면 버렸다. */
        boolean roundedUp();
    }
}
