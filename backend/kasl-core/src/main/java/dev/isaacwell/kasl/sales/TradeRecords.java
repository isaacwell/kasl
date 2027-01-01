package dev.isaacwell.kasl.sales;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.sales.internal.TradeRecordRepository;
import dev.isaacwell.kasl.sales.internal.TradeRecordRepository.Candidate;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 거래 기록의 보관: 처리 목적을 이룬 기록(탈퇴한 구매자, 가입하지 않은 구매자)을 분리해 두고, 법이 정한 기간이 지난 기록을 지운다(전자상거래법 제6조, 시행령 제6조 ①).
 *
 * <p>
 * 분리 보관한 기록은 보존 스키마의 표 {@code kasl_retained.trade_record}에만 있다. 최고관리자가 찾아 여는 것과 구매자 본인이 자기 기록을 보는
 * 것({@link #findForBuyer})뿐이고, 고치거나 지우는 길이 없고, 기간이 지나면 매일 작업이 지운다.
 */
public class TradeRecords {

    /** 분리 보관한 거래 기록에 거는 법적 보류의 종류. */
    public static final String HOLD_TYPE = "separated-trade-record";

    /** 찾는 말의 가장 짧은 길이. 한 글자로 찾으면 관계없는 사람의 기록까지 보인다. */
    public static final int MIN_QUERY = 2;

    /** 전화번호로 보는 가장 짧은 숫자의 수. 짧은 글이 우연히 맞는 일이 없게 한다. */
    private static final int MIN_PHONE_DIGITS = 8;

    /** 한 거래의 기록으로 함께 보이는 가장 많은 수. 거래 번호를 겹치지 않게 정하지 않은 사이트에서 화면이 끝없이 길어지지 않게 한다. */
    private static final int MAX_RELATED = 100;

    /**
     * 구매자의 조회를 방문자 하나(IPv6는 /64 대역)에 허용하는 횟수. 거래 번호나 연락처를 변경하며 맞혀 보는 시도를 차단한다. 구매자가 자기 기록 몇 건을 거듭 여는 데에는 넉넉하다.
     */
    private static final RateLimitPolicy BUYER_LOOKUP = RateLimitPolicy.of("trade-record-buyer", 20, Duration
            .ofMinutes(10));

    private static final Logger log = LoggerFactory.getLogger(TradeRecords.class);

    private static final String SOURCE = "source";

    private static final String COUNT = "count";

    private final List<TradeRecordSource> sources;

    private final TradeRecordRepository repository;

    private final RetentionHoldOperations holds;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    /**
     * @param sources
     *            사이트가 등록한 거래 기록
     * @param repository
     *            분리 보관 표
     * @param holds
     *            법적 보류
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param rateLimiter
     *            구매자의 조회 횟수를 제한한다
     * @param clock
     *            현재 시각의 출처
     */
    public TradeRecords(List<TradeRecordSource> sources, TradeRecordRepository repository,
            RetentionHoldOperations holds,
            AuditLog auditLog, TransactionTemplate transaction, RateLimiter rateLimiter, Clock clock) {
        this.sources = List.copyOf(sources);
        this.repository = repository;
        this.holds = holds;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * 회원을 지우기 전에 그 회원의 거래 기록을 분리해 보관한다. 회원을 지우는 트랜잭션 안에서 부른다: 회원만 지워지고 기록이 사라지거나, 기록만 옮겨지고 회원이 남는 일이 없다.
     *
     * @param memberId
     *            지우는 회원
     */
    public void separate(long memberId) {
        for (TradeRecordSource source : sources) {
            store(source, source.separate(memberId), null);
        }
    }

    /**
     * 매일 작업: 탈퇴한 회원과 가입하지 않은 사람의 거래 가운데 처리가 끝난 것을 분리하고, 기간이 지난 기록을 원래 표와 분리 보관 표에서 지운다. 하나가 실패해도 나머지를 모두 하고, 끝에서 첫 실패를
     * 던진다. 백업에서 복원한 뒤 며칠은 분리만 하고 지우지 않는다: 사라진 보류를 최고관리자가 다시 등록할 시간을 둔다.
     */
    public void purgeExpired() {
        List<RuntimeException> failures = new ArrayList<>();
        for (TradeRecordSource source : sources) {
            attempt(source.key(), () -> purge(source), failures);
        }
        attempt(HOLD_TYPE, this::purgeSeparated, failures);
        if (!failures.isEmpty()) {
            RuntimeException first = failures.getFirst();
            failures.stream()
                    .skip(1)
                    .forEach(first::addSuppressed);
            throw first;
        }
    }

    /**
     * 분리 보관한 기록을 이름, 전자우편주소, 전화번호, 거래 번호로 찾는다. 늦게 분리한 것부터 보인다.
     *
     * @param query
     *            찾는 말. {@link #MIN_QUERY}자 이상
     * @param offset
     *            건너뛸 수
     * @param limit
     *            가장 많은 수
     */
    public List<StoredTradeRecord> search(String query, long offset, int limit) {
        return repository.search(checked(query), offset, limit);
    }

    /** {@link #search}가 찾는 모든 기록의 수. */
    public long count(String query) {
        return repository.count(checked(query));
    }

    /** 분리해 보관하는 거래 기록의 수. 개인정보를 보관하는 수를 보일 때 쓴다. */
    public long total() {
        return repository.total();
    }

    /** 분리 보관한 기록 하나. */
    public Optional<StoredTradeRecord> find(long id) {
        return repository.find(id);
    }

    /**
     * 구매자 본인에게 보여 줄 자기 기록. 가입하지 않은 구매자의 "주문 내역" 화면이, 원래 표에서 식별 정보를 분리한 뒤에도 기록을 보여 줄 때 부른다(전자상거래법 시행령 제6조 ② 1호). 거래 번호와
     * 주문할 때 적은 연락처가 모두 맞아야 돌려준다. 맞는 기록이 여럿이면 먼저 분리한 것이다({@link #findAllForBuyer}가 모두 돌려준다). 조회 횟수는 방문자의 주소마다 제한한다: 거래
     * 번호를 변경하며 맞혀 보지 못하게 한다. 맞는 기록이 있는지와 관계없이 집계한다.
     *
     * @param sourceKey
     *            거래 기록의 이름({@link TradeRecordSource#key()})
     * @param reference
     *            거래 번호
     * @param contact
     *            구매자가 적은 전자우편주소나 전화번호. 전화번호는 숫자만 비교한다
     * @param client
     *            조회를 요청한 방문자의 주소({@code ClientIpResolver}가 판정한다)
     * @throws RateLimitExceededException
     *             그 주소의 조회가 한도를 넘었을 때. 응답은 429다
     */
    public Optional<StoredTradeRecord> findForBuyer(String sourceKey, String reference, String contact,
            ClientAddress client) {
        return findAllForBuyer(sourceKey, reference, contact, client).stream()
                .findFirst();
    }

    /**
     * 구매자 본인에게 보여 줄, 거래 번호가 같은 자기 기록 모두. 분리한 뒤의 청약철회나 불만을 별도 기록으로 넘기는 사이트가 쓴다. 조건과 주의할 점은 {@link #findForBuyer}와 같다:
     * 연락처가 맞는 기록만 돌려준다.
     *
     * @param sourceKey
     *            거래 기록의 이름({@link TradeRecordSource#key()})
     * @param reference
     *            거래 번호
     * @param contact
     *            구매자가 적은 전자우편주소나 전화번호
     * @param client
     *            조회를 요청한 방문자의 주소
     * @return 먼저 분리한 것부터. 없으면 빈 목록
     * @throws RateLimitExceededException
     *             그 주소의 조회가 한도를 넘었을 때
     */
    public List<StoredTradeRecord> findAllForBuyer(String sourceKey, String reference, String contact,
            ClientAddress client) {
        RateLimitResult limit = rateLimiter.hit(BUYER_LOOKUP, client.rateLimitKey());
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        String entered = contact.strip();
        String digits = digits(entered);
        if (entered.isEmpty()) {
            return List.of();
        }
        return repository.findByReference(sourceKey, reference.strip())
                .stream()
                .filter(record -> entered.equalsIgnoreCase(record.email())
                        || (digits.length() >= MIN_PHONE_DIGITS && digits.equals(digits(record.phone()))))
                .toList();
    }

    /** 거래 번호가 같은 다른 기록(먼저 끝난 것부터, {@value #MAX_RELATED}건까지). 관리자 화면이 한 거래의 기록을 함께 보일 때 쓴다. */
    @ModuleApi
    public List<StoredTradeRecord> related(StoredTradeRecord record) {
        return repository.findRelated(record, MAX_RELATED);
    }

    private static String digits(@Nullable String phone) {
        return phone == null ? "" : phone.replaceAll("[^0-9]", "");
    }

    /** 법적 보류가 걸려 기간이 지나도 지우지 않는 기록인지. 넘긴 쪽과 거래 번호가 같은 다른 기록에 보류가 걸려 있어도 그렇다. */
    public boolean held(StoredTradeRecord record) {
        Set<Long> held = holds.heldIds(HOLD_TYPE);
        Map<String, Set<Long>> heldSources = heldSources();
        return repository.findByReference(record.sourceKey(), record.reference())
                .stream()
                .anyMatch(related -> held(related.id(), related.sourceKey(), related.sourceId(), held, heldSources));
    }

    private static boolean held(long id, String sourceKey, long sourceId, Set<Long> held,
            Map<String, Set<Long>> heldSources) {
        return held.contains(id) || heldSources.getOrDefault(sourceKey, Set.of())
                .contains(sourceId);
    }

    private static String checked(String query) {
        String stripped = query.strip();
        if (stripped.length() < MIN_QUERY) {
            throw InvalidInputException.of("q", "kasl.sales.record.error.query", MIN_QUERY);
        }
        return stripped;
    }

    private void purge(TradeRecordSource source) {
        transaction.executeWithoutResult(status -> {
            store(source, source.separateCompleted(), AuditActor.system("trade-record-purge"));
            if (holds.autoDeletionPaused()) {
                return;
            }
            LocalDate today = KstTime.today(clock);
            Map<TradeRecordKind, Instant> cutoffs = new EnumMap<>(TradeRecordKind.class);
            for (TradeRecordKind kind : source.kinds()) {
                cutoffs.put(kind, KstTime.startOfDay(today.minus(kind.retention())));
            }
            recordPurge(source.key(), source.purgeCompletedBefore(Map.copyOf(cutoffs), heldIds(source)));
        });
    }

    /** 넘긴 쪽과 거래 번호가 같은 기록은 한 거래의 것이다. */
    private record Trade(String sourceKey, String reference) {

        static Trade of(Candidate record) {
            return new Trade(record.sourceKey(), record.reference());
        }
    }

    private void purgeSeparated() {
        transaction.executeWithoutResult(status -> {
            if (holds.autoDeletionPaused()) {
                return;
            }
            Set<Long> held = holds.heldIds(HOLD_TYPE);
            Map<String, Set<Long>> heldSources = heldSources();
            List<Candidate> candidates = repository.expiredAndRelated(KstTime.today(clock));
            // 보류가 걸린 거래에서 뒤에 생긴 일의 기록은 번호가 다르므로 거래 번호로 함께 남긴다
            Set<Trade> heldTrades = candidates.stream()
                    .filter(record -> held(record.id(), record.sourceKey(), record.sourceId(), held, heldSources))
                    .map(Trade::of)
                    .collect(Collectors.toSet());
            List<Long> ids = candidates.stream()
                    .filter(Candidate::expired)
                    .filter(record -> !heldTrades.contains(Trade.of(record)))
                    .map(Candidate::id)
                    .toList();
            recordPurge(HOLD_TYPE, repository.delete(ids));
        });
    }

    private void recordPurge(String source, int count) {
        if (count > 0) {
            auditLog.record(AuditEntry.builder(SalesAuditAction.PURGE)
                    .actor(AuditActor.system("trade-record-purge"))
                    .channel(AuditChannel.SYSTEM)
                    .detail(SOURCE, source)
                    .detail(COUNT, count)
                    .detail("reason", "trade-record-expired")
                    .build());
        }
    }

    /**
     * 분리해 보관한다. 기간이 이미 지난 기록도 여기서 버리지 않고 {@link #purgeSeparated}에 맡긴다: 기간이 지나도 남아 있던 기록은 보류가 있던 것이고, 복원 뒤 다시 적용이 회원을
     * 지우는 중이면 그 보류가 사라졌을 수 있다.
     *
     * @param actor
     *            매일 작업이면 시스템. 회원을 지우는 중이면 {@code null}(그 요청을 한 사람으로 남는다)
     */
    private void store(TradeRecordSource source, List<SeparatedTradeRecord> records, @Nullable AuditActor actor) {
        if (records.isEmpty()) {
            return;
        }
        if (TradeRecordSource.withoutBuyer(source)) {
            throw new IllegalStateException("거래 기록 '" + source.key()
                    + "'은 구매자 정보가 없는 표시·광고 기록으로 등록했는데 분리할 기록을 넘겼습니다. 구매자 정보가 있으면 items()에 항목을 지정하세요");
        }
        for (SeparatedTradeRecord record : records) {
            if (!source.kinds()
                    .containsAll(record.kinds())) {
                throw new IllegalStateException("거래 기록 '" + source.key() + "'이 kinds()에 없는 종류의 기록을 넘겼습니다: " + record
                        .kinds());
            }
            repository.insert(source.key(), record, expiresOn(record), clock.instant());
        }
        AuditEntry.Builder entry = AuditEntry.builder(SalesAuditAction.SEPARATE)
                .detail(SOURCE, source.key())
                .detail(COUNT, records.size());
        if (actor != null) {
            entry.actor(actor)
                    .channel(AuditChannel.SYSTEM);
        }
        auditLog.record(entry.build());
    }

    /** 파기하는 날: 끝난 날의 다음 날부터 세어 기간이 다 지난 다음 날. */
    private static LocalDate expiresOn(SeparatedTradeRecord record) {
        return KstTime.toDate(record.completedAt())
                .plus(record.retention())
                .plusDays(1);
    }

    private Map<String, Set<Long>> heldSources() {
        Map<String, Set<Long>> held = new HashMap<>();
        for (TradeRecordSource source : sources) {
            held.put(source.key(), heldIds(source));
        }
        return held;
    }

    /**
     * 그 종류로 보류가 걸린 기록과, 보류가 걸린 회원이 그 기간에 한 거래. 회원이 한 거래를 찾는 방법은 보류 종류의 사본을 내주는 쪽({@link MemberAuthored})이 이미 정해 두었다.
     */
    private Set<Long> heldIds(TradeRecordSource source) {
        RetentionHoldType type = source.holdType();
        Set<Long> held = new HashSet<>(holds.heldIds(type.type()));
        if (type.snapshotSource()
                .map(HoldSnapshotSource::memberAuthored)
                .orElse(null) instanceof MemberAuthored.By authored) {
            Instant now = clock.instant();
            for (RetentionHolds.MemberScope scope : holds.memberScopes()) {
                Instant until = scope.until();
                held.addAll(authored.finder()
                        .authoredBy(scope.memberId(), scope.from(), until == null ? now : until));
            }
        }
        return held;
    }

    private static void attempt(String name, Runnable purge, List<RuntimeException> failures) {
        try {
            purge.run();
        } catch (RuntimeException e) {
            log.warn("거래 기록 '{}'의 파기에 실패했습니다. 나머지 파기는 계속합니다. 다음 날 다시 시도합니다.", name, e);
            failures.add(e);
        }
    }
}
