package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.concurrent.Semaphore;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/**
 * Argon2id 해시와 동시 계산 상한. 회원 비밀번호({@code kasl-member})와 비회원 댓글 비밀번호({@code kasl-comment})가 같은 빈을 받아 동시 계산 상한(세마포어)을 나눠
 * 쓴다.
 *
 * <p>
 * 매개 값은 OWASP 권장값(메모리 19MiB, 반복 2, 병렬 1, 솔트 16바이트, 해시 32바이트)이다. 해시 하나가 메모리 19MiB를 쓰므로 동시에 계산하는 수를 제한한다(힙 보호,
 * {@code kasl.security.password-hash-concurrency}). 페퍼(서버 비밀 값의 HMAC)와 저장 값의 접두어는 쓰는 쪽이 정한다: 이 클래스는 받은 글자를 그대로 해시한다.
 */
@ModuleApi
public final class Argon2Hashing {

    private static final int SALT_BYTES = 16;

    private static final int HASH_BYTES = 32;

    private static final int PARALLELISM = 1;

    private static final int MEMORY_KIB = 19 * 1024;

    private static final int ITERATIONS = 2;

    private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, PARALLELISM,
            MEMORY_KIB, ITERATIONS);

    private final Semaphore permits;

    /**
     * @param concurrency
     *            동시에 계산하는 해시의 수(1 이상)
     */
    public Argon2Hashing(int concurrency) {
        if (concurrency < 1) {
            throw new IllegalArgumentException("동시 계산 수는 1 이상이어야 합니다: " + concurrency);
        }
        this.permits = new Semaphore(concurrency, true);
    }

    /**
     * 해시를 만든다.
     *
     * @param input
     *            해시할 글자(보통 페퍼를 거친 값)
     * @return Argon2 표준 형식({@code $argon2id$v=19$…})
     */
    public String encode(String input) {
        permits.acquireUninterruptibly();
        try {
            return encoder.encode(input);
        } finally {
            permits.release();
        }
    }

    /**
     * 글자가 해시와 맞는지.
     *
     * @param input
     *            비교할 글자
     * @param encoded
     *            Argon2 표준 형식의 해시
     */
    public boolean matches(String input, String encoded) {
        permits.acquireUninterruptibly();
        try {
            return encoder.matches(input, encoded);
        } finally {
            permits.release();
        }
    }
}
