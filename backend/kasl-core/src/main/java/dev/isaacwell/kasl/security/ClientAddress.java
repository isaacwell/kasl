package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.security.internal.IpRange;
import java.net.InetAddress;

/**
 * 요청을 보낸 방문자의 주소. {@link ClientIpResolver}가 판정한다.
 *
 * @param address
 *            방문자 IP
 */
public record ClientAddress(InetAddress address) {

    /**
     * 주소의 글자 표기. 감사 로그의 {@code ip} 열(PostgreSQL {@code inet})에 그대로 넣을 수 있다.
     */
    public String ip() {
        return address.getHostAddress();
    }

    /**
     * 횟수 제한에서 방문자 하나로 묶는 단위의 표기: IPv4는 주소, IPv6는 /64 대역.
     */
    public String rateLimitKey() {
        return IpRange.clientUnit(address)
                .toString();
    }
}
