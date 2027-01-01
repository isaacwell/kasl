package dev.isaacwell.kasl.commerce.payment.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 결제창을 오가는 주소의 토큰. DB에는 해시만 저장한다. 무작위 32바이트라 해시를 계산하는 키가 필요하지 않다.
 *
 * @param value
 *            주소에 넣는 값
 * @param hash
 *            저장하는 값
 */
public record LaunchToken(String value, String hash) {

    private static final int BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** 새 토큰을 만든다. */
    public static LaunchToken create() {
        byte[] bytes = new byte[BYTES];
        RANDOM.nextBytes(bytes);
        String value = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
        return new LaunchToken(value, hashOf(value));
    }

    /** 주소에서 읽은 값의 해시. */
    public static String hashOf(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 토큰을 표시하지 않는다. */
    @Override
    public String toString() {
        return "LaunchToken[]";
    }
}
