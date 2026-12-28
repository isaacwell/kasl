package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiKeyScope;
import dev.isaacwell.kasl.ai.internal.AiExceptions.AiLimitExceededException;
import dev.isaacwell.kasl.i18n.KstTime;
import java.sql.Date;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 사용량 기록({@code kasl.ai_usage})과 요청 횟수 한도. 금액은 세지 않는다: 금액 한도와 알림은 공급자 쪽(키별 프로젝트·작업 공간)에 맡긴다. 남기는 것은 토큰 수와 요청 수다.
 *
 * <p>
 * 호출하기 전에 줄을 하나 넣고(PENDING) 끝나면 토큰 수와 결과로 바꾼다. 관리자 하루 요청 수는 동시에 온 요청이 함께 넘지 못하게 DB 잠금(advisory lock)으로 줄을 세워 센다.
 */
public class AiUsageRepository {

    /** 관리자 하루 요청 수를 넘었다. */
    public static final String SCOPE_ADMIN_DAILY = "ADMIN_DAILY";

    /** 프로필: 단발 작업. */
    public static final String PROFILE_TASK = "TASK";

    /** 프로필: 관리자 챗봇. */
    public static final String PROFILE_ADMIN = "ADMIN_ASSISTANT";

    /** 프로필: 방문자 AI. */
    public static final String PROFILE_VISITOR = "VISITOR_ASSISTANT";

    /** 실패의 종류: 그 키의 사용 한도나 과금 문제로 공급자가 거절했다. */
    public static final String FAILURE_QUOTA = "QUOTA";

    /** 한도 확인의 줄을 세우는 잠금 번호("kasl.ai"의 임의 값). */
    private static final long LIMIT_LOCK = 5_418_210_601L;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate newTransaction;

    private final Clock clock;

