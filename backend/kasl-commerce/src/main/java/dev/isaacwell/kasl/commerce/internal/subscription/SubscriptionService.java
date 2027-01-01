package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.CancellationQuote;
import dev.isaacwell.kasl.commerce.CancellationRequest;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.PriceChange;
import dev.isaacwell.kasl.commerce.PriceChangeView;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.SubscriptionView;
import dev.isaacwell.kasl.commerce.Subscriptions;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.RecurringRefundSettings;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminPriceConsent;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionDetail;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.CancellationOption;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.CancellationPage;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.DateAdvanceRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MyPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MySubscriptionDetail;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MySubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangeCreateRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreview;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreviewRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentResult;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheck;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckDecision;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreHold;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReleaseRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReview;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewReason;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SellerCancelRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionCancelRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionFilter;
import dev.isaacwell.kasl.commerce.internal.SubscriptionOperations;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** 사이트의 코드와 화면이 사용하는 정기 결제의 조회와 처리. */
class SubscriptionService implements Subscriptions, SubscriptionOperations {

    private final SubscriptionStore store;

    private final SubscriptionQueries queries;

    private final CredentialStore credentials;

    private final PriceConsentStore consents;

    private final PriceChanges changes;

    private final SubscriptionEnding ending;

    private final SubscriptionCycles cycles;

    private final CycleProbe probe;

    private final RestoreGuard guard;

    private final SubscriptionNotices notices;

    private final DateAdvance dates;

    private final Enrollments enrollments;

    private final RecurringRefundSettings settings;

    private final OrderActors actors;

    private final boolean developmentActions;

    private final Clock clock;

    SubscriptionService(SubscriptionStore store, SubscriptionQueries queries, CredentialStore credentials,
            PriceConsentStore consents, PriceChanges changes, SubscriptionEnding ending, SubscriptionCycles cycles,
            CycleProbe probe, RestoreGuard guard, SubscriptionNotices notices, DateAdvance dates,
            Enrollments enrollments,
            RecurringRefundSettings settings, OrderActors actors,
            boolean developmentActions, Clock clock) {
        this.store = store;
        this.queries = queries;
        this.credentials = credentials;
        this.consents = consents;
        this.changes = changes;
        this.ending = ending;
        this.cycles = cycles;
        this.probe = probe;
        this.guard = guard;
        this.notices = notices;
        this.dates = dates;
        this.enrollments = enrollments;
        this.settings = settings;
        this.actors = actors;
        this.developmentActions = developmentActions;
        this.clock = clock;
    }

    @Override
    public Optional<SubscriptionView> find(long subscriptionId) {
        return store.find(subscriptionId)
                .map(found -> found);
    }

    @Override
    public Optional<SubscriptionView> findByFirstOrder(long orderId) {
        return store.findByFirstOrder(orderId)
                .map(found -> found);
    }

    @Override
    public List<? extends SubscriptionView> findByMember(long memberId) {
        return store.ofMember(memberId);
    }

    /** 방법마다의 결과. */
    private record Quote(long subscriptionId, List<QuoteOption> options) implements CancellationQuote {
    }

    private record QuoteOption(CancellationChoice choice, LocalDate endsOn,
            @Nullable UsageRefund refund) implements CancellationQuote.Option {

        @Override
        public long refundWon() {
            return refund == null ? 0 : refund.refundWon();
        }

        @Override
        public Optional<UsageRefund> calculation() {
            return Optional.ofNullable(refund);
        }

        CancellationOption toDto() {
            return new CancellationOption(choice, endsOn, refundWon(), refund == null ? null : refund.toDto());
        }
    }

    @Override
    public CancellationQuote quote(long subscriptionId) {
        StoredSubscription subscription = store.require(subscriptionId);
        if (subscription.ended()) {
            throw CommerceErrors.conflict("subscription-ended");
        }
        return new Quote(subscriptionId, options(subscription));
    }

