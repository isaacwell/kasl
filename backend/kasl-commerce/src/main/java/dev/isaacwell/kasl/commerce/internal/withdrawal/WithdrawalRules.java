package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalLimit;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalPeriods.Document;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalPeriods.State;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 상품의 청약철회를 거절하거나 다른 근거로 수락할 수 있는지(전자상거래법 제17조). 제2항의 제한은 상품마다 다르므로 상품마다 확인한다: 제한이 없는 상품이 있으면 그 상품은 거절할 수 없다. 기간은 주문
 * 전체의 마지막 날로 확인한다.
 *
 * <p>
 * 주문할 때 표시하지 않은 제한은 근거가 될 수 없고(제2항 단서, 제6항), 표시·광고나 계약의 내용과 다르다는 신청에는 제한이 적용되지 않는다(제3항). 기록으로 판단할 수 있는 것만 차단한다. 상품의
 * 훼손처럼 모듈이 알 수 없는 사실은 관리자가 판단하고, 다툼이 있으면 판매자가 증명해야 한다(제5항).
 */
public class WithdrawalRules {

    private final WithdrawalPeriods periods;

    /**
     * @param periods
     *            기간의 계산
     */
    public WithdrawalRules(WithdrawalPeriods periods) {
        this.periods = periods;
    }

    /**
     * 판단에 사용하는 기록.
     *
     * @param order
     *            주문
     * @param document
     *            구매자가 받은 계약 내용을 적은 문서
     * @param agreedLines
     *            청약철회를 할 수 없다는 데 구매자가 동의한 주문 제작 상품(시행령 제21조)의 번호
     * @param ground
     *            신청한 이유
     * @param declaredOn
     *            청약철회를 한 날
     * @param knownOn
     *            다르다는 사실을 안 날
     */
    public record Facts(StoredOrder order, Document document, Set<Long> agreedLines, WithdrawalGround ground,
            LocalDate declaredOn, @Nullable LocalDate knownOn) {

        /** 변경할 수 없게 복사한다. */
        public Facts {
            agreedLines = Set.copyOf(agreedLines);
        }
    }

    /**
     * 거절의 근거 하나.
     *
     * @param basis
     *            근거
     * @param refusal
     *            선택할 수 없는 이유의 이름(문구 키의 끝부분). 선택할 수 있으면 {@code null}
     */
    public record Option(WithdrawalRejectionBasis basis, @Nullable String refusal) {

        /** 선택할 수 있는지. */
        public boolean selectable() {
            return refusal == null;
        }
    }

    /**
     * 표시·광고나 계약의 내용과 다르지 않다고 판단한 신청을 일반 청약철회(제1항)로도 받아들일 수 없는 근거.
     *
     * @param basis
     *            근거
     * @param reason
     *            판매자가 작성한 이유. 기간이 지나 모듈이 정했으면 {@code null}
     */
    public record Ordinary(WithdrawalRejectionBasis basis, @Nullable String reason) {
    }

    /** 상품 하나에 적용되는 청약철회의 제한. */
    private enum Limit {

        /** 제한이 없다. */
        NONE,

        /** 제한을 표시했지만 해당하는지는 관리자가 판단한다. */
        POSSIBLE,

        /** 기록으로 제한에 해당하는 것을 알 수 있다. */
        RECORDED
    }

    /**
     * 표시·광고나 계약의 내용과 달라 수락하면 판매자가 부담하는 비용인지. 반환 비용은 제18조 제10항이고, 구매할 때의 배송비는 전자상거래 등에서의 소비자보호 지침(공정거래위원회고시)의 권고다: 판매자가
     * 부담하고 구매자가 이미 지불했으면 환급한다.
     */
    static boolean sellerBears(RefundShortfallBasis basis) {
        return basis == RefundShortfallBasis.RETURN_COST_AGREED || basis == RefundShortfallBasis.INITIAL_SHIPPING;
    }

    /** 그 상품을 거절하는 모든 근거와 선택할 수 있는지. */
    public List<Option> options(Facts facts, StoredOrder.Line line) {
        return Arrays.stream(WithdrawalRejectionBasis.values())
                .map(basis -> new Option(basis, refusal(facts, line, basis)))
                .toList();
    }

