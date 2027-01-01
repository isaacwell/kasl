package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.PriceChange;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MyPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreview;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreviewGroup;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentResult;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 금액 변경의 예고와 구매자의 동의. 대상이 많을 수 있어 정기 결제의 처리를 잠그지 않고 행만 번호의 순서로 잠근다. 회차를 만드는 트랜잭션도 이 행을 잠그므로 동의와 결제의 순서가 정해진다.
 */
class PriceChanges {

    /** 적용 시작일로 지정할 수 있는 가장 먼 날. 연도를 잘못 입력한 예고를 거부한다. */
    private static final int MAX_YEARS = 5;

    private final SubscriptionStore store;

    private final PriceConsentStore consents;

    private final CredentialStore credentials;

    private final ConsentTiming timing;

    private final SubscriptionNotices notices;

    private final SubscriptionTexts texts;

    private final RecurringProviders providers;

    private final Enrollments enrollments;

    private final SubscriptionCycles cycles;

    private final PaymentTasks tasks;

    private final OrderActors actors;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final TransactionTemplate readOnly;

    private final Clock clock;

    PriceChanges(SubscriptionStore store, PriceConsentStore consents, CredentialStore credentials,
            ConsentTiming timing, SubscriptionNotices notices, SubscriptionTexts texts, RecurringProviders providers,
            Enrollments enrollments, SubscriptionCycles cycles, PaymentTasks tasks, OrderActors actors,
            CommerceReplay replay, AuditLog auditLog, TransactionTemplate transaction, TransactionTemplate readOnly,
            Clock clock) {
        this.store = store;
        this.consents = consents;
        this.credentials = credentials;
        this.timing = timing;
        this.notices = notices;
        this.texts = texts;
        this.providers = providers;
        this.enrollments = enrollments;
        this.cycles = cycles;
        this.tasks = tasks;
        this.actors = actors;
        this.replay = replay;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.readOnly = readOnly;
        this.clock = clock;
    }

    /**
     * 예고한다. 앞으로도 결제하는 정기 결제에만 적용하고, 금액이 달라지지 않는 것은 제외한다.
     *
     * @param expectedTargets
     *            미리 보기에서 확인한 대상의 수. 실제와 다르면 예고하지 않는다. 확인하지 않았으면 {@code null}
     */
    AdminPriceChange announce(PriceChange change, @Nullable Integer expectedTargets) {
        requireAcceptable(change);
        return Objects.requireNonNull(transaction.execute(status -> {
            long id = consents.insertChange(false, change.newPriceWon(), change.effectiveOn(), change.withoutConsent(),
                    change.siteItemReference(), change.reason(), actors.current(), clock.instant());
            int targets = 0;
            for (long subscriptionId : targets(change)) {
                if (apply(id, subscriptionId, change)) {
                    targets++;
                }
            }
            requireTarget(targets);
            if (expectedTargets != null && expectedTargets != targets) {
                throw CommerceErrors.priceChangeTargetsChanged(targets);
            }
            auditLog.record(AuditEntry.builder(SubscriptionAuditAction.PRICE_ANNOUNCE)
                    .target(SubscriptionAuditAction.PRICE_CHANGE, id)
                    .detail("newPriceWon", change.newPriceWon())
                    .detail("effectiveOn", change.effectiveOn()
                            .toString())
                    .detail("withoutConsent", change.withoutConsent()
                            .name())
                    .detail("targets", targets)
                    .detail("reason", change.reason())
                    .build());
            return consents.requireChange(id);
        }));
    }