    private List<QuoteOption> options(StoredSubscription subscription) {
        if (subscription.ended()) {
            return List.of();
        }
        LocalDate today = KstTime.today(clock);
        return ending.choices()
                .stream()
                .filter(choice -> choice != subscription.cancelChoiceOrNull())
                .map(choice -> choice == CancellationChoice.PERIOD_END
                        ? new QuoteOption(choice, latest(today, subscription.currentPeriodEnd()), null)
                        : new QuoteOption(choice, today, ending.refund(subscription, today)))
                .toList();
    }

    private static LocalDate latest(LocalDate today, LocalDate periodEnd) {
        return periodEnd.isBefore(today) ? today : periodEnd;
    }

    @Override
    public SubscriptionView cancel(long subscriptionId, CancellationRequest request) {
        store.require(subscriptionId);
        ending.cancel(subscriptionId, null, request.choice(), request
                .requestedBy() == CancellationRequest.RequestedBy.SELLER, request.reason(), actors.current(), null);
        return store.require(subscriptionId);
    }

    /** 예고와 동의 현황. */
    private record Change(long id, long newPriceWon, LocalDate effectiveOn, NoConsentAction withoutConsent,
            Instant announcedAt, int targetCount, int consentedCount, int declinedCount) implements PriceChangeView {
    }

    @Override
    public PriceChangeView announcePriceChange(PriceChange change) {
        AdminPriceChange made = changes.announce(change, null);
        return new Change(made.id(), made.newPriceWon(), made.effectiveOn(), made.withoutConsent(), made
                .announcedAt(), made.targets(), made.consented(), made.declined());
    }

    @Override
    public List<MySubscriptionSummary> mine(long memberId) {
        return store.ofMember(memberId)
                .reversed()
                .stream()
                .map(this::summary)
                .toList();
    }

    private MySubscriptionSummary summary(StoredSubscription subscription) {
        boolean requested = changes.upcoming(subscription)
                .filter(changes::answerable)
                .isPresent();
        NextPayment next = notices.nextPayment(subscription);
        return new MySubscriptionSummary(subscription.id(), subscription.status(), subscription.name(), subscription
                .amountWon(), subscription.cycleUnit(), subscription.cycleCount(), subscription.currentPeriodStart(),
                subscription.currentPeriodEnd(), next == null ? null : next.on(),
                next == null ? null : next.amountWon(), subscription.endedAtOrNull(),
                subscription.endReasonOrNull(), requested);
    }

    @Override
    public MySubscriptionDetail myDetail(long memberId, long subscriptionId, Locale locale) {
        StoredSubscription subscription = store.requireOwn(subscriptionId, memberId);
        return new MySubscriptionDetail(summary(subscription), notices.method(subscription), subscription
                .nextRetryOn(), subscription.cancelChoiceOrNull(), subscription.cancelRequestedAt(),
                queries.cycles(
                        subscriptionId),
                changes.upcoming(subscription)
                        .map(change -> changes.toDto(subscription, change, locale))
                        .orElse(null),
                subscription.renewing()
                        ? credentials.lastReplacementFailure(subscriptionId)
                                .orElse(null)
                        : null);
    }

    @Override
    public CancellationPage cancellation(long memberId, long subscriptionId) {
        StoredSubscription subscription = store.requireOwn(subscriptionId, memberId);
        if (subscription.ended()) {
            throw CommerceErrors.conflict("subscription-ended");
        }
        return page(subscription);
    }

    private CancellationPage page(StoredSubscription subscription) {
        return new CancellationPage(subscription.id(), options(subscription).stream()
                .map(QuoteOption::toDto)
                .toList(), settings.decided());
    }

    @Override
    public MySubscriptionDetail cancel(long memberId, long subscriptionId, SubscriptionCancelRequest request,
            Locale locale) {
        ending.cancel(subscriptionId, memberId, request.choice(), false, null, OrderActors.member(memberId), request
                .refundWon());
        return myDetail(memberId, subscriptionId, locale);
    }

    @Override
    public MySubscriptionDetail undoCancel(long memberId, long subscriptionId, Locale locale) {
        ending.undo(subscriptionId, memberId);
        return myDetail(memberId, subscriptionId, locale);
    }

