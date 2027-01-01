package dev.isaacwell.kasl.commerce.internal.withdrawal;

import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.confirmed;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.goods;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.line;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.numbered;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.sentOn;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.TrialMethod;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalLimit;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalRules.Facts;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalRules.Option;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 청약철회를 거절하거나 일반 청약철회로 수락할 수 있는 조건(전자상거래법 제17조). */
class WithdrawalRulesTest {

    private static final LocalDate MARCH_2 = LocalDate.of(2026, 3, 2);

    private static final LocalDate MARCH_10 = LocalDate.of(2026, 3, 10);

    /** 일반 청약철회 기간의 마지막 날. */
    private static final LocalDate LAST_DAY = LocalDate.of(2026, 3, 17);

    private static final WithdrawalTerms CUSTOM = WithdrawalTerms.madeToOrder("test.limit", "test.harm");

    private final WithdrawalRules rules = new WithdrawalRules(new WithdrawalPeriods(new BusinessDays(year -> List
            .of())));

    private static Facts facts(WithdrawalGround ground, LocalDate declaredOn, StoredOrder.Line line) {
        return new Facts(confirmed(line), sentOn(MARCH_2), Set.of(), ground, declaredOn, null);
    }

    private static Facts agreed(WithdrawalGround ground, LocalDate declaredOn, StoredOrder.Line line) {
        return new Facts(confirmed(line), sentOn(MARCH_2), Set.of(line.lineId()), ground, declaredOn, null);
    }

    private static StoredOrder.Line only(Facts facts) {
        return facts.order()
                .lines()
                .getFirst();
    }

    private @Nullable String refusal(Facts facts, WithdrawalRejectionBasis basis) {
        return rules.refusal(facts, only(facts), basis);
    }

    private @Nullable String changeOfMindRefusal(Facts facts) {
        return rules.changeOfMindRefusal(facts, List.of(only(facts)));
    }

    private static StoredOrder.Line conditional(WithdrawalLimit limit) {
        return line(SalesKind.GOODS, WithdrawalTerms.conditional(limit, "test.limit"), 7, MARCH_2, MARCH_10);
    }

    @Nested
    @DisplayName("단순 변심의 거절 테스트")
    class ChangeOfMindTest {

        private List<WithdrawalRejectionBasis> selectable(Facts facts) {
            return rules.options(facts, only(facts))
                    .stream()
                    .filter(Option::selectable)
                    .map(Option::basis)
                    .toList();
        }

        @Test
        @DisplayName("제한을 표시하지 않은 물건은 기간 안에는 구매자의 책임으로 훼손된 경우에만 거절할 수 있다")
        void options_undeclaredGoods_onlyDamageIsSelectable() {
            assertThat(selectable(facts(WithdrawalGround.CHANGE_OF_MIND, LAST_DAY, goods(MARCH_2, MARCH_10))))
                    .containsExactly(WithdrawalRejectionBasis.DAMAGED_BY_BUYER);
        }

        @Test
        @DisplayName("기간이 지난 뒤에 한 청약철회는 기간을 근거로 거절할 수 있다")
        void options_afterLastDay_periodIsSelectable() {
            assertThat(selectable(facts(WithdrawalGround.CHANGE_OF_MIND, LAST_DAY.plusDays(1), goods(MARCH_2,
                    MARCH_10)))).contains(WithdrawalRejectionBasis.PERIOD_PASSED);
        }

        @Test
        @DisplayName("주문할 때 표시한 제한만 거절의 근거로 선택할 수 있다")
        void options_declaredLimit_onlyThatLimitIsSelectable() {
            assertThat(selectable(facts(WithdrawalGround.CHANGE_OF_MIND, LAST_DAY, conditional(WithdrawalLimit.USED))))
                    .containsExactly(WithdrawalRejectionBasis.DAMAGED_BY_BUYER, WithdrawalRejectionBasis.USED);
            assertThat(selectable(facts(WithdrawalGround.CHANGE_OF_MIND, LAST_DAY, conditional(
                    WithdrawalLimit.PACKAGE_OPENED)))).containsExactly(WithdrawalRejectionBasis.DAMAGED_BY_BUYER,
                            WithdrawalRejectionBasis.PACKAGE_OPENED);
        }

