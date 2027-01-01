package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.ReplayValues;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import java.time.Clock;
import java.util.Optional;

/**
 * 백업 뒤의 정기 결제 변경 가운데 결제를 중단하게 하는 것을 복원한 DB에 다시 적용한다. 환급을 요청하거나 구매자에게 통지하지 않는다.
 */
final class SubscriptionReplayHandlers {

    private SubscriptionReplayHandlers() {
    }

    /** 기록한 정기 결제. 복원한 뒤 같은 번호를 받은 다른 정기 결제이면 비어 있다. */
    private static Optional<StoredSubscription> find(SubscriptionStore store, ReplayRecord record) {
        return store.find(ReplayValues.target(record))
                .filter(found -> found.firstOrderNumber()
                        .equals(ReplayValues.text(record, "orderNumber")));
    }

    private static ReplayResult missing() {
        return ReplayResult.skipped("정기 결제가 복원한 DB에 없습니다");
    }

    /** 정기 결제의 종료. */
    record End(SubscriptionStore store, SubscriptionEnding ending) implements ReplayHandler {

        @Override
        public String kind() {
            return CommerceReplay.SUBSCRIPTION_END;
        }

        @Override
        public ReplayResult apply(ReplayRecord record) {
            StoredSubscription found = find(store, record).orElse(null);
            if (found == null) {
                return missing();
            }
            boolean ended = ending.replayEnd(found.id(), EndReason.valueOf(ReplayValues.text(record, "reason")),
                    ReplayValues.instant(record, "endedAt"));
            return ended ? ReplayResult.applied() : ReplayResult.skipped("이미 종료된 정기 결제입니다");
        }
    }

    /** 해지의 예약. */
    record CancelSchedule(SubscriptionStore store, SubscriptionEnding ending) implements ReplayHandler {

        @Override
        public String kind() {
            return CommerceReplay.CANCEL_SCHEDULE;
        }

        @Override
        public ReplayResult apply(ReplayRecord record) {
            StoredSubscription found = find(store, record).orElse(null);
            if (found == null) {
                return missing();
            }
            return ending.replaySchedule(found.id(), ReplayValues.instant(record, "requestedAt"))
                    ? ReplayResult.applied()
                    : ReplayResult.skipped("이미 해지를 예약했거나 종료된 정기 결제입니다");
        }
    }

    /** 결제 수단의 변경. 새 결제 수단은 되살릴 수 없으므로 이전 결제 수단의 사용만 중단한다. */
    record CredentialReplace(SubscriptionStore store, SubscriptionEnding ending, CredentialStore credentials,
            Clock clock) implements ReplayHandler {

        @Override
        public String kind() {
            return CommerceReplay.CREDENTIAL_REPLACE;
        }

        @Override
        public ReplayResult apply(ReplayRecord record) {
            StoredSubscription found = find(store, record).orElse(null);
            if (found == null) {
                return missing();
            }
            long revoked = ReplayValues.number(record, "revokedCredentialId");
            StoredSubscription subscription = ending.lock(found.id());
            Long used = subscription.credentialId();
            if (subscription.ended() || used == null || used != revoked || !credentials.lock(revoked)
                    .usable()) {
                return ReplayResult.skipped("이미 사용하지 않는 결제 수단입니다");
            }
            credentials.requestRevoke(revoked, clock.instant());
            return ReplayResult.appliedClosed("구매자가 결제 수단을 다시 등록해야 합니다");
        }
    }

    /** 금액 변경에 동의하지 않는다는 응답. */
    record ConsentDecline(SubscriptionStore store, PriceConsentStore consents,
            AuditLog auditLog) implements ReplayHandler {

        @Override
        public String kind() {
            return CommerceReplay.CONSENT_DECLINE;
        }

        @Override
        public ReplayResult apply(ReplayRecord record) {
            PriceConsent change = consents.findPending(ReplayValues.target(record), ReplayValues.text(record,
                    "orderNumber"))
                    .orElse(null);
            if (change == null) {
                return ReplayResult.skipped("응답을 기다리는 금액 변경이 복원한 DB에 없습니다");
            }
            store.lockRow(change.subscriptionId());
            consents.markDeclined(change.id(), ReplayValues.text(record, "messageKey"), ReplayValues.text(record,
                    "textHash"), ReplayValues.text(record, "locale"), ReplayValues.instant(record, "respondedAt"));
            auditLog.record(AuditEntry.builder(SubscriptionAuditAction.PRICE_ANSWER)
                    .actor(AuditActor.system())
                    .target(SubscriptionAuditAction.SUBSCRIPTION, change.subscriptionId())
                    .detail("answer", PriceConsentStatus.DECLINED.name())
                    .detail("replayed", true)
                    .build());
            return ReplayResult.applied();
        }
    }
}