    @Override
    public String changePaymentMethod(long memberId, long subscriptionId, Locale locale) {
        StoredSubscription subscription = store.requireOwn(subscriptionId, memberId);
        if (!subscription.renewing()) {
            throw CommerceErrors.conflict("payment-method-not-used");
        }
        return enrollments.begin(subscription.firstOrderId(), subscriptionId)
                .path();
    }

    @Override
    public MyPriceChange priceChange(long memberId, long subscriptionId, Locale locale) {
        StoredSubscription subscription = store.requireOwn(subscriptionId, memberId);
        return changes.upcoming(subscription)
                .map(change -> changes.toDto(subscription, change, locale))
                .orElseThrow(NotFoundException::new);
    }

    @Override
    public PriceConsentResult consent(long memberId, long subscriptionId, String textHash, Locale locale) {
        return changes.answer(memberId, subscriptionId, textHash, locale, true);
    }

    @Override
    public PriceConsentResult decline(long memberId, long subscriptionId, String textHash, Locale locale) {
        return changes.answer(memberId, subscriptionId, textHash, locale, false);
    }

    @Override
    public PageResponse<AdminSubscriptionSummary> list(SubscriptionFilter filter, @Nullable String query,
            PageRequestParams page) {
        return queries.list(filter, query, page);
    }

    @Override
    public AdminSubscriptionDetail get(long subscriptionId) {
        StoredSubscription subscription = store.require(subscriptionId);
        Map<Long, Instant> failures = notices.consentRequestFailures(subscriptionId);
        List<AdminPriceConsent> answers = consents.all(subscriptionId)
                .stream()
                .map(change -> new AdminPriceConsent(change.priceChangeId(), change.introEnded(), change.newWon(),
                        change.appliesCycleNo(), change.appliesOn(), change.postponedFrom(), change.status(),
                        change.respondedAt(), failures.get(change.id())))
                .toList();
        return new AdminSubscriptionDetail(queries.summary(subscriptionId), subscription.memberIdOrNull(), subscription
                .regularWon(), subscription.introCycles(), subscription.introNoConsent(),
                subscription
                        .cancelChoiceOrNull(),
                subscription.cancelRequestedAt(), subscription.cancelRequestedBy(), subscription.cancelReason(),
                notices.method(subscription), credentials.revokeFailed(subscriptionId), queries.cycles(subscriptionId),
                answers, page(subscription), developmentActions, subscription.restoration()
                        .inquiryFailedAt(),
                restoreReview(subscription), refundCheck(subscription));
    }

    private static @Nullable RestoreReview restoreReview(StoredSubscription subscription) {
        StoredSubscription.Restoration restoration = subscription.restoration();
        RestoreReviewReason reason = restoration.review();
        Integer cycleNo = restoration.reviewCycleNo();
        String json = restoration.reviewFound();
        if (reason == null || cycleNo == null || json == null) {
            return null;
        }
        FoundPayments found = FoundPayments.parse(json);
        return new RestoreReview(reason, cycleNo, found.expectedWon(), found.payments(), subscription.ended()
                || reason != RestoreReviewReason.ATTEMPTS_EXHAUSTED);
    }

    private @Nullable RefundCheck refundCheck(StoredSubscription subscription) {
        StoredSubscription.Restoration restoration = subscription.restoration();
        Instant since = restoration.refundCheckSince();
        Instant endedAt = subscription.endedAtOrNull();
        if (since == null || endedAt == null) {
            return null;
        }
        long orderId = store.orderOfCycle(subscription.id(), subscription.currentCycleNo())
                .orElseThrow();
        long refundWon = restoration.refundCheckedAt() == null
                ? ending.refund(subscription, KstTime.toDate(endedAt))
                        .refundWon()
                : 0;
        String found = restoration.refundCheckFound();
        return new RefundCheck(since, orderId, store.orderNumber(orderId), refundWon, found == null
                ? List.of()
                : FoundPayments.parse(found)
                        .payments(),
                restoration.refundCheckedAt(),
                restoration.refundCheckedBy(), restoration.refundCheckDecision());
    }

