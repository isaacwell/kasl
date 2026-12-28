package dev.isaacwell.kasl.files.internal;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 암호화 보관하는 파일의 암호화 ({@code FileVault}). 파일마다 무작위 데이터 키(256비트)를 만들어 AES-256-GCM으로 한 번에 암호화한다. 파일은 올리기 상한(이미지·문서)을 넘지
 * 않으므로 메모리에서 다룬다.
 *
 * <p>
 * 암호문의 모양: {@code "KV1"} 3바이트, IV 12바이트, 암호문과 인증 태그. 추가 인증 데이터는 암호화 보관 폴더 안의 파일 이름이다(암호문을 다른 파일의 것과 바꿔 놓으면 복호화되지 않는다).
 */
public final class VaultCipher {

    /** 데이터 키의 길이(바이트). */
    public static final int KEY_BYTES = 32;

    private static final byte[] MAGIC = "KV1".getBytes(StandardCharsets.US_ASCII);

    private static final String CIPHER = "AES/GCM/NoPadding";

    private static final int IV_BYTES = 12;

    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();

    /**
     * 새 데이터 키.
     */
    public byte[] newKey() {
        byte[] key = new byte[KEY_BYTES];
        random.nextBytes(key);
        return key;
    }

    /**
     * 암호화한다.
     *
     * @param key
     *            데이터 키
     * @param name
     *            암호화 보관 폴더 안의 파일 이름(추가 인증 데이터)
     * @param plain
     *            원본
     */
    public byte[] seal(byte[] key, String name, byte[] plain) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(plain);
            return ByteBuffer.allocate(MAGIC.length + IV_BYTES + sealed.length)
                    .put(MAGIC)
                    .put(iv)
                    .put(sealed)
                    .array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("암호화해 보관할 파일을 AES-GCM으로 암호화하지 못했습니다", e);
        }
    }

    /**
     * 복호화한다.
     *
     * @return 원본. 모양이 틀렸거나 키·이름이 맞지 않거나 바뀐 암호문이면 빈 값
     */
    public Optional<byte[]> open(byte[] key, String name, byte[] sealed) {
        if (sealed.length <= MAGIC.length + IV_BYTES || !Arrays.equals(Arrays.copyOf(sealed, MAGIC.length), MAGIC)) {
            return Optional.empty();
        }
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, sealed,
                    MAGIC.length, IV_BYTES));
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            return Optional.of(cipher.doFinal(sealed, MAGIC.length + IV_BYTES, sealed.length - MAGIC.length
                    - IV_BYTES));
        } catch (GeneralSecurityException e) {
            return Optional.empty();
        }
    }
}
