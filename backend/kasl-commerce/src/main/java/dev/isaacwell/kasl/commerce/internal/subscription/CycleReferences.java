package dev.isaacwell.kasl.commerce.internal.subscription;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 회차의 결제에 사용하는 참조 번호. 정기 결제마다 저장한 값에서 계산하므로, 백업에서 복원한 DB가 같은 회차를 다시 결제하려 해도 같은 번호가 나와 이미 결제한 회차인지 업체에 조회할 수 있다.
 */
final class CycleReferences {

    /** 회차마다 사용할 수 있는 번호의 수. 결제하기 전에 조회하는 범위이기도 하다. */
    static final int MAX_ATTEMPTS = 10;

    /** 업체의 주문 번호에 사용할 수 있는 글자. 혼동하기 쉬운 글자를 제외한다. 32자여서 5비트마다 한 글자가 된다. */
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final int SEED_LENGTH = 32;

    private static final int REFERENCE_LENGTH = 24;

    private static final int LETTER_BITS = 5;

    private static final String ALGORITHM = "HmacSHA256";

    private static final SecureRandom RANDOM = new SecureRandom();

    private CycleReferences() {
    }

    /** 새 정기 결제에 저장할 값. */
    static String newSeed() {
        StringBuilder seed = new StringBuilder(SEED_LENGTH);
        for (int i = 0; i < SEED_LENGTH; i++) {
            seed.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
        }
        return seed.toString();
    }

    /**
     * 참조 번호를 계산한다.
     *
     * @param seed
     *            정기 결제에 저장한 값
     * @param cycleNo
     *            회차
     * @param number
     *            그 회차에서 몇 번째 번호인지(1부터)
     */
    static String of(String seed, int cycleNo, int number) {
        byte[] hash = hash(seed, "c" + cycleNo + "-" + number);
        StringBuilder reference = new StringBuilder(REFERENCE_LENGTH);
        int buffer = 0;
        int bits = 0;
        for (int i = 0; reference.length() < REFERENCE_LENGTH; i++) {
            buffer = (buffer << Byte.SIZE) | (hash[i] & 0xFF);
            bits += Byte.SIZE;
            while (bits >= LETTER_BITS && reference.length() < REFERENCE_LENGTH) {
                bits -= LETTER_BITS;
                reference.append(LETTERS.charAt((buffer >> bits) & (LETTERS.length() - 1)));
            }
        }
        return reference.toString();
    }

    private static byte[] hash(String seed, String message) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(seed.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256을 사용할 수 없습니다", e);
        }
    }
}
