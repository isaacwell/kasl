package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.security.internal.IpRange;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 계정이 로그인한 적 있는 IP ({@code kasl.admin_login_ip}). "처음 보는 IP에서 로그인" 알림의 판단 자료다.
 *
 * <p>
 * IPv4는 주소, IPv6는 /64 대역으로 묶어 적는다(횟수 제한과 같은 단위). IPv6는 기기가 주소의 뒷부분을 자주 바꾸므로 주소 그대로 적으면 매번 "처음 보는 IP"가 된다. 감사 로그를 뒤지지 않고
 * 작은 테이블을 따로 두는 것은, 로그인마다 3년 치 기록을 조회하지 않기 위해서다. 오래 쓰지 않은 행은 지운다.
 */
public class AdminLoginIps {

    /** 마지막으로 쓴 뒤 이만큼 지난 행은 지운다. 그 뒤의 로그인은 다시 "처음 보는 IP"다. */
    public static final Duration RETENTION = Duration.ofDays(180);

    private final JdbcClient jdbcClient;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param clock
     *            현재 시각의 출처
     */
    public AdminLoginIps(JdbcClient jdbcClient, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    /**
     * 로그인한 IP를 적고, 알릴 만한 새 IP인지 돌려준다.
     *
     * <p>
     * 그 계정의 첫 로그인은 알리지 않는다. 설정을 마친 직후의 로그인이라 본인이 한 일이고, 비교할 IP도 없다.
     *
     * @return 이 계정이 다른 IP로 로그인한 적은 있는데 이 IP는 처음이면 참
     */
    public boolean record(long adminUserId, String ip) {
        String key = keyOf(ip);
        Timestamp now = Timestamp.from(clock.instant());
        int known = jdbcClient.sql("SELECT count(*) FROM kasl.admin_login_ip WHERE admin_user_id = :id")
                .param("id", adminUserId)
                .query(Integer.class)
                .single();
        int inserted = jdbcClient.sql("""
                INSERT INTO kasl.admin_login_ip (admin_user_id, ip_key, first_seen_at, last_seen_at)
                VALUES (:id, :key, :now, :now)
                ON CONFLICT (admin_user_id, ip_key) DO NOTHING
                """)
                .param("id", adminUserId)
                .param("key", key)
                .param("now", now)
                .update();
        if (inserted == 0) {
            jdbcClient.sql("""
                    UPDATE kasl.admin_login_ip SET last_seen_at = :now WHERE admin_user_id = :id AND ip_key = :key
                    """)
                    .param("id", adminUserId)
                    .param("key", key)
                    .param("now", now)
                    .update();
        }
        return inserted == 1 && known > 0;
    }

    /**
     * 오래 쓰지 않은 행을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 수
     */
    public int purgeOld() {
        Instant before = clock.instant()
                .minus(RETENTION);
        return jdbcClient.sql("DELETE FROM kasl.admin_login_ip WHERE last_seen_at < :before")
                .param("before", Timestamp.from(before))
                .update();
    }

    private static String keyOf(String ip) {
        try {
            // 숫자로 된 주소만 온다(ClientIpResolver의 결과). 이름 풀이는 일어나지 않는다.
            return IpRange.clientUnit(InetAddress.getByName(ip))
                    .toString();
        } catch (UnknownHostException e) {
            return ip;
        }
    }
}
