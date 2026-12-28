package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.security.Argon2Hashing;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * 회원 비밀번호의 해시: HMAC-SHA256(페퍼, 비밀번호) 뒤에 Argon2id.
 *
 * <p>
 * Argon2id 계산과 동시 계산 상한은 코어의 {@link Argon2Hashing}이 한다(비회원 댓글 비밀번호와 상한을 함께 쓴다). 이 클래스는 페퍼와 저장 형식만 더한다: 저장하는 글자는
 * {@code {argon2id-p<페퍼의 지문>}<Argon2 표준 형식>}이라, 페퍼를 바꾼 뒤에도 예전 페퍼의 해시를 확인할 수 있고 로그인에 성공할 때 지금 페퍼로 다시 저장한다.
 *
 * <p>
 * 페퍼를 구분하는 것은 운영자가 적는 번호가 아니라 페퍼에서 계산한 <b>지문</b>({@link #pepperIdOf}, 16진수 8자)이다: 페퍼만 바꾸고 번호를 올리지 않아 모든 회원의 비밀번호가 맞지 않게
 * 되는 일이 없다. 지문은 비밀이 아니다.
 */
public final class PasswordHasher {

    private static final String PREFIX = "{argon2id-p";

    private static final Pattern STORED = Pattern.compile("\\{argon2id-p([0-9a-f]{8})}(.+)");

    /** 지문을 계산할 때의 글. 페퍼에서 파생하는 다른 키의 글과 겹치지 않는다. */
    private static final String ID_TEXT = "kasl-member-pepper-id";

    private static final int ID_BYTES = 4;

    private final Argon2Hashing argon2;

    private final String pepperId;

    /** 지문마다의 페퍼. 지금 페퍼가 맨 앞이다. */
    private final Map<String, byte[]> peppers;

    private final String burnHash;

    /**
     * @param pepper
     *            지금 페퍼
     * @param previousPeppers
     *            예전 페퍼
     * @param argon2
     *            Argon2id 계산(동시 계산 상한 포함, 코어의 빈)
     * @throws IllegalArgumentException
     *             지문이 겹칠 때(같은 페퍼를 두 번 준 때)
     */
    public PasswordHasher(String pepper, Collection<String> previousPeppers, Argon2Hashing argon2) {
        Map<String, byte[]> byId = new LinkedHashMap<>();
        this.pepperId = add(byId, pepper);
        for (String previous : previousPeppers) {
            add(byId, previous);
        }
        this.peppers = Collections.unmodifiableMap(byId);
        this.argon2 = argon2;
        this.burnHash = argon2.encode(pepper("kasl-member-burn", pepper.getBytes(StandardCharsets.UTF_8)));
    }

    private static String add(Map<String, byte[]> byId, String pepper) {
        String id = pepperIdOf(pepper);
        if (byId.putIfAbsent(id, pepper.getBytes(StandardCharsets.UTF_8)) != null) {
            throw new IllegalArgumentException("같은 페퍼를 두 번 넣었습니다: 지문 " + id);
        }
        return id;
    }

    /**
     * 페퍼의 지문(16진수 소문자 8자): {@code HMAC-SHA256(페퍼, "kasl-member-pepper-id")}의 앞 4바이트. 비밀이 아니다.
     */
    public static String pepperIdOf(String pepper) {
        return HexFormat.of()
                .formatHex(Arrays.copyOf(hmac(pepper.getBytes(StandardCharsets.UTF_8), ID_TEXT),
                        ID_BYTES));
    }

    /**
     * 지금 페퍼의 지문.
     */
    public String pepperId() {
        return pepperId;
    }

    /**
     * 설정에 있는 모든 페퍼의 지문. 지금 페퍼가 맨 앞이다.
     */
    public Set<String> pepperIds() {
        return peppers.keySet();
    }

    /**
     * 저장할 해시를 만든다.
     */
    public String hash(String password) {
        return PREFIX + pepperId + "}" + argon2.encode(pepper(password, currentPepper()));
    }

    /**
     * 비밀번호가 저장된 해시와 맞는지. 모르는 형식이나 설정에 없는 페퍼의 해시면 거짓이다(그때도 해시 한 번만큼의 시간을 쓴다).
     */
    public boolean matches(String password, @Nullable String stored) {
        Parsed parsed = parse(stored);
        byte[] pepper = parsed == null ? null : peppers.get(parsed.pepperId());
        if (parsed == null || pepper == null) {
            burn(password);
            return false;
        }
        return argon2.matches(pepper(password, pepper), parsed.encoded());
    }

    /**
     * 계정이 없거나 잠긴 때에도 해시 한 번만큼의 시간을 쓴다. 응답 시간으로 계정이 있는지 드러나지 않게 한다.
     */
    public void burn(String password) {
        argon2.matches(pepper(password, currentPepper()), burnHash);
    }

    /**
     * 지금 페퍼로 저장된 해시가 아닌지. 로그인에 성공하면 지금 페퍼로 다시 저장한다.
     */
    public boolean needsRehash(String stored) {
        Parsed parsed = parse(stored);
        return parsed == null || !parsed.pepperId()
                .equals(pepperId);
    }

    private byte[] currentPepper() {
        return Objects.requireNonNull(peppers.get(pepperId));
    }

    private static String pepper(String password, byte[] pepper) {
        return Base64.getEncoder()
                .encodeToString(hmac(pepper, password));
    }

    private static byte[] hmac(byte[] key, String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }

    private static @Nullable Parsed parse(@Nullable String stored) {
        if (stored == null) {
            return null;
        }
        Matcher matcher = STORED.matcher(stored);
        return matcher.matches() ? new Parsed(matcher.group(1), matcher.group(2)) : null;
    }

    private record Parsed(String pepperId, String encoded) {
    }
}
