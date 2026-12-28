package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.security.internal.RateLimitRepository;
import dev.isaacwell.kasl.security.internal.RateLimitRepository.Counted;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * DB 기반 횟수 제한기 ({@code kasl.rate_limit}).
 *
 * <p>
 * 종류와 키(보통 방문자 IP, IPv6는 /64 대역)마다 고정 창으로 센다: 첫 요청에서 창이 시작하고, 창이 끝나면 다음 요청이 새 창을 연다. DB에 두므로 앱 여러 개가 함께 세고 재시작해도 유지된다.
 * 시각은 DB가 아니라 {@link Clock}에서 가져온다(테스트가 시간을 옮긴다).
 *
 * <p>
 * 세는 일은 부른 쪽의 트랜잭션과 따로 커밋한다. 로그인 실패처럼 업무 트랜잭션이 되돌려져도 센 횟수는 남아야 하기 때문이다.
 *
 * <p>
 * 쓰는 방법은 둘이다.
 * <ul>
 * <li>요청 수 제한: 요청마다 {@link #hit}을 부르고 {@link RateLimitResult#allowed()}가 거짓이면 429로 답한다(공개 API, 검색, 예외 목록의 API는 코어의 필터가
 * 한다).
 * <li>실패 횟수 잠금(로그인): 시도 전에 {@link #peek}으로 잠겼는지 보고, 실패하면 {@link #hit}, 성공하면 {@link #reset}을 부른다.
 * </ul>
 */
public class RateLimiter {

    private final RateLimitRepository repository;

    private final TransactionTemplate newTransaction;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param transactionManager
     *            세는 일을 따로 커밋하는 데 쓴다
     * @param clock
     *            현재 시각의 출처
     */
    public RateLimiter(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        this.repository = new RateLimitRepository(jdbcClient);
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * 한 번을 세고 한도 안인지 돌려준다. 한도를 넘은 뒤의 요청도 센다(창은 늘어나지 않는다).
     *
     * @param policy
     *            정책
     * @param key
     *            세는 단위(방문자 IP는 {@link ClientAddress#rateLimitKey()})
     */
    public RateLimitResult hit(RateLimitPolicy policy, String key) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(policy.window());
        Counted counted = newTransaction.execute(status -> repository.hit(policy.kind(), key, now, expiresAt));
        if (counted == null) {
            throw new IllegalStateException("횟수 제한 결과를 읽지 못했습니다");
        }
        return toResult(policy, counted, now);
    }

    /**
     * 세지 않고 지금 상태만 본다. 창이 끝났거나 센 적이 없으면 0회다.
     */
    public RateLimitResult peek(RateLimitPolicy policy, String key) {
        Instant now = clock.instant();
        Optional<Counted> counted = repository.peek(policy.kind(), key, now);
        if (counted.isEmpty()) {
            return new RateLimitResult(true, 0, policy.limit(), Duration.ZERO);
        }
        Counted current = counted.get();
        // 보기만 할 때는 "다음 한 번이 허용되는가"를 답한다.
        return new RateLimitResult(current.count() < policy.limit(), current.count(), policy.limit(),
                Duration.between(now, current.expiresAt()));
    }

    /**
     * 센 것을 지운다(로그인 성공 뒤 실패 횟수 초기화).
     */
    public void reset(RateLimitPolicy policy, String key) {
        newTransaction.executeWithoutResult(status -> repository.delete(policy.kind(), key));
    }

    /**
     * 창이 끝난 행을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        return repository.deleteExpired(clock.instant());
    }

    private static RateLimitResult toResult(RateLimitPolicy policy, Counted counted, Instant now) {
        return new RateLimitResult(counted.count() <= policy.limit(), counted.count(), policy.limit(),
                Duration.between(now, counted.expiresAt()));
    }
}
