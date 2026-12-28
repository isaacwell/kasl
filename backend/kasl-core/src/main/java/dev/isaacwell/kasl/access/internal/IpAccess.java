package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.access.BlockedAccess;
import dev.isaacwell.kasl.access.IpAccessVerdict;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.internal.ShortCache;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.IpRange;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

/**
 * IP 접근 제어: 규칙의 관리와 요청마다의 판정.
 *
 * <ul>
 * <li><b>판정</b>({@link #check}): 차단 → 전용 허용 → 국내만(국내이거나 예외 허용이면 통과). 만료된 규칙은 적용하지 않고 매일 지운다({@link #purgeExpired}).
 * "국내만"은 설정({@link AccessSettings#ADMIN_DOMESTIC_ONLY})이 켜져 있고 국내 IP 목록({@link KrIpRanges})을 읽었을 때만 적용한다.
 * <li><b>자기 잠금 방지</b>: 규칙 추가·삭제와 "국내만" 변경은 저장하기 전에 같은 판정 코드로 미리 판정한다. 적용하면 지금 접속한 IP가 관리자 영역에 들어올 수 없게 될 때는
 * {@link IpAccessLockoutException}(409)으로 거부한다.
 * <li><b>기록</b>: 변경은 사유와 함께 감사 로그에 남는다. 차단의 추가와 해제는 다시 적용 기록에도 남는다. 막힌 접속은 같은 IP에 시간당 한 건만 감사 로그에 남긴다.
 * <li><b>캐시</b>: 모든 요청이 판정을 거치므로 적용 중인 규칙을 한 번에 읽어 {@value #RULE_CACHE_SECONDS}초 동안 쓴다. 이 인스턴스에서 바꾸면 바로 비운다. 다른 인스턴스나
 * 서버 명령이 바꾼 규칙은 늦어도 그 시간 뒤에 적용된다.
 * </ul>
 *
 * <p>
 * 권한(최고관리자)과 재인증은 관리자 API 계층이 검사한다. 서버 명령과 다시 적용 처리기도 이 서비스를 쓴다.
 */
public class IpAccess {

    /** 다시 적용 기록의 종류: 차단 규칙 추가. */
    public static final String REPLAY_BLOCK_ADD = "access.block.add";

    /** 다시 적용 기록의 종류: 차단 규칙 해제. */
    public static final String REPLAY_BLOCK_REMOVE = "access.block.remove";

    /** 감사 로그와 다시 적용 기록에서 규칙을 가리키는 대상 종류. */
    public static final String TARGET_RULE = "ip-rule";

    /** 감사 로그에 적는 만료 규칙 정리의 이름. */
    private static final String PURGE_ACTOR = "ip-rule-purge";

    /** 사유의 최대 길이. */
    public static final int MAX_REASON_LENGTH = 500;

    /** 규칙의 최대 개수(만료되어 아직 지우지 않은 것 포함). 모든 요청이 규칙을 훑으므로 끝없이 늘지 않게 한다. */
    static final int MAX_RULES = 2000;

    /** 규칙 캐시를 쓰는 시간(초). */
    static final long RULE_CACHE_SECONDS = 5;

    /** 막힌 접속을 같은 IP에 한 건으로 묶는 시간. */
    static final Duration BLOCKED_RECORD_WINDOW = Duration.ofHours(1);

    private static final Duration RULE_CACHE_TTL = Duration.ofSeconds(RULE_CACHE_SECONDS);

    private static final RateLimitPolicy BLOCKED_RECORD_POLICY = RateLimitPolicy.of("ip-access-blocked", 1,
            BLOCKED_RECORD_WINDOW);

    private static final int MAX_REMEMBERED_BLOCKS = 10_000;

    private static final Logger log = LoggerFactory.getLogger(IpAccess.class);

    private final IpAccessRuleRepository repository;

    private final KrIpRanges krIpRanges;

    private final Settings settings;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final ReplayLog replayLog;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    private final Map<String, Instant> recentlyRecorded = new ConcurrentHashMap<>();