    public AiUsageRepository(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * 호출 요청.
     *
     * @param actorId
     *            관리자. 방문자 호출이면 {@code null}
     * @param profile
     *            {@link #PROFILE_TASK} 등
     * @param continuation
     *            같은 질문의 도구 호출 반복에서 이어진 호출(관리자 하루 요청 수에 세지 않는다)
     * @param adminDailyLimit
     *            관리자 하루 요청 수 상한. 없으면 보지 않는다
     */
    public record Reservation(String task, String promptVersion, String provider, String model,
            @Nullable Long actorId, String profile, boolean continuation, @Nullable Integer adminDailyLimit) {
    }

    /**
     * 한도를 확인하고 호출 기록을 연다.
     *
     * @return 기록의 id
     * @throws AiLimitExceededException
     *             관리자 하루 요청 수를 넘을 때(아무것도 기록하지 않는다)
     */
    public long start(Reservation reservation) {
        Instant now = clock.instant();
        Long id = newTransaction.execute(status -> {
            Long actorId = reservation.actorId();
            Integer dailyLimit = reservation.adminDailyLimit();
            if (actorId != null && dailyLimit != null && !reservation.continuation()) {
                jdbcClient.sql("SELECT pg_advisory_xact_lock(:key)")
                        .param("key", LIMIT_LOCK)
                        .query((result, rowNumber) -> 0)
                        .single();
                if (requestsToday(actorId, now) >= dailyLimit) {
                    throw new AiLimitExceededException(SCOPE_ADMIN_DAILY);
                }
            }
            return jdbcClient.sql("""
                    INSERT INTO kasl.ai_usage (started_at, task, prompt_version, provider, model, actor_id, status,
                                               profile, continuation)
                    VALUES (:now, :task, :promptVersion, :provider, :model, :actorId, 'PENDING', :profile,
                            :continuation)
                    RETURNING id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("task", reservation.task())
                    .param("promptVersion", reservation.promptVersion())
                    .param("provider", reservation.provider())
                    .param("model", reservation.model())
                    .param("actorId", actorId, Types.BIGINT)
                    .param("profile", reservation.profile())
                    .param("continuation", reservation.continuation())
                    .query(Long.class)
                    .single();
        });
        if (id == null) {
            throw new IllegalStateException("사용량 기록의 id를 받지 못했습니다");
        }
        return id;
    }

    /**
     * 호출이 끝났다: 결과와 토큰 수를 적는다.
     *
     * @param failure
     *            실패했으면 그 종류({@code QUOTA} 등). 성공이면 {@code null}
     */
    public void complete(long id, String status, long inputTokens, long outputTokens, @Nullable String failure) {
        newTransaction.executeWithoutResult(transaction -> jdbcClient.sql("""
                UPDATE kasl.ai_usage
                   SET status = :status, finished_at = :now, input_tokens = :inputTokens,
                       output_tokens = :outputTokens, failure = :failure
                 WHERE id = :id AND status = 'PENDING'
                """)
                .param("status", status)
                .param("now", Timestamp.from(clock.instant()))
                .param("inputTokens", inputTokens)
                .param("outputTokens", outputTokens)
                .param("failure", failure, Types.VARCHAR)
                .param("id", id)
                .update());
    }

    /** 그 달의 요약(작업별). 요청이 많은 것부터. */
    public List<TaskUsage> byTask(YearMonth month) {
        return jdbcClient.sql("""
                SELECT task, count(*) AS requests, sum(input_tokens) AS input_tokens,
                       sum(output_tokens) AS output_tokens,
                       count(*) FILTER (WHERE status IN ('REFUSED', 'INVALID', 'FAILED')) AS failures
                  FROM kasl.ai_usage
                 WHERE started_at >= :from AND started_at < :to
                 GROUP BY task
                 ORDER BY requests DESC, task
                """)
                .param("from", Timestamp.from(start(month)))
                .param("to", Timestamp.from(start(month.plusMonths(1))))
                .query((result, rowNumber) -> new TaskUsage(String.valueOf(result.getString("task")), result.getLong(
                        "requests"), result.getLong("input_tokens"), result.getLong("output_tokens"),
                        result.getLong(
                                "failures")))
                .list();
    }

    /** 그 관리자가 오늘(한국 시간) 한 요청 수. */
    public int requestsToday(long adminId) {
        return requestsToday(adminId, clock.instant());
    }

    private int requestsToday(long adminId, Instant now) {
        Instant dayStart = KstTime.startOfDay(KstTime.toDate(now));
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.ai_usage
                 WHERE actor_id = :actorId AND started_at >= :from AND NOT continuation
                """)
                .param("actorId", adminId)
                .param("from", Timestamp.from(dayStart))
                .query(Integer.class)
                .single();
    }

    /**
     * 그 키가 공급자의 한도에 닿아 있는지: 그 키를 쓴 마지막 결과(성공 또는 한도 거절)가 한도 거절이고 그때가 {@code since} 뒤면 그 시각.
     */
    public Optional<Instant> quotaReachedSince(AiKeyScope scope, Instant since) {
        List<String> profiles = profilesOf(scope);
        if (profiles.isEmpty()) {
            return Optional.empty();
        }
        return jdbcClient.sql("""
                SELECT started_at, failure FROM kasl.ai_usage
                 WHERE profile IN (:profiles) AND started_at >= :since
                   AND (status = 'OK' OR failure = 'QUOTA')
                 ORDER BY started_at DESC, id DESC
                 LIMIT 1
                """)
                .param("profiles", profiles)
                .param("since", Timestamp.from(since))
                .query((result, rowNumber) -> FAILURE_QUOTA.equals(result.getString("failure"))
                        ? Optional.of(result.getTimestamp("started_at")
                                .toInstant())
                        : Optional.<Instant>empty())
                .optional()
                .flatMap(found -> found);
    }

    /** 그 키를 쓰는 프로필. 관리자 키는 단발 작업과 관리자 챗봇, 방문자 키는 방문자 AI다. */
    static List<String> profilesOf(AiKeyScope scope) {
        return switch (scope) {
            case ADMIN -> List.of(PROFILE_TASK, PROFILE_ADMIN);
            case VISITOR -> List.of(PROFILE_VISITOR);
            case MEMBER -> List.of();
        };
    }

    /**
     * 끝났다는 기록 없이 오래 남은 PENDING을 실패로 닫는다(앱이 호출 중에 죽은 경우).
     *
     * @return 닫은 수
     */
    public int closeStale(Instant startedBefore) {
        Integer closed = newTransaction.execute(status -> jdbcClient.sql("""
                UPDATE kasl.ai_usage
                   SET status = 'FAILED', finished_at = :now, failure = 'ERROR'
                 WHERE status = 'PENDING' AND started_at < :before
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("before", Timestamp.from(startedBefore))
                .update());
        return closed == null ? 0 : closed;
    }

    /** 보관 기간이 지난 기록을 지운다. */
    public int purgeBefore(Instant before) {
        Integer purged = newTransaction.execute(status -> jdbcClient.sql(
                "DELETE FROM kasl.ai_usage WHERE started_at < :before AND status <> 'PENDING'")
                .param("before", Timestamp.from(before))
                .update());
        newTransaction.executeWithoutResult(status -> jdbcClient.sql(
                "DELETE FROM kasl.ai_assistant_stat WHERE day < :day")
                .param("day", Date.valueOf(KstTime.toDate(before)))
                .update());
        return purged == null ? 0 : purged;
    }

    private static Instant start(YearMonth month) {
        return KstTime.startOfDay(month.atDay(1));
    }

    /**
     * 작업 하나의 그 달 사용량.
     *
     * @param task
     *            작업
     * @param requests
     *            요청 수
     * @param inputTokens
     *            입력 토큰
     * @param outputTokens
     *            출력 토큰
     * @param failures
     *            결과를 쓰지 못한 요청 수(거절, 형식 오류, 실패)
     */
    public record TaskUsage(String task, long requests, long inputTokens, long outputTokens, long failures) {
    }

    /** 통계 한 줄을 올린다(방문자 AI·관리자 챗봇의 사건 횟수, 대화 내용은 저장하지 않는다). */
    public void countEvent(String profile, String event) {
        LocalDate day = KstTime.toDate(clock.instant());
        jdbcClient.sql("""
                INSERT INTO kasl.ai_assistant_stat (day, profile, event, hits) VALUES (:day, :profile, :event, 1)
                ON CONFLICT (day, profile, event) DO UPDATE SET hits = kasl.ai_assistant_stat.hits + 1
                """)
                .param("day", Date.valueOf(day))
                .param("profile", profile)
                .param("event", event)
                .update();
    }

    /** 그 달의 프로필별 사건 횟수. */
    public List<EventStat> events(YearMonth month) {
        return jdbcClient.sql("""
                SELECT profile, event, sum(hits) AS hits FROM kasl.ai_assistant_stat
                 WHERE day >= :from AND day <= :to GROUP BY profile, event ORDER BY profile, event
                """)
                .param("from", Date.valueOf(month.atDay(1)))
                .param("to", Date.valueOf(month.atEndOfMonth()))
                .query((result, rowNumber) -> new EventStat(String.valueOf(result.getString("profile")), String
                        .valueOf(result.getString("event")), result.getLong("hits")))
                .list();
    }

    /** 사건 횟수 한 줄. */
    public record EventStat(String profile, String event, long hits) {
    }
}