    /** 그 상품을 그 근거로 거절할 수 없는 이유의 이름. 거절할 수 있으면 {@code null}. */
    public @Nullable String refusal(Facts facts, StoredOrder.Line line, WithdrawalRejectionBasis basis) {
        boolean different = facts.ground() == WithdrawalGround.NOT_AS_AGREED;
        if (basis == WithdrawalRejectionBasis.PERIOD_PASSED) {
            return different
                    ? periodRefusalOfDifferent(facts, line)
                    : ordinary(facts) == State.OPEN ? "period-open" : null;
        }
        if (basis == WithdrawalRejectionBasis.AS_AGREED) {
            if (!different) {
                return "not-claimed";
            }
            return ordinaryPassed(facts) || ordinaryOptions(facts, line).stream()
                    .anyMatch(Option::selectable) ? null : "ordinary-open";
        }
        if (different) {
            return "not-applied";
        }
        return switch (basis) {
            case DAMAGED_BY_BUYER -> RefundDeadlines.shipped(line) ? null : "no-goods";
            case USED -> declared(facts, line, WithdrawalLimit.USED);
            case TIME_PASSED -> declared(facts, line, WithdrawalLimit.TIME_PASSED);
            case PACKAGE_OPENED -> declared(facts, line, WithdrawalLimit.PACKAGE_OPENED);
            case SUPPLY_STARTED -> !limitedOnceStarted(line)
                    ? "not-declared"
                    : line.supplyStartedAtOrNull() == null ? "not-started" : null;
            case MADE_TO_ORDER -> line.withdrawalTerms()
                    .rule() != WithdrawalTerms.Rule.MADE_TO_ORDER
                            ? "not-declared"
                            : facts.agreedLines()
                                    .contains(line.lineId()) ? null : "not-agreed";
            case PERIOD_PASSED, AS_AGREED -> throw new IllegalStateException("위에서 판단한 근거입니다: " + basis);
        };
    }

    /**
     * 표시·광고나 계약의 내용과 다르다는 신청을 일반 청약철회(제1항)로 수락할 수 없는 이유의 이름. 할 수 있으면 {@code null}. 반환 비용을 구매자가 부담하게 되므로(제18조 제9항) 일반
     * 청약철회를 할 수 있는 상품에만 허용한다.
     *
     * @param accepted
     *            수락하는 상품
     */
    public @Nullable String changeOfMindRefusal(Facts facts, List<StoredOrder.Line> accepted) {
        if (facts.ground() != WithdrawalGround.NOT_AS_AGREED) {
            return "not-claimed";
        }
        if (ordinary(facts) == State.PASSED) {
            return "ordinary-passed";
        }
        return accepted.stream()
                .anyMatch(line -> limit(facts, line) == Limit.RECORDED) ? "ordinary-limited" : null;
    }

    /** 일반 청약철회 기간이 기록으로 지난 것이 분명한지. 그러면 일반 청약철회를 할 수 없는 근거를 판매자가 선택하지 않는다. */
    public boolean ordinaryPassed(Facts facts) {
        return ordinary(facts) == State.PASSED;
    }

    /** 같은 신청을 일반 청약철회로 보았을 때 그 상품을 거절할 수 있는 근거. 표시·광고나 계약의 내용과 다르지 않다고 판단하면 제2항의 제한이 적용된다. */
    public List<Option> ordinaryOptions(Facts facts, StoredOrder.Line line) {
        Facts ordinary = new Facts(facts.order(), facts.document(), facts.agreedLines(),
                WithdrawalGround.CHANGE_OF_MIND, facts.declaredOn(), null);
        return options(ordinary, line).stream()
                .filter(option -> option.basis() != WithdrawalRejectionBasis.AS_AGREED)
                .toList();
    }

    /** 제3항의 기간이 지났어도 그 상품에 제1항의 청약철회를 할 수 있으면 거절할 수 없다. */
    private @Nullable String periodRefusalOfDifferent(Facts facts, StoredOrder.Line line) {
        if (periods.stateNotAsAgreed(facts.order(), facts.knownOn(), facts.declaredOn()) == State.OPEN) {
            return "period-open";
        }
        return ordinary(facts) == State.OPEN && limit(facts, line) == Limit.NONE ? "ordinary-open" : null;
    }

    private State ordinary(Facts facts) {
        return periods.state(facts.order(), facts.document(), facts.declaredOn());
    }

    private static @Nullable String declared(Facts facts, StoredOrder.Line line, WithdrawalLimit limit) {
        if (line.withdrawalTerms()
                .limit() != limit) {
            return "not-declared";
        }
        return limit(facts, line) == Limit.NONE ? "not-started" : null;
    }

    private static boolean limitedOnceStarted(StoredOrder.Line line) {
        WithdrawalTerms.Rule rule = line.withdrawalTerms()
                .rule();
        return rule == WithdrawalTerms.Rule.SERVICE_ONCE_STARTED || rule == WithdrawalTerms.Rule.DIGITAL_ONCE_STARTED;
    }

    private static Limit limit(Facts facts, StoredOrder.Line line) {
        return switch (line.withdrawalTerms()
                .rule()) {
            case UNRESTRICTED -> Limit.NONE;
            case CONDITIONAL -> line.kind() == SalesKind.GOODS && line.supplyStartedAtOrNull() == null
                    ? Limit.NONE
                    : Limit.POSSIBLE;
            case MADE_TO_ORDER -> facts.agreedLines()
                    .contains(line.lineId()) ? Limit.RECORDED : Limit.NONE;
            // 나누어 제공하는 용역이나 디지털 콘텐츠는 제공하지 않은 부분의 청약철회를 할 수 있다(제2항 제5호 단서)
            case SERVICE_ONCE_STARTED, DIGITAL_ONCE_STARTED -> line.supplyStartedAtOrNull() == null
                    ? Limit.NONE
                    : line.suppliedAtOrNull() == null ? Limit.POSSIBLE : Limit.RECORDED;
        };
    }
}
