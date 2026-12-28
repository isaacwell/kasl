package dev.isaacwell.kasl.core.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 글의 SHA-256. 확인한 글과 보내는 글이 같은지처럼 비밀이 아닌 글을 대조하는 데 쓴다. */
public final class Sha256 {

    private Sha256() {
    }

    /** UTF-8 글의 SHA-256(소문자 16진수 64자). */
    public static String hex(String text) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }
}
