package dev.isaacwell.kasl.commerce;

import java.util.Collections;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * 청약철회의 수락. 환급할 금액은 사람이 정한다: 모듈은 계산하지 않고 상한만 검사한다.
 */
public final class WithdrawalAcceptance {

    private static final int MAX_REASON = 1_000;

    private final long refundWon;

    private final SortedMap<Integer, Rejected> rejections;

    private final @Nullable RefundShortfallBasis shortfallBasis;

    private final @Nullable String shortfallReason;

    private final @Nullable String asChangeOfMindReason;

    private WithdrawalAcceptance(long refundWon, SortedMap<Integer, Rejected> rejections,
            @Nullable RefundShortfallBasis shortfallBasis,
            @Nullable String shortfallReason, @Nullable String asChangeOfMindReason) {
        if (refundWon < 0) {
            throw new IllegalArgumentException("환급 금액은 0원 이상이어야 합니다");
        }
        this.refundWon = refundWon;
        this.rejections = Collections.unmodifiableSortedMap(rejections);
        this.shortfallBasis = shortfallBasis;
        this.shortfallReason = shortfallReason;
        this.asChangeOfMindReason = asChangeOfMindReason;
    }

    /**
     * 수락하면서 거절하는 상품.
     *
     * @param quantity
     *            거절하는 수량. 신청한 수량 전체이면 {@code null}
     * @param rejection
     *            근거와 이유
     */
    public record Rejected(@Nullable Integer quantity, WithdrawalRejection rejection) {
    }

    /**
     * 신청한 상품과 수량을 모두 수락한다. 일부를 거절하려면 {@link #rejecting(int, WithdrawalRejection)}을 이어서 호출한다. 0원 주문이면 금액도 0이고 환급 없이 끝난다.
     *
     * @param refundWon
     *            환급할 금액(원)
     */
    public static WithdrawalAcceptance whole(long refundWon) {
        return new WithdrawalAcceptance(refundWon, new TreeMap<>(), null, null, null);
    }

    /**
     * 신청한 상품 가운데 하나를 거절하고 나머지를 수락하는 값. 상품마다 근거를 검사한다. 모두 거절하려면 {@link Withdrawals#reject}를 사용한다.
     *
     * @param lineSeq
     *            거절하는 상품의 순서({@link OrderLineView#seq()})
     * @param rejection
     *            그 상품을 거절하는 근거와 이유
     */
    public WithdrawalAcceptance rejecting(int lineSeq, WithdrawalRejection rejection) {
        return with(lineSeq, new Rejected(null, rejection));
    }

    /**
     * 신청한 수량의 일부만 거절하는 값.
     *
     * @param lineSeq
     *            거절하는 상품의 순서
     * @param quantity
     *            거절하는 수량. 1 이상
     * @param rejection
     *            근거와 이유
     */
    public WithdrawalAcceptance rejecting(int lineSeq, int quantity, WithdrawalRejection rejection) {
        if (quantity < 1) {
            throw new IllegalArgumentException("거절하는 수량은 1 이상이어야 합니다");
        }
        return with(lineSeq, new Rejected(quantity, rejection));
    }

    private WithdrawalAcceptance with(int lineSeq, Rejected rejected) {
        SortedMap<Integer, Rejected> changed = new TreeMap<>(rejections);
        if (changed.putIfAbsent(lineSeq, rejected) != null) {
            throw new IllegalArgumentException("같은 상품을 두 번 거절했습니다: " + lineSeq);
        }
        return new WithdrawalAcceptance(refundWon, changed, shortfallBasis, shortfallReason, asChangeOfMindReason);
    }

    /**
     * 수락한 상품의 대금보다 적게 환급하는 근거를 추가한 값. 근거가 없으면 수락이 거부된다. 표시·광고나 계약의 내용과 달라 수락하면 반환 비용과 처음 배송비는 근거로 사용할 수 없다.
     *
     * @param basis
     *            근거
     * @param reason
     *            설명. {@link RefundShortfallBasis#OTHER}이면 필수다
     */
    public WithdrawalAcceptance withShortfall(RefundShortfallBasis basis, @Nullable String reason) {
        String checked = InputTexts.optional("적게 환급하는 이유", reason, MAX_REASON);
        if (basis == RefundShortfallBasis.OTHER && checked == null) {
            throw new IllegalArgumentException("적게 환급하는 근거가 그 밖의 이유이면 이유를 입력해야 합니다");
        }
        return new WithdrawalAcceptance(refundWon, rejections, basis, checked, asChangeOfMindReason);
    }

    /**
     * 표시·광고나 계약의 내용과 다르다는 신청({@link WithdrawalGround#NOT_AS_AGREED})을 그 이유로는 받아들이지 않고 일반 청약철회(전자상거래법 제17조 제1항)로 수락한다.
     * 지정하지 않으면 신청한 이유대로 수락한다.
     *
     * <p>
     * 반환 비용을 부담하는 사람이 달라진다: 일반 청약철회는 구매자(제18조 제9항), 신청한 이유대로 수락하면 판매자(같은 조 제10항)다. 그래서 이유가 필요하고, 구매자에게 보내는 글에 그대로 표시한다.
     * 일반 청약철회의 기간 안이고 제한에 해당하지 않는 신청에만 사용할 수 있다.
     *
     * @param reason
     *            신청한 이유대로 받아들이지 않는 이유. 1,000자까지
     */
    public WithdrawalAcceptance asChangeOfMind(String reason) {
        return new WithdrawalAcceptance(refundWon, rejections, shortfallBasis, shortfallReason, InputTexts.required(
                "신청한 이유대로 받아들이지 않는 이유", reason, MAX_REASON));
    }

    /** 환급할 금액(원). */
    public long refundWon() {
        return refundWon;
    }

    /** 거절하는 상품. 키는 상품의 순서다. */
    public SortedMap<Integer, Rejected> rejections() {
        return rejections;
    }

    /** 수락한 상품의 대금보다 적게 환급하는 근거. */
    public @Nullable RefundShortfallBasis shortfallBasis() {
        return shortfallBasis;
    }

    /** 적게 환급하는 이유의 설명. */
    public @Nullable String shortfallReason() {
        return shortfallReason;
    }

    /** 일반 청약철회로 수락하는 이유. 신청한 이유대로 수락하면 {@code null}이다. */
    public @Nullable String asChangeOfMindReason() {
        return asChangeOfMindReason;
    }
}
