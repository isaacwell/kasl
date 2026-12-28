package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.security.internal.IpRange;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * DB에 두는 방문자 IP의 해시: 비회원 신고인, 댓글 작성자 등.
 *
 * <p>
 * 키 없는 SHA-256은 IPv4 주소 공간(약 43억)을 모두 넣어 보면 되짚을 수 있어 가명 처리가 되지 못한다. 그래서 <b>서버 키에서 용도별로 파생한 키의 HMAC-SHA256</b>을
 * 쓴다({@link KeyedHasher}). 용도마다 키가 달라 두 표의 값을 서로 잇지 못한다. 운영 비밀 값은 늘리지 않는다. 마스터 키를 변경하면 해시도 바뀌어 변경 전의 같은 방문자와 이어지지 않는다.
 *
 * <p>
 * 방문자 하나의 단위는 코어의 횟수 제한과 같다: IPv4는 주소 하나, IPv6는 /64({@link #unit}).
 */
@ModuleApi
public final class IpHasher {

    private final KeyedHasher hasher;

    private final String purpose;

    /**
     * @param keys
     *            서버 키
     * @param purpose
     *            용도 이름(예: {@code kasl.report.ip-hash}). 키의 파생과 해시 입력의 접두어에 함께 쓴다
     */
    public IpHasher(ServerKeys keys, String purpose) {
        this.hasher = new KeyedHasher(keys, purpose);
        this.purpose = purpose;
    }

    /**
     * 방문자 하나로 묶는 단위의 표기: IPv4는 주소, IPv6는 /64 대역.
     *
     * @param ip
     *            숫자로 된 주소({@link ClientIpResolver}의 결과). 이름 풀이는 일어나지 않는다
     */
    public static String unit(String ip) {
        try {
            return IpRange.clientUnit(InetAddress.getByName(ip))
                    .toString();
        } catch (UnknownHostException e) {
            return ip;
        }
    }

    /**
     * 방문자 단위의 해시. {@code hash(unit(ip))}와 같다.
     */
    public String hashVisitor(String ip) {
        return hash(unit(ip));
    }

    /**
     * 값의 해시(16진수 64자).
     */
    public String hash(String value) {
        return hasher.hash(value);
    }

    @Override
    public String toString() {
        return "IpHasher[" + purpose + "]";
    }
}
