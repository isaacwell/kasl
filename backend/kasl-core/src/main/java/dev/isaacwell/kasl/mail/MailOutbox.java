package dev.isaacwell.kasl.mail;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.mail.internal.MailAttachmentLoader;
import dev.isaacwell.kasl.mail.internal.MailAuditAction;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.mail.internal.MailOutboxRepository.DueBatch;
import dev.isaacwell.kasl.mail.internal.MailOutboxRepository.Pending;
import dev.isaacwell.kasl.mail.internal.MailOutboxRepository;
import dev.isaacwell.kasl.security.KeyedHasher;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 메일을 내보내는 두 분기. 기능 코드는 {@link MailSender}가 아니라 이 클래스를 부른다.
 *
 * <ul>
 * <li><b>알림 메일</b>({@link #enqueue}): 발송 대기 테이블({@code kasl.mail_outbox})에 넣고 예약 작업이 보낸다. 실패하면 간격을 늘려 가며 24시간까지 다시
 * 시도한다. 메일 서비스 장애가 로그인 같은 요청을 막지 않는다. 본문과 받는 사람 주소는 보낸 뒤(또는 끝내 못 보낸 뒤) 지우고 행은 30일 뒤 지운다.
 * <li><b>링크가 든 메일</b>({@link #sendLink}): 본문을 저장하지 않는다. 요청 처리가 끝난 직후(트랜잭션 안이면 커밋 뒤) 요청 처리 밖에서 바로 보내고, 짧게 다시 시도하고도 실패하면
 * 부른 쪽이 토큰을 버린다. 발송 대기 테이블에는 본문과 받는 사람 주소 없이 종류, 제목, 받는 사람 키, 결과만 남는다. 토큰이 평문으로 DB와 백업에 남지 않게 하기 위해서다.
 * </ul>
 *
 * <p>
 * 받는 사람 주소({@code recipient})는 다시 보내야 하는 동안(PENDING)만 둔다. 모든 행에는 서버 키로 만든 받는 사람 키({@code recipient_key}, 주소의 HMAC)가 남아
 * "그 사람에게 갔는가"는 따질 수 있지만, 30일 보관과 백업에 평문 주소가 남지 않는다. 연락처나 회원을 파기한 뒤에도 주소가 남지 않게 하기 위해서다.
 *
 * <p>
 * 한 번에 여러 사람에게 보내는 알림 메일은 묶음({@link #openBatch}, {@link #enqueueInBatch})으로 넣는다. 한 사람에게 가는 메일을 먼저 보낸 뒤 묶음을 보내므로, 받는 사람이
 * 아무리 많아도 로그인 알림 같은 메일이 밀리지 않는다. 기한도 {@link #BATCH_RETRY_LIMIT}로 더 길다.
 *
 * <p>
 * 메일은 적어도 한 번 나간다. 한 통마다 결과를 따로 커밋하므로 발송 중에 앱이 멈춰도 이미 보낸 메일은 다시 나가지 않는다. 메일 서버가 받은 직후, 결과를 적기 전에 멈춘 그 한 통만 다시 나갈 수 있다.
 * 앱이 여럿이어도 예약 작업은 한 곳에서만 돈다.
 *
 * <p>
 * 발송 결과는 {@link MailHealth}에 알려 메일 장애 상태를 만든다. 받는 주소만 거절된 것은 장애로 세지 않는다. 끝내 보내지 못한 메일은 감사 로그에 남긴다. 로그와 감사 기록에는 본문, 링크,
 * 받는 사람을 넣지 않는다.
 */
public class MailOutbox implements DisposableBean {

    /** 한 사람에게 가는 알림 메일을 다시 시도하는 기한. 넣은 때부터 잰다. */
    public static final Duration RETRY_LIMIT = Duration.ofHours(24);

    /**
     * 묶음의 메일을 보내는 기한(5일). 묶음을 연 때부터 잰다. 하루 한도가 받는 사람 수보다 작은 메일 서비스에서도 며칠에 나눠 보낼 수 있어야 한다. 메일의 다시 시도는 적어도 4~5일이라야 한다는
     * RFC 5321 4.5.4.1을 따랐고, 받는 사람 주소가 그동안 발송 대기와 백업에 남으므로 그보다 늘리지 않는다. 법정 통지 기한과는 관계없다: 기한이 있는 통지는 부르는 기능이 늦어지는 것을
     * 관리자에게 알린다.
     */
    public static final Duration BATCH_RETRY_LIMIT = Duration.ofDays(5);

    /** 발송 대기 행을 두는 기간. */
    public static final Duration RETENTION = Duration.ofDays(30);

    /** 받는 사람 키의 HMAC 키를 파생하는 용도 이름. */
    public static final String RECIPIENT_KEY_PURPOSE = "kasl.mail.recipient";

    /**
     * 메일 한 통에 붙이는 파일의 합계 상한(7 MiB). 첨부는 base64로 3분의 1쯤 커지므로 흔한 SMTP·SES 한도(메시지 10MB)에 들게 잡았다. 붙일 파일을 받는 쪽(요청서 등록)이 이
     * 값으로 막는다.
     */
    public static final long MAX_ATTACHMENT_BYTES = 7L * 1024 * 1024;

    /** 링크가 든 메일을 보내 보는 횟수. */
    public static final int LINK_ATTEMPTS = 3;

    private static final List<Duration> BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(15), Duration.ofMinutes(30), Duration.ofHours(1), Duration.ofHours(2),
            Duration.ofHours(4));

    private static final Duration LINK_RETRY_DELAY = Duration.ofSeconds(2);

    /** 메일 서비스가 묶음의 메일을 받지 않았을 때 그 묶음이 쉬는 시간. 한 통이라도 보내면 처음부터 다시 센다. */
    private static final List<Duration> BATCH_PAUSE = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(15), Duration.ofMinutes(30));

    /** 한 차례에 보내는 수. 한 사람에게 가는 메일과 묶음에 저마다 쓴다. */
    private static final int RUN_SIZE = 50;

    /** 한 차례에서 한 사람에게 가는 메일에 쓰는 시간. 메일 서비스가 느려도 묶음의 차례가 오고, 예약 작업의 잠금(10분)이 풀리기 전에 끝난다. */
    private static final Duration SINGLE_TIME = Duration.ofMinutes(1);

    /** 한 차례에서 묶음에 쓰는 시간. 그동안 들어온 한 사람의 메일이 다음 차례(20초 간격)에 나가게 짧게 둔다. */
    private static final Duration BATCH_TIME = Duration.ofSeconds(10);

    private static final int MAX_ERROR_LENGTH = 300;

    private static final Logger log = LoggerFactory.getLogger(MailOutbox.class);

    private final MailOutboxRepository repository;

    private final TransactionTemplate newTransaction;

    private final MailSender sender;

    private final MailHealth health;

    private final AuditLog auditLog;

    private final KeyedHasher recipientKeys;

    private final Clock clock;

    private final @Nullable ExecutorService executor;

    private final MailAttachmentLoader attachments;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param transactionManager
     *            발송 결과를 따로 커밋하는 데 쓴다
     * @param sender
     *            메일을 실제로 내보내는 수단
     * @param health
     *            메일 장애 상태
     * @param auditLog
     *            감사 로그
     * @param recipientKeys
     *            받는 사람 키를 만드는 해시({@link #RECIPIENT_KEY_PURPOSE}로 파생한 키)
     * @param clock
     *            현재 시각의 출처
     * @param async
     *            링크가 든 메일을 다른 스레드에서 보낼지. 거짓이면 부른 스레드에서 바로 보내고 다시 시도 사이에 기다리지 않는다(테스트용)
     */
    public MailOutbox(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, MailSender sender,
            MailHealth health, AuditLog auditLog, KeyedHasher recipientKeys, Clock clock, boolean async) {
        this(jdbcClient, transactionManager, sender, health, auditLog, recipientKeys, clock, async,
                (vaultId, kind) -> Optional.empty());
    }

    /**
     * 붙일 파일을 푸는 수단을 주는 생성자.
     *
     * @param attachments
     *            발송 대기에 번호로 둔 첨부를 보낼 때 푼다({@code FileVault})
     */
    public MailOutbox(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, MailSender sender,
            MailHealth health, AuditLog auditLog, KeyedHasher recipientKeys, Clock clock, boolean async,
            MailAttachmentLoader attachments) {
        this.attachments = attachments;
        this.repository = new MailOutboxRepository(jdbcClient);
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.sender = sender;
        this.health = health;
        this.auditLog = auditLog;
        this.recipientKeys = recipientKeys;
        this.clock = clock;
        this.executor = async ? newExecutor() : null;
    }

    /**
     * 알림 메일을 발송 대기에 넣는다. 부른 쪽의 트랜잭션에 함께 들어가므로 작업이 되돌려지면 메일도 나가지 않는다.
     *
     * <p>
     * 링크나 토큰이 든 메일은 넣지 않는다. 본문이 DB에 남기 때문이다. 그런 메일은 {@link #sendLink}로 보낸다.
     *
     * @param kind
     *            메일 종류(예: {@code admin.passkey-registered})
     * @return 발송 대기 행의 id
     */
    public long enqueue(String kind, MailMessage message) {
        return enqueue(kind, message, List.of());
    }

    /**
     * 파일을 붙인 알림 메일을 발송 대기에 넣는다. 파일 내용은 넣지 않고 암호화 보관({@code FileVault})의 번호만 둔다. 보낼 때 풀어 붙이고(풀 때마다 그쪽 감사 로그에 남는다), 보냈거나
     * 실패로 끝나면 번호도 지운다. 파일이 그새 파기됐으면 다시 시도하지 않고 실패로 끝내고, 디스크 오류로 읽지 못했으면 다음 시도로 미룬다.
     *
     * @param attachmentVaultIds
     *            붙일 파일의 암호화 보관 번호. 합계 크기({@link #MAX_ATTACHMENT_BYTES})는 부른 쪽이 지킨다
     * @return 발송 대기 행의 id
     * @throws IllegalArgumentException
     *             메일에 내용으로 붙인 파일이 있을 때(발송 대기에 평문으로 남는다)
     */
    public long enqueue(String kind, MailMessage message, List<Long> attachmentVaultIds) {
        if (!message.attachments()
                .isEmpty()) {
            throw new IllegalArgumentException("발송 대기에는 파일 내용을 넣을 수 없습니다. 암호화 보관 번호로 붙이세요");
        }
        return repository.insertPending(kind, message, recipientKey(message.to()), clock.instant(),
                attachmentVaultIds, null);
    }

    /**
     * 발송 대기에 넣은 메일 한 통의 결과. 법정 문서처럼 구매자에게 갔는지를 기능의 기록에 남겨야 하는 모듈이 {@link #enqueue}가 돌려준 번호로 읽는다. 행을 지우는
     * 기간({@link #RETENTION}) 안에 읽어 자기 기록에 옮긴다.
     *
     * @param id
     *            {@link #enqueue}가 돌려준 번호
     * @return 없거나 이미 지운 행이면 비어 있다
     */
    @ModuleApi
    public Optional<MailDelivery> delivery(long id) {
        return repository.findDelivery(id);
    }

    /**
     * 한 번에 여러 사람에게 보낼 메일의 묶음을 연다. 받는 사람이 여럿인 메일은 {@link #enqueue}를 되풀이하지 않고 묶음으로 넣는다: 묶음은 한 사람에게 가는 메일을 밀지 않고, 기한이
     * {@link #BATCH_RETRY_LIMIT}이며, 여러 묶음이 있으면 번갈아 나간다. 메일을 넣는 트랜잭션 안에서 연다.
     *
     * <p>
     * 전송된 수와 끝내 실패한 수가 {@code kasl.mail_batch}에 남아, 발송 대기의 행을 지운 뒤에도 몇 명에게 닿지 않았는지 알 수 있다.
     *
     * @param total
     *            묶음에 넣을 메일 수
     * @return 묶음의 id. {@link #enqueueInBatch}에 주고, 결과를 보이려면 기능의 기록에 남긴다({@link #batchResult})
     */
    public long openBatch(int total) {
        return repository.insertBatch(total, clock.instant());
    }

    /**
     * 묶음의 알림 메일 한 통을 발송 대기에 넣는다. 링크나 토큰이 든 메일은 넣지 않는다.
     *
     * @param batchId
     *            {@link #openBatch}가 준 묶음
     * @return 발송 대기 행의 id
     */
    public long enqueueInBatch(long batchId, String kind, MailMessage message) {
        return repository.insertPending(kind, message, recipientKey(message.to()), clock.instant(), List.of(),
                batchId);
    }

    /**
     * 묶음의 결과: 전송 중, 전송됨, 전송 실패의 수. 메일을 넣은 것은 전송된 것이 아니므로 화면은 이 수를 보인다.
     *
     * @param batchId
     *            {@link #openBatch}가 준 묶음
     * @return 없거나 지운 묶음이면 비어 있다
     */
    public Optional<MailBatchResult> batchResult(long batchId) {
        return repository.findBatchResult(batchId);
    }

    /**
     * 묶음의 결과를 지운다. 묶음을 만든 기능이 자기 기록을 지울 때 함께 부른다. 아직 보내지 않은 메일은 취소되지 않고 한 사람에게 가는 메일처럼 나간다.
     *
     * @param batchId
     *            {@link #openBatch}가 준 묶음
     */
    public void deleteBatch(long batchId) {
        repository.deleteBatch(batchId);
    }

    /**
     * 이 주소 가운데 묶음의 메일이 닿은 주소. 아직 다시 시도하는 메일은 닿은 것으로 본다. 끝내 실패한 메일이 있는 묶음에서는 전송을 확인할 수 있는 주소만 준다(실패한 뒤에 바꾼 새 주소로 다시 보낼 수
     * 있게). 발송 대기의 행을 지운 뒤({@link #RETENTION})에는 누가 실패했는지 알 수 없어 모두 닿은 것으로 본다.
     *
     * @param batchId
     *            {@link #openBatch}가 준 묶음
     * @param addresses
     *            이 묶음의 메일을 받기로 했던 사람의 지금 주소
     */
    public Set<String> reachedInBatch(long batchId, Collection<String> addresses) {
        Map<String, Boolean> failures = repository.findBatchFailures(batchId);
        if (!failures.containsValue(true)) {
            return Set.copyOf(addresses);
        }
        return addresses.stream()
                .filter(address -> Boolean.FALSE.equals(failures.get(recipientKey(address))))
                .collect(Collectors.toSet());
    }

    /**
     * 묶음의 메일 가운데 끝내 전송하지 못한 것이 이 주소들의 누구 것인지. 발송 대기에는 받는 주소가 남지 않으므로 기능이 가진 지금 주소와 맞춰 본다. 발송 대기의 행을 지운
     * 뒤({@link #RETENTION})에는 알 수 없다.
     *
     * @param batchId
     *            {@link #openBatch}가 준 묶음
     * @param addresses
     *            이 묶음의 메일을 받기로 했던 사람의 지금 주소
     */
    @ModuleApi
    public MailBatchFailures batchFailures(long batchId, Collection<String> addresses) {
        Map<String, Boolean> failures = repository.findBatchFailures(batchId);
        Set<String> failed = new HashSet<>();
        Set<String> unknown = new HashSet<>();
        Set<String> matched = new HashSet<>();
        for (String address : addresses) {
            String key = recipientKey(address);
            Boolean gaveUp = failures.get(key);
            if (gaveUp == null) {
                unknown.add(address);
            } else if (gaveUp) {
                failed.add(address);
                matched.add(key);
            }
        }
        long total = failures.values()
                .stream()
                .filter(gaveUp -> gaveUp)
                .count();
        return new MailBatchFailures(failures.isEmpty(), failed, unknown, Math.toIntExact(total - matched.size()));
    }

    /**
     * 이 묶음의 메일이 누구에게 가지 못했는지 이제 알 수 없는지. 발송 대기의 행을 지운 뒤({@link #RETENTION})다. 몇 통이 실패했는지는 묶음에 남아 있다.
     *
     * @param batchId
     *            {@link #openBatch}가 준 묶음
     */
    public boolean recipientsForgotten(long batchId) {
        return repository.findBatchFailures(batchId)
                .isEmpty();
    }

    /**
     * 링크가 든 메일을 요청 처리 밖에서 바로 보낸다. 진행 중인 트랜잭션이 있으면 커밋된 뒤에 보낸다(되돌려지면 보내지 않는다).
     *
     * @param kind
     *            메일 종류(예: {@code admin.invite})
     * @param message
     *            보낼 메일. 메모리에만 있고 저장하지 않는다
     * @param resultHandler
     *            결과를 받을 곳. 실패하면 여기서 토큰을 버린다
     */
    public void sendLink(String kind, MailMessage message, MailResultHandler resultHandler) {
        Runnable task = () -> deliverLink(kind, message, resultHandler);
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    dispatch(kind, message, resultHandler, task);
                }
            });
            return;
        }
        dispatch(kind, message, resultHandler, task);
    }

    /**
     * 메일을 일으킬 수도 있는 일을 요청 처리 밖에서 한다: 링크 메일과 같은 발송 스레드에서 돌린다. 테스트처럼 발송 스레드를 쓰지 않는 설정이면 부른 스레드에서 바로 한다.
     *
     * <p>
     * 계정이 있을 때만 DB에 쓰는 일(재설정 링크 발급 등)을 여기로 옮기면 응답 시간으로 계정이 있는지 드러나지 않는다(계정 존재 숨김). 발송 대기열이 가득 차면 버린다: 받지 못한 사람은 다시
     * 요청한다. 실패는 로그에만 남긴다.
     *
     * <p>
     * 발송 스레드를 쓰지 않는 설정(테스트용)은 다르다: 예외를 잡지 않고 부른 쪽으로 내보내, 할 일의 실패가 로그에 묻히지 않고 테스트에서 드러난다.
     *
     * @param kind
     *            일의 이름(로그용, 예: {@code member.reset})
     * @param task
     *            할 일. 자기 트랜잭션을 연다
     */
    public void runOutsideRequest(String kind, Runnable task) {
        Runnable guarded = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("요청 밖에서 하던 작업이 실패했습니다: kind={}", kind, e);
            }
        };
        if (executor == null) {
            task.run();
            return;
        }
        try {
            executor.execute(guarded);
        } catch (RejectedExecutionException e) {
            log.warn("요청 밖에서 할 작업의 대기열이 가득 차 버렸습니다: kind={}", kind);
        }
    }

    /**
     * 보낼 때가 된 알림 메일을 보낸다. 예약 작업이 부른다.
     *
     * <p>
     * 한 사람에게 가는 메일을 먼저 보내고 이어서 묶음을 보낸다. 묶음은 한 사람에게 가는 메일이 남아 있어도 차례마다 얼마씩 나가고, 묶음이 여럿이면 번갈아 나간다. 메일 서비스가 묶음의 메일을 받지
     * 않으면(발송 한도 초과 등) 그 묶음만 얼마간 쉰다. 그 실패는 메일 장애로 세지 않는다: 묶음의 본문이나 양 때문일 수 있어 "지금 한 통을 보낼 수 있는가"의 답이 아니다. 기한이 지난 묶음은 남은
     * 메일을 모두 실패로 끝낸다.
     *
     * <p>
     * 실패한 메일은 다음 시도 시각을 뒤로 미룬다. 넣은 지 24시간(묶음은 연 지 5일)이 지나도록 못 보냈으면 실패로 끝내고 감사 로그에 남긴다. 보냈거나 실패로 끝낸 행은 본문과 받는 사람 주소를
     * 지운다. 메일 서비스가 받지 않으면(연결, 인증, 보내는 주소, 본문의 문제) 그 차례는 거기서 멈춘다(장애 중인 메일 서비스를 계속 두드리지 않는다).
     *
     * <p>
     * 그 메일만의 문제는 {@link MailHealth}에 알리지 않고 다음 메일을 계속 보낸다. 붙일 파일이 파기됐거나, 본문·받는 사람이 없거나, 받는 주소가 영구 거절된 메일은 바로 실패로 끝낸다.
     * 받는 주소가 잠시 거절됐거나({@link MailRecipientRejectedException}) 붙일 파일을 읽지 못한 메일은 다음 시도로 미룬다.
     *
     * @return 보낸 수
     */
    public int deliverPending() {
        Instant startedAt = clock.instant();
        failExpiredBatches(startedAt);
        int sent = 0;
        for (Pending pending : repository.findDueSingles(startedAt, RUN_SIZE)) {
            if (passed(startedAt, SINGLE_TIME)) {
                break;
            }
            Delivery result = deliver(pending, null);
            if (result == Delivery.SERVICE_FAILED) {
                return sent;
            }
            if (result == Delivery.SENT) {
                sent++;
            }
        }
        return sent + deliverBatches();
    }

    /** 묶음의 메일을 번갈아 보낸다. 메일 서비스가 받지 않으면 그 묶음을 쉬게 하고 이 차례를 끝낸다. */
    private int deliverBatches() {
        Instant startedAt = clock.instant();
        List<DueBatch> batches = repository.findDueBatches(startedAt, RUN_SIZE);
        if (batches.isEmpty()) {
            return 0;
        }
        int share = RUN_SIZE / batches.size();
        Map<DueBatch, Iterator<Pending>> waiting = new LinkedHashMap<>();
        for (DueBatch batch : batches) {
            waiting.put(batch, repository.findDueInBatch(batch.id(), startedAt, share)
                    .iterator());
        }
        int sent = 0;
        while (!waiting.isEmpty()) {
            waiting.values()
                    .removeIf(mails -> !mails.hasNext());
            for (Map.Entry<DueBatch, Iterator<Pending>> entry : waiting.entrySet()) {
                if (passed(startedAt, BATCH_TIME)) {
                    return sent;
                }
                DueBatch batch = entry.getKey();
                Delivery result = deliver(entry.getValue()
                        .next(), batch);
                if (result == Delivery.SERVICE_FAILED) {
                    pause(batch);
                    return sent;
                }
                if (result == Delivery.SENT) {
                    sent++;
                }
            }
        }
        return sent;
    }

    private void pause(DueBatch batch) {
        Duration pause = BATCH_PAUSE.get(Math.min(batch.serviceFailures(), BATCH_PAUSE.size() - 1));
        Instant until = clock.instant()
                .plus(pause);
        newTransaction.executeWithoutResult(status -> repository.pauseBatch(batch.id(), until));
    }

    /** 기한이 지난 묶음의 남은 메일을 실패로 끝낸다. 한 통씩 두면 받는 사람 주소가 기한보다 오래 남는다. 감사 로그에는 묶음마다 한 번 남긴다. */
    private void failExpiredBatches(Instant now) {
        for (long batchId : repository.findUnfinishedBatches(now.minus(BATCH_RETRY_LIMIT))) {
            newTransaction.executeWithoutResult(status -> {
                String kind = repository.findPendingKind(batchId)
                        .orElse(null);
                int failed = repository.failRemaining(batchId, "기한 안에 보내지 못했습니다");
                if (kind != null) {
                    log.warn("묶음의 메일을 기한 안에 보내지 못해 실패로 끝냈습니다: kind={}, batch={}, count={}", kind, batchId, failed);
                    auditLog.record(AuditEntry.builder(MailAuditAction.SEND_FAILURE)
                            .actor(AuditActor.system("mail"))
                            .detail("kind", kind)
                            .detail("count", failed)
                            .build());
                }
            });
        }
    }

    private boolean passed(Instant startedAt, Duration time) {
        return !clock.instant()
                .isBefore(startedAt.plus(time));
    }

    /**
     * 30일이 지난 발송 대기 행을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 수
     */
    public int purgeOld() {
        return repository.deleteCreatedBefore(clock.instant()
                .minus(RETENTION));
    }

    @Override
    public void destroy() {
        if (executor != null) {
            // 기다리는 메일은 버린다. 링크를 받지 못한 사람은 다시 요청한다.
            executor.shutdownNow();
        }
    }

    private void dispatch(String kind, MailMessage message, MailResultHandler resultHandler, Runnable task) {
        if (executor == null) {
            task.run();
            return;
        }
        try {
            executor.execute(task);
        } catch (RejectedExecutionException e) {
            log.warn("링크 메일의 대기열이 가득 차 보내지 않고 버렸습니다: kind={}", kind);
            finishLink(kind, message, 0, "발송 대기열이 가득 찼습니다", resultHandler);
        }
    }

    private void deliverLink(String kind, MailMessage message, MailResultHandler resultHandler) {
        String error = "알 수 없는 오류";
        boolean serviceFailed = true;
        int attempts = 0;
        for (int attempt = 1; attempt <= LINK_ATTEMPTS; attempt++) {
            attempts = attempt;
            try {
                sender.send(message);
                health.recordSuccess();
                finishLink(kind, message, attempt, null, resultHandler);
                return;
            } catch (MailRecipientRejectedException e) {
                error = describe(e);
                serviceFailed = false;
                if (e.permanent()) {
                    break;
                }
            } catch (RuntimeException e) {
                error = describe(e);
                serviceFailed = true;
            }
            if (attempt < LINK_ATTEMPTS && executor != null && !pause()) {
                break;
            }
        }
        if (serviceFailed) {
            health.recordFailure();
        }
        finishLink(kind, message, attempts, error, resultHandler);
    }

    /** 결과만 남기고(본문과 받는 사람 주소 없음) 부른 쪽에 알린다. */
    private void finishLink(String kind, MailMessage message, int attempts, @Nullable String error,
            MailResultHandler resultHandler) {
        boolean sent = error == null;
        try {
            Instant now = clock.instant();
            Long id = newTransaction.execute(
                    status -> repository.insertLinkResult(kind, recipientKey(message.to()), message, attempts, error,
                            now));
            if (!sent) {
                log.warn("링크 메일을 보내지 못했습니다: kind={}, outbox={}", kind, id);
                recordFailure(kind, id, attempts);
            }
        } catch (RuntimeException e) {
            log.error("링크 메일의 결과를 남기지 못했습니다: kind={}", kind, e);
        }
        try {
            resultHandler.handle(sent);
        } catch (RuntimeException e) {
            log.error("링크 메일의 결과 처리에 실패했습니다: kind={}, sent={}", kind, sent, e);
        }
    }

    /** 알림 메일 한 통을 보낸 결과. */
    private enum Delivery {

        /** 보냈다. */
        SENT,

        /** 이 메일만의 까닭(붙일 파일을 파기했다, 받는 주소가 거절됐다 등)으로 보내지 못해 실패로 끝내거나 다음 시도로 미뤘다. */
        MAIL_FAILED,

        /** 메일 서비스가 받지 않았다. */
        SERVICE_FAILED
    }

    /**
     * 알림 메일 한 통을 보낸다.
     *
     * @param batch
     *            메일의 묶음. 한 사람에게 가는 메일이면 {@code null}
     */
    private Delivery deliver(Pending pending, @Nullable DueBatch batch) {
        Instant now = clock.instant();
        Instant deadline = batch == null
                ? pending.createdAt()
                        .plus(RETRY_LIMIT)
                : batch.openedAt()
                        .plus(BATCH_RETRY_LIMIT);
        int attempts = pending.attempts() + 1;
        String recipient = pending.recipient();
        String subject = pending.subject();
        String body = pending.body();
        String bodyHtml = pending.bodyHtml();
        // 없는 본문·주소와 파기한 파일은 다시 나타나지 않는다: 기다리지 않고 실패로 끝낸다
        if (subject == null || body == null || bodyHtml == null) {
            return failForGood(pending, attempts, "본문이 없습니다");
        }
        if (recipient == null) {
            return failForGood(pending, attempts, "받는 사람이 없습니다");
        }
        List<MailAttachment> files = new ArrayList<>();
        try {
            for (long vaultId : pending.attachmentVaultIds()) {
                attachments.load(vaultId, pending.kind())
                        .ifPresent(files::add);
            }
        } catch (UncheckedIOException e) {
            log.warn("메일에 붙일 파일을 읽지 못해 다음 시도로 미룹니다: kind={}, outbox={}", pending.kind(), pending.id(), e);
            retryOrFail(pending, attempts, "붙일 파일을 읽지 못했습니다", now, deadline);
            return Delivery.MAIL_FAILED;
        }
        if (files.size() < pending.attachmentVaultIds()
                .size()) {
            return failForGood(pending, attempts, "붙일 파일이 없습니다");
        }
        try {
            sender.send(new MailMessage(recipient, Locale.forLanguageTag(pending.locale()), subject, body, bodyHtml,
                    files));
        } catch (MailRecipientRejectedException e) {
            if (e.permanent()) {
                return failForGood(pending, attempts, describe(e));
            }
            retryOrFail(pending, attempts, describe(e), now, deadline);
            return Delivery.MAIL_FAILED;
        } catch (RuntimeException e) {
            retryOrFail(pending, attempts, describe(e), now, deadline);
            if (batch == null) {
                health.recordFailure();
            }
            return Delivery.SERVICE_FAILED;
        }
        newTransaction.executeWithoutResult(status -> repository.markSent(pending.id(), attempts, now));
        health.recordSuccess();
        return Delivery.SENT;
    }

    /** 다음 시도를 미룬다. 기한이 지났으면 실패로 끝낸다. */
    private void retryOrFail(Pending pending, int attempts, String error, Instant now, Instant deadline) {
        if (!now.isBefore(deadline)) {
            markFailed(pending, attempts, error);
            return;
        }
        Duration delay = BACKOFF.get(Math.min(attempts, BACKOFF.size()) - 1);
        Instant next = now.plus(delay);
        Instant nextAttemptAt = next.isAfter(deadline) ? deadline : next;
        newTransaction.executeWithoutResult(
                status -> repository.scheduleRetry(pending.id(), attempts, nextAttemptAt, error));
    }

    private Delivery failForGood(Pending pending, int attempts, String error) {
        markFailed(pending, attempts, error);
        return Delivery.MAIL_FAILED;
    }

    private void markFailed(Pending pending, int attempts, String error) {
        newTransaction.executeWithoutResult(status -> repository.markFailed(pending.id(), attempts, error));
        log.warn("알림 메일을 보내지 못해 실패로 끝냈습니다: kind={}, outbox={}, error={}", pending.kind(), pending.id(), error);
        recordFailure(pending.kind(), pending.id(), attempts);
    }

    /** 받는 사람 키. 주소의 대소문자만 다른 값은 같은 받는 사람으로 본다. */
    private String recipientKey(String address) {
        return recipientKeys.hash(address.toLowerCase(Locale.ROOT));
    }

    private void recordFailure(String kind, @Nullable Long outboxId, int attempts) {
        auditLog.recordInNewTransaction(AuditEntry.builder(MailAuditAction.SEND_FAILURE)
                .actor(AuditActor.system("mail"))
                .target("mail", outboxId)
                .detail("kind", kind)
                .detail("attempts", attempts)
                .build());
    }

    private static boolean pause() {
        try {
            Thread.sleep(LINK_RETRY_DELAY);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            return false;
        }
    }

    /** 오류의 종류와 짧은 설명. 본문은 들어가지 않는다. */
    private static String describe(RuntimeException e) {
        String message = e.getMessage();
        String text = e.getClass()
                .getSimpleName() + (message == null ? "" : ": " + message);
        return text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }

    private static ExecutorService newExecutor() {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 2, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(200),
                runnable -> {
                    Thread thread = new Thread(runnable, "kasl-mail");
                    thread.setDaemon(true);
                    return thread;
                });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
}
