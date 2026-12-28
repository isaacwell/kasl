package dev.isaacwell.kasl.member.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Collection;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원이 로그인한 적이 있는 IP ({@code kasl.member_login_ip}). 새 기기 로그인 알림의 판정에 쓴다.
 *
 * <p>
 * 관리자의 "처음 보는 IP"와 같은 기준이다: IPv4는 주소 하나, IPv6는 /64를 한 단위로 본다. 주소 원문은 저장하지 않고 회원 id와 함께 해시한 값만 둔다(회원의 접속 주소 목록이 DB에 쌓이지
 * 않게). 해시는 서버 비밀 값으로 만든 HMAC이다({@link MemberIpHasher}): DB만 본 사람이 주소를 넣어 보아 되짚을 수 없다. 180일 쓰지 않은 기록은 지운다. 부른 쪽의 트랜잭션
 * 안에서 쓴다.
 */
public class MemberLoginIps {

    /** 쓰지 않은 기록을 지우기까지의 기간. 관리자의 기록과 같다. 처리방침 사실 {@code member.login-ip-retention}으로도 나간다. */
    public static final Duration RETENTION = Duration.ofDays(180);

    private final JdbcClient jdbcClient;

    private final MemberIpHasher hasher;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param hasher
     *            IP 해시
     * @param clock
     *            현재 시각의 출처
     */
    public MemberLoginIps(JdbcClient jdbcClient, MemberIpHasher hasher, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.hasher = hasher;
        this.clock = clock;
    }

    /**
     * 로그인한 IP를 적는다.
     *
     * @return 이 회원에게 처음 보는 IP이고, 앞서 로그인한 기록이 하나라도 있으면 참(알릴 일). 가입 뒤의 첫 로그인은 알리지 않는다
     */
    public boolean record(long memberId, @Nullable String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        Timestamp now = Timestamp.from(clock.instant());
        // 예전 페퍼로 만든 해시도 같은 IP로 보고 지금 키의 해시로 고쳐 적는다(페퍼를 바꾼 직후의 헛알림을 막는다).
        List<String> known = hasher.candidates(MemberIpHasher.LOGIN, memberId + ":" + MemberIpHasher.unit(ip));
        String hash = known.getFirst();
        int updated = jdbcClient.sql("""
                UPDATE kasl.member_login_ip SET last_seen_at = :now, ip_hash = :hash
                 WHERE member_id = :memberId AND ip_hash IN (:known)
                """)
                .param("now", now)
                .param("memberId", memberId)
                .param("hash", hash)
                .param("known", known)
                .update();
        if (updated > 0) {
            return false;
        }
        Long seenBefore = jdbcClient.sql("SELECT count(*) FROM kasl.member_login_ip WHERE member_id = :memberId")
                .param("memberId", memberId)
                .query(Long.class)
                .single();
        jdbcClient.sql("""
                INSERT INTO kasl.member_login_ip (member_id, ip_hash, first_seen_at, last_seen_at)
                VALUES (:memberId, :hash, :now, :now)
                ON CONFLICT (member_id, ip_hash) DO UPDATE SET last_seen_at = EXCLUDED.last_seen_at
                """)
                .param("memberId", memberId)
                .param("hash", hash)
                .param("now", now)
                .update();
        return seenBefore > 0;
    }

    /**
     * 오래 쓰지 않은 기록을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeOld(Collection<Long> heldMemberIds) {
        Instant before = clock.instant()
                .minus(RETENTION);
        // 자동 삭제 보류가 걸린 회원의 기록은 남긴다. 빈 목록은 IN ()이 되어 문장이 깨지므로 없는 id 하나를 넣는다
        return jdbcClient.sql("""
                DELETE FROM kasl.member_login_ip WHERE last_seen_at < :before
                   AND member_id NOT IN (:held)
                """)
                .param("held", heldMemberIds.isEmpty() ? List.of(-1L) : List.copyOf(heldMemberIds))
                .param("before", Timestamp.from(before))
                .update();
    }
}
