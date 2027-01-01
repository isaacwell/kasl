package dev.isaacwell.kasl.commerce;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 청약철회의 거절. 근거와 이유가 필수이고 구매자에게 알린다.
 */
public final class WithdrawalRejection {

    private static final int MAX_REASON = 1_000;

    private final WithdrawalRejectionBasis basis;

    private final String reason;

    private final @Nullable WithdrawalRejectionBasis ordinaryBasis;

    private final @Nullable String ordinaryReason;

    private WithdrawalRejection(WithdrawalRejectionBasis basis, String reason,
            @Nullable WithdrawalRejectionBasis ordinaryBasis, @Nullable String ordinaryReason) {
        this.basis = basis;
        this.reason = reason;
        this.ordinaryBasis = ordinaryBasis;
        this.ordinaryReason = ordinaryReason;
    }

    /**
     * 거절을 만든다.
     *
     * @param basis
     *            근거
     * @param reason
     *            구매자에게 알릴 이유
     */
    public static WithdrawalRejection of(WithdrawalRejectionBasis basis, String reason) {
        return new WithdrawalRejection(basis, InputTexts.required("거절하는 이유", reason, MAX_REASON), null, null);
    }

    /**
     * 일반 청약철회(제17조 제1항)도 할 수 없는 근거와 이유를 추가한다. {@link WithdrawalRejectionBasis#AS_AGREED}로 거절할 때 일반 청약철회 기간이 지나지 않았으면
     * 필요하다. 기간이 지난 신청에는 모듈이 {@link WithdrawalRejectionBasis#PERIOD_PASSED}를 기록하므로 추가하지 않는다.
     *
     * @param ordinaryBasis
     *            일반 청약철회를 할 수 없는 근거. {@link WithdrawalRejectionBasis#AS_AGREED}는 사용할 수 없다
     * @param ordinaryReason
     *            구매자에게 알릴 이유
     */
    public WithdrawalRejection withOrdinaryBasis(WithdrawalRejectionBasis ordinaryBasis, String ordinaryReason) {
        if (basis != WithdrawalRejectionBasis.AS_AGREED || ordinaryBasis == WithdrawalRejectionBasis.AS_AGREED) {
            throw new IllegalArgumentException(
                    "일반 청약철회를 할 수 없는 근거는 AS_AGREED로 거절할 때만 추가하고, AS_AGREED가 아닌 근거를 선택해야 합니다");
        }
        return new WithdrawalRejection(basis, reason, ordinaryBasis, InputTexts.required("일반 청약철회를 할 수 없는 이유",
                ordinaryReason, MAX_REASON));
    }

    /** 근거. */
    public WithdrawalRejectionBasis basis() {
        return basis;
    }

    /** 이유. */
    public String reason() {
        return reason;
    }

    /** 일반 청약철회를 할 수 없는 근거. */
    public Optional<WithdrawalRejectionBasis> ordinaryBasis() {
        return Optional.ofNullable(ordinaryBasis);
    }

    /** 일반 청약철회를 할 수 없는 이유. */
    public Optional<String> ordinaryReason() {
        return Optional.ofNullable(ordinaryReason);
    }
}