    /** 예고하면 적용되는 대상. 대상과 건수를 같은 시점의 값으로 계산하며, 읽기 전용 트랜잭션이라 저장하거나 발송할 수 없다. */
    PriceChangePreview preview(PriceChange change) {
        requireAcceptable(change);
        return Objects.requireNonNull(readOnly.execute(status -> {
            List<StoredSubscription> chosen = targets(change).stream()
                    .map(store::require)
                    .toList();
            List<Planned> planned = chosen.stream()
                    .map(subscription -> plan(subscription, change))
                    .flatMap(Optional::stream)
                    .toList();
            requireTarget(planned.size());
            String item = change.siteItemReference();
            int scheduled = item == null
                    ? count(chosen, subscription -> subscription.status() == SubscriptionStatus.CANCEL_SCHEDULED)
                    : store.countScheduledOfItem(item);
            return new PriceChangePreview(planned.size(), count(chosen, subscription -> subscription
                    .status() == SubscriptionStatus.ENDED), scheduled, count(chosen,
                            StoredSubscription::renewing) - planned.size(),
                    count(planned, Planned::increase),
                    count(planned, Planned::postponed), groups(planned));
        }));
    }

    private static <T> int count(List<T> items, Predicate<T> condition) {
        return Math.toIntExact(items.stream()
                .filter(condition)
                .count());
    }

    /** 상품의 이름과 종전 금액의 순서다. */
    private static List<PriceChangePreviewGroup> groups(List<Planned> planned) {
        Map<GroupKey, List<LocalDate>> dates = planned.stream()
                .collect(Collectors.groupingBy(
                        target -> new GroupKey(target.name(), target.oldWon()), () -> new TreeMap<>(
                                Comparator.comparing(GroupKey::name)
                                        .thenComparingLong(GroupKey::oldWon)),
                        Collectors.mapping(Planned::appliesOn, Collectors.toList())));
        return dates.entrySet()
                .stream()
                .map(group -> new PriceChangePreviewGroup(group.getKey()
                        .name(),
                        group.getKey()
                                .oldWon(),
                        group.getValue()
                                .size(),
                        Collections.min(group.getValue()), Collections.max(group.getValue())))
                .toList();
    }

    private record GroupKey(String name, long oldWon) {
    }

    private void requireAcceptable(PriceChange change) {
        LocalDate today = KstTime.today(clock);
        if (change.effectiveOn()
                .isBefore(today)
                || change.effectiveOn()
                        .isAfter(today.plusYears(MAX_YEARS))) {
            throw InvalidInputException.of("effectiveOn", "kasl.commerce.error.price-change-date", MAX_YEARS);
        }
        providers.requireChargeable(change.newPriceWon());
    }

    private static void requireTarget(int targets) {
        if (targets == 0) {
            throw CommerceErrors.conflict("price-change-no-target");
        }
    }

    private List<Long> targets(PriceChange change) {
        String item = change.siteItemReference();
        return item != null
                ? store.renewingOfItem(item)
                : change.subscriptionIds()
                        .stream()
                        .distinct()
                        .sorted()
                        .toList();
    }

    private boolean apply(long changeId, long subscriptionId, PriceChange change) {
        StoredSubscription subscription = store.lockRow(subscriptionId);
        Planned planned = plan(subscription, change).orElse(null);
        if (planned == null) {
            return false;
        }
        consents.insertConsent(changeId, subscriptionId, planned.cycleNo(), planned.appliesOn(), planned.oldWon());
        PriceConsent added = consents.ofCycle(subscriptionId, planned.cycleNo())
                .orElseThrow();
        if (added.status() == PriceConsentStatus.NOT_REQUIRED) {
            notices.priceLowered(subscription, added);
        }
        return true;
    }

    /**
     * 정기 결제 하나에 적용할 내용.
     *
     * @param oldWon
     *            새 금액을 적용하기 바로 앞의 금액
     * @param postponed
     *            구매자가 응답할 시간이 모자라 뒤의 회차부터 적용하는지
     */
    private record Planned(String name, long oldWon, int cycleNo, LocalDate appliesOn, boolean increase,
            boolean postponed) {
    }