    private final ShortCache<IpAccessPolicy> cache = new ShortCache<>(RULE_CACHE_TTL);

    /**
     * @param repository
     *            규칙 테이블
     * @param krIpRanges
     *            국내 IP 목록
     * @param settings
     *            설정 저장소("관리자 접속은 국내 IP만")
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금의 행위자(규칙을 넣은 관리자)
     * @param replayLog
     *            다시 적용 기록
     * @param rateLimiter
     *            막힌 접속 기록을 앱 여러 개가 함께 시간당 한 건으로 묶는 데 쓴다
     * @param clock
     *            현재 시각의 출처
     */
    public IpAccess(IpAccessRuleRepository repository, KrIpRanges krIpRanges, Settings settings, AuditLog auditLog,
            AuditContextProvider contextProvider, ReplayLog replayLog, RateLimiter rateLimiter, Clock clock) {
        this.repository = repository;
        this.krIpRanges = krIpRanges;
        this.settings = settings;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.replayLog = replayLog;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * 요청 하나를 판정한다. 모든 요청이 거치므로 DB를 읽지 않고 캐시한 규칙으로 계산한다.
     *
     * @param client
     *            방문자 주소({@code ClientIpResolver}가 판정한 값)
     * @param adminArea
     *            관리자 영역(관리자 화면 주소와 {@code /api/admin/**})의 요청인지
     */
    public IpAccessDecision check(ClientAddress client, boolean adminArea) {
        return currentPolicy().decide(client.address(), adminArea, clock.instant());
    }

    /**
     * "관리자 접속은 국내 IP만" 설정이 켜져 있는지. 저장된 값이 없으면 켠 상태다.
     */
    public boolean domesticOnly() {
        return settings.get(AccessSettings.ADMIN_DOMESTIC_ONLY);
    }

    /**
     * "국내만" 규칙이 지금 실제로 적용되는지: 설정이 켜져 있고 국내 IP 목록이 있다.
     */
    public boolean domesticOnlyEnforced() {
        return domesticOnly() && krIpRanges.available();
    }

    /**
     * 관리자 화면에 적용 중인 전용 허용 규칙이 있는지(있으면 관리자 영역은 그 대역 안의 IP만 들어온다). 내부 관리계획 6호의 지금 설정으로 쓴다.
     */
    @Transactional(readOnly = true)
    public boolean adminAllowOnly() {
        return repository.count(IpRuleKind.ALLOW_ONLY, false, clock.instant()) > 0;
    }

    /**
     * 관리자 화면의 전용 허용이 지금 적용 중인지와 언제 풀리는지. 적용 중인 전용 허용이 하나도 없으면 관리자 화면은 다른 IP에도 열린다.
     */
    @Transactional(readOnly = true)
    public AllowOnlyState allowOnlyState() {
        Instant now = clock.instant();
        List<IpAccessRule> rules = repository.findAll()
                .stream()
                .filter(rule -> rule.kind() == IpRuleKind.ALLOW_ONLY)
                .toList();
        List<IpAccessRule> active = rules.stream()
                .filter(rule -> rule.activeAt(now))
                .toList();
        boolean permanent = active.stream()
                .anyMatch(rule -> rule.expiresAt() == null);
        return new AllowOnlyState(active.size(), permanent ? null : latestExpiry(active), latestExpiry(rules.stream()
                .filter(rule -> !rule.activeAt(now))
                .toList()));
    }

    private static @Nullable Instant latestExpiry(List<IpAccessRule> rules) {
        Instant latest = null;
        for (IpAccessRule rule : rules) {
            Instant expiresAt = rule.expiresAt();
            if (expiresAt != null && (latest == null || expiresAt.isAfter(latest))) {
                latest = expiresAt;
            }
        }
        return latest;
    }

    /**
     * 관리자 화면의 전용 허용의 상태.
     *
     * @param active
     *            적용 중인 규칙 수
     * @param endsAt
     *            적용 중인 규칙이 모두 만료되는 시각. 만료일이 없는 규칙이 있거나 적용 중인 규칙이 없으면 {@code null}
     * @param lastExpiredAt
     *            이미 만료됐지만 아직 지우지 않은 규칙 가운데 가장 늦게 만료된 시각. 없으면 {@code null}
     */
    public record AllowOnlyState(int active, @Nullable Instant endsAt, @Nullable Instant lastExpiredAt) {
    }

    /**
     * 규칙 목록의 한 쪽. 최근에 넣은 것부터.
     *
     * @param kind
     *            종류. {@code null}이면 모든 종류
     * @param includeExpired
     *            만료된 규칙도 넣을지
     */
    @Transactional(readOnly = true)
    public Page<IpAccessRule> rules(@Nullable IpRuleKind kind, boolean includeExpired, Pageable pageable) {
        Instant now = clock.instant();
        long total = repository.count(kind, includeExpired, now);
        List<IpAccessRule> items = repository.list(kind, includeExpired, now, pageable.getOffset(),
                pageable.getPageSize());
        return new PageImpl<>(items, pageable, total);
    }

    /**
     * 모든 규칙(만료된 것 포함). 서버 명령 {@code list-ip-rules}가 쓴다.
     */
    @Transactional(readOnly = true)
    public List<IpAccessRule> allRules() {
        return repository.findAll();
    }

    /**
     * 규칙을 넣는다.
     *
     * @param draft
     *            넣을 규칙
     * @param reason
     *            사유(필수)
     * @param current
     *            지금 접속한 주소. 이 변경으로 막히면 저장하지 않는다. 요청 밖(다시 적용)에서는 {@code null}
     * @throws InvalidInputException
     *             대역 표기가 틀렸거나, 예외 허용에 만료일이 없거나, 만료일이 지났거나, 허용 규칙에 사이트 전체 범위를 줬거나, 사유가 없거나 너무 길 때(400)
     * @throws ConflictException
     *             같은 종류에 같은 대역의 규칙이 이미 적용 중이거나, 규칙이 최대 개수에 닿았을 때(409)
     * @throws IpAccessLockoutException
     *             저장하면 지금 접속한 IP가 막힐 때(409)
     */
    @Transactional
    public IpAccessRule addRule(IpRuleDraft draft, String reason, @Nullable ClientAddress current) {
        Instant now = clock.instant();
        Checked checked = validate(draft, reason, now);
        Optional<IpAccessRule> existing = repository.find(checked.kind(), checked.range());
        if (existing.isPresent() && existing.get()
                .activeAt(now)) {
            throw new ConflictException("kasl.access.error.duplicate", checked.range());
        }
        List<IpAccessRule> all = repository.findAll();
        if (all.size() >= MAX_RULES) {
            throw new ConflictException("kasl.access.error.too-many", MAX_RULES);
        }
        IpAccessRule planned = new IpAccessRule(0, checked.kind(), checked.range(), checked.scope(),
                checked.expiresAt(), checked.reason(), null, now);
        List<IpAccessRule> after = new ArrayList<>(all);
        after.add(planned);
        requireNotLockedOut(after, domesticOnly(), current, now);
        // 만료된 같은 규칙은 새 규칙으로 바꾼다.
        existing.ifPresent(rule -> repository.delete(rule.id()));
        return insert(checked, now, Map.of());
    }

    /**
     * 규칙을 지운다(차단 해제 포함).
     *
     * @param current
     *            지금 접속한 주소. 이 변경으로 막히면(자기 IP의 허용 규칙을 지움) 지우지 않는다
     * @throws NotFoundException
     *             없는 규칙일 때(404)
     * @throws IpAccessLockoutException
     *             지우면 지금 접속한 IP가 막힐 때(409)
     */
    @Transactional
    public void removeRule(long id, String reason, @Nullable ClientAddress current) {
        Instant now = clock.instant();
        String checkedReason = requireReason(reason);
        IpAccessRule rule = repository.find(id)
                .orElseThrow(NotFoundException::new);
        List<IpAccessRule> after = repository.findAll()
                .stream()
                .filter(other -> other.id() != id)
                .toList();
        requireNotLockedOut(after, domesticOnly(), current, now);
        delete(rule, checkedReason, now, Map.of());
    }

    /**
     * "관리자 접속은 국내 IP만"을 켜거나 끈다. 설정 저장소가 변경 전후 값과 사유를 감사 로그에 남긴다.
     *
     * @param current
     *            지금 접속한 주소. 켜면 막히는 곳(국외 IP이고 예외 허용에도 없음)에서는 켤 수 없다
     * @throws IpAccessLockoutException
     *             저장하면 지금 접속한 IP가 막힐 때(409)
     */
    @Transactional
    public void setDomesticOnly(boolean enabled, String reason, @Nullable ClientAddress current) {
        String checkedReason = requireReason(reason);
        requireNotLockedOut(repository.findAll(), enabled, current, clock.instant());
        settings.set(AccessSettings.ADMIN_DOMESTIC_ONLY, enabled, SettingChange.because(checkedReason));
    }

    /**
     * 규칙을 넣으면 그 주소가 관리자 영역에서 어떤 판정을 받는지 미리 본다. 저장하지 않는다.
     *
     * @throws InvalidInputException
     *             규칙의 형식이 틀렸을 때
     */
    @Transactional(readOnly = true)
    public IpAccessDecision previewAdd(IpRuleDraft draft, ClientAddress current) {
        Instant now = clock.instant();
        Checked checked = validate(draft, "미리 보기", now);
        List<IpAccessRule> after = new ArrayList<>(repository.findAll());
        after.add(new IpAccessRule(0, checked.kind(), checked.range(), checked.scope(), checked.expiresAt(),
                checked.reason(), null, now));
        return decideAfter(after, domesticOnly(), current, now);
    }

    /**
     * 규칙을 지우면 그 주소가 관리자 영역에서 어떤 판정을 받는지 미리 본다.
     *
     * @throws NotFoundException
     *             없는 규칙일 때
     */
    @Transactional(readOnly = true)
    public IpAccessDecision previewRemove(long id, ClientAddress current) {
        if (repository.find(id)
                .isEmpty()) {
            throw new NotFoundException();
        }
        List<IpAccessRule> after = repository.findAll()
                .stream()
                .filter(other -> other.id() != id)
                .toList();
        return decideAfter(after, domesticOnly(), current, clock.instant());
    }

    /**
     * "관리자 접속은 국내 IP만"을 그 값으로 바꾸면 그 주소가 관리자 영역에서 어떤 판정을 받는지 미리 본다.
     */
    @Transactional(readOnly = true)
    public IpAccessDecision previewDomesticOnly(boolean enabled, ClientAddress current) {
        return decideAfter(repository.findAll(), enabled, current, clock.instant());
    }

    /**
     * 서버 명령 {@code allow-ip}: 그 IP가 실제로 관리자 영역에 들어올 수 있게 필요한 허용 규칙을 모두 넣는다.
     *
     * <p>
     * 예외 허용에 넣고, 적용 중인 전용 허용 규칙이 있으면 거기에도 같은 만료일로 넣는다. 다른 규칙은 건드리지 않는다. 같은 대역의 허용 규칙이 이미 있고 만료일이 없거나 더 늦으면 그대로 둔다. 차단은
     * 풀지 않는다: 그 IP를 막는 차단 규칙이 있으면 결과로 알려 준다.
     *
     * @param range
     *            허용할 주소나 대역
     * @param until
     *            만료 시각(지금보다 뒤)
     * @param reason
     *            사유
     * @throws InvalidInputException
     *             주소 표기가 틀렸거나 만료 시각이 지났을 때
     */
    @Transactional
    public ServerAllowance allowFromServer(String range, Instant until, String reason) {
        Instant now = clock.instant();
        Checked exception = validate(new IpRuleDraft(IpRuleKind.ALLOW_EXCEPTION, range, IpRuleScope.ADMIN, until),
                reason, now);
        IpAccessPolicy policy = policyOf(repository.findAll(), false);
        List<IpRuleKind> kinds = new ArrayList<>(List.of(IpRuleKind.ALLOW_EXCEPTION));
        if (policy.hasAllowOnly(now)) {
            kinds.add(IpRuleKind.ALLOW_ONLY);
        }
        List<IpAccessRule> added = new ArrayList<>();
        List<IpAccessRule> kept = new ArrayList<>();
        for (IpRuleKind kind : kinds) {
            Optional<IpAccessRule> existing = repository.find(kind, exception.range());
            if (existing.isPresent() && outlasts(existing.get(), until)) {
                kept.add(existing.get());
                continue;
            }
            existing.ifPresent(rule -> repository.delete(rule.id()));
            added.add(insert(new Checked(kind, exception.range(), IpRuleScope.ADMIN, until, exception.reason()), now,
                    Map.of("source", "allow-ip")));
        }
        return new ServerAllowance(added, kept, policy.blocking(firstAddress(exception.range()), now));
    }

    /**
     * 서버 명령 {@code clear-ip-rules}: 규칙을 모두 비운다. 규칙이 꼬여 관리자가 모두 막혔을 때만 쓴다. "관리자 접속은 국내 IP만" 설정은 바꾸지 않는다.
     *
     * @return 지운 규칙 수
     */
    @Transactional
    public int clearAll(String reason) {
        Instant now = clock.instant();
        String checkedReason = requireReason(reason);
        List<IpAccessRule> all = repository.findAll();
        Map<IpRuleKind, Integer> counts = new EnumMap<>(IpRuleKind.class);
        for (IpAccessRule rule : all) {
            repository.delete(rule.id());
            counts.merge(rule.kind(), 1, Integer::sum);
            recordBlockRemoval(rule, now);
        }
        Map<String, Object> removed = new LinkedHashMap<>();
        counts.forEach((kind, count) -> removed.put(kind.name(), count));
        auditLog.record(AuditEntry.builder(AccessAuditAction.RULES_CLEAR)
                .detail("removed", removed)
                .detail("reason", checkedReason)
                .build());
        cache.invalidateAfterCompletion();
        return all.size();
    }

    /**
     * 만료된 규칙을 지운다. 매일 예약 작업이 부른다. 만료된 규칙은 판정에 쓰지 않으므로 둘 근거가 없다(차단한 IP 주소는 개인정보일 수 있다, 「개인정보 보호법」 제21조 ①). 추가한 사실과
     * 대역·사유는 감사 로그에 남아 있으므로 여기서는 지운 건수만 남긴다. 다시 적용 기록에는 남기지 않는다: 복원으로 되살아난 만료 규칙은 다음 작업이 다시 지운다.
     *
     * @return 지운 규칙 수
     */
    @Transactional
    public int purgeExpired() {
        int deleted = repository.deleteExpired(clock.instant());
        if (deleted > 0) {
            auditLog.record(AuditEntry.builder(AccessAuditAction.RULE_PURGE)
                    .actor(AuditActor.system(PURGE_ACTOR))
                    .detail("count", deleted)
                    .build());
            cache.invalidateAfterCompletion();
        }
        return deleted;
    }

    /** 다시 적용으로 되살린 차단 규칙에 적는 사유. 기록에는 사유가 없다. 관리자가 적었던 사유는 감사 로그 내보내기에 있다. */
    public static final String REPLAY_REASON = "복원 뒤 다시 적용";

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 넣었던 차단 규칙을 다시 만든다. 여러 번 실행해도 결과가 같다.
     *
     * @return 만들었으면 참. 같은 대역의 차단 규칙이 이미 있거나 만료일이 이미 지났으면 거짓
     */
    @Transactional
    public boolean restoreBlockForReplay(String range, IpRuleScope scope, @Nullable Instant expiresAt) {
        String reason = REPLAY_REASON;
        Instant now = clock.instant();
        if (expiresAt != null && !now.isBefore(expiresAt)) {
            return false;
        }
        String canonical = IpRange.parse(range)
                .toString();
        Optional<IpAccessRule> existing = repository.find(IpRuleKind.BLOCK, canonical);
        if (existing.isPresent() && existing.get()
                .activeAt(now)) {
            return false;
        }
        existing.ifPresent(rule -> repository.delete(rule.id()));
        insert(new Checked(IpRuleKind.BLOCK, canonical, scope, expiresAt, reason), now, Map.of("source", "replay"));
        return true;
    }

    /**
     * 복원 뒤 다시 적용: 백업 뒤에 해제했던 차단 규칙을 다시 지운다. 추가한 뒤 해제한 규칙이 다시 적용으로 되살아난 채 남지 않게 한다.
     *
     * @return 지웠으면 참. 그 대역의 차단 규칙이 없으면 거짓
     */
    @Transactional
    public boolean removeBlockForReplay(String range) {
        String canonical = IpRange.parse(range)
                .toString();
        Optional<IpAccessRule> existing = repository.find(IpRuleKind.BLOCK, canonical);
        if (existing.isEmpty()) {
            return false;
        }
        repository.delete(existing.get()
                .id());
        auditLog.record(AuditEntry.builder(AccessAuditAction.RULE_REMOVE)
                .target(TARGET_RULE, existing.get()
                        .id(), canonical)
                .detail("kind", IpRuleKind.BLOCK.name())
                .detail("source", "replay")
                .build());
        cache.invalidateAfterCompletion();
        return true;
    }

    /**
     * 막힌 접속을 감사 로그에 남긴다. 같은 IP(IPv6는 /64 대역)는 한 시간에 한 건만 남긴다.
     *
     * <p>
     * 요청을 처리하는 중에 부르므로 가볍게 한다. 이 인스턴스가 최근에 남긴 IP는 메모리에서 걸러 DB에 가지 않는다. 처음 보는 IP만 횟수 제한 테이블에서 다른 인스턴스가 이미 남겼는지 확인한 뒤 별도
     * 트랜잭션으로 기록한다. 기록에 실패해도 예외를 던지지 않는다(응답은 이미 정해졌다).
     */
    public void recordBlocked(ClientAddress client, boolean adminArea, IpAccessDecision decision) {
        String key = client.rateLimitKey();
        Instant now = clock.instant();
        Instant last = recentlyRecorded.get(key);
        if (last != null && !now.isBefore(last) && now.isBefore(last.plus(BLOCKED_RECORD_WINDOW))) {
            return;
        }
        try {
            if (recentlyRecorded.size() >= MAX_REMEMBERED_BLOCKS) {
                recentlyRecorded.clear();
            }
            recentlyRecorded.put(key, now);
            if (!rateLimiter.hit(BLOCKED_RECORD_POLICY, key)
                    .allowed()) {
                return;
            }
            auditLog.recordInNewTransaction(AuditEntry.builder(AccessAuditAction.BLOCKED)
                    .target("ip", client.ip())
                    .detail("area", adminArea ? IpRuleScope.ADMIN.name() : IpRuleScope.SITE.name())
                    .detail("verdict", decision.verdict()
                            .name())
                    .detail("rule_id", decision.ruleId())
                    .build());
        } catch (RuntimeException e) {
            // 방문자 IP는 로그에 남기지 않는다.
            log.warn("IP 접근 제어로 막힌 접속을 기록하지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }

    /**
     * IP 접근 제어로 막힌 접속 현황(최신 순). 접속기록 점검 화면이 쓴다.
     *
     * @param from
     *            이 시각부터(포함). {@code null}이면 처음부터
     * @param to
     *            이 시각 전까지(제외). {@code null}이면 지금까지
     */
    public Page<BlockedAccess> blockedAccesses(@Nullable Instant from, @Nullable Instant to, Pageable pageable) {
        Page<AuditRecord> records = auditLog.find(AuditLogQuery.builder()
                .between(from, to)
                .action(AccessAuditAction.BLOCKED)
                .build(), pageable);
        return records.map(IpAccess::toBlockedAccess);
    }

    /**
     * 규칙 캐시와 "최근에 남긴 막힌 접속" 기억을 비운다. 다음 판정이 DB에서 다시 읽는다.
     */
    public void refresh() {
        cache.invalidate();
        recentlyRecorded.clear();
    }

    private IpAccessPolicy currentPolicy() {
        Instant now = clock.instant();
        return cache.get(now, () -> new IpAccessPolicy(repository.findActive(now), this::domesticOnlyEnforced,
                krIpRanges::contains));
    }

    private IpAccessPolicy policyOf(List<IpAccessRule> rules, boolean domesticOnlySetting) {
        return new IpAccessPolicy(rules, () -> domesticOnlySetting && krIpRanges.available(), krIpRanges::contains);
    }

    private IpAccessDecision decideAfter(List<IpAccessRule> rules, boolean domesticOnlySetting, ClientAddress current,
            Instant now) {
        return policyOf(rules, domesticOnlySetting).decide(current.address(), true, now);
    }

    private void requireNotLockedOut(List<IpAccessRule> rules, boolean domesticOnlySetting,
            @Nullable ClientAddress current, Instant now) {
        if (current == null) {
            return;
        }
        IpAccessDecision decision = decideAfter(rules, domesticOnlySetting, current, now);
        if (!decision.allowed()) {
            throw new IpAccessLockoutException(decision.verdict(), current.ip());
        }
    }

    private static Checked validate(IpRuleDraft draft, String reason, Instant now) {
        String checkedReason = requireReason(reason);
        String canonical;
        try {
            canonical = IpRange.parse(draft.range())
                    .toString();
        } catch (IllegalArgumentException e) {
            throw InvalidInputException.of("range", "kasl.access.error.invalid-range");
        }
        IpRuleScope scope = draft.scope() == null ? IpRuleScope.ADMIN : draft.scope();
        if (scope == IpRuleScope.SITE && draft.kind() != IpRuleKind.BLOCK) {
            throw InvalidInputException.of("scope", "kasl.access.error.scope-block-only");
        }
        Instant expiresAt = draft.expiresAt();
        if (expiresAt == null && draft.kind() == IpRuleKind.ALLOW_EXCEPTION) {
            throw InvalidInputException.of("expiresAt", "kasl.access.error.expiry-required");
        }
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            throw InvalidInputException.of("expiresAt", "kasl.access.error.expiry-past");
        }
        return new Checked(draft.kind(), canonical, scope, expiresAt, checkedReason);
    }

    private static String requireReason(@Nullable String reason) {
        if (reason == null || reason.isBlank()) {
            throw InvalidInputException.of("reason", "kasl.access.error.reason-required");
        }
        String stripped = reason.strip();
        if (stripped.length() > MAX_REASON_LENGTH) {
            throw InvalidInputException.of("reason", "kasl.access.error.reason-too-long", MAX_REASON_LENGTH);
        }
        return stripped;
    }

    private IpAccessRule insert(Checked checked, Instant now, Map<String, Object> extraDetail) {
        Long createdBy = currentAdminId();
        long id;
        try {
            id = repository.insert(checked.kind(), checked.range(), checked.scope(), checked.expiresAt(),
                    checked.reason(), createdBy, now);
        } catch (DuplicateKeyException e) {
            // 두 관리자가 같은 규칙을 동시에 넣었다.
            throw new ConflictException("kasl.access.error.duplicate", checked.range());
        }
        AuditEntry.Builder entry = AuditEntry.builder(AccessAuditAction.RULE_ADD)
                .target(TARGET_RULE, id, checked.range())
                .detail("kind", checked.kind()
                        .name())
                .detail("scope", checked.scope()
                        .name())
                .detail("expires_at", checked.expiresAt() == null
                        ? null
                        : checked.expiresAt()
                                .toString())
                .detail("reason", checked.reason());
        extraDetail.forEach(entry::detail);
        auditLog.record(entry.build());
        if (checked.kind() == IpRuleKind.BLOCK) {
            Map<String, @Nullable Object> payload = new LinkedHashMap<>();
            payload.put("range", checked.range());
            payload.put("scope", checked.scope()
                    .name());
            payload.put("expiresAt", checked.expiresAt() == null
                    ? null
                    : checked.expiresAt()
                            .toString());
            // 사유는 넣지 않는다: 사람이 적는 글이라 이름·연락처 같은 식별 값이 섞일 수 있고, 이 기록은 서버 밖에도 올라가
            // 보관 날수 동안 지울 수 없다.
            // 다시 만든 규칙의 사유는 고정된 글이고, 원래 사유는 감사 로그에 있다
            replayLog.record(REPLAY_BLOCK_ADD, ReplayTarget.of(TARGET_RULE, id), payload);
        }
        cache.invalidateAfterCompletion();
        return new IpAccessRule(id, checked.kind(), checked.range(), checked.scope(), checked.expiresAt(),
                checked.reason(), createdBy, now);
    }

    private void delete(IpAccessRule rule, String reason, Instant now, Map<String, Object> extraDetail) {
        repository.delete(rule.id());
        AuditEntry.Builder entry = AuditEntry.builder(AccessAuditAction.RULE_REMOVE)
                .target(TARGET_RULE, rule.id(), rule.range())
                .detail("kind", rule.kind()
                        .name())
                .detail("scope", rule.scope()
                        .name())
                .detail("expires_at", rule.expiresAt() == null
                        ? null
                        : rule.expiresAt()
                                .toString())
                .detail("reason", reason);
        extraDetail.forEach(entry::detail);
        auditLog.record(entry.build());
        recordBlockRemoval(rule, now);
        cache.invalidateAfterCompletion();
    }

    /** 적용 중이던 차단을 풀면 다시 적용 기록에 남긴다. 만료된 차단은 복원해도 적용되지 않으므로 남기지 않는다. */
    private void recordBlockRemoval(IpAccessRule rule, Instant now) {
        if (rule.kind() == IpRuleKind.BLOCK && rule.activeAt(now)) {
            replayLog.record(REPLAY_BLOCK_REMOVE, ReplayTarget.of(TARGET_RULE, rule.id()),
                    Map.of("range", rule.range()));
        }
    }

    private @Nullable Long currentAdminId() {
        AuditActor actor = contextProvider.current()
                .actor();
        return actor.type() == AuditActorType.ADMIN ? actor.id() : null;
    }

    private static boolean outlasts(IpAccessRule rule, Instant until) {
        Instant expiresAt = rule.expiresAt();
        return expiresAt == null || !expiresAt.isBefore(until);
    }

    /** 대역의 첫 주소. 차단 규칙에 걸리는지 볼 때 쓴다. */
    private static InetAddress firstAddress(String range) {
        int slash = range.indexOf('/');
        return IpRange.parseAddress(slash < 0 ? range : range.substring(0, slash))
                .orElseThrow(() -> new IllegalStateException("표준 표기의 대역에서 주소를 읽지 못했습니다"));
    }

    private static BlockedAccess toBlockedAccess(AuditRecord record) {
        Map<String, @Nullable Object> detail = record.detail();
        IpAccessVerdict verdict;
        try {
            verdict = IpAccessVerdict.valueOf(String.valueOf(detail.get("verdict")));
        } catch (IllegalArgumentException e) {
            verdict = IpAccessVerdict.BLOCKED;
        }
        Object ruleId = detail.get("rule_id");
        return new BlockedAccess(record.occurredAt(), record.ip(), IpRuleScope.ADMIN.name()
                .equals(detail.get("area")), verdict, ruleId instanceof Number number ? number.longValue() : null);
    }

    private record Checked(IpRuleKind kind, String range, IpRuleScope scope, @Nullable Instant expiresAt,
            String reason) {
    }
}
