package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * DB에 두는 값의 <b>키 있는 해시</b>: 서버 키에서 용도별로 파생한 키의 HMAC-SHA256({@code HMAC(키, 용도 + ":" + 값)}, 16진수 64자).
 *
 * <p>
 * 이메일 주소나 IP처럼 후보를 모아 넣어 보면 되짚을 수 있는 값은 키 없는 SHA-256으로는 가명 처리가 되지 못한다. 키는 DB에 없고 용도마다 달라, 두 표의 값을 서로 잇지 못한다.
 *
 * <p>
 * 지금 마스터 키만 쓴다. 마스터 키를 변경하면 해시도 모두 바뀌어 그 해시로 세던 한도는 한 번 초기화되고, 변경 전의 값과는 이어지지 않는다. 그래서 오래 두고 대조해야 하는 값에는 쓰지 않는다: 그런 값은
 * {@link Sealer}로 잠가 둔다(마스터 키를 변경하면 다시 잠근다).
 */
@ModuleApi
public final class KeyedHasher {

    private static final String HMAC = "HmacSHA256";

    private final byte[] key;

    private final String purpose;

    /**
     * @param keys
     *            서버 키
     * @param purpose
     *            용도 이름(예: {@code kasl.mail.recipient}). 키의 파생과 해시 입력의 접두어에 함께 쓴다
     */
    public KeyedHasher(ServerKeys keys, String purpose) {
        this.key = keys.derive(purpose);
        this.purpose = purpose;
    }

    /**
     * 값의 해시(16진수 64자).
     */
    public String hash(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return HexFormat.of()
                    .formatHex(mac.doFinal((purpose + ":" + value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }

    @Override
    public String toString() {
        return "KeyedHasher[" + purpose + "]";
    }
}
