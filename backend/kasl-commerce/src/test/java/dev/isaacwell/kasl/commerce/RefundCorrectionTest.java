package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.PaymentTestSupport.assertCode;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.request;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.single;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.AdminRefund;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionBasisOption;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionManual;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionOptions;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionResult;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionSettlement;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.sales.TradeRecords;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;

/** 법에 따라 돌려주어야 하는 환급이 실패했을 때의 금액 정정: 근거가 있어야 줄일 수 있고, 환급은 한 번만 하며, 구매자에게 알린다. */
@WithdrawalIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class RefundCorrectionTest {

    private static final long AMOUNT = 10_000;

    private static final String REFUNDS = "/api/admin/commerce/refunds";

    private static final String REASON = "반납한 컵에 사용한 흔적이 있음";

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private PaymentTestSupport.RefundRecorder refunded;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private Refunds refunds;

    @Autowired
    private RefundOperations operations;

    @Autowired
    private CorrectionOperations corrections;

    @Autowired
    private PaymentOperations payments;

    @Autowired
    private RefundStore store;

    @Autowired
    private TradeRecords records;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        shop.reset();
    }

    private PaymentTestSupport.Opened paid(long amountWon) {
        return shop.payments()
                .paid(amountWon);
    }

    /** 같은 물건 두 개를 결제한 주문. */
    private PaymentTestSupport.Opened pair() {
        return shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.member("m" + System.nanoTime()), AMOUNT / 2,
                2));
    }

    private void rejectNext() {
        provider.nextRefund(order -> {
            throw FakePaymentProvider.rejected();
        });
    }

    private static List<Long> ids(PaymentTestSupport.Opened opened) {
        return CommerceFixtures.superuser()
                .sql("SELECT id FROM kasl.commerce_refund WHERE payment_id = :id ORDER BY id")
                .param("id", opened.id())
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private long settled(PaymentTestSupport.Opened opened, String state) {
        long id = ids(opened).getLast();
        PaymentTestSupport.await(() -> row(id).startsWith(state), () -> row(id));
        return id;
    }

    private long requested(PaymentTestSupport.Opened opened, RefundReason reason, long amountWon, String state) {
        refunds.refund(RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(amountWon)
                .reason(reason, "설명")
                .build());
        return settled(opened, state);
    }

    /** 업체가 거절한 환급. */
    private long failed(PaymentTestSupport.Opened opened, RefundReason reason, long amountWon) {
        rejectNext();
        return requested(opened, reason, amountWon, "FAILED");
    }

    /** 수락했지만 업체가 환급을 거절한 청약철회. */
    private WithdrawalView rejected(PaymentTestSupport.Opened opened, WithdrawalRequest request, long refundWon) {
        WithdrawalView withdrawal = withdrawals.request(request);
        rejectNext();
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(refundWon));
        settled(opened, "FAILED");
        return withdrawal;
    }

    /** 두 개 가운데 하나만 철회한 5,000원의 환급을 10,000원으로 입력해 업체가 거절한 청약철회. */
    private WithdrawalView overstated(PaymentTestSupport.Opened opened) {
        return rejected(opened, WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .item(1, 1)
                .build(), AMOUNT);
    }

    /** 환급의 상태와 실패의 종류, 기한, 지연배상금. */
    private static String row(long refundId) {
        return single("SELECT concat_ws(' ', status, failure_category, amount, coalesce(due_on::text, '-'),"
                + " coalesce(delay_interest::text, '-')) FROM kasl.commerce_refund WHERE id = :id", refundId);
    }

    private static String withdrawalRow(WithdrawalView withdrawal) {
        return single("SELECT concat_ws(' ', status, CASE WHEN closed_at IS NULL THEN 'open' ELSE 'closed' END,"
                + " accepted_refund_amount, shortfall_basis, shortfall_reason)"
                + " FROM kasl.commerce_withdrawal WHERE id = :id", withdrawal.id());
    }

    private CorrectionResult correct(long refundId, long amountWon, RefundCorrectionBasis basis) {
        return handled(corrections.correct(refundId, new CorrectionRequest(corrections.options(refundId)
                .owedWon(), amountWon, basis, REASON, amountWon == 0 ? null : CorrectionSettlement.REQUEST, null)));
    }

    private CorrectionResult correctDirectly(long refundId, long amountWon, RefundCorrectionBasis basis) {
        return handled(corrections.correct(refundId, new CorrectionRequest(corrections.options(refundId)
                .owedWon(), amountWon, basis, REASON, CorrectionSettlement.MANUAL,
                new CorrectionManual(KstTime.today(
                        clock), "계좌 이체", null))));
    }

    /** 새 환급을 업체에 요청하거나 주문에 반영하는 일은 커밋한 뒤 따로 실행되므로 끝날 때까지 기다린다. */
    private static CorrectionResult handled(CorrectionResult result) {
        if (result.successor() != null) {
            PaymentTestSupport.await(
                    () -> "true".equals(single("SELECT (status = 'FAILED' OR applied_at IS NOT NULL)::text"
                            + " FROM kasl.commerce_refund WHERE id = :id", successor(result))),
                    () -> row(successor(result)));
        }
        return result;
    }

    private void refuses(String code, long refundId, long amountWon, RefundCorrectionBasis basis) {
        assertCode(catchThrowable(() -> correct(refundId, amountWon, basis)), code);
    }

    private CorrectionBasisOption option(long refundId, RefundCorrectionBasis basis) {
        return corrections.options(refundId)
                .bases()
                .stream()
                .filter(option -> option.basis() == basis)
                .findFirst()
                .orElseThrow();
    }

    private static long successor(CorrectionResult result) {
        return Objects.requireNonNull(result.successor())
                .id();
    }

    private int refundFailed() {
        return store.pending(clock.instant())
                .refundFailed();
    }

    private List<String> subjects() {
        return shop.mailsToBuyer()
                .stream()
                .map(MailMessage::subject)
                .toList();
    }

    @Nested
    @DisplayName("정정할 수 없는 요청")
    class Refused {

        @Test
        @DisplayName("결과를 알 수 없거나 진행 중인 환급이 있으면 금액을 조회하거나 정정할 수 없다")
        void correct_openRefund_isRefused() {
            // Given
            PaymentTestSupport.Opened unknown = paid(AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.lost();
            });
            long lost = requested(unknown, RefundReason.MISMATCH, 4_000, "UNKNOWN");
            PaymentTestSupport.Opened running = paid(AMOUNT);
            long waiting = failed(running, RefundReason.MISMATCH, 4_000);
            CommerceFixtures.refund(running.id(), "REQUESTED", 1_000);

            // When & Then
            for (long id : List.of(lost, waiting)) {
                assertCode(catchThrowable(() -> corrections.options(id)), "refund-in-progress");
                assertCode(catchThrowable(() -> corrections.correct(id, new CorrectionRequest(4_000L, 1_000L,
                        RefundCorrectionBasis.ENTRY_MISTAKE, REASON, CorrectionSettlement.REQUEST, null))),
                        "refund-in-progress");
            }
        }

        @ParameterizedTest
        @EnumSource(value = RefundReason.class, names = {"AUTO_CANCEL", "PAYMENT_CANCEL", "SUBSCRIPTION_CANCEL"})
        @DisplayName("결제의 취소와 정기 결제의 해지는 모듈이 금액을 정하므로 정정할 수 없다")
        void correct_moduleAmount_isRefused(RefundReason reason) {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            rejectNext();
            operations.request(new RefundOperations.Command(opened.order()
                    .id(), AMOUNT, reason, null, null, RefundDue.NONE, null, null, "system"));
            long id = settled(opened, "FAILED");

            // When & Then
            assertThat(operations.get(id)
                    .correctable()).isFalse();
            assertCode(catchThrowable(() -> corrections.options(id)), reason == RefundReason.PAYMENT_CANCEL
                    ? "refund-correct-nothing"
                    : "refund-correct-module-amount");
        }

        @Test
        @DisplayName("정기 결제의 해지를 이어받은 환급도 이유와 관계없이 정정할 수 없다")
        void correct_continuedModuleAmount_isRefused() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            rejectNext();
            operations.request(new RefundOperations.Command(opened.order()
                    .id(), 4_000, RefundReason.SUBSCRIPTION_CANCEL, null, null,
                    RefundDue.single(KstTime.today(clock)
                            .plusDays(3)),
                    null, null, "system"));
            settled(opened, "FAILED");
            long continued = failed(opened, RefundReason.AGREEMENT, 4_000);

            // When & Then
            assertThat(operations.get(continued)
                    .correctable()).isFalse();
            assertCode(catchThrowable(() -> corrections.options(continued)), "refund-correct-module-amount");
        }

        @Test
        @DisplayName("법에 따라 돌려주어야 하는 환급이 아니면 정정하지 않고 환급하지 않기로 함을 사용한다")
        void correct_agreement_isRefused() {
            // Given
            long id = failed(paid(AMOUNT), RefundReason.AGREEMENT, 4_000);

            // When & Then
            assertThat(operations.get(id)
                    .correctable()).isFalse();
            assertCode(catchThrowable(() -> corrections.options(id)), "refund-correct-not-mandatory");
        }

        @Test
        @DisplayName("남은 금액보다 적지 않거나 화면을 연 뒤에 남은 금액이 달라졌거나 처리 방법이 금액과 맞지 않으면 거부한다")
        void correct_invalidAmount_isRefused() {
            // Given
            long id = failed(paid(AMOUNT), RefundReason.MISMATCH, 4_000);
            CorrectionManual manual = new CorrectionManual(KstTime.today(clock), "계좌 이체", null);

            // When & Then
            for (CorrectionRequest request : List.of(request(4_000, 4_000, CorrectionSettlement.REQUEST, null), request(
                    4_000, 4_001, CorrectionSettlement.REQUEST, null), request(4_000, 1_000, null, null),
                    request(4_000,
                            0, CorrectionSettlement.REQUEST, null),
                    request(4_000, 1_000, CorrectionSettlement.MANUAL,
                            null),
                    request(4_000, 1_000, CorrectionSettlement.REQUEST, manual))) {
                assertThat(catchThrowable(() -> corrections.correct(id, request))).as(request.toString())
                        .isInstanceOf(InvalidInputException.class);
            }
            assertCode(catchThrowable(() -> corrections.correct(id, request(5_000, 1_000, CorrectionSettlement.REQUEST,
                    null))), "refund-correct-stale");
            assertThat(row(id)).startsWith("FAILED REJECTED");
        }

        private static CorrectionRequest request(long owedWon, long amountWon,
                @Nullable CorrectionSettlement settlement, @Nullable CorrectionManual manual) {
            return new CorrectionRequest(owedWon, amountWon, RefundCorrectionBasis.ENTRY_MISTAKE, REASON, settlement,
                    manual);
        }

        private static String body(String basis, String reason) {
            return "{\"owedWon\":4000,\"amountWon\":1000,\"basis\":" + basis + ",\"reason\":\"" + reason
                    + "\",\"settlement\":\"REQUEST\"}";
        }

        @Test
        @DisplayName("권한과 재인증이 없거나 근거와 이유가 없거나 이유에 연락처가 있으면 거부하고, 모두 갖추면 정정한다")
        void correct_overHttp_checksPermissionAndInput() {
            // Given
            long id = failed(paid(AMOUNT), RefundReason.MISMATCH, 4_000);
            String path = REFUNDS + "/" + id + "/correction";
            String valid = body("\"ENTRY_MISTAKE\"", REASON);
            AdminBrowser viewer = admins.loginWith("commerce-refunds:VIEW");
            AdminBrowser manager = admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE");
            clock.advance(Duration.ofMinutes(6));

            // When
            String seen = CommerceFixtures.result(viewer, viewer.get(path));
            String forbidden = CommerceFixtures.result(viewer, viewer.postJson(path, valid));
            String withoutReauth = CommerceFixtures.result(manager, manager.postJson(path, valid));
            manager.reauthenticate();
            List<String> invalid = Stream.of(body("null", REASON), body("\"ENTRY_MISTAKE\"", " "), body(
                    "\"ENTRY_MISTAKE\"", "buyer@example.com과 확인함"), body("\"ENTRY_MISTAKE\"", "010-1234-5678로 확인함"))
                    .map(text -> CommerceFixtures.result(manager, manager.postJson(path, text)))
                    .toList();
            String stale = CommerceFixtures.result(manager, manager.postJson(path, valid.replace("4000", "3000")));
            String corrected = manager.json(manager.postJson(path, valid))
                    .toString();

            // Then
            assertThat(List.of(seen, forbidden, withoutReauth)).containsExactly("200", "403 forbidden",
                    "403 reauth-required");
            assertThat(invalid).hasSize(4)
                    .allSatisfy(result -> assertThat(result).startsWith("400"));
            assertThat(stale).isEqualTo("409 refund-correct-stale");
            assertThat(corrected).contains("\"failureCategory\":\"CORRECTED\"", "\"correctedAmountWon\":1000",
                    "\"correctedBasis\":\"ENTRY_MISTAKE\"", "\"buyerNotified\":true");
        }
    }

    @Nested
    @DisplayName("청약철회의 환급")
    class OfWithdrawal {

        @Test
        @DisplayName("수락한 상품의 대금보다 많이 입력한 금액을 대금까지 정정하면 새 환급이 기한을 이어받아 끝나고, 수락한 상품과 근거는 그대로다")
        void correct_overstated_refundsItemAmount() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            WithdrawalView withdrawal = overstated(opened);
            long id = ids(opened).getLast();
            CorrectionOptions options = corrections.options(id);
            String due = single("SELECT due_on::text FROM kasl.commerce_refund WHERE id = :id", id);
            clock.advance(Duration.ofDays(1));

            // When
            CorrectionResult result = correct(id, 5_000, RefundCorrectionBasis.ENTRY_MISTAKE);
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED module 5000");

            // Then
            assertThat(options).satisfies(shown -> {
                assertThat(List.of(shown.owedWon(), shown.refundedWon(), shown.paidWon(), shown.refundableWon()))
                        .containsExactly(AMOUNT, 0L, AMOUNT, AMOUNT);
                assertThat(Objects.requireNonNull(shown.withdrawal())).satisfies(view -> assertThat(List.of(view.id(),
                        view.acceptedRefundWon(), view.fullWon(), view.leastWon())).containsExactly(withdrawal.id(),
                                AMOUNT, 5_000L, 5_000L));
                assertThat(List.of(shown.requestSupported(), shown.cardPaid(), shown.buyerEmailKnown())).containsOnly(
                        true);
                assertThat(shown.closingRefundIds()).containsExactly(id);
            });
            assertThat(row(successor(result))).isEqualTo("SUCCEEDED 5000 " + due + " -");
            assertThat(single("SELECT (withdrawal_id = " + withdrawal.id() + ")::text || reason_kind"
                    + " FROM kasl.commerce_refund WHERE id = :id", successor(result))).isEqualTo("trueWITHDRAWAL");
            assertThat(withdrawalRow(withdrawal)).isEqualTo("ACCEPTED closed 5000");
            assertThat(single(
                    "SELECT accepted_quantity::text FROM kasl.commerce_withdrawal_item WHERE withdrawal_id = :id",
                    withdrawal.id())).isEqualTo("1");
            assertThat(shop.status(opened.order())).isEqualTo(OrderStatus.CONFIRMED);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(5_000);
            assertThat(refunded.amounts()).containsExactly(5_000L);
            assertThat(single("SELECT count(DISTINCT request_key)::text FROM kasl.commerce_refund WHERE order_id = :id",
                    opened.order()
                            .id()))
                    .isEqualTo("2");
        }

        @Test
        @DisplayName("수락한 상품의 대금보다 적게 정정하려면 공제의 근거가 있어야 하고, 그 근거와 이유를 청약철회에 기록한다")
        void correct_belowItemAmount_requiresDeduction() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            WithdrawalView withdrawal = overstated(opened);
            long id = ids(opened).getLast();

            // When
            refuses("withdrawal-shortfall-basis", id, 4_999, RefundCorrectionBasis.ENTRY_MISTAKE);
            refuses("refund-correct-basis", id, 5_000, RefundCorrectionBasis.SUPPLIED);
            refuses("refund-correct-basis", id, 5_000, RefundCorrectionBasis.AGREED_WITH_BUYER);
            correct(id, 3_000, RefundCorrectionBasis.PARTIAL_USE);

            // Then
            assertThat(withdrawalRow(withdrawal)).isEqualTo("ACCEPTED closed 3000 PARTIAL_USE " + REASON);
        }

        @Test
        @DisplayName("표시·광고나 계약의 내용과 달라 수락했으면 반환 비용과 처음 배송비로 정정할 수 없다")
        void correct_notAsAgreed_refusesBuyerCosts() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            rejected(opened, request(opened.order(), WithdrawalGround.NOT_AS_AGREED), AMOUNT);
            long id = ids(opened).getLast();

            // When & Then
            refuses("withdrawal-return-cost", id, 7_000, RefundCorrectionBasis.RETURN_COST_AGREED);
            refuses("withdrawal-initial-shipping", id, 7_000, RefundCorrectionBasis.INITIAL_SHIPPING);
            assertThat(option(id, RefundCorrectionBasis.RETURN_COST_AGREED)).satisfies(option -> {
                assertThat(option.selectable()).isFalse();
                assertThat(option.refusal()).contains("판매자");
            });
            assertThat(option(id, RefundCorrectionBasis.PARTIAL_USE)
                    .selectable()).isTrue();
        }

        @Test
        @DisplayName("한 금액도 환급하지 않으려면 공제의 근거가 있어야 하고, 정정하면 환급 없이 청약철회가 끝나고 주문이 취소된다")
        void correct_zero_closesWithdrawal() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            WithdrawalView withdrawal = rejected(opened, request(opened.order(), WithdrawalGround.CHANGE_OF_MIND),
                    AMOUNT);
            long id = ids(opened).getLast();
            long before = provider.calls("refund");

            // When
            refuses("refund-correct-zero-withdrawal", id, 0, RefundCorrectionBasis.OTHER);
            refuses("withdrawal-shortfall-basis", id, 0, RefundCorrectionBasis.ENTRY_MISTAKE);
            List<Boolean> zeroAllowed = Stream.of(RefundCorrectionBasis.OTHER, RefundCorrectionBasis.ENTRY_MISTAKE,
                    RefundCorrectionBasis.RETURN_COST_AGREED)
                    .map(basis -> option(id, basis)
                            .zeroAllowed())
                    .toList();
            CorrectionResult result = correct(id, 0, RefundCorrectionBasis.RETURN_COST_AGREED);

            // Then
            assertThat(zeroAllowed).containsExactly(false, false, true);
            assertThat(result.successor()).isNull();
            assertThat(withdrawalRow(withdrawal)).isEqualTo("ACCEPTED closed 0 RETURN_COST_AGREED " + REASON);
            assertThat(shop.status(opened.order())).isEqualTo(OrderStatus.CANCELLED);
            assertThat(provider.calls("refund")).isEqualTo(before);
            assertThat(refunded.amounts()).isEmpty();
            assertThat(shop.mailsToBuyer()
                    .getLast()
                    .text()).contains("더 환급하지 않습니다")
                    .doesNotContain("기한은 달라지지 않습니다");
        }

        @Test
        @DisplayName("기한이 지난 환급을 정정하면 지연배상금을 정정한 금액으로 계산하고, 청약철회 화면도 정정한 환급의 기한으로 계산한다")
        void correct_afterDeadline_recalculatesInterest() {
            // Given
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            WithdrawalView withdrawal = rejected(opened, request(opened.order(), WithdrawalGround.CHANGE_OF_MIND),
                    AMOUNT);
            long id = ids(opened).getLast();
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(9)));
            CorrectionOptions options = corrections.options(id);
            rejectNext();

            // When
            CorrectionResult result = correct(id, 5_000, RefundCorrectionBasis.PARTIAL_USE);
            long next = settled(opened, "FAILED");
            Long expected = operations.get(next)
                    .delayInterestWon();
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String shown = admin.json(admin.get("/api/admin/commerce/withdrawals/" + withdrawal.id()))
                    .toString();
            operations.retry(next);

            // Then: 10,000원 × 15% × 5일 ÷ 365일 = 20.5원, 5,000원이면 10.2원이고 1원 미만은 올린다
            assertThat(options.delayInterestWon()).isEqualTo(21L);
            assertThat(options.dueOn()).isEqualTo(LocalDate.of(2026, 1, 5));
            assertThat(successor(result)).isEqualTo(next);
            assertThat(expected).isEqualTo(11L);
            assertThat(shown).contains("\"delayInterestWon\":11")
                    .doesNotContain("\"delayInterestWon\":21");
            assertThat(row(next)).isEqualTo("SUCCEEDED 5000 2026-01-05 11");
        }

        @Test
        @DisplayName("물건과 용역을 함께 철회한 환급을 정정하면 줄인 금액을 기한이 늦은 물건의 대금에서 제외한다")
        void correct_mixedSupply_reducesGoodsFirst() {
            // Given
            PaymentTestSupport.Opened opened = shop.pay(WithdrawalTestSupport.Shop
                    .goods(CommerceFixtures.member("mixed"),
                            6_000)
                    .line(OrderLine.builder(SalesKind.SERVICE, "이용권", 4_000, 1)
                            .build()));
            shop.supply(opened.order());
            rejected(opened, request(opened.order(), WithdrawalGround.CHANGE_OF_MIND), AMOUNT);
            long id = ids(opened).getLast();
            rejectNext();

            // When
            long next = successor(correct(id, 7_000, RefundCorrectionBasis.PARTIAL_USE));

            // Then
            assertThat(operations.get(id)
                    .goodsAmountWon()).isEqualTo(6_000L);
            assertThat(operations.get(next)).satisfies(refund -> {
                assertThat(refund.goodsAmountWon()).isEqualTo(3_000L);
                assertThat(refund.dueOn()).isNotNull()
                        .isEqualTo(operations.get(id)
                                .dueOn());
            });
        }

        @Test
        @DisplayName("업체의 관리 화면에서 일부를 환급했으면 나머지만 정정하고, 정정한 총액에는 이미 환급한 금액을 포함한다")
        void correct_partlyRefundedAtProvider_countsRefunded() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            WithdrawalView withdrawal = rejected(opened, request(opened.order(), WithdrawalGround.CHANGE_OF_MIND),
                    AMOUNT);
            long id = ids(opened).getLast();
            provider.refundAtProvider(opened.reference(), 3_000);
            clock.advance(Duration.ofMinutes(1));
            payments.recheck(opened.order()
                    .id());
            CorrectionOptions options = corrections.options(id);

            // When
            correct(id, 2_000, RefundCorrectionBasis.PARTIAL_USE);
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED provider-side 3000",
                            "SUCCEEDED module 2000");

            // Then
            assertThat(List.of(options.owedWon(), options.refundedWon(), options.refundableWon())).containsExactly(
                    7_000L, 3_000L, 7_000L);
            assertThat(withdrawalRow(withdrawal)).isEqualTo("ACCEPTED closed 5000 PARTIAL_USE " + REASON);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(5_000);
        }

        @Test
        @DisplayName("같은 청약철회의 실패한 환급이 둘이면 함께 닫고 새 환급은 하나만 만들며, 이유가 다른 환급은 그대로 둔다")
        void correct_twoFailed_closesBothOnly() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            WithdrawalView withdrawal = rejected(opened, WithdrawalRequest.builder(opened.order()
                    .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                    .item(1, 1)
                    .build(), 6_000);
            long first = ids(opened).getLast();
            long second = failed(opened, RefundReason.AGREEMENT, 6_000);
            List<Long> closing = corrections.options(second)
                    .closingRefundIds();

            // When
            long next = successor(correct(second, 5_000, RefundCorrectionBasis.ENTRY_MISTAKE));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 6000", "FAILED module 6000", "SUCCEEDED module 5000");

            // Then
            assertThat(closing).containsExactly(first, second);
            assertThat(operations.ofOrder(opened.order()
                    .id())).extracting(AdminRefund::correctedSuccessorId)
                    .containsExactlyInAnyOrder(next, next, null);
            assertThat(List.of(row(first), row(second))).allSatisfy(text -> assertThat(text).startsWith(
                    "FAILED CORRECTED"));
            assertThat(operations.get(next)
                    .withdrawalId()).isEqualTo(withdrawal.id());
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(5_000);
        }

        @Test
        @DisplayName("같은 결제의 다른 의무인 실패한 환급은 정정한 뒤에도 남는다")
        void correct_otherDuty_isKept() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            long mismatch = failed(opened, RefundReason.MISMATCH, 1_000);
            overstated(opened);
            long id = ids(opened).getLast();

            // When
            correct(id, 5_000, RefundCorrectionBasis.ENTRY_MISTAKE);

            // Then
            assertThat(row(mismatch)).startsWith("FAILED REJECTED");
            assertThat(operations.get(mismatch)
                    .correctable()).isTrue();
            assertThat(refundFailed()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("그 밖의 이유")
    class OtherReasons {

        @Test
        @DisplayName("공급할 수 없다고 등록한 환급은 상품을 공급한 기록이 있어야 환급하지 않고 끝낼 수 있다")
        void correct_supplyImpossible_requiresSupplyForZero() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            long id = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, AMOUNT);

            // When
            refuses("refund-correct-zero-supply", id, 0, RefundCorrectionBasis.ENTRY_MISTAKE);
            refuses("refund-correct-supply-missing", id, 0, RefundCorrectionBasis.SUPPLIED);
            refuses("refund-correct-supply-missing", id, 5_000, RefundCorrectionBasis.SUPPLIED);
            refuses("refund-correct-basis", id, 5_000, RefundCorrectionBasis.PARTIAL_USE);
            shop.supply(opened.order());
            refuses("refund-correct-zero-supply", id, 0, RefundCorrectionBasis.ENTRY_MISTAKE);
            CorrectionResult result = correct(id, 0, RefundCorrectionBasis.SUPPLIED);

            // Then
            assertThat(result.successor()).isNull();
            assertThat(row(id)).startsWith("FAILED CORRECTED");
            assertThat(shop.status(opened.order())).isEqualTo(OrderStatus.COMPLETED);
            assertThat(refundFailed()).isZero();
        }

        @Test
        @DisplayName("일부를 환급한 뒤 정정한 환급이 다시 실패해도 먼저 환급한 금액을 포함해 판단하므로, 공급한 기록 없이 더 환급하지 않고 끝낼 수 있다")
        void correct_againAfterPartialRefund_countsEarlierRefund() {
            // Given
            PaymentTestSupport.Opened opened = paid(100_000);
            long first = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 80_000);
            requested(opened, RefundReason.AGREEMENT, 10_000, "SUCCEEDED");
            CorrectionOptions before = corrections.options(first);
            rejectNext();
            long second = successor(correct(first, 50_000, RefundCorrectionBasis.ENTRY_MISTAKE));
            settled(opened, "FAILED");

            // When
            CorrectionOptions again = corrections.options(second);
            CorrectionResult result = correct(second, 0, RefundCorrectionBasis.ENTRY_MISTAKE);

            // Then
            assertThat(List.of(before.owedWon(), before.refundedWon())).containsExactly(70_000L, 10_000L);
            assertThat(List.of(again.owedWon(), again.refundedWon())).containsExactly(50_000L, 10_000L);
            assertThat(again.closingRefundIds()).containsExactly(second);
            assertThat(result.successor()).isNull();
            assertThat(shop.mailsToBuyer()
                    .getLast()
                    .text()).contains("60,000원", "10,000원");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(10_000);
        }

        @ParameterizedTest
        @EnumSource(value = RefundReason.class, names = {"SUPPLY_IMPOSSIBLE", "MINOR_CANCEL", "MISMATCH"})
        @DisplayName("같은 결제의 청약철회로 환급한 금액은 이미 환급한 금액에 포함하지 않으므로, 공급한 기록 없이 환급하지 않고 끝낼 수 없다")
        void correct_afterOtherWithdrawal_excludesItsRefund(RefundReason reason) {
            // Given: 10,000원의 환급이 실패한 뒤 다른 의무의 환급으로 결제에는 5,000원만 남았다
            PaymentTestSupport.Opened opened = pair();
            long id = failed(opened, reason, AMOUNT);
            WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                    .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                    .item(1, 1)
                    .build());
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(5_000));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED module 5000");

            // When
            CorrectionOptions options = corrections.options(id);
            Throwable zero = catchThrowable(() -> correct(id, 0, RefundCorrectionBasis.ENTRY_MISTAKE));
            correct(id, 2_000, RefundCorrectionBasis.ENTRY_MISTAKE);

            // Then
            assertThat(List.of(options.owedWon(), options.refundedWon(), options.refundableWon(), options
                    .beforeWon())).containsExactly(5_000L, 0L, 5_000L, AMOUNT);
            assertCode(zero, "refund-correct-zero-supply");
            assertThat(single("SELECT concat_ws(' ', corrected_from, corrected_refunded, corrected_amount)"
                    + " FROM kasl.commerce_refund WHERE id = :id", id)).isEqualTo("10000 0 2000");
            assertThat(shop.mailsToBuyer()).filteredOn(mail -> mail.subject()
                    .contains("정정"))
                    .singleElement()
                    .extracting(MailMessage::text)
                    .asString()
                    .contains("10,000원", "2,000원")
                    .doesNotContain("5,000원", "7,000원");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(7_000);
        }

        @Test
        @DisplayName("결제의 남은 금액이 돌려주어야 하는 금액보다 적으면 남은 금액을 모두 직접 환급한 것으로 기록해 끝낼 수 있다")
        void recordManualReplacement_cappedByPayment_settlesRest() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            long id = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, AMOUNT);
            WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                    .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                    .item(1, 1)
                    .build());
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(5_000));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED module 5000");

            // When
            operations.recordManualReplacement(id, 5_000, KstTime.today(clock), "계좌 이체", null);

            // Then
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED module 5000", "SUCCEEDED manual 5000");
            assertThat(refundFailed()).isZero();
        }

        @Test
        @DisplayName("공급 불가의 환급이 끝나도 청약철회의 실패한 환급은 남고, 청약철회의 이미 환급한 금액에 포함하지 않는다")
        void correct_withdrawalAfterOtherRefund_excludesIt() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 5_000);
            WithdrawalView withdrawal = rejected(opened, WithdrawalRequest.builder(opened.order()
                    .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                    .item(1, 1)
                    .build(), 5_000);
            long id = ids(opened).getLast();

            // When
            clock.advance(Duration.ofMinutes(1));
            operations.retry(unavailable);
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 5000", "FAILED module 5000");

            // Then
            assertThat(withdrawalRow(withdrawal)).isEqualTo("ACCEPTED open 5000");
            CorrectionOptions options = corrections.options(id);
            assertThat(List.of(options.owedWon(), options.refundedWon())).containsExactly(5_000L, 0L);
        }

        @Test
        @DisplayName("미성년자가 취소한 계약의 환급은 잘못 입력한 금액만 정정하고, 환급하지 않으려면 공급한 기록이 있어야 한다")
        void correct_minorCancel_allowsEntryMistakeOnly() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            long id = failed(opened, RefundReason.MINOR_CANCEL, 4_000);
            List<RefundCorrectionBasis> bases = corrections.options(id)
                    .bases()
                    .stream()
                    .map(CorrectionBasisOption::basis)
                    .toList();

            // When
            refuses("refund-correct-basis", id, 1_000, RefundCorrectionBasis.PARTIAL_USE);
            refuses("refund-correct-basis", id, 1_000, RefundCorrectionBasis.AGREED_WITH_BUYER);
            refuses("refund-correct-zero-supply", id, 0, RefundCorrectionBasis.ENTRY_MISTAKE);
            rejectNext();
            long next = successor(correct(id, 3_000, RefundCorrectionBasis.ENTRY_MISTAKE));
            shop.supply(opened.order());
            CorrectionResult zero = correct(next, 0, RefundCorrectionBasis.ENTRY_MISTAKE);

            // Then
            assertThat(bases).containsExactly(RefundCorrectionBasis.ENTRY_MISTAKE);
            assertThat(zero.successor()).isNull();
        }

        @Test
        @DisplayName("청약철회 없이 등록한 계약 내용과 다름의 환급은 구매자와 다시 합의한 금액으로 정정할 수 있지만, 그 근거로 환급하지 않을 수는 없다")
        void correct_mismatch_allowsAgreement() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            long id = failed(opened, RefundReason.MISMATCH, 4_000);
            shop.supply(opened.order());

            // When
            refuses("refund-correct-zero-supply", id, 0, RefundCorrectionBasis.AGREED_WITH_BUYER);
            correct(id, 1_000, RefundCorrectionBasis.AGREED_WITH_BUYER);

            // Then
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED module 1000");
        }
    }

    @Nested
    @DisplayName("처리 방법")
    class Settlement {

        @Test
        @DisplayName("일부 환급을 지원하지 않는 업체이면 요청을 거부하고 아무것도 변경하지 않으며, 직접 환급한 기록으로는 정정할 수 있다")
        void correct_partialUnsupported_allowsManualOnly() {
            // Given
            PaymentTestSupport.Opened opened = pair();
            WithdrawalView withdrawal = overstated(opened);
            long id = ids(opened).getLast();
            provider.capabilities(PaymentCapability.INQUIRE_BY_ATTEMPT_REF);
            long before = provider.calls("refund");

            // When
            boolean supported = corrections.options(id)
                    .requestSupported();
            refuses("refund-partial-unsupported", id, 5_000, RefundCorrectionBasis.ENTRY_MISTAKE);
            String unchanged = row(id) + " " + withdrawalRow(withdrawal);
            correctDirectly(id, 5_000, RefundCorrectionBasis.ENTRY_MISTAKE);

            // Then
            assertThat(supported).isFalse();
            assertThat(unchanged).startsWith("FAILED REJECTED")
                    .endsWith("ACCEPTED open 10000");
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED manual 5000");
            assertThat(withdrawalRow(withdrawal)).isEqualTo("ACCEPTED closed 5000");
            assertThat(refunded.amounts()).containsExactly(5_000L);
            assertThat(provider.calls("refund")).isEqualTo(before);
            assertThat(CommerceFixtures.audits()).contains("commerce.refund.correct", "commerce.refund.manual");
        }

        @Test
        @DisplayName("정정한 환급이 다시 실패하면 다시 정정하거나 다시 시도하거나 직접 환급한 것으로 기록할 수 있다")
        void correct_successorFails_canContinue() {
            // Given
            PaymentTestSupport.Opened retried = paid(AMOUNT);
            PaymentTestSupport.Opened direct = paid(AMOUNT);

            // When
            long retry = failedSuccessor(retried);
            operations.retry(retry);
            long manual = failedSuccessor(direct);
            rejectNext();
            long again = successor(correct(manual, 2_000, RefundCorrectionBasis.ENTRY_MISTAKE));
            operations.recordManualReplacement(again, 2_000, KstTime.today(clock), "계좌 이체", null);

            // Then
            shop.payments()
                    .awaitRefunds(retried, "FAILED module 4000", "SUCCEEDED module 3000");
            shop.payments()
                    .awaitRefunds(direct, "FAILED module 4000", "FAILED module 3000", "FAILED module 2000",
                            "SUCCEEDED manual 2000");
        }

        private long failedSuccessor(PaymentTestSupport.Opened opened) {
            long id = failed(opened, RefundReason.MISMATCH, 4_000);
            rejectNext();
            return successor(correct(id, 3_000, RefundCorrectionBasis.ENTRY_MISTAKE));
        }

        @Test
        @DisplayName("정정한 환급은 다시 시도하거나 직접 환급한 것으로 기록하거나 환급하지 않기로 하거나 또 정정할 수 없다")
        void correct_closedRefund_cannotBeReused() {
            // Given
            long id = failed(paid(AMOUNT), RefundReason.MISMATCH, 4_000);
            correct(id, 1_000, RefundCorrectionBasis.ENTRY_MISTAKE);

            // When & Then
            assertCode(catchThrowable(() -> operations.retry(id)), "refund-not-retryable");
            assertCode(catchThrowable(() -> operations.recordManualReplacement(id, 4_000, KstTime.today(clock), "계좌 이체",
                    null)), "manual-not-failed");
            assertCode(catchThrowable(() -> operations.dismiss(id, "환급하지 않음")), "refund-dismiss-nothing");
            assertCode(catchThrowable(() -> corrections.options(id)), "refund-correct-nothing");
            assertThat(operations.get(id)).satisfies(refund -> {
                assertThat(List.of(refund.retryable(), refund.manuallyReplaceable(), refund.dismissible(), refund
                        .correctable())).containsOnly(false);
                assertThat(refund.correctedReason()).isEqualTo(REASON);
                assertThat(refund.correctedAt()).isNotNull();
            });
        }

        @Test
        @DisplayName("정정과 다시 시도가 겹치면 먼저 잠근 정정만 처리하고 환급을 한 번만 요청한다")
        void correct_concurrentRetryAndCorrection_handlesOne() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            long id = failed(opened, RefundReason.MISMATCH, 4_000);
            long before = provider.calls("refund");

            // When
            List<Object> outcomes = CommerceFixtures.race(shop.payments()
                    .transaction(), () -> corrected(id, 1_000), List.of(() -> {
                        operations.retry(id);
                        return "다시 시도함";
                    }, () -> corrected(id, 2_000)));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED module 1000");

            // Then
            assertThat(outcomes).hasSize(2)
                    .allSatisfy(outcome -> assertThat(outcome).isInstanceOf(RuntimeException.class));
            assertThat(provider.calls("refund") - before).isEqualTo(1);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(1_000);
        }

        @Test
        @DisplayName("다시 시도가 먼저 시작되었으면 겹친 정정은 거부하고 처음 금액을 한 번만 환급한다")
        void correct_retryFirst_isRefused() {
            // Given
            PaymentTestSupport.Opened opened = paid(AMOUNT);
            long id = failed(opened, RefundReason.MISMATCH, 4_000);
            List<Throwable> whileRequesting = new CopyOnWriteArrayList<>();
            provider.nextRefund(order -> {
                whileRequesting.add(CompletableFuture.supplyAsync(() -> catchThrowable(() -> corrected(id, 1_000)))
                        .join());
                return provider.doRefund(order);
            });

            // When
            operations.retry(id);

            // Then
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 4000");
            assertThat(whileRequesting).singleElement()
                    .satisfies(thrown -> assertCode(thrown, "refund-in-progress"));
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        private Object corrected(long id, long amountWon) {
            return corrections.correct(id, new CorrectionRequest(4_000L, amountWon, RefundCorrectionBasis.ENTRY_MISTAKE,
                    REASON, CorrectionSettlement.REQUEST, null));
        }
    }

    @Nested
    @DisplayName("구매자의 주문 상세")
    class BuyerScreen {

        @Test
        @DisplayName("적게 환급한 근거와 정정한 금액, 근거, 설명을 본인에게만 표시하고, 처리한 관리자는 표시하지 않는다")
        void correct_withdrawal_isShownToOwnerOnly() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "corrbuyer");
            AdminBrowser other = CommerceFixtures.login(admins, mails, "corrother");
            PaymentTestSupport.Opened opened = shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId(
                    "corrbuyer"), AMOUNT));
            WithdrawalView withdrawal = withdrawals.request(request(opened.order(), WithdrawalGround.CHANGE_OF_MIND));
            rejectNext();
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(8_000)
                    .withShortfall(RefundShortfallBasis.OTHER,
                            "할인을 나누어 적용함"));
            settled(opened, "FAILED");
            provider.refundAtProvider(opened.reference(), 1_000);
            clock.advance(Duration.ofMinutes(1));
            payments.recheck(opened.order()
                    .id());
            String path = CommerceFixtures.ORDERS + "/" + opened.order()
                    .orderNumber();
            JsonNode accepted = withdrawalOf(buyer, path);

            // When
            correct(ids(opened).getFirst(), 4_000, RefundCorrectionBasis.PARTIAL_USE);
            JsonNode corrected = withdrawalOf(buyer, path);
            JsonNode outside = buyer.json(buyer.get(path))
                    .get("refundCorrections");

            // Then
            assertThat(accepted.get("shortfallBasis")
                    .asString()).isEqualTo("OTHER");
            assertThat(accepted.get("shortfallReason")
                    .asString()).isEqualTo("할인을 나누어 적용함");
            assertThat(accepted.get("corrections")
                    .size()).isZero();
            assertThat(outside.size()).isZero();
            assertThat(corrected.get("acceptedRefundWon")
                    .asLong()).isEqualTo(5_000);
            assertThat(corrected.get("corrections")
                    .size()).isEqualTo(1);
            JsonNode correction = corrected.get("corrections")
                    .get(0);
            assertThat(List.of(correction.get("beforeWon")
                    .asLong(),
                    correction.get("totalWon")
                            .asLong(),
                    correction.get("refundedWon")
                            .asLong()))
                    .containsExactly(8_000L, 5_000L, 1_000L);
            assertThat(correction.get("basis")
                    .asString()).isEqualTo("PARTIAL_USE");
            assertThat(correction.get("reason")
                    .asString()).isEqualTo(REASON);
            assertThat(correction.propertyNames()).containsExactlyInAnyOrder("correctedAt", "beforeWon", "totalWon",
                    "refundedWon", "basis", "reason");
            assertThat(corrected.propertyNames()).noneMatch(name -> name.toLowerCase(Locale.ROOT)
                    .endsWith("by"));
            assertThat(other.get(path)
                    .getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("한 번의 정정으로 실패한 환급 둘을 함께 끝내도 정정한 기록은 하나로 표시한다")
        void correct_twoFailed_isShownOnce() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "corrtwo");
            PaymentTestSupport.Opened opened = shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId(
                    "corrtwo"), AMOUNT));
            rejected(opened, request(opened.order(), WithdrawalGround.CHANGE_OF_MIND), AMOUNT);
            long second = failed(opened, RefundReason.AGREEMENT, AMOUNT);

            // When
            correct(second, 6_000, RefundCorrectionBasis.PARTIAL_USE);

            // Then
            assertThat(withdrawalOf(buyer, CommerceFixtures.ORDERS + "/" + opened.order()
                    .orderNumber()).get("corrections")
                    .size()).isEqualTo(1);
        }

        @ParameterizedTest
        @CsvSource({"SUPPLY_IMPOSSIBLE, ENTRY_MISTAKE", "MISMATCH, AGREED_WITH_BUYER", "MINOR_CANCEL, ENTRY_MISTAKE"})
        @DisplayName("청약철회가 아닌 환급의 정정은 본인의 환급 내역에만 표시하고, 정정하고 끝낸 환급은 처리하는 중으로 표시하지 않는다")
        void correct_otherReason_isShownToOwnerOnly(RefundReason reason, RefundCorrectionBasis basis) {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "othbuyer");
            AdminBrowser other = CommerceFixtures.login(admins, mails, "othother");
            PaymentTestSupport.Opened opened = shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId(
                    "othbuyer"), AMOUNT));
            long id = failed(opened, reason, 4_000);
            String path = CommerceFixtures.ORDERS + "/" + opened.order()
                    .orderNumber();
            JsonNode before = buyer.json(buyer.get(path));

            // When
            correct(id, 1_000, basis);
            JsonNode after = buyer.json(buyer.get(path));

            // Then
            assertThat(List.of(before.get("refunds")
                    .size(),
                    before.get("refundCorrections")
                            .size()))
                    .containsExactly(1, 0);
            assertThat(after.get("refunds")
                    .size()).isEqualTo(1);
            assertThat(after.get("refunds")
                    .get(0)
                    .get("amountWon")
                    .asLong()).isEqualTo(1_000);
            assertThat(after.get("refundCorrections")
                    .size()).isEqualTo(1);
            JsonNode correction = after.get("refundCorrections")
                    .get(0);
            assertThat(List.of(correction.get("beforeWon")
                    .asLong(),
                    correction.get("totalWon")
                            .asLong(),
                    correction.get("refundedWon")
                            .asLong()))
                    .containsExactly(4_000L, 1_000L, 0L);
            assertThat(correction.get("basis")
                    .asString()).isEqualTo(basis.name());
            assertThat(correction.get("reason")
                    .asString()).isEqualTo(REASON);
            assertThat(correction.propertyNames()).containsExactlyInAnyOrder("correctedAt", "beforeWon", "totalWon",
                    "refundedWon", "basis", "reason");
            assertThat(other.get(path)
                    .getStatus()).isEqualTo(404);
        }

        private static JsonNode withdrawalOf(AdminBrowser buyer, String path) {
            return buyer.json(buyer.get(path))
                    .get("withdrawal")
                    .get("requests")
                    .get(0);
        }
    }

    @Nested
    @DisplayName("기록과 안내")
    class Records {

        @Test
        @DisplayName("정정한 금액과 근거, 이유를 감사 로그에 남기고 구매자에게 이메일로 알리며, 이유는 로그에 남지 않는다")
        void correct_recordsAuditAndNotifiesBuyer(CapturedOutput output) {
            // Given
            PaymentTestSupport.Opened opened = pair();
            WithdrawalView withdrawal = overstated(opened);
            long id = ids(opened).getLast();

            // When
            CorrectionResult result = correct(id, 3_000, RefundCorrectionBasis.PARTIAL_USE);

            // Then
            assertThat(result.buyerNotified()).isTrue();
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'commerce.refund.correct'")
                    .query(String.class)
                    .single()
                    .replace(" ", "")
                    .replace("\"", "")).contains("refund:" + id, "closed:" + id, "from:10000", "amount:3000",
                            "basis:PARTIAL_USE", "reason:" + REASON.replace(" ", ""), "settlement:REQUEST", "successor:"
                                    + successor(result),
                            "withdrawal:" + withdrawal.id(), "acceptedFrom:10000",
                            "acceptedTo:3000");
            assertThat(subjects()).filteredOn(subject -> subject.contains("정정"))
                    .hasSize(1);
            assertThat(shop.mailsToBuyer()).filteredOn(mail -> mail.subject()
                    .contains("정정"))
                    .singleElement()
                    .extracting(MailMessage::text)
                    .asString()
                    .contains(opened.order()
                            .orderNumber(), "10,000원", "3,000원", "0원", "일부를 사용하거나 소비함(전자상거래법 제18조 제8항)", REASON,
                            "기한은 달라지지 않습니다", "1372");
            assertThat(output.getAll()).doesNotContain(REASON);
        }

        @Test
        @DisplayName("0원으로 정정하고 끝난 주문은 거래 기록을 분리하고, 이유는 분리한 기록에만 남긴다")
        void correct_zero_isSeparated() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "corrected");
            PaymentTestSupport.Opened opened = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId("corrected"),
                    AMOUNT));
            shop.supply(opened.order());
            long id = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 4_000);
            assertThat(WithdrawalTestSupport.leave(buyer)).isEqualTo(204);
            clock.advance(Duration.ofDays(1));
            records.purgeExpired();
            List<String> whileFailed = separated(opened);

            // When
            correct(id, 0, RefundCorrectionBasis.SUPPLIED);
            shop.sendMails();
            records.purgeExpired();

            // Then
            assertThat(whileFailed).isEmpty();
            assertThat(separated(opened)).singleElement()
                    .asString()
                    .contains("4,000원", "0원으로 정정함", "상품을 공급함", REASON);
            assertThat(single("SELECT corrected_reason FROM kasl.commerce_refund WHERE id = :id", id)).isNotEqualTo(
                    REASON);
        }

        @Test
        @DisplayName("거래 기록을 분리해 구매자의 이메일 주소가 없으면 정정하고 알리지 않았다고 답한다")
        void correct_withoutAddress_isNotNotified() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "gone");
            PaymentTestSupport.Opened opened = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId("gone"),
                    AMOUNT));
            shop.supply(opened.order());
            assertThat(WithdrawalTestSupport.leave(buyer)).isEqualTo(204);
            assertThat(separated(opened)).hasSize(1);
            long id = failed(opened, RefundReason.MISMATCH, 4_000);

            // When
            boolean known = corrections.options(id)
                    .buyerEmailKnown();
            CorrectionResult result = correct(id, 1_000, RefundCorrectionBasis.AGREED_WITH_BUYER);

            // Then
            assertThat(List.of(known, result.buyerNotified())).containsOnly(false);
            assertThat(subjects()).noneMatch(subject -> subject.contains("정정"));
        }

        private static List<String> separated(PaymentTestSupport.Opened opened) {
            return CommerceFixtures.superuser()
                    .sql("SELECT fields::text FROM kasl_retained.trade_record WHERE reference = :number ORDER BY id")
                    .param("number", opened.order()
                            .orderNumber())
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();
        }

        @Test
        @DisplayName("미성년자의 취소와 계약 내용과 다름의 환급이 함께 실패하면 한쪽을 환급해도 다른 쪽이 알림에 남고 거래 기록을 분리하지 않으며, 주문 목록에는 결제 취소의 실패로 표시하지 않는다")
        void correct_minorAndMismatch_areSeparateDuties() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "two");
            PaymentTestSupport.Opened opened = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId("two"),
                    AMOUNT));
            shop.supply(opened.order());
            long minor = failed(opened, RefundReason.MINOR_CANCEL, 3_000);
            clock.advance(Duration.ofMinutes(1));
            long mismatch = failed(opened, RefundReason.MISMATCH, 3_000);
            int both = refundFailed();
            List<Long> closing = corrections.options(minor)
                    .closingRefundIds();
            assertThat(WithdrawalTestSupport.leave(buyer)).isEqualTo(204);
            clock.advance(Duration.ofMinutes(1));

            // When
            operations.retry(minor);
            settledAs(minor, "SUCCEEDED");
            records.purgeExpired();
            int rest = refundFailed();
            String alerts = WithdrawalTestSupport.alerts(admins.loginAsSuperAdmin());
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String listed = admin.json(admin.get(CommerceFixtures.ADMIN_ORDERS))
                    .toString();
            List<String> whileFailed = separated(opened);
            correct(mismatch, 0, RefundCorrectionBasis.ENTRY_MISTAKE);
            shop.sendMails();
            records.purgeExpired();

            // Then
            assertThat(List.of(both, rest, refundFailed())).containsExactly(2, 1, 0);
            assertThat(closing).containsExactly(minor);
            assertThat(alerts).contains("refund-failed");
            assertThat(listed).contains(opened.order()
                    .orderNumber())
                    .doesNotContain("CANCEL_FAILED", "\"cancelFailed\":true");
            assertThat(whileFailed).isEmpty();
            assertThat(separated(opened)).hasSize(1);
            assertThat(WithdrawalTestSupport.alerts(admins.loginAsSuperAdmin())).doesNotContain("refund-failed");
        }

        private static void settledAs(long id, String state) {
            PaymentTestSupport.await(() -> row(id).startsWith(state), () -> row(id));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
                "status = 'REQUESTED', failure_category = NULL, failure_text = NULL | 23",
                "corrected_amount = 2000 | 23001", "corrected_basis = 'OTHER' | 23001", "corrected_by = 'x' | 23001",
                "corrected_reason = 'x' | 23001", "corrected_from = 9000 | 23001", "corrected_refunded = 1 | 23001",
                "corrected_successor_id = id | 23001", "corrected_successor_id = NULL | 23001",
                "corrected_at = NULL | 23", "amount = 1 | 23001",
                "failure_category = 'REJECTED' | 23"})
        @DisplayName("DB는 정정한 환급을 다시 요청하는 상태로 변경하거나 정정한 기록과 금액을 변경하는 것을 거부한다")
        void update_correctedRefund_isRejectedByDatabase(String change, String sqlState) {
            // Given
            long id = failed(paid(AMOUNT), RefundReason.MISMATCH, 4_000);
            correct(id, 1_000, RefundCorrectionBasis.ENTRY_MISTAKE);

            // When
            Throwable thrown = catchThrowable(() -> CommerceFixtures.superuser()
                    // nosemgrep: kasl-sql-string-concat -- 테스트가 작성한 SQL을 그대로 실행한다
                    .sql("UPDATE kasl.commerce_refund SET " + change + " WHERE id = :id")
                    .param("id", id)
                    .update());

            // Then
            assertThat(thrown).isInstanceOf(DataAccessException.class)
                    .rootCause()
                    .isInstanceOfSatisfying(java.sql.SQLException.class, cause -> assertThat(cause.getSQLState())
                            .startsWith(sqlState));
        }
    }
}
