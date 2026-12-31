package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesBuyers;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.legal.SiteSales;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.internal.SalesStartupCheck;
import dev.isaacwell.kasl.test.TestHoldSnapshots;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 거래 기록의 규칙: 판매 설정과 코드의 대조, 종류와 기간, 넘길 수 있는 값. */
class SalesRulesTest {

    private static final SiteSales MEMBERS_ONLY = new SiteSales(List.of(SalesKind.GOODS), SalesBuyers.MEMBERS,
            RecurringPayment.NONE);

    private static TradeRecordSource createSource(String key, TradeRecordKind... kinds) {
        return createSource(key, List.of(TradeRecordItem.required("site.order.item.name")), kinds);
    }

    private static TradeRecordSource createSource(String key, List<TradeRecordItem> items, TradeRecordKind... kinds) {
        return new FixedSource(key, Set.of(kinds), items,
                RetentionHoldType.of("order", "site.order.name", HoldTargetReauth.REQUIRED,
                        TestHoldSnapshots.noTargets(), TestHoldSnapshots.none()));
    }

    /** 정해 둔 종류만 답하는 거래 기록. */
    private record FixedSource(String key, Set<TradeRecordKind> kinds, List<TradeRecordItem> items,
            RetentionHoldType holdType)
            implements
                TradeRecordSource {

        @Override
        public List<String> tables() {
            return List.of("site.shop_order", "site.shop_order_item");
        }

        @Override
        public List<SeparatedTradeRecord> separate(long memberId) {
            return List.of();
        }

        @Override
        public List<SeparatedTradeRecord> separateCompleted() {
            return List.of();
        }

        @Override
        public int purgeCompletedBefore(Map<TradeRecordKind, Instant> cutoffs, Set<Long> heldIds) {
            return 0;
        }
    }

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("팔지 않고 거래 기록도 없으면, 또 팔면서 계약과 결제·공급의 기록을 모두 이으면 문제가 없다")
        void problems_consistent_returnsEmpty() {
            // When
            List<String> notSelling = SalesStartupCheck.problems(SiteSales.NONE, List.of(), false);
            List<String> split = SalesStartupCheck.problems(MEMBERS_ONLY, List.of(createSource("order",
                    TradeRecordKind.CONTRACT), createSource("payment", TradeRecordKind.PAYMENT_AND_SUPPLY)), true);

            // Then
            assertThat(List.of(notSelling, split)).containsOnly(List.of());
        }

        @Test
        @DisplayName("파는데 거래 기록을 잇지 않았으면 빠진 종류와 추가할 모듈, 등록할 빈, 안내서를 알린다")
        void problems_sellingWithoutSource_namesMissingKinds() {
            // When
            List<String> none = SalesStartupCheck.problems(MEMBERS_ONLY, List.of(), true);
            List<String> half = SalesStartupCheck.problems(MEMBERS_ONLY, List.of(createSource("order",
                    TradeRecordKind.CONTRACT)), true);

            // Then
            assertThat(none).singleElement()
                    .asString()
                    .contains("CONTRACT", "PAYMENT_AND_SUPPLY", "kasl-commerce", "TradeRecordSource",
                            "docs/site-guide/selling.md");
            assertThat(half).singleElement()
                    .asString()
                    .contains("[PAYMENT_AND_SUPPLY]");
        }

        @Test
        @DisplayName("팔지 않는다고 적었는데 거래 기록이 있으면 알린다")
        void problems_notSellingWithSource_isReported() {
            // When
            List<String> problems = SalesStartupCheck.problems(SiteSales.NONE, List.of(createSource("order",
                    TradeRecordKind.CONTRACT)), true);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("[none]", "order");
        }

