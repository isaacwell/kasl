package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MyPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangeCreateRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreview;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreviewGroup;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreviewRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentResult;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 금액 변경의 예고와 동의: 구매자가 정해진 기간에 동의한 정기 결제에만 인상한 금액으로 결제한다. 예고한 금액은 12,900원이다. */
@PaymentIntegrationTest
class SubscriptionPriceChangeTest {

    private static final long RAISED = 12_900;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcClient jdbcClient;

    private RecurringSupport recurring;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
    }

    private PriceChangeView announce(long id, long priceWon, String effectiveOn, NoConsentAction action) {
        return recurring.subscriptions.announcePriceChange(PriceChange.forSubscriptions(List.of(id), priceWon, LocalDate
                .parse(effectiveOn), action, "제공 비용 상승"));
    }

    private MyPriceChange page(long id) {
        return recurring.operations.priceChange(recurring.memberOf(id), id, Locale.KOREAN);
    }

    private PriceConsentResult agree(long id) {
        return recurring.operations.consent(recurring.memberOf(id), id, page(id).textHash(), Locale.KOREAN);
    }

    private static String consent(long id) {
        return RecurringSupport.consents(id);
    }

    @Nested
    @DisplayName("인상 테스트")
    class IncreaseTest {

        @Test
        @DisplayName("동의한 정기 결제는 예고한 회차부터 새 금액으로 결제하고, 동의 행의 새 금액은 예고의 금액과 같다")
        void consent_beforeCharge_appliesNewPrice() {
            // Given
            long id = recurring.subscribe();
            PriceChangeView announced = announce(id, RAISED, "2026-02-01", NoConsentAction.END);
            recurring.moveTo("2026-01-10");
            MyPriceChange page = page(id);

            // When
            PriceConsentResult result = agree(id);
            recurring.chargeOn("2026-02-01");
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(announced.targetCount()).isEqualTo(1);
            assertThat(page.text()).contains("9,900원에서 12,900원으로", "제공 비용 상승", "2026. 2. 1.", "예시카드 0199", "해지");
            assertThat(result).isEqualTo(new PriceConsentResult(PriceConsentStatus.CONSENTED, null));
            assertThat(recurring.cycles(id)).containsExactly("1 COMPLETED 9900 PAID", "2 COMPLETED 12900 PAID",
                    "3 CONFIRMED 12900 PAID");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.commerce_price_change_consent c JOIN kasl.commerce_price_change p"
                            + " ON p.id = c.price_change_id WHERE c.new_amount <> p.new_amount OR c.new_amount <> 12900")
                    .query(Long.class)
                    .single()).isZero();
        }

        @ParameterizedTest(name = "거절 {0}, {1} → {2}")
        @CsvSource({"false, KEEP_PRICE, ACTIVE 2 2026-02-28 next=2026-03-01",
                "true, KEEP_PRICE, ACTIVE 2 2026-02-28 next=2026-03-01", "false, END, ENDED NO_CONSENT 1 2026-01-31",
                "true, END, ENDED NO_CONSENT 1 2026-01-31"})
        @DisplayName("동의하지 않으면 새 금액으로 결제하지 않고, 예고한 처리대로 지금 금액을 유지하거나 결제하지 않고 종료한다")
        void runCharges_withoutConsent_followsAnnouncedAction(boolean decline, NoConsentAction action,
                String expected) {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", action);
            recurring.moveTo("2026-01-20");
            if (decline) {
                recurring.operations.decline(recurring.memberOf(id), id, page(id).textHash(), Locale.KOREAN);
            }

            // When
            recurring.chargeOn("2026-02-01");

            // Then
            assertThat(recurring.state(id)).isEqualTo(expected);
            assertThat(recurring.cycles(id)).noneMatch(cycle -> cycle.contains("12900"));
            assertThat(recurring.provider.calls("charge")).isEqualTo(action == NoConsentAction.END ? 1 : 2);
            assertThat(consent(id)).isEqualTo("2 9900>12900 " + (decline ? "DECLINED" : "LAPSED"));
        }

        @Test
        @DisplayName("동의하지 않는다고 응답한 뒤에도 결제하기 전이면 동의로 변경할 수 있고, 동의한 뒤에는 다시 응답할 수 없다")
        void consent_afterDecline_isAcceptedOnce() {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", NoConsentAction.END);
            recurring.moveTo("2026-01-20");
            recurring.operations.decline(recurring.memberOf(id), id, page(id).textHash(), Locale.KOREAN);

            // When
            agree(id);

            // Then
            assertThat(consent(id)).isEqualTo("2 9900>12900 CONSENTED");
            assertThatThrownBy(() -> recurring.operations.decline(recurring.memberOf(id), id, page(id).textHash(),
                    Locale.KOREAN)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                            "price-change-consented"));
        }

        @Test
        @DisplayName("적용일 30일 전보다 앞선 동의와, 화면이 표시한 내용과 다른 내용의 동의는 거부한다")
        void consent_tooEarlyOrStaleText_isRejected() {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-03-01", NoConsentAction.END);
            long member = recurring.memberOf(id);

            // When & Then: 적용일은 3월 1일이고 30일 전은 1월 30일이다
            recurring.moveTo("2026-01-29");
            assertThat(page(id).answerFrom()).isEqualTo(LocalDate.of(2026, 1, 30));
            assertThatThrownBy(() -> agree(id)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                    "price-change-early"));
            recurring.moveTo("2026-01-30");
            assertThatThrownBy(() -> recurring.operations.consent(member, id, "0".repeat(64), Locale.KOREAN))
                    .satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "notices-changed"));
            assertThat(consent(id)).isEqualTo("3 9900>12900 PENDING");
            agree(id);
            assertThat(consent(id)).isEqualTo("3 9900>12900 CONSENTED");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"PENDING", "TOO_EARLY", "OTHER_AMOUNT"})
        @DisplayName("코드가 잘못되어도 동의하지 않았거나, 동의가 30일보다 앞섰거나, 동의한 금액과 다른 회차 주문을 DB가 거부한다")
        void insertCycle_withoutValidConsent_isRejectedByDatabase(String flaw) {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", NoConsentAction.END);
            if (!flaw.equals("PENDING")) {
                CommerceFixtures.superuser()
                        .sql("UPDATE kasl.commerce_price_change_consent SET status = 'CONSENTED', message_key = 'k', text_hash = 'h',"
                                + " locale = 'ko', responded_at = CAST(:at AS timestamptz) WHERE subscription_id = :id")
                        .param("at",
                                flaw.equals("TOO_EARLY") ? "2026-01-01T23:59:59+09:00" : "2026-01-10T00:00:00+09:00")
                        .param("id", id)
                        .update();
            }

            // When & Then
            assertThatThrownBy(() -> insertCycle(id, flaw.equals("OTHER_AMOUNT") ? RAISED + 1 : RAISED))
                    .hasMessageContaining("구매자가 동의하지 않은 금액");
        }

        private void insertCycle(long id, long amountWon) {
            jdbcClient
                    .sql("""
                            INSERT INTO kasl.commerce_order (order_number, status, total_amount, locale, subscription_id, cycle_no,
                                placed_at, placed_by, buyer_email)
                            VALUES ('TEST-1', 'PENDING', :amount, 'ko', :id, 2, now(), 'system', 'buyer@example.org')
                            """)
                    .param("amount", amountWon)
                    .param("id", id)
                    .update();
        }

        @Test
        @DisplayName("회차를 만드는 트랜잭션이 끝나기 전에는 동의 행을 변경할 수 없고, 만든 회차의 금액은 그때의 동의와 같다")
        void insertCycle_concurrentConsentChange_waits() {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", NoConsentAction.END);
            recurring.moveTo("2026-01-20");
            agree(id);

            // When
            List<Object> outcomes = CommerceFixtures.race(recurring.payments.transaction(), () -> insertCycle(id,
                    RAISED), List.of(
                            () -> CommerceFixtures.superuser()
                                    .sql("UPDATE kasl.commerce_price_change_consent SET status = 'LAPSED' WHERE subscription_id = :id")
                                    .param("id", id)
                                    .update()));

            // Then
            assertThat(outcomes).singleElement()
                    .asString()
                    .contains("구매자가 동의한 기록은 변경할 수 없습니다");
            assertThat(recurring.cycles(id)).endsWith("2 PENDING 12900");
            assertThat(consent(id)).isEqualTo("2 9900>12900 CONSENTED");
        }

        @Test
        @DisplayName("결제 작업이 정기 결제를 처리하는 동안 도착한 동의는 기다렸다가, 이미 지난 변경이면 거부한다")
        void consent_whileCycleIsCreated_isNotAppliedLate() {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", NoConsentAction.KEEP_PRICE);
            recurring.notifyBefore("2026-02-01");
            long member = recurring.memberOf(id);
            String hash = page(id).textHash();
            recurring.moveTo("2026-02-01");

            // When
            List<Object> outcomes = CommerceFixtures.race(recurring.payments.transaction(), () -> {
                jdbcClient.sql("SELECT id FROM kasl.commerce_subscription WHERE id = :id FOR UPDATE")
                        .param("id", id)
                        .query(Long.class)
                        .single();
                insertCycle(id, RecurringSupport.PRICE);
            }, List.of(() -> recurring.operations.consent(member, id, hash, Locale.KOREAN)));

            // Then
            assertThat(outcomes).singleElement()
                    .isInstanceOf(NotFoundException.class);
            assertThat(consent(id)).isEqualTo("2 9900>12900 PENDING");
        }
    }

    @Nested
    @DisplayName("다시 등록이 필요한 동의 테스트")
    class ReenrollmentTest {

        private long announced() {
            recurring.provider.capabilities(PaymentCapability.INQUIRE_BY_ATTEMPT_REF,
                    PaymentCapability.ENROLLMENT_SHOWS_TERMS);
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", NoConsentAction.END);
            recurring.moveTo("2026-01-20");
            return id;
        }

        @Test
        @DisplayName("등록 창이 금액을 표시하는 업체이면 새 금액으로 다시 등록해야 동의가 끝나고, 새 결제 수단으로 결제한다")
        void consent_reenrolled_appliesNewPriceWithNewMethod() {
            // Given
            long id = announced();

            // When
            boolean required = page(id).paymentMethodRequired();
            PriceConsentResult result = agree(id);
            String base = RecurringSupport.base(Objects.requireNonNull(result.launchPath()));
            String whileOpen = consent(id);
            recurring.launch(base);
            recurring.comeBack(base);
            String finished = consent(id);
            recurring.chargeOn("2026-02-01");

            // Then
            assertThat(required).isTrue();
            assertThat(result.status()).isEqualTo(PriceConsentStatus.PENDING);
            assertThat(whileOpen).isEqualTo("2 9900>12900 PENDING");
            assertThat(finished).isEqualTo("2 9900>12900 CONSENTED");
            assertThat(recurring.provider.begunEnrollments()
                    .getLast()).endsWith(" 12900");
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 12900 PAID");
            recurring.awaitCredentials(recurring.view(id)
                    .firstOrderId(), "REVOKED", "ACTIVE");
        }

        @Test
        @DisplayName("다시 등록을 마치지 않으면 동의한 것이 아니므로 새 금액으로 결제하지 않는다")
        void runCharges_reenrollmentUnfinished_isNotConsent() {
            // Given
            long id = announced();
            recurring.launch(RecurringSupport.base(Objects.requireNonNull(agree(id).launchPath())));

            // When
            recurring.chargeOn("2026-02-01");

            // Then
            assertThat(recurring.state(id)).isEqualTo("ENDED NO_CONSENT 1 2026-01-31");
            assertThat(recurring.provider.calls("charge")).isEqualTo(1);
            assertThat(consent(id)).isEqualTo("2 9900>12900 LAPSED");
        }

        private @Nullable PaymentFailureCategory methodFailure(long id) {
            return recurring.operations.myDetail(recurring.memberOf(id), id, Locale.KOREAN)
                    .paymentMethodFailure();
        }

        @Test
        @DisplayName("동의하면서 다시 등록한 결제 수단이 거절되면 동의한 것이 아니고, 상세에 이유의 종류를 표시한다")
        void returned_rejected_isNotConsentAndShowsFailure() {
            // Given
            long id = announced();
            String base = RecurringSupport.base(Objects.requireNonNull(agree(id).launchPath()));

            // When
            recurring.comeBack(base, "failure", "REJECTED");

            // Then
            assertThat(consent(id)).isEqualTo("2 9900>12900 PENDING");
            assertThat(methodFailure(id)).isEqualTo(PaymentFailureCategory.REJECTED);
        }

        @Test
        @DisplayName("다시 등록하는 동안 동의하지 않는다고 응답을 변경하면, 앞서 연 등록 창을 나중에 마쳐도 동의로 처리하지 않는다")
        void returned_afterDecline_isNotConsent() {
            // Given
            long id = announced();
            String base = RecurringSupport.base(Objects.requireNonNull(agree(id).launchPath()));
            recurring.operations.decline(recurring.memberOf(id), id, page(id).textHash(), Locale.KOREAN);

            // When
            recurring.comeBack(base);

            // Then
            assertThat(consent(id)).isEqualTo("2 9900>12900 DECLINED");
            assertThat(methodFailure(id)).as("구매자가 응답을 변경해 닫은 등록의 실패")
                    .isNull();
            assertThat(recurring.credentials(recurring.view(id)
                    .firstOrderId())).containsExactly("ACTIVE", "FAILED");
        }
    }

    @Nested
    @DisplayName("할인·무료 기간의 종료 테스트")
    class IntroEndTest {

        private long introduced(long firstWon, NoConsentAction action) {
            return recurring.subscribe(recurring.place(CommerceFixtures.member("m" + System.nanoTime()), firstWon,
                    RecurringSupport.monthly()
                            .introCycles(2)
                            .whenIntroEndsWithoutConsent(action)
                            .build()));
        }

        @Test
        @DisplayName("무료 기간에는 0원 회차를 결제 없이 넘기고, 구매자가 정상 금액에 동의하면 그 회차부터 결제한다")
        void consent_freeTrial_chargesRegularPriceAfterIntro() {
            // Given
            long id = introduced(0, NoConsentAction.END);

            // When
            recurring.runChargesOn("2026-02-01");
            String free = recurring.state(id);
            recurring.moveTo("2026-02-10");
            agree(id);
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(free).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(recurring.cycles(id)).containsExactly("1 COMPLETED 0", "2 COMPLETED 0",
                    "3 CONFIRMED 9900 PAID");
            assertThat(recurring.view(id)
                    .amountWon()).isEqualTo(9_900);
        }

        @Test
        @DisplayName("무료 기간이 끝날 때까지 동의하지 않으면 한 번도 결제하지 않고 종료한다")
        void runCharges_freeTrialWithoutConsent_endsWithoutCharge() {
            // Given
            long id = introduced(0, NoConsentAction.END);
            recurring.runChargesOn("2026-02-01");

            // When
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(recurring.state(id)).isEqualTo("ENDED NO_CONSENT 2 2026-02-28");
            assertThat(recurring.provider.calls("charge")).isZero();
        }

        @Test
        @DisplayName("할인 기간이 끝나도 지금 금액을 유지하기로 약정했으면 동의하지 않은 구매자에게 할인한 금액으로 결제한다")
        void runCharges_discountKept_keepsDiscountedPrice() {
            // Given
            long id = introduced(5_000, NoConsentAction.KEEP_PRICE);
            recurring.chargeOn("2026-02-01");

            // When
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(recurring.cycles(id)).endsWith("3 CONFIRMED 5000 PAID");
        }
    }

    @Nested
    @DisplayName("announcePriceChange 테스트")
    class AnnounceTest {

        @Test
        @DisplayName("인하는 동의 없이 다음 회차부터 적용하고 구매자에게 알린다")
        void announce_decrease_appliesWithoutConsent() {
            // Given
            long id = recurring.subscribe();
            recurring.deliver();

            // When
            announce(id, 7_900, "2026-02-01", NoConsentAction.END);
            List<String> mails = recurring.deliveredSubjects();
            recurring.chargeOn("2026-02-01");

            // Then
            assertThat(mails).containsExactly("금액 인하 안내: 이용권");
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 7900 PAID");
        }

        /** 한 회차를 5,000원에 이용하고 정상 금액 9,900원에 동의했지만, 그 회차의 결제가 실패해 다시 시도하는 정기 결제. */
        private long retryingAtRegularPrice() {
            long id = recurring.subscribe(recurring.place(CommerceFixtures.member("m" + System.nanoTime()), 5_000,
                    RecurringSupport.monthly()
                            .introCycles(1)
                            .build()));
            recurring.moveTo("2026-01-10");
            agree(id);
            recurring.provider.declineCharges(true);
            recurring.chargeOn("2026-02-01");
            return id;
        }

        @ParameterizedTest(name = "{0}원, {1} → {2}")
        @CsvSource({"7900, END, 3 9900>7900 NOT_REQUIRED", "7900, KEEP_PRICE, 3 9900>7900 NOT_REQUIRED",
                "12900, END, 3 9900>12900 PENDING", "12900, KEEP_PRICE, 3 9900>12900 PENDING"})
        @DisplayName("다시 결제하는 동안 예고하면 결제하고 있는 회차의 금액과 비교해, 인하이면 동의를 요구하지 않는다")
        void announce_whileRetrying_comparesWithOpenCycle(long priceWon, NoConsentAction action, String expected) {
            // Given
            long id = retryingAtRegularPrice();

            // When
            announce(id, priceWon, "2026-03-01", action);
            String announced = consent(id);
            recurring.provider.declineCharges(false);
            recurring.runChargesOn("2026-02-02");
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(announced).isEqualTo("2 5000>9900 CONSENTED, " + expected);
            assertThat(recurring.cycles(id)).contains("2 COMPLETED 9900 FAILED,PAID");
            if (priceWon < RecurringSupport.PRICE) {
                assertThat(recurring.cycles(id)).endsWith("3 CONFIRMED 7900 PAID");
            } else if (action == NoConsentAction.KEEP_PRICE) {
                assertThat(recurring.cycles(id)).endsWith("3 CONFIRMED 9900 PAID");
            } else {
                assertThat(recurring.state(id)).startsWith("ENDED NO_CONSENT 2 ");
            }
        }

        @Test
        @DisplayName("다시 결제하는 동안 예고한 뒤 마지막 시도까지 실패하면, 예고는 적용하지 않고 닫는다")
        void announce_whileRetryingThenAllFail_isClosed() {
            // Given
            long id = retryingAtRegularPrice();
            announce(id, 12_900, "2026-03-01", NoConsentAction.KEEP_PRICE);

            // When
            recurring.runChargesOn("2026-02-02");
            recurring.runChargesOn("2026-02-03");
            recurring.runChargesOn("2026-02-04");

            // Then
            assertThat(recurring.state(id)).startsWith("ENDED PAYMENT_FAILED 1 ");
            assertThat(consent(id)).isEqualTo("2 5000>9900 CONSENTED, 3 9900>12900 LAPSED");
        }

        @Test
        @DisplayName("상품으로 지정하면 그 상품의 이용 중인 정기 결제만 대상이고, 종료했거나 해지를 예약했거나 금액이 같은 것은 제외한다")
        void announce_byItem_selectsRenewingOnly() {
            // Given
            long active = subscribeItem("plan-a");
            long other = subscribeItem("plan-b");
            long scheduled = subscribeItem("plan-a");
            recurring.subscriptions.cancel(scheduled, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));

            // When
            PriceChangeView change = recurring.subscriptions.announcePriceChange(PriceChange.forItem("plan-a", RAISED,
                    LocalDate.of(2026, 2, 1), NoConsentAction.END, "제공 비용 상승"));

            // Then
            assertThat(change.targetCount()).isEqualTo(1);
            assertThat(consent(active)).isEqualTo("2 9900>12900 PENDING");
            assertThatThrownBy(() -> announce(scheduled, RAISED, "2026-02-01", NoConsentAction.END)).satisfies(
                    thrown -> PaymentTestSupport.assertCode(thrown, "price-change-no-target"));
            assertThatThrownBy(() -> announce(other, RecurringSupport.PRICE, "2026-02-01", NoConsentAction.END))
                    .satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "price-change-no-target"));
        }

        @Test
        @DisplayName("미리 보기의 대상, 이유마다 제외하는 수, 동의 요청, 다음 회차로 옮기는 건수와 적용일이 이어서 예고한 결과와 같고, 미리 보기는 아무것도 남기지 않는다")
        void previewPriceChange_mixedTargets_matchesAnnouncementAndWritesNothing() {
            // Given: 인상 2건(적용일이 다르다), 인하 1건, 같은 금액 1건, 해지 예약 1건, 종료 1건
            long late = subscribeItem("plan-a");
            long lowered = subscribeItem("plan-a", 15_000);
            long same = subscribeItem("plan-a", RAISED);
            long scheduled = subscribeItem("plan-a");
            recurring.subscriptions.cancel(scheduled, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));
            long ended = subscribeItem("plan-a");
            recurring.subscriptions.cancel(ended, CancellationRequest.byBuyer(CancellationChoice.IMMEDIATE_REFUND));
            recurring.moveTo("2026-01-10");
            long inTime = subscribeItem("plan-a");
            recurring.moveTo("2026-01-26");
            LocalDate from = LocalDate.of(2026, 2, 1);
            String before = stored();

            // When
            PriceChangePreview preview = recurring.operations.previewPriceChange(new PriceChangePreviewRequest(null,
                    "plan-a", RAISED, from, NoConsentAction.END, "제공 비용 상승"));
            String after = stored();
            PriceChangePreview byIds = recurring.operations.previewPriceChange(new PriceChangePreviewRequest(List.of(
                    late, lowered, same, scheduled, ended, inTime), null, RAISED, from, NoConsentAction.END,
                    "제공 비용 상승"));
            AdminPriceChange made = recurring.operations.announce(new PriceChangeCreateRequest(null, "plan-a", RAISED,
                    from, NoConsentAction.END, "제공 비용 상승", preview.targets()));

            // Then
            List<PriceChangePreviewGroup> groups = List.of(
                    new PriceChangePreviewGroup("이용권", 9_900, 2, LocalDate.of(2026, 2, 10), LocalDate.of(2026, 3, 1)),
                    new PriceChangePreviewGroup("이용권", 15_000, 1, from, from));
            // 상품으로 지정하면 예전에 종료된 정기 결제는 제외하는 수에 포함하지 않는다
            assertThat(preview).isEqualTo(new PriceChangePreview(3, 0, 1, 1, 2, 1, groups));
            assertThat(byIds).isEqualTo(new PriceChangePreview(3, 1, 1, 1, 2, 1, groups));
            assertThat(after).isEqualTo(before);
            assertThat(made.targets()).isEqualTo(preview.targets());
            assertThat(made.pending()).isEqualTo(preview.consentRequired());
            assertThat(applied(made.id())).isEqualTo(preview.groups());
            assertThat(consent(late)).isEqualTo("3 9900>12900 PENDING");
            assertThat(consent(lowered)).isEqualTo("2 15000>12900 NOT_REQUIRED");
            assertThat(consent(inTime)).isEqualTo("2 9900>12900 PENDING");
        }

        /** 예고로 실제로 저장된 대상. 미리 보기와 같은 단위로 묶는다. */
        private List<PriceChangePreviewGroup> applied(long changeId) {
            return jdbcClient.sql("""
                    SELECT old_amount, count(*) AS targets, min(applies_on) AS first_on, max(applies_on) AS last_on
                      FROM kasl.commerce_price_change_consent WHERE price_change_id = :id
                     GROUP BY old_amount ORDER BY old_amount
                    """)
                    .param("id", changeId)
                    .query((result, row) -> new PriceChangePreviewGroup("이용권", result.getLong("old_amount"), result
                            .getInt("targets"), result.getObject("first_on", LocalDate.class),
                            result.getObject(
                                    "last_on", LocalDate.class)))
                    .list();
        }

        /** 예고, 동의, 발송함, 감사 로그의 건수. */
        private String stored() {
            return CommerceFixtures.superuser()
                    .sql("""
                            SELECT concat_ws(' ', (SELECT count(*) FROM kasl.commerce_price_change),
                                   (SELECT count(*) FROM kasl.commerce_price_change_consent),
                                   (SELECT count(*) FROM kasl.mail_outbox), (SELECT count(*) FROM kasl_audit.audit_log))
                            """)
                    .query(String.class)
                    .single();
        }

        private long subscribeItem(String reference) {
            return subscribeItem(reference, RecurringSupport.PRICE);
        }

        private long subscribeItem(String reference, long priceWon) {
            long member = CommerceFixtures.member("m" + System.nanoTime());
            return recurring.subscribe(context.getBean(Orders.class)
                    .place(OrderRequest.builder(Buyer.member(member, "buyer@example.com"))
                            .line(OrderLine.builder(SalesKind.SERVICE, "이용권",
                                    priceWon, 1)
                                    .siteItemReference(reference)
                                    .build())
                            .recurring(RecurringTerms.builder(CycleUnit.MONTH, 1, priceWon)
                                    .build())
                            .build()));
        }

        @Test
        @DisplayName("응답을 기다리는 변경이 있으면 새 변경은 그 다음 회차부터이고, 앞선 변경이 처리되면 변경 전 금액을 다시 맞춘다")
        void announce_whilePending_appliesAfterAndRebases() {
            // Given
            long id = recurring.subscribe();
            announce(id, RAISED, "2026-02-01", NoConsentAction.KEEP_PRICE);
            announce(id, 11_900, "2026-02-01", NoConsentAction.END);
            String before = consent(id);
            recurring.moveTo("2026-01-20");
            agree(id);

            // When
            recurring.chargeOn("2026-02-01");
            String after = consent(id);
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(before).isEqualTo("2 9900>12900 PENDING, 3 9900>11900 PENDING");
            assertThat(after).isEqualTo("2 9900>12900 CONSENTED, 3 12900>11900 NOT_REQUIRED");
            assertThat(recurring.cycles(id)).endsWith("3 CONFIRMED 11900 PAID");
        }
    }
}