    @Override
    public RestoreHold restoreHold() {
        RestoreGuard.Status status = guard.status();
        SubscriptionStore.RestoreCounts counts = store.restoreCounts(KstTime.today(clock));
        return new RestoreHold(status.held(), status.source(), status.detectedAt(), status.logUntil(), status
                .adopted(), counts.reviews(), status.held() ? counts.waiting() : 0, counts.refundChecks(),
                counts.unappliedRefunds(), counts
                        .matchedRefunds(),
                status.releasedAt(), status.releasedBy());
    }

    @Override
    public RestoreHold releaseRestoreHold(RestoreReleaseRequest request) {
        RestoreHold shown = restoreHold();
        guard.release(request.detectedAt(), actors.current(), Map.of("adopted", shown.adopted(), "reviews", shown
                .reviews(), "waiting", shown.waiting(), "refundChecks", shown.refundChecks()));
        return restoreHold();
    }

    @Override
    public AdminSubscriptionDetail clearRestoreReview(long subscriptionId) {
        probe.clear(subscriptionId);
        return get(subscriptionId);
    }

    @Override
    public AdminSubscriptionDetail checkRefund(long subscriptionId, RefundCheckRequest request) {
        ending.checkRefund(subscriptionId, request.decision() == RefundCheckDecision.REQUESTED
                ? request.refundWon()
                : null, actors.current());
        return get(subscriptionId);
    }

    @Override
    public AdminSubscriptionDetail cancelBySeller(long subscriptionId, SellerCancelRequest request) {
        CancellationRequest cancellation = CancellationRequest.bySeller(request.reason());
        ending.cancel(subscriptionId, null, cancellation.choice(), true, cancellation.reason(), actors.current(),
                request
                        .refundWon());
        return get(subscriptionId);
    }

    @Override
    public PageResponse<AdminPriceChange> priceChanges(PageRequestParams page) {
        return PageResponse.of(consents.changes(page.size(), page.offset()), page, consents.countChanges());
    }

    @Override
    public PriceChangePreview previewPriceChange(PriceChangePreviewRequest request) {
        return changes.preview(priceChange(request));
    }

    @Override
    public AdminPriceChange announce(PriceChangeCreateRequest request) {
        return changes.announce(priceChange(request.content()), request.expectedTargets());
    }

    private static PriceChange priceChange(PriceChangePreviewRequest request) {
        String item = request.siteItemReference();
        List<Long> ids = request.subscriptionIds();
        return item != null && !item.isBlank()
                ? PriceChange.forItem(item, request.newPriceWon(), request.effectiveOn(), request.withoutConsent(),
                        request.reason())
                : PriceChange.forSubscriptions(ids == null ? List.of() : ids, request.newPriceWon(), request
                        .effectiveOn(), request.withoutConsent(), request.reason());
    }

    @Override
    public LocalDate nextChargeIfStartedToday(RecurringTerms terms) {
        return CyclePeriods.starting(KstTime.today(clock), terms)
                .startOf(2);
    }

    @Override
    public @Nullable LocalDate regularChargeIfStartedToday(RecurringTerms terms) {
        return CyclePeriods.regularChargeOn(KstTime.today(clock), terms);
    }

    @Override
    public List<CancellationChoice> cancellationChoices() {
        return ending.choices();
    }

    @Override
    public boolean developmentActions() {
        return developmentActions;
    }

    @Override
    public AdminSubscriptionDetail chargeNow(long subscriptionId) {
        store.require(subscriptionId);
        cycles.charge(subscriptionId, true);
        return get(subscriptionId);
    }

    @Override
    public AdminSubscriptionDetail sendNoticesNow(long subscriptionId) {
        store.require(subscriptionId);
        notices.sendNow(subscriptionId);
        return get(subscriptionId);
    }

    @Override
    public AdminSubscriptionDetail advanceDates(long subscriptionId, DateAdvanceRequest request) {
        store.require(subscriptionId);
        dates.advance(subscriptionId, request.days());
        return get(subscriptionId);
    }
}
