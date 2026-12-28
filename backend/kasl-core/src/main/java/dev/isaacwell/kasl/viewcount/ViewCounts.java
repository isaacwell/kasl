package dev.isaacwell.kasl.viewcount;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.internal.KnownBots;
import dev.isaacwell.kasl.viewcount.internal.ViewCountRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 글별 조회수 (코어 선택 기능). 쓰려는 기능만 부른다.
 *
 * <pre>
 * // 공개 상세를 돌려주는 서비스 메소드에서 (공개 API와 첫 HTML이 같은 메소드를 쓴다)
 * viewCounts.record(Owner.of("notice", id));
 * long views = viewCounts.get(Owner.of("notice", id));
 * </pre>
 *
 * <ul>
 * <li><b>저장</b>: 글 테이블이 아니라 {@code kasl.view_count(owner_type, owner_id, count)}에 둔다. 글 행을 갱신하지 않으므로 관리자가 고칠 때 동시 수정
 * 충돌(409)이 잘못 뜨지 않는다.
 * <li><b>중복 판단</b>: 방문자(IPv4 주소, IPv6는 /64 대역: 횟수 제한과 같은 단위)와 글을 <b>날마다 바뀌는 비밀 값</b>으로 해시해 메모리에만 둔다. 같은 방문자가 같은 글을 하루에
 * 여러 번 봐도 한 번으로 센다. User-Agent는 방문자를 가르는 데 쓰지 않는다(보내는 쪽이 바꿀 수 있는 값이다): 같은 주소를 함께 쓰는 사람들(사무실, 학교)은 한 사람으로 세어진다. DB에도
 * 로그에도 IP를 남기지 않는다. 비밀 값은 프로세스 안에서 만들고 날짜(한국 시간)가 바뀌면 버리므로, 지난 날의 해시로 방문자를 되짚을 수 없다.
 * <li><b>봇</b>: 알려진 봇의 User-Agent({@link KnownBots})와 User-Agent가 없는 요청은 세지 않는다.
 * <li><b>기록</b>: 메모리에 모았다가 1분마다 DB에 더한다({@link #flush}). 앱이 갑자기 죽으면 최대 1분치가 빠진다. 앱 서버에 남는 상태는 잃어도 되는 이 값뿐이다.
 * <li><b>집계 시점</b>: 상세 조회(GET) 때 서버가 센다. 조회수를 올리는 쓰기 API는 없다.
 * </ul>
 *
 * <p>
 * 앱이 여러 개면 중복 판단은 인스턴스마다 따로라, 같은 방문자가 두 인스턴스에 번갈아 닿으면 두 번까지 세어질 수 있다. 통계용 값이라 받아들인다.
 */
public class ViewCounts implements DisposableBean {

    /**
     * 하루 동안 기억하는 "이미 센 조회"의 상한. 넘으면 비우고 다시 모은다(그날 일부가 한 번 더 세어질 수 있다).
     *
     * <p>
     * 방문자의 단위에 User-Agent가 없으므로 주소 하나가 채울 수 있는 칸은 글의 수만큼뿐이다. 비우게 만들어 조회수 하나를 더 올리려면 그때마다 50만 칸을 다시 채워야 하므로, 가득 찼을 때 세기를
     * 멈추는 것(주소가 많은 한 사람이 그날의 조회수를 멈출 수 있다)보다 비우는 쪽을 유지한다.
     */
    static final int MAX_SEEN = 500_000;

    private static final String HMAC = "HmacSHA256";

    private final ViewCountRepository repository;

    private final TransactionTemplate transactions;

    private final @Nullable ClientIpResolver clientIpResolver;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    private final Set<Long> seen = ConcurrentHashMap.newKeySet();

    private final Object lock = new Object();

    private Map<Owner, Long> pending = new HashMap<>();

    private @Nullable LocalDate secretDate;

    private byte[] secret = new byte[0];

    /**
     * @param jdbcClient
     *            DB 접근
     * @param transactionManager
     *            트랜잭션 관리자
     * @param clientIpResolver
     *            방문자 IP 판정. 웹 서버가 없는 실행 모드(서버 명령)에서는 {@code null}이고 그때는 아무것도 세지 않는다
     * @param clock
     *            현재 시각의 출처
     */
    public ViewCounts(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            @Nullable ClientIpResolver clientIpResolver, Clock clock) {
        this.repository = new ViewCountRepository(jdbcClient);
        this.transactions = new TransactionTemplate(transactionManager);
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
    }

    /**
     * 지금 처리 중인 웹 요청을 그 글의 조회로 센다. 웹 요청 밖(예약 작업, 서버 명령)에서 부르면 아무것도 하지 않는다.
     *
     * @return 새 조회로 세었는지(봇이거나 오늘 이미 센 방문자면 거짓)
     */
    public boolean record(Owner owner) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servlet)) {
            return false;
        }
        return record(owner, servlet.getRequest());
    }

    /**
     * 그 요청을 그 글의 조회로 센다.
     *
     * @return 새 조회로 세었는지
     */
    public boolean record(Owner owner, HttpServletRequest request) {
        ClientIpResolver resolver = clientIpResolver;
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        if (resolver == null || !"GET".equals(request.getMethod()) || KnownBots.isBot(userAgent)) {
            return false;
        }
        // 방문자 한 사람의 단위는 횟수 제한과 같다(IPv4 주소, IPv6 /64). User-Agent는 넣지 않는다: 보내는 쪽이 마음대로 바꾸는 값이라
        // 넣으면 한 사람이 값을 바꿔 가며 조회수를 얼마든지 올린다.
        String visitor = resolver.resolve(request)
                .rateLimitKey();
        synchronized (lock) {
            long fingerprint = fingerprint(visitor, owner);
            if (seen.size() >= MAX_SEEN) {
                seen.clear();
            }
            if (!seen.add(fingerprint)) {
                return false;
            }
            pending.merge(owner, 1L, Long::sum);
            return true;
        }
    }

    /**
     * 그 글의 조회수. DB에 반영된 값에 이 인스턴스가 아직 반영하지 않은 값을 더한다.
     */
    public long get(Owner owner) {
        long stored = repository.count(owner);
        synchronized (lock) {
            return stored + pending.getOrDefault(owner, 0L);
        }
    }

    /**
     * 여러 글의 조회수(목록 화면용). 한 번도 조회되지 않은 글은 0이다.
     *
     * @param ownerType
     *            소유자 종류
     * @param ids
     *            글의 id들
     * @return id → 조회수(받은 순서대로)
     */
    public Map<Long, Long> get(String ownerType, Collection<Long> ids) {
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Long id : ids) {
            counts.put(id, 0L);
        }
        if (ids.isEmpty()) {
            return counts;
        }
        repository.putCounts(ownerType, ids, counts);
        synchronized (lock) {
            for (Map.Entry<Owner, Long> entry : pending.entrySet()) {
                Owner owner = entry.getKey();
                if (owner.type()
                        .equals(ownerType)) {
                    counts.computeIfPresent(owner.id(), (id, count) -> count + entry.getValue());
                }
            }
        }
        return counts;
    }

    /**
     * 메모리에 모은 조회를 DB에 더한다. 예약 작업이 1분마다 부른다. 실패하면 모은 값을 되돌려 다음에 다시 더한다.
     *
     * @return 반영한 글의 수
     */
    public int flush() {
        Map<Owner, Long> batch;
        synchronized (lock) {
            if (pending.isEmpty()) {
                return 0;
            }
            batch = pending;
            pending = new HashMap<>();
        }
        try {
            transactions.executeWithoutResult(status -> {
                for (Map.Entry<Owner, Long> entry : batch.entrySet()) {
                    repository.add(entry.getKey(), entry.getValue());
                }
            });
        } catch (RuntimeException e) {
            synchronized (lock) {
                batch.forEach((owner, count) -> pending.merge(owner, count, Long::sum));
            }
            throw e;
        }
        return batch.size();
    }

    /**
     * 그 글의 조회수를 지운다. 글을 영구 삭제하는 기능이 부른다(남겨도 해는 없지만 찌꺼기 행이 된다).
     */
    public void delete(Owner owner) {
        synchronized (lock) {
            pending.remove(owner);
        }
        repository.delete(owner);
    }

    /**
     * 앱이 정상 종료할 때 남은 조회를 반영한다.
     */
    @Override
    public void destroy() {
        flush();
    }

    /** 방문자와 글의 조합을 오늘의 비밀 값으로 해시한 값(앞 8바이트). 날짜가 바뀌면 비밀 값과 기억을 버린다. */
    private long fingerprint(String visitor, Owner owner) {
        LocalDate today = KstTime.today(clock);
        if (!today.equals(secretDate)) {
            byte[] fresh = new byte[32];
            random.nextBytes(fresh);
            secret = fresh;
            secretDate = today;
            seen.clear();
        }
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(secret, HMAC));
            mac.update(visitor.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            mac.update(owner.toString()
                    .getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(mac.doFinal())
                    .getLong();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }
}
