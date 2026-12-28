package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactLabels;
import dev.isaacwell.kasl.sales.internal.SalesPolicyFacts;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 약관과 처리방침이 쓸 판매의 사실과 그 이름표. */
@KaslIntegrationTest(classes = TestApplication.class, properties = {SellingSite.KINDS, SellingSite.BUYERS,
        SellingSite.RECURRING, SellingSite.HOSTING})
class SalesPolicyFactsTest {

    @Autowired
    private SalesPolicyFacts facts;

    @Autowired
    private PolicyFactLabels labels;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    @Nested
    @DisplayName("facts 테스트")
    class FactsTest {

        @Test
        @DisplayName("설정과 등록된 거래 기록, 구매안전서비스에서 사실을 만들고 모두 관리자가 읽는 이름과 값이 있다")
        void facts_sellingSite_haveValuesAndLabels() {
            // When
            Map<String, String> found = facts.facts()
                    .stream()
                    .collect(Collectors.toMap(PolicyFact::key, PolicyFact::value));

            // Then
            assertThat(found).containsExactlyInAnyOrderEntriesOf(Map.of("sales.kinds", "goods,digital,service",
                    "sales.buyers", "anyone", "sales.recurring", "prorated-refund", "sales.records",
                    "contract,payment-and-supply", "sales.items",
                    "kasl.sales.record.field.name:required,kasl.sales.record.field.phone:optional", "sales.escrow",
                    "unset", "sales.contact", "unset"));
            assertThat(labels.unlabeled(found)).isEmpty();
            assertThat(List.of(String.valueOf(labels.value("sales.kinds", found.get("sales.kinds"))), String.valueOf(
                    labels.value("sales.items", found.get("sales.items"))),
                    String.valueOf(labels.value(
                            "sales.records", found.get("sales.records")))))
                    .containsExactly("배송하는 물건, 디지털 콘텐츠, 용역·이용권", "이름(필수), 전화번호(선택)",
                            "계약 또는 청약철회 등에 관한 기록, 대금결제 및 재화 등의 공급에 관한 기록");
        }

        @ParameterizedTest
        @EnumSource(RecurringPayment.class)
        @DisplayName("정기 결제의 값마다 관리자가 읽는 이름이 있다")
        void facts_recurringValues_haveLabels(RecurringPayment recurring) {
            // When
            List<String> unlabeled = labels.unlabeled(Map.of("sales.recurring", recurring.code()));

            // Then
            assertThat(unlabeled).isEmpty();
        }
    }
}
