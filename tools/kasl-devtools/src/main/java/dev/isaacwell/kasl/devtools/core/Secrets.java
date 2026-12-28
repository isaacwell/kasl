package dev.isaacwell.kasl.devtools.core;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * 개발용 무작위 값(개발 DB의 비밀번호 등).
 */
public final class Secrets {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Secrets() {
    }

    /** {@code bytes}바이트의 무작위 값을 소문자 16진수로(길이 {@code bytes * 2}). 따옴표 처리가 필요 없는 글자만 나온다. */
    public static String randomHex(int bytes) {
        byte[] value = new byte[bytes];
        RANDOM.nextBytes(value);
        return HexFormat.of()
                .formatHex(value);
    }
}
