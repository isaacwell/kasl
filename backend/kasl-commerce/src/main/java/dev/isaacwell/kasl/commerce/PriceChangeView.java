package dev.isaacwell.kasl.commerce;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 예고한 금액 변경과 동의 현황. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface PriceChangeView {

    /** 번호. */
    long id();

    /** 한 회차의 새 금액(원). */
    long newPriceWon();

    /** 적용 시작일. */
    LocalDate effectiveOn();

    /** 구매자가 인상에 동의하지 않을 때의 처리. */
    NoConsentAction withoutConsent();

    /** 예고한 때. */
    Instant announcedAt();

    /** 대상인 정기 결제의 수. */
    int targetCount();

    /** 동의한 수. */
    int consentedCount();

    /** 동의하지 않은 수. */
    int declinedCount();
}
