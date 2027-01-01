package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 정기 결제 하나에 적용할 금액 변경과 구매자의 응답.
 *
 * @param introEnded
 *            처음 약정한 할인·무료 기간이 끝나 정상 금액이 적용되는 변경인지
 * @param appliesCycleNo
 *            새 금액을 처음 적용하는 회차
 * @param appliesOn
 *            그 회차의 결제 예정일
 * @param reason
 *            구매자에게 알릴 이유. 예고한 변경에만 있다
 * @param postponedFrom
 *            응답할 시간이 모자라 뒤의 회차로 옮긴 인상이면 처음의 적용 예정일
 * @param credentialId
 *            동의하면서 다시 등록하는 결제 수단
 */
record PriceConsent(long id, long priceChangeId, long subscriptionId, boolean introEnded, long oldWon, long newWon,
        NoConsentAction withoutConsent, @Nullable String reason, int appliesCycleNo, LocalDate appliesOn,
        PriceConsentStatus status, @Nullable LocalDate postponedFrom,
        @Nullable Instant respondedAt, @Nullable Long credentialId) {

    /** 동의를 받을 수 있는 첫 날. 인상하기 전 30일 안에 받은 동의만 유효하다. */
    LocalDate answerFrom() {
        return appliesOn.minusDays(ComplianceDefaults.RECURRING_CHANGE_CONSENT_DAYS);
    }

    /** 구매자가 아직 동의하지 않았는지. 동의하지 않는다고 응답한 뒤에도 적용되기 전에는 동의할 수 있다. */
    boolean awaiting() {
        return status == PriceConsentStatus.PENDING || status == PriceConsentStatus.DECLINED;
    }

    /** 이 변경이 처리된 뒤에 적용될 것으로 예상하는 금액. */
    long expectedWon() {
        return awaiting() ? oldWon : newWon;
    }
}
