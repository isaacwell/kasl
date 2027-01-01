package dev.isaacwell.kasl.replay;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.replay.internal.ReplayFiles;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.core.Ordered;
import org.springframework.dao.DataAccessException;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 복원 뒤 다시 적용해야 하는 변경을 DB와 별도로 서버 파일에 적는다 ({@code docs/recipes/README.md} "다시 적용 기록").
 *
 * <p>
 * DB를 복원하면 백업 이후의 삭제·공개 해제·차단·동의 철회가 되살아난다. 이 기록을 DB 안에 두면 복원할 때 함께 과거로 돌아가므로 파일에 둔다. 복원 뒤 서버 명령 {@code replay}가 파일을 읽어
 * {@link ReplayHandler}로 다시 적용한다.
 *
 * <p>
 * <b>무엇을 기록하나</b>: 영구 삭제, 공개 해제, 보안 상태를 닫는 변경(계정 중지, 역할 변경, 패스키 삭제, 토큰 폐기, IP 차단), 동의 철회. 권한을 넓히는 변경(계정 재개, 차단 해제)은
 * 기록하지 않는다. 코어의 공개 상태·휴지통·파일을 거치는 변경은 코어가 기록하므로 기능 코드가 따로 부르지 않는다.
 *
 * <p>
 * <b>정보주체를 식별하는 값은 넣지 않는다.</b> 이름, 이메일, 전화번호, 아이디 같은 값을 {@code target}이나 {@code payload}에 넣지 않는다. 이 파일은 서버 밖 감사 버킷에 올라가
 * 오래 남는다. 대상은 DB의 id로 가리킨다. 다시 적용에 꼭 필요한 값(차단한 IP 대역과 만료일, 바꾼 역할의 id)은 넣는다. 백업 뒤에 만든 차단 규칙은 복원된 DB에 없어서 값이 없으면 되살릴 수 없기
 * 때문이다.
 *
 * <p>
 * <b>언제 쓰나</b>: {@link #record}는 줄을 모아 두었다가 트랜잭션 <b>커밋 직전</b>에 파일에 쓰고 디스크에 내린다({@code fsync}). 쓰기에 실패하면
 * {@link ReplayLogWriteException}을 던져 트랜잭션을 되돌린다. 기록 없는 삭제를 만들지 않기 위해서다. 롤백된 트랜잭션은 줄을 남기지 않는다. 파일에 쓴 뒤 커밋이 실패하면(그 순간 DB
 * 연결이 끊김 등) 실제로는 없던 변경의 줄만 남는다. 처리기는 이런 줄을 가려내지 못하므로, 복원하면 남아 있어야 할 대상에 적용될 수 있다. 줄이려고 쓰기 전에 JPA의 변경을 먼저 DB로 내보내고(제약
 * 위반이 여기서 드러난다), 남는 것은 복원하는 사람이 미리 보기({@code replay --dry-run})에서 보고 {@code --exclude}로 뺀다.
 *
 * <p>
 * <b>파일</b>: 한 줄에 JSON 하나(JSON Lines). 앱 인스턴스(와 실행)마다, 날짜(UTC)마다 따로 쓴다: {@code replay-<날짜>-<인스턴스 표시>.jsonl}. blue-green
 * 전환 중 앱 두 개가 한 파일에 쓰지 않는다.
 *
 * <pre>
 * {"v":1,"at":"2026-11-27T01:02:03.456Z","writer":"app-blue-mh2k9x0a","seq":12,"kind":"account.suspend",
 *  "target":{"type":"admin","id":"7"},"tx":"app-blue-mh2k9x0a-41","payload":{}}
 * </pre>
 *
 * <p>
 * 폴더({@code kasl.replay.dir})가 설정되지 않은 개발 환경에서는 기록을 건너뛴다. 운영 환경에서는 설정이 없으면 앱이 시작하지 않는다.
 */
public class ReplayLog implements DisposableBean {

    /** 줄 형식의 버전. */
    public static final int FORMAT_VERSION = 1;

    private static final Logger log = LoggerFactory.getLogger(ReplayLog.class);

    private final Clock clock;

    private final @Nullable Path dir;

    private final String writerId;

    private final @Nullable EntityManager entityManager;

    private final AtomicLong transactionCounter = new AtomicLong();

    private final ReentrantLock fileLock = new ReentrantLock();

    private long seq;

    private @Nullable LocalDate openDate;

    private @Nullable FileChannel channel;

    /**
     * @param clock
     *            현재 시각의 출처
     * @param dir
     *            기록 폴더. {@code null}이면 기록하지 않는다(개발 환경)
     * @param instanceId
     *            앱 인스턴스의 이름(컨테이너 이름 등). 파일 이름에 들어간다
     * @param entityManager
     *            쓰기 전에 변경을 DB로 내보낼 JPA 연결. 없으면 건너뛴다
     */
    public ReplayLog(Clock clock, @Nullable Path dir, String instanceId, @Nullable EntityManager entityManager) {
        this.clock = clock;
        this.dir = dir;
        this.writerId = ReplayFiles.sanitize(instanceId) + "-" + Long.toString(clock.millis(), Character.MAX_RADIX);
        this.entityManager = entityManager;
    }

    /**
     * 기록을 실제로 쓰는지. 폴더가 설정되지 않았으면 {@code false}.
     */
    public boolean enabled() {
        return dir != null;
    }

    /**
     * 이 인스턴스가 쓰는 줄에 들어가는 표시.
     */
    public String writerId() {
        return writerId;
    }

    /**
     * 지금 트랜잭션이 커밋되기 직전에 기록 한 줄을 쓰도록 등록한다.
     *
     * @param kind
     *            종류. 같은 값의 {@link ReplayHandler#kind()}가 다시 적용한다(예: {@code account.suspend})
     * @param target
     *            대상. 정보주체를 식별하는 값을 넣지 않는다
     * @param payload
     *            다시 적용에 필요한 값. JSON으로 바꿀 수 있는 값만 쓰고, 정보주체를 식별하는 값을 넣지 않는다
     * @throws IllegalStateException
     *             진행 중인 트랜잭션이 없을 때. 변경과 기록이 함께 커밋되거나 함께 되돌려져야 하기 때문이다
     */
    public void record(String kind, ReplayTarget target, Map<String, ? extends @Nullable Object> payload) {
        Map<String, @Nullable Object> fixed = new LinkedHashMap<>(payload);
        record(kind, target, () -> fixed);
    }

    /**
     * 커밋 직전에야 정해지는 값이 있는 기록을 등록한다. 값은 이 트랜잭션의 다른 커밋 직전 작업이 모두 끝난 뒤, 파일에 기록하기 직전에 계산한다. 계산하면서 DB를 변경할 수 있고, 그 변경도 함께
     * 커밋된다.
     *
     * @param kind
     *            종류
     * @param target
     *            대상
     * @param payload
     *            값의 계산. 예외를 던지면 트랜잭션을 되돌린다
     * @throws IllegalStateException
     *             진행 중인 트랜잭션이 없을 때
     */
    public void record(String kind, ReplayTarget target,
            Supplier<? extends Map<String, ? extends @Nullable Object>> payload) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("ReplayLog.record는 변경과 같은 트랜잭션 안에서 불러야 합니다: " + kind);
        }
        if (dir == null) {
            log.debug("kasl.replay.dir이 없어 다시 적용 기록을 건너뜁니다: {}", kind);
            return;
        }
        Pending pending = (Pending) TransactionSynchronizationManager.getResource(this);
        if (pending == null) {
            pending = new Pending(writerId + "-" + transactionCounter.incrementAndGet());
            TransactionSynchronizationManager.bindResource(this, pending);
            TransactionSynchronizationManager.registerSynchronization(new Synchronization(pending));
        }
        pending.entries.add(new Entry(kind, target, payload));
    }

    /**
     * 지정한 시각부터 기록한 것을 시각, 인스턴스, 순번 순서로 읽는다. 다른 인스턴스가 기록한 것도 포함한다. 읽지 못한 파일과 줄은 건너뛴다. 폴더가 설정되지 않았으면 비어 있다.
     *
     * @param since
     *            이 시각부터(포함)
     */
    public List<ReplayRecord> readSince(Instant since) {
        return dir == null
                ? List.of()
                : ReplayFiles.read(dir, since)
                        .records();
    }

    /**
     * 열어 둔 파일을 닫는다.
     */
    @Override
    public void destroy() {
        fileLock.lock();
        try {
            closeChannel();
        } finally {
            fileLock.unlock();
        }
    }

    private void write(Path directory, Pending pending) {
        fileLock.lock();
        try {
            Instant now = clock.instant();
            StringBuilder lines = new StringBuilder();
            long nextSeq = seq;
            for (Entry entry : pending.entries) {
                nextSeq++;
                Map<String, @Nullable Object> line = new LinkedHashMap<>();
                line.put("v", FORMAT_VERSION);
                line.put("at", now.toString());
                line.put("writer", writerId);
                line.put("seq", nextSeq);
                line.put("kind", entry.kind());
                Map<String, Object> target = new LinkedHashMap<>();
                target.put("type", entry.target()
                        .type());
                target.put("id", entry.target()
                        .id());
                line.put("target", target);
                line.put("tx", pending.tx);
                line.put("payload", entry.payload()
                        .get());
                lines.append(Json.write(line))
                        .append('\n');
            }
            FileChannel target = channelFor(directory, now.atZone(ZoneOffset.UTC)
                    .toLocalDate());
            ByteBuffer buffer = ByteBuffer.wrap(lines.toString()
                    .getBytes(StandardCharsets.UTF_8));
            while (buffer.hasRemaining()) {
                target.write(buffer);
            }
            target.force(true);
            seq = nextSeq;
        } catch (IOException | RuntimeException e) {
            closeChannel();
            throw new ReplayLogWriteException(e);
        } finally {
            fileLock.unlock();
        }
    }

    private FileChannel channelFor(Path directory, LocalDate date) throws IOException {
        FileChannel current = channel;
        if (current != null && date.equals(openDate) && current.isOpen()) {
            return current;
        }
        closeChannel();
        Path file = directory.resolve(ReplayFiles.fileName(date, writerId));
        boolean created = !Files.exists(file);
        FileChannel opened = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        if (created) {
            syncDirectory(directory);
        }
        channel = opened;
        openDate = date;
        return opened;
    }

    /**
     * 새 파일의 이름이 디스크에 남도록 폴더도 내린다. 폴더를 열 수 없는 파일 시스템에서는 건너뛴다.
     */
    private static void syncDirectory(Path directory) {
        try (FileChannel directoryChannel = FileChannel.open(directory, StandardOpenOption.READ)) {
            directoryChannel.force(true);
        } catch (IOException e) {
            log.debug("다시 적용 기록 폴더를 fsync하지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }

    private void closeChannel() {
        FileChannel current = channel;
        channel = null;
        openDate = null;
        if (current != null) {
            try {
                current.close();
            } catch (IOException e) {
                log.debug("다시 적용 기록 파일을 닫지 못했습니다: {}", e.getClass()
                        .getSimpleName());
            }
        }
    }

    private record Entry(String kind, ReplayTarget target,
            Supplier<? extends Map<String, ? extends @Nullable Object>> payload) {

        /** 값을 계산해 고정한다. */
        private Entry fixed() {
            Map<String, @Nullable Object> value = new LinkedHashMap<>(payload.get());
            return new Entry(kind, target, () -> value);
        }
    }

    private static final class Pending {

        private final String tx;

        private final List<Entry> entries = new ArrayList<>();

        private Pending(String tx) {
            this.tx = tx;
        }
    }

    /**
     * 커밋 직전에 모아 둔 줄을 쓴다. 다른 커밋 직전 작업이 모두 끝난 뒤에 쓰도록 순서를 맨 뒤로 둔다.
     */
    private final class Synchronization implements TransactionSynchronization, Ordered {

        private final Pending pending;

        private Synchronization(Pending pending) {
            this.pending = pending;
        }

        @Override
        public int getOrder() {
            return Ordered.LOWEST_PRECEDENCE;
        }

        @Override
        public void beforeCommit(boolean readOnly) {
            Path directory = dir;
            if (directory == null || pending.entries.isEmpty()) {
                return;
            }
            if (entityManager != null) {
                try {
                    entityManager.flush();
                } catch (RuntimeException e) {
                    // 커밋 때 났을 때와 같은 예외로 바꿔 던진다(동시 수정 등). 호출한 쪽의 예외 처리가 달라지지 않게 한다.
                    DataAccessException translated = EntityManagerFactoryUtils.convertJpaAccessExceptionIfPossible(e);
                    throw translated == null ? e : translated;
                }
            }
            // 계산하면서 DB의 잠금을 기다릴 수 있으므로 파일을 잠그기 전에 끝낸다
            pending.entries.replaceAll(Entry::fixed);
            write(directory, pending);
        }

        @Override
        public void afterCompletion(int status) {
            TransactionSynchronizationManager.unbindResourceIfPossible(ReplayLog.this);
        }
    }
}