        @Test
        @DisplayName("용역과 디지털 콘텐츠의 제한은 제공을 시작한 기록이 있어야 한다")
        void refusal_supplyNotStarted_isNotSelectable() {
            // Given
            WithdrawalTerms terms = WithdrawalTerms.digitalOnceStarted("test.limit", TrialMethod.PARTIAL_USE);
            StoredOrder.Line waiting = line(SalesKind.DIGITAL, terms, 7, null, null);
            StoredOrder.Line started = line(SalesKind.DIGITAL, terms, 7, MARCH_10, null);

            // When & Then
            assertThat(refusal(facts(WithdrawalGround.CHANGE_OF_MIND, MARCH_10, waiting),
                    WithdrawalRejectionBasis.SUPPLY_STARTED)).isEqualTo("not-started");
            assertThat(refusal(facts(WithdrawalGround.CHANGE_OF_MIND, MARCH_10, started),
                    WithdrawalRejectionBasis.SUPPLY_STARTED)).isNull();
        }

        @Test
        @DisplayName("주문 제작 상품은 구매자가 동의한 기록이 있을 때만 거절할 수 있다")
        void refusal_madeToOrder_requiresAgreement() {
            // Given
            StoredOrder.Line custom = line(SalesKind.GOODS, CUSTOM, 7, null, null);

            // When & Then
            assertThat(refusal(facts(WithdrawalGround.CHANGE_OF_MIND, MARCH_10, custom),
                    WithdrawalRejectionBasis.MADE_TO_ORDER)).isEqualTo("not-agreed");
            assertThat(refusal(agreed(WithdrawalGround.CHANGE_OF_MIND, MARCH_10, custom),
                    WithdrawalRejectionBasis.MADE_TO_ORDER)).isNull();
        }
    }

    @Test
    @DisplayName("상품이 섞인 주문은 제한을 표시한 상품만 그 제한으로 거절할 수 있다")
    void refusal_mixedOrder_isCheckedPerLine() {
        // Given
        StoredOrder.Line used = numbered(conditional(WithdrawalLimit.USED), 1, 10_000, 0);
        StoredOrder.Line free = numbered(goods(MARCH_2, MARCH_10), 2, 10_000, 0);
        Facts facts = new Facts(confirmed(used, free), sentOn(MARCH_2), Set.of(), WithdrawalGround.CHANGE_OF_MIND,
                LAST_DAY, null);

        // When & Then
        assertThat(rules.refusal(facts, used, WithdrawalRejectionBasis.USED)).isNull();
        assertThat(rules.refusal(facts, free, WithdrawalRejectionBasis.USED)).isEqualTo("not-declared");
    }

    @Nested
    @DisplayName("표시·계약과 다르다는 신청 테스트")
    class NotAsAgreedTest {

        @Test
        @DisplayName("제한을 표시한 상품이어도 제한과 훼손은 거절의 근거가 될 수 없다")
        void refusal_limits_areNotApplied() {
            // Given
            Facts facts = facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, conditional(WithdrawalLimit.USED));

            // When & Then
            for (WithdrawalRejectionBasis basis : List.of(WithdrawalRejectionBasis.DAMAGED_BY_BUYER,
                    WithdrawalRejectionBasis.USED, WithdrawalRejectionBasis.TIME_PASSED,
                    WithdrawalRejectionBasis.PACKAGE_OPENED, WithdrawalRejectionBasis.SUPPLY_STARTED,
                    WithdrawalRejectionBasis.MADE_TO_ORDER)) {
                assertThat(rules.refusal(facts, only(facts), basis)).as(basis.name())
                        .isEqualTo("not-applied");
            }
        }