    /** 적용할 회차와 금액을 정한다. 적용하지 않는 정기 결제이면 비어 있다. 미리 보기와 예고가 함께 사용한다. */
    private Optional<Planned> plan(StoredSubscription subscription, PriceChange change) {
        if (!subscription.renewing()) {
            return Optional.empty();
        }
        long subscriptionId = subscription.id();
        int from = firstOpenCycle(subscription);
        List<PriceConsent> waiting = consents.after(subscriptionId, from - 1);
        // 다음 회차의 주문을 이미 만들었으면 그 주문의 금액이 이 변경의 바로 앞 금액이다
        long before = store.amountOfCycle(subscriptionId, subscription.currentCycleNo() + 1)
                .orElse(subscription.amountWon());
        if (!waiting.isEmpty()) {
            // 먼저 적용할 변경이 있으면 그 다음 회차부터다. 이미 동의를 요청한 변경을 다른 내용으로 대신하지 않는다
            from = waiting.getLast()
                    .appliesCycleNo() + 1;
            before = waiting.getLast()
                    .expectedWon();
        }
        if (before == change.newPriceWon()) {
            return Optional.empty();
        }
        boolean increase = change.newPriceWon() > before;
        CyclePeriods periods = subscription.periods();
        LocalDate earliest = KstTime.today(clock)
                .plusDays(ConsentTiming.RESPONSE_DAYS);
        // 인상은 구매자가 응답할 시간이 있는 회차부터 적용한다
        int requested = periods.firstCycleFrom(from, change.effectiveOn());
        int cycleNo = increase ? periods.firstCycleFrom(requested, earliest) : requested;
        return Optional.of(new Planned(subscription.name(), before, cycleNo, periods.startOf(cycleNo), increase,
                cycleNo > requested));
    }

    /** 아직 주문을 만들지 않은 첫 회차. */
    private int firstOpenCycle(StoredSubscription subscription) {
        int next = subscription.currentCycleNo() + 1;
        return store.orderOfCycle(subscription.id(), next)
                .isPresent() ? next + 1 : next;
    }

    /** 구매자에게 표시할 다음 금액 변경. 앞선 변경이 처리되기 전에는 뒤의 변경에 응답할 수 없으므로 첫 번째만 표시한다. */
    Optional<PriceConsent> upcoming(StoredSubscription subscription) {
        if (!subscription.renewing()) {
            return Optional.empty();
        }
        return consents.after(subscription.id(), firstOpenCycle(subscription) - 1)
                .stream()
                .findFirst()
                .filter(change -> change.awaiting() || change.status() == PriceConsentStatus.CONSENTED);
    }

    /** 지금 응답할 수 있는 변경인지. */
    boolean answerable(PriceConsent change) {
        return change.awaiting() && !change.answerFrom()
                .isAfter(KstTime.today(clock));
    }

    /** 결제 수단을 다시 등록해야 동의가 끝나는지. 처음 약정한 기간이 끝나는 변경은 등록할 때 이미 정상 금액을 표시했으므로 다시 등록하지 않는다. */
    boolean enrollmentRequired(PriceConsent change) {
        return !change.introEnded() && providers.enrollmentShowsTerms();
    }

    MyPriceChange toDto(StoredSubscription subscription, PriceConsent change, Locale locale) {
        ConsentText text = text(subscription, change, locale);
        return new MyPriceChange(change.id(), change.introEnded(), change.oldWon(), change.newWon(), change
                .appliesOn(), change.withoutConsent(), notices.method(subscription), enrollmentRequired(change),
                change
                        .status(),
                change.answerFrom(), change.awaiting() ? timing.lastDay(change) : null, answerable(change), text.text(),
                text.hash());
    }

    private ConsentText text(StoredSubscription subscription, PriceConsent change, Locale locale) {
        LocalDate today = KstTime.today(clock);
        // 결제 예정일이 지났으면 동의한 날에 바로 결제한다
        return texts.consent(change, change.appliesOn()
                .isBefore(today) ? today : change.appliesOn(), timing.lastDay(change), notices.method(subscription),
                locale);
    }

