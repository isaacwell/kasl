package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 주문·결제의 다시 적용 기록. 결제를 중단하게 하는 변경, 업체에서 참조 번호를 알 수 없게 되는 결제 시도, 업체를 거치지 않은 환급, 환급 금액의 정정만 기록한다. 결제된 사실과 업체를 통한 환급은 업체에
 * 조회해 확인하므로 표시만 남긴다. 구매자를 식별하는 값, 결제 수단의 식별값, 사람이 입력한 설명은 기록하지 않는다.
 *
 * <p>
 * 기록마다 표시({@code mark})를 1 올려 함께 남긴다. DB의 표시와 파일의 표시가 다르면 DB를 과거로 복원한 것이다. 표시의 행은 커밋 직전에 잠그므로 어떤 처리에서 기록해도 가장 마지막 잠금이다.
 */
public class CommerceReplay {

    /** 정기 결제를 종료함. */
    public static final String SUBSCRIPTION_END = "commerce.subscription.end";

    /** 정기 결제의 해지를 예약함. */
    public static final String CANCEL_SCHEDULE = "commerce.subscription.cancel-schedule";

    /** 결제 수단을 변경해 이전 결제 수단의 폐기를 요청함. */
    public static final String CREDENTIAL_REPLACE = "commerce.subscription.credential-replace";

    /** 구매자가 금액 변경에 동의하지 않음. */
    public static final String CONSENT_DECLINE = "commerce.price-consent.decline";

    /** 회차의 결제가 아닌 결제 시도를 만듦. */
    public static final String PAYMENT_OPEN = "commerce.payment.open";

    /** 결제 시도에 업체의 결제 번호를 저장함. */
    public static final String PAYMENT_CONFIRM = "commerce.payment.confirm";

    /** 업체를 거치지 않은 환급을 기록함. */
    public static final String REFUND_MANUAL = "commerce.refund.manual";

    /** 법에 따라 돌려주어야 하는 환급의 금액을 정정함. */
    public static final String REFUND_CORRECT = "commerce.refund.correct";

    /** 표시만 남기는 기록. */
    public static final String MARK = "commerce.mark";

    /** 대상의 종류: 정기 결제. */
    public static final String SUBSCRIPTION = "commerce-subscription";

    /** 대상의 종류: 금액 변경의 응답. */
    public static final String CONSENT = "commerce-price-consent";

    /** 대상의 종류: 주문. */
    public static final String ORDER = "commerce-order";

    /** 대상의 종류: 결제. */
    public static final String PAYMENT = "commerce-payment";

    /** 대상의 종류: 환급. */
    public static final String REFUND = "commerce-refund";

    private static final String MARK_KEY = "mark";

    private static final String PREFIX = "commerce.";

    private final ReplayLog log;

    private final RestoreState state;

    private final Clock clock;

    /**
     * @param log
     *            다시 적용 기록
     * @param jdbcClient
     *            DB
     * @param clock
     *            시계
     */
    public CommerceReplay(ReplayLog log, JdbcClient jdbcClient, Clock clock) {
        this.log = log;
        this.state = new RestoreState(jdbcClient);
        this.clock = clock;
    }

    /** 기록하는 환경인지. 기록 폴더가 없는 개발 환경에서는 기록하지도 표시를 비교하지도 않는다. */
    public boolean enabled() {
        return log.enabled();
    }

    /** 정기 결제의 변경을 기록한다. 변경과 같은 트랜잭션에서 호출한다. */
    public void subscription(String kind, long subscriptionId, Map<String, ? extends @Nullable Object> payload) {
        marked(kind, ReplayTarget.of(SUBSCRIPTION, subscriptionId), payload);
    }

    /** 동의하지 않는다는 응답을 기록한다. */
    public void declined(long consentId, Map<String, ? extends @Nullable Object> payload) {
        marked(CONSENT_DECLINE, ReplayTarget.of(CONSENT, consentId), payload);
    }

    /** 업체를 거치지 않은 환급을 기록한다. */
    public void manualRefund(long paymentId, Map<String, ? extends @Nullable Object> payload) {
        marked(REFUND_MANUAL, ReplayTarget.of(PAYMENT, paymentId), payload);
    }

    /** 환급 금액의 정정을 기록한다. */
    public void corrected(long refundId, Map<String, ? extends @Nullable Object> payload) {
        marked(REFUND_CORRECT, ReplayTarget.of(REFUND, refundId), payload);
    }

    /** 결제 시도를 기록한다. 결제마다 같은 행을 잠그지 않도록 표시를 올리지 않는다. */
    public void payment(String kind, long orderId, Map<String, ? extends @Nullable Object> payload) {
        log.record(kind, ReplayTarget.of(ORDER, orderId), payload);
    }

    /** 표시만 남긴다. 변경과 같은 트랜잭션에서 호출한다. */
    public void mark() {
        marked(MARK, new ReplayTarget("commerce-restore", "state"), Map.of());
    }

    private void marked(String kind, ReplayTarget target, Map<String, ? extends @Nullable Object> payload) {
        log.record(kind, target, () -> {
            Map<String, @Nullable Object> values = new LinkedHashMap<>(payload);
            values.put(MARK_KEY, state.advance(clock.instant()));
            return values;
        });
    }

    /** 파일에 있는 가장 큰 표시. 없으면 0이다. */
    long markInFiles(Instant since) {
        return maxMark(log.readSince(since));
    }

    static long maxMark(List<ReplayRecord> records) {
        return records.stream()
                .filter(record -> record.kind()
                        .startsWith(PREFIX))
                .mapToLong(record -> record.payload()
                        .get(MARK_KEY) instanceof Number mark ? mark.longValue() : 0)
                .max()
                .orElse(0);
    }
}
