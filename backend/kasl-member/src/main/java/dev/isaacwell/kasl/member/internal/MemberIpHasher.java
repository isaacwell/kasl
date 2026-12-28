package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.security.IpHasher;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 회원 모듈이 DB에 두는 IP 해시: 새 기기 로그인 알림의 {@code member_login_ip.ip_hash}. 같은 키로 이메일 인증 코드의 해시({@link MemberEmailCodes})도
 * 만든다. 비회원 신고인의 IP 해시는 신고 모듈 ({@code kasl-moderation})이 코어 {@code IpHasher}(서버 키에서 파생)로 만든다.
 *
 * <p>
 * 키 없는 SHA-256은 IPv4 주소 공간(약 43억)을 모두 넣어 보면 되짚을 수 있어 가명 처리가 되지 못한다. 그래서 <b>서버 비밀 값으로 만든 HMAC-SHA256</b>을 쓴다. 운영 비밀 값을
 * 늘리지 않도록 키는 비밀번호 페퍼에서 용도 이름을 넣어 파생한다({@code HMAC(페퍼, "kasl.member.ip-hash.v1")}): 페퍼 그대로를 다른 용도에 쓰지 않는다.
 *
 * <p>
 * 페퍼를 바꾸면 키도 바뀐다. 남겨 둔 예전 페퍼({@code kasl.member.previous-peppers})로 만든 해시도 {@link #candidates}로 함께 찾아, 바꾼 직후에 모든 회원에게
 * "새 기기" 알림이 가지 않게 한다.
 *
 * <p>
 * 방문자 하나의 단위는 코어의 횟수 제한과 같다: IPv4는 주소 하나, IPv6는 /64.
 */
public final class MemberIpHasher {

    /** 새 기기 로그인 알림의 용도 이름. */
    public static final String LOGIN = "login";

    private static final String HMAC = "HmacSHA256";

    private static final String DERIVATION = "kasl.member.ip-hash.v1";

    private final List<byte[]> keys = new ArrayList<>();

    /**
     * @param pepper
     *            지금 비밀번호 페퍼
     * @param previousPeppers
     *            남겨 둔 예전 페퍼
     */
    public MemberIpHasher(String pepper, Collection<String> previousPeppers) {
        keys.add(derive(pepper));
        for (String previous : previousPeppers) {
            keys.add(derive(previous));
        }
    }

    /**
     * 방문자 하나로 묶는 단위의 표기: IPv4는 주소, IPv6는 /64 대역.
     */
    public static String unit(String ip) {
        return IpHasher.unit(ip);
    }

    /**
     * 지금 키로 만든 해시(16진수 64자).
     *
     * @param purpose
     *            용도 이름. 용도가 다르면 같은 값의 해시도 다르다
     * @param value
     *            해시할 값
     */
    public String hash(String purpose, String value) {
        return hmac(keys.getFirst(), purpose + ":" + value);
    }

    /**
     * 저장된 해시와 비교할 후보들: 지금 키의 해시가 맨 앞이고 예전 페퍼의 해시가 뒤따른다.
     */
    public List<String> candidates(String purpose, String value) {
        List<String> hashes = new ArrayList<>();
        for (byte[] key : keys) {
            hashes.add(hmac(key, purpose + ":" + value));
        }
        return hashes;
    }

    private static byte[] derive(String pepper) {
        return mac(pepper.getBytes(StandardCharsets.UTF_8), DERIVATION);
    }

    private static String hmac(byte[] key, String value) {
        return HexFormat.of()
                .formatHex(mac(key, value));
    }

    private static byte[] mac(byte[] key, String value) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }
}