    PriceConsentResult answer(long memberId, long subscriptionId, String textHash, Locale locale, boolean agreed) {
        return Objects.requireNonNull(transaction.execute(status -> {
            store.requireOwn(subscriptionId, memberId);
            StoredSubscription subscription = store.lockRow(subscriptionId);
            PriceConsent change = upcoming(subscription).orElseThrow(NotFoundException::new);
            if (change.status() == PriceConsentStatus.CONSENTED) {
                throw CommerceErrors.conflict("price-change-consented");
            }
            if (!answerable(change)) {
                throw CommerceErrors.conflict("price-change-early", KstTime.formatDate(change
                        .answerFrom(), locale));
            }
            ConsentText text = text(subscription, change, locale);
            if (!text.hash()
                    .equals(textHash)) {
                throw CommerceErrors.coded(CommerceErrors.NOTICES_CHANGED, "notices-changed");
            }
            closeEnrollment(change);
            LocalDate chargeOn = subscription.nextChargeOnOrNull();
            if (chargeOn != null && !chargeOn.isAfter(KstTime.today(clock))) {
                // 결제 예정일이 지나 응답을 기다리고 있었다
                tasks.afterCommit(() -> cycles.charge(subscriptionId, false));
            }
            return agreed
                    ? agree(subscription, change, text, locale)
                    : decline(subscription, change, text, locale);
        }));
    }

    /** 앞서 시작한 다시 등록을 닫는다. 그 등록을 나중에 마쳐도 지금의 응답을 변경하지 않는다. */
    private void closeEnrollment(PriceConsent change) {
        Long started = change.credentialId();
        if (started != null) {
            credentials.markFailed(started, PaymentFailureCategory.OTHER, CredentialStore.REPLACED, null);
        }
    }

    private PriceConsentResult agree(StoredSubscription subscription, PriceConsent change, ConsentText text,
            Locale locale) {
        if (enrollmentRequired(change)) {
            Enrollments.Started started = enrollments
                    .begin(subscription.firstOrderId(), subscription.id());
            consents.recordEvidence(change.id(), text, locale, started.credentialId());
            return new PriceConsentResult(PriceConsentStatus.PENDING, started.path());
        }
        Instant now = clock.instant();
        consents.recordEvidence(change.id(), text, locale, null);
        consents.markConsented(change.id(), now);
        auditLog.record(answered(subscription, change, PriceConsentStatus.CONSENTED));
        return new PriceConsentResult(PriceConsentStatus.CONSENTED, null);
    }

    private PriceConsentResult decline(StoredSubscription subscription, PriceConsent change, ConsentText text,
            Locale locale) {
        Instant now = clock.instant();
        consents.markDeclined(change.id(), text.messageKey(), text.hash(), locale.toLanguageTag(), now);
        replay.declined(change.id(), Map.of("orderNumber", subscription.firstOrderNumber(), "messageKey", text
                .messageKey(), "textHash", text.hash(), "locale", locale.toLanguageTag(), "respondedAt",
                now
                        .toString()));
        auditLog.record(answered(subscription, change, PriceConsentStatus.DECLINED));
        return new PriceConsentResult(PriceConsentStatus.DECLINED, null);
    }

    static AuditEntry answered(StoredSubscription subscription, PriceConsent change, PriceConsentStatus answer) {
        AuditEntry.Builder entry = AuditEntry.builder(SubscriptionAuditAction.PRICE_ANSWER)
                .target(SubscriptionAuditAction.SUBSCRIPTION, subscription.id())
                .detail("answer", answer.name())
                .detail("oldPriceWon", change.oldWon())
                .detail("newPriceWon", change.newWon())
                .detail("appliesOn", change.appliesOn()
                        .toString());
        Long memberId = subscription.memberIdOrNull();
        return memberId == null
                ? entry.build()
                : entry.actor(AuditActor.member(memberId, null))
                        .build();
    }
}
