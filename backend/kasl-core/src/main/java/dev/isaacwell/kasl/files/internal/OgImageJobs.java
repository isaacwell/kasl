package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.ImageFormat;
import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor.Rendered;
import dev.isaacwell.kasl.files.ImageProcessor.Source;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageTransform;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.internal.FileRepository.FileRow;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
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
 * 공유 이미지({@code og}) 사본 만들기의 대기열 ({@code kasl.file_og_job}).
 *
 * <p>
 * <b>글 저장 트랜잭션 안에서 만들지 않는다.</b> 대표 이미지 연결이 생기거나 그 기준점이 바뀌는 트랜잭션이 {@link #enqueue}로 할 일만 넣는다. 커밋된 뒤에 imaging을 불러 만들고,
 * 실패하면(imaging이 멈춤) 예약 작업이 1분마다 다시 한다. 그래서 imaging이 멈춰도 글 저장은 된다. 글 저장이 되돌려지면 할 일도 사라진다.
 *
 * <p>
 * 사본은 파일과 기준점의 조합마다 하나다. 이름은 {@code og-<가로 천분율>-<세로 천분율>}이다(가운데는 {@code og-500-500}). 같은 파일을 두 글이 다른 기준점으로 대표 이미지에 써도
 * 겹치지 않는다. 새 사본을 만들 때, 어느 대표 이미지 연결도 쓰지 않게 된 옛 {@code og} 사본은 지운다.
 */
public class OgImageJobs implements AutoCloseable {

    /** 다시 시도하는 간격. */
    public static final Duration RETRY_INTERVAL = Duration.ofMinutes(1);

    /** 이 횟수만큼 실패하면 포기한다(하루). */
    public static final int MAX_ATTEMPTS = 1440;

    /** {@code og} 사본 이름의 앞부분. */
    public static final String NAME_PREFIX = "og-";

    private static final int BATCH_SIZE = 50;

    private static final int MAX_ERROR_LENGTH = 300;

    private static final BigDecimal CENTER = new BigDecimal("0.5");

    private static final Logger log = LoggerFactory.getLogger(OgImageJobs.class);

    private final JdbcClient jdbcClient;

    private final FileRepository repository;

    private final FileStore store;

    private final ImageProcessor processor;

    private final FilePurgeJobs purgeJobs;

    private final FileOwnerTypes ownerTypes;

    private final Clock clock;

    private final TransactionTemplate transaction;

    private final @Nullable ExecutorService executor;

    private record Job(long id, long fileId, String variantName, BigDecimal focalX, BigDecimal focalY, int attempts) {
    }

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param repository
     *            파일 테이블
     * @param store
     *            저장소
     * @param processor
     *            이미지 처리기
     * @param purgeJobs
     *            삭제·퍼지 대기열(쓰지 않게 된 옛 사본을 지운다)
     * @param ownerTypes
     *            등록된 소유자 종류(대표 이미지의 자리)
     * @param clock
     *            현재 시각의 출처
     * @param async
     *            커밋 뒤의 실행을 요청 처리 스레드 밖에서 할지. {@code false}면 커밋한 스레드에서 바로 실행한다(테스트)
     */
    public OgImageJobs(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            FileRepository repository, FileStore store, ImageProcessor processor, FilePurgeJobs purgeJobs,
            FileOwnerTypes ownerTypes, Clock clock, boolean async) {
        this.jdbcClient = jdbcClient;
        this.repository = repository;
        this.store = store;
        this.processor = processor;
        this.purgeJobs = purgeJobs;
        this.ownerTypes = ownerTypes;
        this.clock = clock;
        // 커밋 직후의 실행은 끝난 트랜잭션의 연결이 아직 묶여 있는 채로 돈다. 쓰는 일은 모두 새 트랜잭션으로 한다.
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.executor = async ? newExecutor() : null;
    }

    /**
     * 그 기준점의 {@code og} 사본 이름. 기준점이 없으면 가운데다.
     */
    public static String variantName(@Nullable BigDecimal focalX, @Nullable BigDecimal focalY) {
        return NAME_PREFIX + permille(focalX) + "-" + permille(focalY);
    }

    private static int permille(@Nullable BigDecimal value) {
        return (value == null ? CENTER : value).movePointRight(3)
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();
    }

    /**
     * 그 소유자 종류에서 그 자리가 대표 이미지의 자리인지.
     */
    public boolean representative(String ownerType, String role) {
        return ownerTypes.find(ownerType)
                .map(FileOwnerType::representativeRole)
                .filter(role::equals)
                .isPresent();
    }

    /**
     * 지금 트랜잭션에 "이 파일의 이 기준점으로 {@code og} 사본 만들기"를 넣고 커밋 뒤에 실행하도록 등록한다. 이미 있는 사본이면 아무 일도 하지 않는다. 처리기를 쓸 수 없으면(개발 환경에
     * imaging 설정이 없음) 넣지 않는다: 공유 이미지는 가장 가까운 폭의 사본으로 나간다.
     *
     * @throws IllegalStateException
     *             진행 중인 트랜잭션이 없을 때
     */
    public void enqueue(long fileDbId, @Nullable BigDecimal focalX, @Nullable BigDecimal focalY) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("og 사본 만들기는 연결을 바꾸는 트랜잭션 안에서 넣어야 합니다");
        }
        if (!processor.available()) {
            return;
        }
        String name = variantName(focalX, focalY);
        if (variantExists(fileDbId, name)) {
            return;
        }
        Timestamp now = Timestamp.from(clock.instant());
        long jobId = jdbcClient.sql("""
                INSERT INTO kasl.file_og_job (file_id, variant_name, focal_x, focal_y, next_attempt_at, created_at)
                VALUES (:fileId, :name, :x, :y, :now, :now)
                ON CONFLICT (file_id, variant_name)
                DO UPDATE SET status = 'PENDING', next_attempt_at = EXCLUDED.next_attempt_at
                RETURNING id
                """)
                .param("fileId", fileDbId)
                .param("name", name)
                .param("x", focalX == null ? CENTER : focalX)
                .param("y", focalY == null ? CENTER : focalY)
                .param("now", now)
                .query(Long.class)
                .single();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                ExecutorService background = executor;
                if (background == null) {
                    runQuietly(jobId);
                    return;
                }
                try {
                    background.execute(() -> runQuietly(jobId));
                } catch (RejectedExecutionException e) {
                    // 밀려 있다. 할 일은 DB에 남아 있고 예약 작업이 한다.
                    log.warn("og 사본 만들기가 밀려 예약 작업으로 넘겼습니다");
                }
            }
        });
    }

    /**
     * 다시 시도할 때가 된 할 일을 실행한다. 예약 작업이 1분마다 부른다. 한 장씩 처리한다.
     *
     * @return 만든 사본의 수
     */
    public int runPending() {
        List<Long> ids = jdbcClient.sql("""
                SELECT id FROM kasl.file_og_job
                 WHERE status = 'PENDING' AND next_attempt_at <= :now
                 ORDER BY next_attempt_at, id
                 LIMIT :limit
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("limit", BATCH_SIZE)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
        int made = 0;
        for (long id : ids) {
            if (runQuietly(id)) {
                made++;
            }
        }
        return made;
    }

    /** 아직 끝내지 못한 할 일의 수(포기한 것 포함). */
    public int count() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.file_og_job")
                .query(Integer.class)
                .single();
    }

    private boolean runQuietly(long jobId) {
        try {
            return run(jobId);
        } catch (RuntimeException e) {
            // 할 일은 DB에 남아 있고 예약 작업이 다시 한다.
            log.warn("og 사본을 만들지 못했습니다(1분 뒤 다시 시도): {}", e.getClass()
                    .getSimpleName());
            return false;
        }
    }

    private boolean run(long jobId) {
        Optional<Job> found = jdbcClient.sql("""
                SELECT id, file_id, variant_name, focal_x, focal_y, attempts
                  FROM kasl.file_og_job WHERE id = :id AND status = 'PENDING'
                """)
                .param("id", jobId)
                .query((result, rowNumber) -> new Job(result.getLong("id"), result.getLong("file_id"),
                        Objects.requireNonNull(result.getString("variant_name")),
                        Objects.requireNonNull(result.getBigDecimal("focal_x")),
                        Objects.requireNonNull(result.getBigDecimal("focal_y")), result.getInt("attempts")))
                .optional();
        if (found.isEmpty()) {
            return false;
        }
        Job job = found.get();
        Optional<FileRow> row = repository.findById(job.fileId());
        Optional<Source> source = row.flatMap(StoredImages::sourceOf);
        // 지워진 파일, 격리된 파일, 이미 있는 사본은 만들 것이 없다.
        boolean quarantined = row.map(fileRow -> fileRow.file()
                .quarantined())
                .orElse(false);
        if (row.isEmpty() || source.isEmpty() || quarantined || variantExists(job.fileId(), job.variantName())) {
            transaction.executeWithoutResult(status -> deleteJob(job.id()));
            return false;
        }
        StoredFile file = row.get()
                .file();
        Path original = null;
        Path target = null;
        try {
            original = store.createTempFile();
            target = store.createTempFile();
            try (InputStream content = store.open(file.storageKey())) {
                Files.copy(content, original, StandardCopyOption.REPLACE_EXISTING);
            }
            Source base = source.get();
            Rendered rendered = processor.render(new Source(original, base.format(), base.width(), base.height()),
                    ImageTransform.og(job.focalX()
                            .doubleValue(),
                            job.focalY()
                                    .doubleValue()),
                    target);
            return save(job, rendered, target);
        } catch (ImageProcessingException e) {
            fail(job, "imaging 실패: " + e.reason());
            return false;
        } catch (IOException e) {
            fail(job, "저장소 오류: " + e.getClass()
                    .getSimpleName());
            return false;
        } finally {
            deleteQuietly(original);
            deleteQuietly(target);
        }
    }

    /** 파일 행을 잠근 채로 사본을 저장소에 넣고 행을 만든다. 그 사이 파일이 지워졌으면 아무것도 남기지 않는다. */
    private boolean save(Job job, Rendered rendered, Path target) throws IOException {
        long size = Files.size(target);
        String[] storedKey = new String[1];
        try {
            Boolean saved = transaction.execute(status -> {
                Optional<FileRow> locked = repository.lockById(job.fileId());
                if (locked.isEmpty()) {
                    return false;
                }
                if (variantExists(job.fileId(), job.variantName())) {
                    deleteJob(job.id());
                    return false;
                }
                FileRow row = locked.get();
                String key = StorageKeys.key(StoredImages.directoryOf(row.file()),
                        job.variantName() + "." + ImageFormat.JPEG.extension());
                try {
                    // 앞선 시도가 행을 만들기 전에 죽어 파일만 남았을 수 있다.
                    store.delete(key);
                    store.store(key, target);
                } catch (IOException e) {
                    throw new IllegalStateException("og 사본을 저장소에 넣지 못했습니다", e);
                }
                storedKey[0] = key;
                purgeJobs.forgetDeletion(key);
                repository.insertVariant(job.fileId(),
                        new FileVariant(job.variantName(), key, rendered.width(), rendered.height(), size));
                deleteJob(job.id());
                removeStale(row);
                return true;
            });
            return Boolean.TRUE.equals(saved);
        } catch (RuntimeException e) {
            if (storedKey[0] != null) {
                try {
                    store.delete(storedKey[0]);
                } catch (IOException | RuntimeException deleteFailure) {
                    log.warn("저장에 실패한 og 사본의 파일을 지우지 못했습니다: {}", deleteFailure.getClass()
                            .getSimpleName());
                }
            }
            fail(job, "저장 실패: " + e.getClass()
                    .getSimpleName());
            return false;
        }
    }

    /** 어느 대표 이미지 연결도 쓰지 않는 옛 og 사본을 지운다. */
    private void removeStale(FileRow row) {
        Set<String> wanted = new HashSet<>();
        for (FileLink link : repository.linksOf(row.dbId())) {
            if (representative(link.owner()
                    .type(), link.role())) {
                wanted.add(variantName(link.focalX(), link.focalY()));
            }
        }
        for (FileVariant variant : repository.variants(row.dbId())) {
            if (variant.name()
                    .startsWith(NAME_PREFIX) && !wanted.contains(variant.name())) {
                repository.deleteVariant(row.dbId(), variant.name());
                purgeJobs.enqueue(List.of(variant.storageKey()), true, row.file()
                        .visibility() == FileVisibility.PUBLIC);
            }
        }
    }

    private boolean variantExists(long fileDbId, String name) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.file_variant WHERE file_id = :fileId AND name = :name")
                .param("fileId", fileDbId)
                .param("name", name)
                .query(Integer.class)
                .single() > 0;
    }

    private void deleteJob(long jobId) {
        jdbcClient.sql("DELETE FROM kasl.file_og_job WHERE id = :id")
                .param("id", jobId)
                .update();
    }

    private void fail(Job job, String error) {
        int attempts = job.attempts() + 1;
        Instant now = clock.instant();
        boolean giveUp = attempts >= MAX_ATTEMPTS;
        if (giveUp) {
            log.error("og 사본 만들기를 {}번 실패해 더 시도하지 않습니다: job={}", attempts, job.id());
        }
        transaction.executeWithoutResult(status -> jdbcClient.sql("""
                UPDATE kasl.file_og_job
                   SET attempts = :attempts, last_error = :error, next_attempt_at = :next, status = :status
                 WHERE id = :id
                """)
                .param("attempts", attempts)
                .param("error", error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error)
                .param("next", Timestamp.from(now.plus(RETRY_INTERVAL)))
                .param("status", giveUp ? "FAILED" : "PENDING")
                .param("id", job.id())
                .update());
    }

    /** 한 번에 한 장씩 만드는 스레드 하나. 밀리면 예약 작업에 맡긴다. */
    private static ExecutorService newExecutor() {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 1, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(100),
                task -> {
                    Thread thread = new Thread(task, "kasl-og-image");
                    thread.setDaemon(true);
                    return thread;
                });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    /**
     * 커밋 뒤 실행에 쓰는 스레드를 멈춘다. 남은 할 일은 DB에 있다.
     */
    @Override
    public void close() {
        ExecutorService background = executor;
        if (background != null) {
            background.shutdownNow();
        }
    }

    private static void deleteQuietly(@Nullable Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("og 사본의 임시 파일을 지우지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }
}
