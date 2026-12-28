package dev.isaacwell.kasl.access.internal;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 국내(KR) IP 대역 목록 ({@code docs/environment/roles/kr-ip.md}).
 *
 * <p>
 * 목록은 서버의 주 1회 작업이 APNIC 할당 통계에서 뽑아 파일로 둔다({@code /srv/<사이트>/data/kr-ip-ranges}, 한 줄에 CIDR 하나, {@code #}은 설명). 앱은 그 파일을
 * 읽기 전용으로 연결해 읽기만 한다. KASL 릴리스에는 목록을 넣지 않는다(설치할 때 이미 낡았을 수 있다).
 *
 * <ul>
 * <li><b>다시 읽기</b>: 파일의 수정 시각이나 크기가 바뀌면 다시 읽는다. 재시작이 필요 없다. 확인은 판정할 때 {@value #CHECK_SECONDS}초에 한 번만 한다.
 * <li><b>깨진 파일</b>: 읽을 수 없는 줄이 있거나 IPv4 대역이 하나도 없으면 통째로 버리고 앞서 읽은 목록을 계속 쓴다. 변화 폭(5%) 검사는 서버 작업이 파일을 바꾸기 전에 한다.
 * <li><b>목록이 없을 때</b>: 파일이 없거나 한 번도 제대로 읽지 못했으면 {@link #available()}이 거짓이고, IP 접근 제어는 "관리자 접속은 국내 IP만" 규칙을 적용하지 않는다.
 * 목록이 없는데 규칙을 적용하면 국내 관리자가 모두 잠긴다.
 * </ul>
 */
public class KrIpRanges {

    /** 파일이 바뀌었는지 확인하는 간격(초). */
    public static final long CHECK_SECONDS = 30;

    /** 목록 파일의 크기 상한. 실제 목록은 수십 KB다. */
    static final long MAX_FILE_SIZE = 4L * 1024 * 1024;

    private static final Duration CHECK_INTERVAL = Duration.ofSeconds(CHECK_SECONDS);

    private static final Logger log = LoggerFactory.getLogger(KrIpRanges.class);

    private final @Nullable Path file;

    private final Clock clock;

    private final ReentrantLock reloadLock = new ReentrantLock();

    private volatile @Nullable Loaded loaded;

    private volatile @Nullable KrIpListProblem problem;

    private volatile @Nullable Stamp checkedStamp;

    private volatile @Nullable Instant checkedAt;

    /**
     * @param file
     *            목록 파일({@code kasl.access.kr-ip-ranges-file}). {@code null}이면 목록이 없는 것으로 본다(개발 환경)
     * @param clock
     *            현재 시각의 출처
     */
    public KrIpRanges(@Nullable Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
        this.problem = file == null ? KrIpListProblem.NOT_CONFIGURED : null;
    }

    /**
     * 목록 파일의 경로. 설정하지 않았으면 {@code null}.
     */
    public @Nullable Path file() {
        return file;
    }

    /**
     * 판정에 쓸 목록이 있는지.
     */
    public boolean available() {
        checkIfDue();
        return loaded != null;
    }

    /**
     * 국내 IP인지. 목록이 없으면 언제나 거짓이다(부르는 쪽이 {@link #available()}을 먼저 본다).
     *
     * <p>
     * 등록 국가와 실제 위치는 다를 수 있다(해외 VPN, 해외에서 쓰는 국내 등록 클라우드 주소). 보조 수단으로만 쓴다.
     */
    public boolean contains(InetAddress address) {
        checkIfDue();
        Loaded current = loaded;
        return current != null && current.table()
                .contains(address);
    }

    /**
     * 지금 쓰는 목록의 상태.
     */
    public KrIpListStatus status() {
        checkIfDue();
        Loaded current = loaded;
        if (current == null) {
            return new KrIpListStatus(file != null, false, 0, 0, null, null, problem);
        }
        return new KrIpListStatus(true, true, current.table()
                .ipv4Count(),
                current.table()
                        .ipv6Count(),
                current.loadedAt(), current.stamp()
                        .modifiedAt(),
                problem);
    }

    /**
     * 파일을 지금 확인해 바뀌었으면 다시 읽는다. 확인 간격을 기다리지 않는다.
     */
    public void refresh() {
        if (file == null) {
            return;
        }
        reloadLock.lock();
        try {
            reload(file);
        } finally {
            reloadLock.unlock();
        }
    }

    /** 읽은 목록을 버리고 처음 상태로 돌린다. 테스트가 뒷정리에 쓴다(운영 코드는 읽은 목록을 버리지 않는다). */
    public void clear() {
        reloadLock.lock();
        try {
            loaded = null;
            checkedStamp = null;
            checkedAt = null;
            problem = file == null ? KrIpListProblem.NOT_CONFIGURED : null;
        } finally {
            reloadLock.unlock();
        }
    }

    /** 확인할 때가 됐으면 확인한다. 다른 스레드가 이미 확인하는 중이면 기다리지 않고 앞서 읽은 목록을 쓴다. */
    private void checkIfDue() {
        if (file == null) {
            return;
        }
        Instant now = clock.instant();
        Instant last = checkedAt;
        if (last != null && !now.isBefore(last) && now.isBefore(last.plus(CHECK_INTERVAL))) {
            return;
        }
        if (!reloadLock.tryLock()) {
            return;
        }
        try {
            reload(file);
        } finally {
            reloadLock.unlock();
        }
    }

    private void reload(Path path) {
        checkedAt = clock.instant();
        Stamp stamp;
        try {
            BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
            stamp = new Stamp(attributes.lastModifiedTime()
                    .toInstant(), attributes.size());
        } catch (NoSuchFileException e) {
            fail(null, KrIpListProblem.MISSING);
            return;
        } catch (IOException e) {
            fail(null, KrIpListProblem.UNREADABLE);
            return;
        }
        if (stamp.equals(checkedStamp)) {
            return;
        }
        if (stamp.size() > MAX_FILE_SIZE) {
            fail(stamp, KrIpListProblem.TOO_LARGE);
            return;
        }
        IpRangeTable table;
        try {
            table = IpRangeTable.parse(Files.readAllLines(path, StandardCharsets.UTF_8));
        } catch (IOException e) {
            fail(null, KrIpListProblem.UNREADABLE);
            return;
        } catch (IllegalArgumentException e) {
            fail(stamp, KrIpListProblem.INVALID);
            return;
        }
        if (table.ipv4Count() == 0) {
            fail(stamp, KrIpListProblem.EMPTY);
            return;
        }
        loaded = new Loaded(table, stamp, clock.instant());
        checkedStamp = stamp;
        problem = null;
        log.info("국내 IP 목록을 읽었습니다: IPv4 {}개, IPv6 {}개", table.ipv4Count(), table.ipv6Count());
    }

    /** 이번 파일은 쓰지 않는다. 앞서 읽은 목록이 있으면 그대로 둔다. 같은 파일을 다시 읽지 않게 표시를 남긴다. */
    private void fail(@Nullable Stamp stamp, KrIpListProblem reason) {
        if (problem != reason) {
            log.warn("국내 IP 목록을 읽지 못했습니다({}). {}", reason,
                    loaded == null ? "목록이 없어 '관리자 접속은 국내 IP만' 규칙을 적용하지 않습니다" : "앞서 읽은 목록을 계속 씁니다");
        }
        checkedStamp = stamp;
        problem = reason;
    }

    private record Stamp(Instant modifiedAt, long size) {
    }

    private record Loaded(IpRangeTable table, Stamp stamp, Instant loadedAt) {
    }
}
