package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderGuards;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderMembers;
import dev.isaacwell.kasl.commerce.internal.OrderNumbers;
import dev.isaacwell.kasl.commerce.internal.OrderReadiness;
import dev.isaacwell.kasl.commerce.internal.OrderService;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderTerms;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.RecurringRefundSettings;
import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.sales.BusinessInfoLookup;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 운영 환경에서 주문을 받을 준비(사업자 정보, 토요일의 처리, 이용약관, 정기 결제 환급액 계산의 선택)와 결제 전 확인을 등록하지 않은 사이트.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class OrderReadinessTest {

    @Autowired
    private OrderStore store;

    @Autowired
    private OrderVoids voids;

    @Autowired
    private OrderHandlers handlers;

    @Autowired
    private OrderNumbers numbers;

    @Autowired
    private OrderActors actors;

    @Autowired
    private OrderMembers members;

    @Autowired
    private SalesLookup sales;

    @Autowired
    private RecurringRefundSettings recurringRefund;

    @Autowired
    private MessageSource messages;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private TestOrderHandler handler;

    @Autowired
    private TestOrderGuard guard;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        CommerceFixtures.cleanUp(clock, mails, handler, guard);
    }

    /** 운영 환경의 준비 상태. */
    private OrderReadiness production(boolean complete, BusinessDays.@Nullable Saturday saturday) {
        return production(complete, saturday, new OrderTerms(1, clock.instant()));
    }

    private OrderReadiness production(boolean complete, BusinessDays.@Nullable Saturday saturday,
            @Nullable OrderTerms terms) {
        BusinessInfoLookup info = Mockito.mock(BusinessInfoLookup.class);
        Mockito.when(info.complete())
                .thenReturn(complete);
        SalesBusinessDays days = Mockito.mock(SalesBusinessDays.class);
        Mockito.when(days.saturday())
                .thenReturn(Optional.ofNullable(saturday));
        return new OrderReadiness(true, () -> info, () -> days, () -> terms, recurringRefund);
    }

    private Orders orders(OrderReadiness readiness) {
        return new OrderService(store, voids, handlers, readiness, numbers, actors, () -> members, () -> null, sales,
                messages, Locale.KOREAN, auditLog, transactionManager, clock);
    }

    @Nested
    @DisplayName("place 테스트")
    class PlaceTest {

        @Test
        @DisplayName("운영 환경에서 사업자 정보를 완성하지 않았거나 토요일의 처리를 선택하지 않았거나 시행 중인 이용약관이 없으면 주문을 만들지 않는다")
        void place_productionNotReady_isRejected() {
            // Given
            OrderRequest request = CommerceFixtures.service(CommerceFixtures.member("buyer"), 1_000)
                    .build();

            // When & Then
            assertThatThrownBy(() -> orders(production(false, BusinessDays.Saturday.DAY_OFF)).place(request))
                    .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.messageKey()).isEqualTo(
                            "kasl.commerce.error.business-info-incomplete"));
            assertThatThrownBy(() -> orders(production(true, null)).place(request)).isInstanceOfSatisfying(
                    ConflictException.class, e -> assertThat(e.messageKey()).isEqualTo(
                            "kasl.commerce.error.saturday-undecided"));
            assertThatThrownBy(() -> orders(production(true, BusinessDays.Saturday.DAY_OFF, null)).place(request))
                    .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.messageKey()).isEqualTo(
                            "kasl.commerce.error.terms-missing"));
            assertThat(orders(production(true, BusinessDays.Saturday.DAY_OFF)).place(request)
                    .status()).isEqualTo(OrderStatus.PENDING);
        }
    }

    @Nested
    @DisplayName("require 테스트")
    class RequireTest {

        @Test
        @DisplayName("정기 결제 주문은 환급액 계산의 선택까지 있어야 하고, 개발 환경에서는 준비를 요구하지 않는다")
        void require_recurringUndecided_isRejectedInProductionOnly() {
            // Given
            OrderReadiness production = production(true, BusinessDays.Saturday.BUSINESS_DAY);
            OrderReadiness development = new OrderReadiness(false, () -> null, () -> null, () -> null,
                    recurringRefund);

            // When & Then
            assertThatThrownBy(() -> production.require(true)).isInstanceOfSatisfying(ConflictException.class,
                    e -> assertThat(e.messageKey()).isEqualTo("kasl.commerce.error.recurring-refund-undecided"));
            assertThatCode(() -> development.require(true)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("OrderGuard가 없는 사이트 테스트")
    class WithoutGuardTest {

        @Test
        @DisplayName("사이트가 OrderGuard를 등록하지 않으면 확인 없이 진행한다")
        void check_noGuards_proceeds() {
            // Given
            OrderGuards guards = new OrderGuards(List::of, store, auditLog, transactionManager, clock);

            // When
            OrderGuards.Outcome outcome = guards.check(1, OrderGuardStage.CONFIRM);

            // Then
            assertThat(outcome.refused()).isFalse();
        }
    }
}
