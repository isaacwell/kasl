package dev.isaacwell.kasl.inbound;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * 비밀 값으로 계산한 HMAC 서명의 확인. 서명 대상을 업체의 규격에 정해진 순서대로 {@link #signed}로 추가한 뒤 받은 서명과 비교한다.
 *
 * <pre>
 * boolean matches = HmacSignature.sha256(secrets)
 *         .signed(request.header("X-Timestamp"))
 *         .signed(".")
 *         .signed(request.body())
 *         .prefix("sha256=")
 *         .matchesHex(request.header("X-Signature"));
 * </pre>
 *
 * <p>
 * 추가한 값이나 받은 서명이 {@code null}이면(헤더가 없거나 둘 이상) 맞지 않는 것으로 본다. 비교에 걸리는 시간은 값과 관계없이 일정하다.
 */
public final class HmacSignature {

    /** 한 번에 비교하는 서명의 수. 헤더에 서명을 많이 넣어 비교를 되풀이하게 하지 못한다. */
    private static final int MAX_SIGNATURES = 10;

    private final InboundSecrets secrets;

    private final String algorithm;

    private final ByteArrayOutputStream signed = new ByteArrayOutputStream();

    private String prefix = "";

    private boolean incomplete;

    private HmacSignature(InboundSecrets secrets, String algorithm) {
        this.secrets = secrets;
        this.algorithm = algorithm;
    }

    /** HMAC-SHA256. */
    public static HmacSignature sha256(InboundSecrets secrets) {
        return new HmacSignature(secrets, "HmacSHA256");
    }

    /** HMAC-SHA512. */
    public static HmacSignature sha512(InboundSecrets secrets) {
        return new HmacSignature(secrets, "HmacSHA512");
    }

    /** 서명 대상에 글(UTF-8)을 추가한다. */
    public HmacSignature signed(@Nullable String text) {
        if (text == null) {
            incomplete = true;
            return this;
        }
        return signed(text.getBytes(StandardCharsets.UTF_8));
    }

    /** 서명 대상에 바이트를 추가한다. */
    public HmacSignature signed(byte[] bytes) {
        signed.writeBytes(bytes);
        return this;
    }

    /** 받은 서명의 앞에 붙는 정해진 글(예: {@code sha256=}). 없는 서명은 맞지 않는 것으로 본다. */
    public HmacSignature prefix(String text) {
        prefix = text;
        return this;
    }

    /** 16진수로 적은 서명과 같은지. 대소문자는 구분하지 않는다. */
    public boolean matchesHex(@Nullable String sent) {
        return matches(sent, HexFormat.of()::parseHex);
    }

    /** Base64로 적은 서명과 같은지. */
    public boolean matchesBase64(@Nullable String sent) {
        return matches(sent, Base64.getDecoder()::decode);
    }

    /**
     * 받은 서명(16진수) 가운데 하나라도 맞는지. 비밀 값을 교체하는 동안 서명을 여러 개 보내는 업체에 사용한다. {@link #prefix}가 다른 값은 건너뛴다. 10개를 넘으면 맞지 않는 것으로
     * 본다.
     *
     * @param sent
     *            받은 서명({@link InboundRequest#headerValues})
     */
    public boolean matchesAnyHex(List<String> sent) {
        return matchesAny(sent, HexFormat.of()::parseHex);
    }

    /** {@link #matchesAnyHex}와 같고 서명이 Base64다. */
    public boolean matchesAnyBase64(List<String> sent) {
        return matchesAny(sent, Base64.getDecoder()::decode);
    }

    private boolean matches(@Nullable String sent, Decoder decoder) {
        return sent != null && matchesAny(List.of(sent), decoder);
    }

    private boolean matchesAny(List<String> sent, Decoder decoder) {
        if (incomplete || sent.size() > MAX_SIGNATURES) {
            return false;
        }
        List<byte[]> signatures = new ArrayList<>();
        for (String signature : sent) {
            if (signature.startsWith(prefix)) {
                try {
                    signatures.add(decoder.decode(signature.substring(prefix.length())));
                } catch (IllegalArgumentException e) {
                    // 형식이 다른 값은 맞지 않는 서명이다
                }
            }
        }
        if (signatures.isEmpty()) {
            return false;
        }
        byte[] content = signed.toByteArray();
        return secrets.matchesAny(secret -> {
            byte[] expected = hmac(secret, content);
            boolean found = false;
            for (byte[] signature : signatures) {
                found |= MessageDigest.isEqual(expected, signature);
            }
            return found;
        });
    }

    private byte[] hmac(String secret, byte[] content) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), algorithm));
            return mac.doFinal(content);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(algorithm + "을 사용할 수 없습니다", e);
        }
    }

    /** 받은 글을 바이트로 바꾼다. */
    @FunctionalInterface
    private interface Decoder {

        byte[] decode(String text);
    }
}