        @Test
        @DisplayName("회원만 주문한다고 적었는데 회원 모듈이 없거나, 거래 기록의 이름이 겹치면 알린다")
        void problems_noMemberModuleAndDuplicateKey_areReported() {
            // Given
            TradeRecordSource order = createSource("order", TradeRecordKind.CONTRACT,
                    TradeRecordKind.PAYMENT_AND_SUPPLY);

            // When
            List<String> problems = SalesStartupCheck.problems(MEMBERS_ONLY, List.of(order, order), false);

            // Then
            assertThat(problems).hasSize(2);
            assertThat(problems.get(0)).contains("kasl-member");
            assertThat(problems.get(1)).contains("겹칩니다: order");
        }

        @Test
        @DisplayName("개인정보 항목은 표시·광고 기록만 담는 거래 기록에서만 비울 수 있다")
        void problems_emptyItems_isAllowedOnlyForAdvertisement() {
            // Given
            TradeRecordSource order = createSource("order", TradeRecordKind.CONTRACT,
                    TradeRecordKind.PAYMENT_AND_SUPPLY);

            // When
            List<String> advertisement = SalesStartupCheck.problems(MEMBERS_ONLY, List.of(order, createSource(
                    "campaign", List.of(), TradeRecordKind.ADVERTISEMENT)), true);
            List<String> complaint = SalesStartupCheck.problems(MEMBERS_ONLY, List.of(order, createSource("inquiry",
                    List.of(), TradeRecordKind.ADVERTISEMENT, TradeRecordKind.COMPLAINT)), true);

            // Then
            assertThat(advertisement).isEmpty();
            assertThat(complaint).singleElement()
                    .asString()
                    .contains("'inquiry'의 items()가 비었습니다");
        }
    }

    @Nested
    @DisplayName("거래 기록의 값 테스트")
    class ValueTest {

        @ParameterizedTest
        @EnumSource(TradeRecordKind.class)
        @DisplayName("근거 문구의 기간이 실제로 지우는 기간과 같다")
        void basis_eachKind_statesRetention(TradeRecordKind kind) throws IOException {
            // Given
            Properties messages = new Properties();
            try (Reader reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(
                    "/messages/kasl/sales.properties")), StandardCharsets.UTF_8)) {
                messages.load(reader);
            }
            Period retention = kind.retention();
            String period = retention.getYears() > 0
                    ? retention.getYears() + "년"
                    : retention.getMonths() + "개월";

            // When / Then
            assertThat(messages.getProperty(kind.basisKey())).startsWith(messages.getProperty(kind.labelKey()) + ": "
                    + period + "(");
        }

        @Test
        @DisplayName("보존 기간이 다른 종류를 한 기록에 묶거나 종류를 비우면 만들지 못한다")
        void separated_mixedRetention_isRejected() {
            // When / Then
            for (Set<TradeRecordKind> kinds : List.of(Set.of(TradeRecordKind.CONTRACT, TradeRecordKind.COMPLAINT), Set
                    .<TradeRecordKind>of())) {
                assertThatThrownBy(() -> SeparatedTradeRecord.builder(1, kinds, "1", Instant.EPOCH))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("보존 기간이 같은 종류");
            }
        }

        @Test
        @DisplayName("이름을 받지 않은 구매자의 기록도 만들 수 있고, 빈 이름은 받지 않은 것으로 본다")
        void separated_withoutName_isAllowed() {
            // When
            SeparatedTradeRecord record = SeparatedTradeRecord.builder(1, Set.of(TradeRecordKind.CONTRACT), "1",
                    Instant.EPOCH)
                    .name(" ")
                    .email("buyer@example.org")
                    .build();

            // Then
            assertThat(record.name()).isNull();
        }

        @Test
        @DisplayName("거래 기록의 표는 보류 종류로 지키는 표로 선언된다")
        void retentionTables_source_declaresHeldTables() {
            // When
            String declared = createSource("order", TradeRecordKind.CONTRACT).retentionTables()
                    .toString();

            // Then
            assertThat(declared).contains("heldBy(order)", "site.shop_order", "site.shop_order_item");
        }
    }
}