        @Test
        @DisplayName("일반 청약철회 기간 안이고 제한에 해당할 수 있는 상품이 없으면 표시·계약과 다르지 않다는 이유로 거절할 수 없다")
        void refusal_asAgreedWithoutAnyLimit_isRefused() {
            // Given
            StoredOrder.Line notShipped = line(SalesKind.GOODS, WithdrawalTerms.unrestricted(), 7, null, null);

            // When & Then
            assertThat(refusal(facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, notShipped),
                    WithdrawalRejectionBasis.AS_AGREED)).isEqualTo("ordinary-open");
        }

        @Test
        @DisplayName("일반 청약철회 기간 안이면 훼손이나 표시한 제한 가운데서 일반 청약철회를 할 수 없는 근거를 선택한다")
        void ordinaryOptions_withinPeriod_followChangeOfMind() {
            // Given
            Facts goods = facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, goods(MARCH_2, MARCH_10));
            Facts used = facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, conditional(WithdrawalLimit.USED));

            // When & Then
            assertThat(rules.refusal(goods, only(goods), WithdrawalRejectionBasis.AS_AGREED)).isNull();
            assertThat(rules.ordinaryPassed(goods)).isFalse();
            assertThat(rules.ordinaryOptions(goods, only(goods))).filteredOn(Option::selectable)
                    .extracting(Option::basis)
                    .containsExactly(WithdrawalRejectionBasis.DAMAGED_BY_BUYER);
            assertThat(rules.ordinaryOptions(used, only(used))).filteredOn(Option::selectable)
                    .extracting(Option::basis)
                    .containsExactly(WithdrawalRejectionBasis.DAMAGED_BY_BUYER, WithdrawalRejectionBasis.USED);
            assertThat(rules.ordinaryOptions(goods, only(goods))).extracting(Option::basis)
                    .doesNotContain(WithdrawalRejectionBasis.AS_AGREED);
        }

        @Test
        @DisplayName("일반 청약철회 기간이 지났거나 제한된 상품이면 표시·계약과 다르지 않다는 이유로 거절할 수 있다")
        void refusal_asAgreedWithoutOrdinaryWithdrawal_isAllowed() {
            assertThat(refusal(facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY.plusDays(1), goods(MARCH_2,
                    MARCH_10)), WithdrawalRejectionBasis.AS_AGREED)).isNull();
            assertThat(refusal(agreed(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, line(SalesKind.GOODS, CUSTOM, 7,
                    MARCH_2, MARCH_10)), WithdrawalRejectionBasis.AS_AGREED)).isNull();
        }

        @Test
        @DisplayName("단순 변심의 청약철회에는 표시·계약과 다르지 않다는 근거를 사용할 수 없다")
        void refusal_asAgreedForChangeOfMind_isNotClaimed() {
            assertThat(refusal(facts(WithdrawalGround.CHANGE_OF_MIND, LAST_DAY.plusDays(1), goods(MARCH_2,
                    MARCH_10)), WithdrawalRejectionBasis.AS_AGREED)).isEqualTo("not-claimed");
        }

        @Test
        @DisplayName("일반 청약철회로 수락하는 것은 그 기간 안이고 제한이 없는 상품일 때만 할 수 있다")
        void changeOfMindRefusal_onlyWithinOrdinaryWithdrawal_isAllowed() {
            assertThat(changeOfMindRefusal(facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, goods(MARCH_2,
                    MARCH_10)))).isNull();
            assertThat(changeOfMindRefusal(facts(WithdrawalGround.NOT_AS_AGREED, LAST_DAY.plusDays(1), goods(
                    MARCH_2, MARCH_10)))).isEqualTo("ordinary-passed");
            assertThat(changeOfMindRefusal(agreed(WithdrawalGround.NOT_AS_AGREED, LAST_DAY, line(
                    SalesKind.GOODS, CUSTOM, 7, MARCH_2, MARCH_10)))).isEqualTo("ordinary-limited");
        }
    }
}
