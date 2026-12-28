package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.CachePurger;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.MediaUrls;
import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 디스크 삭제와 캐시 퍼지의 대기열 ({@code kasl.file_purge_job}).
 *
 * <p>
 * 파일 행을 지우거나 비공개로 바꾸는 트랜잭션이 {@link #enqueue}로 할 일을 함께 넣는다. 트랜잭션이 되돌려지면 할 일도 사라져 디스크의 파일은 그대로 남는다. 커밋되면 <b>바로</b> 한 번
 * 실행하고, 실패하면(디스크 오류, Cloudflare 응답 없음) 예약 작업이 1분마다 다시 한다. 앱이 커밋 직후에 죽어도 할 일이 DB에 남아 있어 다음 실행에서 처리된다. 삭제와 퍼지는 여러 번 해도
 * 결과가 같다.
 *
 * <p>
 * 끝낼 때까지 포기하지 않는다. 지우지 못한 파일은 캐시에서 계속 나가므로, 원인(만료된 토큰 등)을 고치면 저절로 끝나야 한다. 하루 동안 실패하면 간격만 한 시간으로 늘린다. 오래 실패하는 것은
 * {@link FilePurgeAlerts}가 알린다. 일관성 점검은 이 대기열의 파일을 "아는 파일"로 세어 보고하지 않는다.
 */
public class FilePurgeJobs {

    /** 다시 시도하는 간격. */
    public static final Duration RETRY_INTERVAL = Duration.ofMinutes(1);

    /** 이 횟수만큼 실패하면(하루) 간격을 {@link #SLOW_RETRY_INTERVAL}로 늘린다. */
    public static final int FAST_ATTEMPTS = 1440;

    /** 하루 넘게 실패한 할 일을 다시 시도하는 간격. */
    public static final Duration SLOW_RETRY_INTERVAL = Duration.ofHours(1);

    private static final int BATCH_SIZE = 200;

    private static final int MAX_ERROR_LENGTH = 300;

    private static final Logger log = LoggerFactory.getLogger(FilePurgeJobs.class);

    private final JdbcClient jdbcClient;

    private final FileStore store;

    private final CachePurger purger;

    private final MediaUrls mediaUrls;

    private final Clock clock;

    private final TransactionTemplate newTransaction;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param store
     *            저장소
     * @param purger
     *            캐시 퍼지
     * @param mediaUrls
     *            저장 경로를 주소로 바꾸는 도우미
     * @param clock
     *            현재 시각의 출처
     */
    public FilePurgeJobs(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, FileStore store,
            CachePurger purger, MediaUrls mediaUrls, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.store = store;
        this.purger = purger;
        this.mediaUrls = mediaUrls;
        this.clock = clock;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private record Job(long id, String storageKey, boolean deleteObject, boolean purgeCache, int attempts) {
    }

    /**
     * 지금 트랜잭션에 할 일을 넣고, 커밋 직후에 실행하도록 등록한다.
     *
     * @param storageKeys
     *            저장 경로들
     * @param deleteObject
     *            저장소에서 지울지
     * @param purgeCache
     *            캐시에서 지울지
     * @throws IllegalStateException
     *             진행 중인 트랜잭션이 없을 때
     */
    public void enqueue(Collection<String> storageKeys, boolean deleteObject, boolean purgeCache) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("삭제·퍼지 할 일은 파일을 바꾸는 트랜잭션 안에서 넣어야 합니다");
        }
        if (storageKeys.isEmpty() || (!deleteObject && !purgeCache)) {
            return;
        }
        Timestamp now = Timestamp.from(clock.instant());
        List<Long> ids = new ArrayList<>();
        for (String key : storageKeys) {
            ids.add(jdbcClient
                    .sql("""
                            INSERT INTO kasl.file_purge_job (storage_key, delete_object, purge_cache, next_attempt_at, created_at)
                            VALUES (:key, :deleteObject, :purgeCache, :now, :now)
                            RETURNING id
                            """)
                    .param("key", key)
                    .param("deleteObject", deleteObject)
                    .param("purgeCache", purgeCache)
                    .param("now", now)
                    .query(Long.class)
                    .single());
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                try {
                    run(ids);
                } catch (RuntimeException e) {
                    // 커밋은 이미 끝났다. 할 일은 DB에 남아 있고 예약 작업이 다시 한다.
                    log.warn("커밋 직후의 파일 삭제·퍼지 실패(1분 뒤 다시 시도): {}", e.getClass()
                            .getSimpleName());
                }
            }
        });
    }

    /**
     * 다시 시도할 때가 된 할 일을 실행한다. 예약 작업이 1분마다 부른다.
     *
     * @return 끝낸 할 일의 수
     */
    public int runPending() {
        int done = 0;
        int processed;
        do {
            int[] result = runBatch(null);
            processed = result[0];
            done += result[1];
        } while (processed == BATCH_SIZE);
        return done;
    }

    /**
     * 그 저장 경로를 지우려던 할 일을 없앤다. 같은 경로에 사본을 다시 만들 때 부른다(같은 파일과 기준점의 og 사본, 사본 다시 만들기). 남겨 두면 다시 시도하던 삭제가 새 파일을 지운다.
     */
    public void forgetDeletion(String storageKey) {
        jdbcClient.sql("DELETE FROM kasl.file_purge_job WHERE storage_key = :key AND delete_object")
                .param("key", storageKey)
                .update();
    }

    /**
     * 그 시각 전에 넣었는데 한 번 넘게 실패하고 아직 끝내지 못한 할 일의 요약.
     */
    public Stuck stuckSince(Instant createdBefore) {
        return jdbcClient.sql("""
                SELECT count(DISTINCT storage_key) FILTER (WHERE purge_cache),
                       count(DISTINCT storage_key) FILTER (WHERE NOT purge_cache),
                       min(created_at),
                       (array_agg(last_error ORDER BY next_attempt_at DESC, id DESC))[1]
                  FROM kasl.file_purge_job
                 WHERE attempts > 0 AND created_at <= :before
                """)
                .param("before", Timestamp.from(createdBefore))
                .query((result, rowNumber) -> {
                    Timestamp oldest = result.getTimestamp(3);
                    return new Stuck(result.getInt(1), result.getInt(2), oldest == null ? null : oldest.toInstant(),
                            result.getString(4));
                })
                .single();
    }

    /**
     * 오래 끝내지 못한 할 일의 요약.
     *
     * @param cache
     *            캐시에 남아 있을 수 있는 파일의 수(디스크에도 남았을 수 있다)
     * @param diskOnly
     *            디스크에만 남은 파일의 수. 공개하지 않은 파일이라 캐시에는 없다
     * @param oldest
     *            그 가운데 가장 먼저 넣은 시각. 없으면 {@code null}
     * @param lastError
     *            가장 최근의 오류. 주소나 파일 이름은 들어 있지 않다. 없으면 {@code null}
     */
    public record Stuck(int cache, int diskOnly, @Nullable Instant oldest, @Nullable String lastError) {

        /** 파일의 수. */
        public int total() {
            return cache + diskOnly;
        }
    }

    /** 아직 끝내지 못한 할 일의 수. */
    public int count() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.file_purge_job")
                .query(Integer.class)
                .single();
    }

    private void run(List<Long> ids) {
        runBatch(ids);
    }

    /** 할 일 한 묶음을 잠그고 실행한다. 돌려주는 값은 {처리한 수, 끝낸 수}. */
    private int[] runBatch(@Nullable List<Long> ids) {
        int[] result = newTransaction.execute(status -> {
            List<Job> jobs = lockJobs(ids);
            return new int[]{jobs.size(), execute(jobs)};
        });
        return result == null ? new int[]{0, 0} : result;
    }

    private List<Job> lockJobs(@Nullable List<Long> ids) {
        if (ids != null) {
            return jdbcClient.sql("""
                    SELECT id, storage_key, delete_object, purge_cache, attempts
                      FROM kasl.file_purge_job
                     WHERE id IN (:ids)
                     ORDER BY id
                       FOR UPDATE SKIP LOCKED
                    """)
                    .param("ids", ids)
                    .query(FilePurgeJobs::mapJob)
                    .list();
        }
        return jdbcClient.sql("""
                SELECT id, storage_key, delete_object, purge_cache, attempts
                  FROM kasl.file_purge_job
                 WHERE next_attempt_at <= :now
                 ORDER BY next_attempt_at, id
                 LIMIT :limit
                   FOR UPDATE SKIP LOCKED
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("limit", BATCH_SIZE)
                .query(FilePurgeJobs::mapJob)
                .list();
    }

    private static Job mapJob(ResultSet result, int rowNumber) throws SQLException {
        return new Job(result.getLong("id"), result.getString("storage_key"), result.getBoolean("delete_object"),
                result.getBoolean("purge_cache"), result.getInt("attempts"));
    }

    private int execute(List<Job> jobs) {
        List<Job> deleted = new ArrayList<>();
        for (Job job : jobs) {
            if (!job.deleteObject()) {
                deleted.add(job);
                continue;
            }
            try {
                store.delete(job.storageKey());
                deleted.add(job);
            } catch (IOException | RuntimeException e) {
                fail(job, "디스크 삭제 실패: " + e.getClass()
                        .getSimpleName());
            }
        }
        List<Job> toPurge = deleted.stream()
                .filter(Job::purgeCache)
                .toList();
        String purgeError = null;
        if (!toPurge.isEmpty()) {
            try {
                purger.purge(toPurge.stream()
                        .map(job -> mediaUrls.url(job.storageKey()))
                        .toList());
            } catch (CachePurger.CachePurgeException e) {
                // 캐시 서비스의 답(권한 없음 등)을 담은 글이다. 주소와 토큰은 들어 있지 않다
                purgeError = e.getMessage();
            } catch (RuntimeException e) {
                purgeError = "캐시 퍼지 실패: " + e.getClass()
                        .getSimpleName();
            }
        }
        int done = 0;
        for (Job job : deleted) {
            if (purgeError != null && job.purgeCache()) {
                fail(job, purgeError);
                continue;
            }
            jdbcClient.sql("DELETE FROM kasl.file_purge_job WHERE id = :id")
                    .param("id", job.id())
                    .update();
            done++;
        }
        return done;
    }

    private void fail(Job job, String error) {
        int attempts = job.attempts() + 1;
        Instant now = clock.instant();
        if (attempts == FAST_ATTEMPTS) {
            log.error("파일 삭제·퍼지를 {}번 실패해 앞으로는 한 시간마다 다시 시도합니다: job={}, {}", attempts, job.id(), error);
        }
        jdbcClient.sql("""
                UPDATE kasl.file_purge_job
                   SET attempts = :attempts, last_error = :error, next_attempt_at = :next
                 WHERE id = :id
                """)
                .param("attempts", attempts)
                .param("error", error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error)
                .param("next", Timestamp.from(now.plus(attempts < FAST_ATTEMPTS
                        ? RETRY_INTERVAL
                        : SLOW_RETRY_INTERVAL)))
                .param("id", job.id())
                .update();
    }
}
