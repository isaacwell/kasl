package dev.isaacwell.kasl.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * DB에 암호화해 두는 값(신고인의 연락처, 비회원 댓글의 통지용 이메일). AES-256-GCM이다.
 *
 * <p>
 * 운영 비밀 값을 늘리지 않게 서버의 마스터 키({@link ServerKeys})에서 용도 이름(예: {@code kasl.report.seal})으로 키를 파생한다. 저장하는 글은
 * {@code k2.<지문>.<base64url(IV + 암호문)>}이고, 지문은 잠근 마스터 키의 것이다: 풀 때 지문으로 키를 고른다. 행을 가리키는 값을 덧붙인 데이터(AAD)로 넣어 다른 행에 옮겨 붙인
 * 값은 풀리지 않는다.
 *
 * <p>
 * 마스터 키를 변경해도 예전 키가 설정에 있으면 풀리고, 매시 예약 작업이 지금 키로 다시 잠근다. 그래서 <b>이것으로 잠근 값을 저장하는 열은 모두 다시 잠글 대상으로 등록한다</b>
 * ({@link RekeyTargetProvider}, 흔한 경우는 {@link SealedColumn}). 등록을 잊은 열은 예전 키를 지울 때 조용히 잃으므로, 만들 때 잠근 값을 둘 열을 모두 적고 잠글
 * 때마다 어느 열에 둘 값인지 준다: 적은 열 가운데 등록하지 않은 것이 있으면 앱이 시작하지 않고, 적지 않은 열의 값은 잠기지 않는다.
 */
public final class Sealer {

    private static final String VERSION = "k2";

    /** 잠근 값의 모양. 첫 묶음이 지문이다. */
    private static final Pattern SEALED = Pattern.compile("k2\\.([0-9a-f]{8})\\.([A-Za-z0-9_-]+)");

    /** 열의 이름: 스키마를 붙인 테이블과 열. */
    private static final Pattern COLUMN = Pattern.compile("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*){2}");

    private static final String CIPHER = "AES/GCM/NoPadding";

    private static final int IV_BYTES = 12;

    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();

    private final ServerKeys serverKeys;

    private final String purpose;

    private final Set<String> columns;

    /** 설정에 있는 마스터 키의 지문마다 파생한 키. */
    private final Map<String, SecretKeySpec> keys = new HashMap<>();

    /**
     * @param keys
     *            서버 키
     * @param purpose
     *            키의 용도 이름(예: {@code kasl.report.seal})
     * @param columns
     *            이것으로 잠근 값을 두는 열 전부({@code 스키마.테이블.열}). 풀기만 하는 곳에서도 그 값이 있는 열을 적는다
     * @throws IllegalArgumentException
     *             열을 적지 않았거나 이름의 모양이 맞지 않을 때
     */
    public Sealer(ServerKeys keys, String purpose, String... columns) {
        if (columns.length == 0) {
            throw new IllegalArgumentException("잠근 값을 두는 열을 하나 이상 지정하세요: 용도 " + purpose);
        }
        for (String column : columns) {
            if (!COLUMN.matcher(column)
                    .matches()) {
                throw new IllegalArgumentException("열은 스키마.테이블.열로 지정하세요: " + column);
            }
        }
        for (String id : keys.keyIds()) {
            this.keys.put(id, new SecretKeySpec(keys.derive(id, purpose)
                    .orElseThrow(), "AES"));
        }
        this.serverKeys = keys;
        this.purpose = purpose;
        this.columns = Set.copyOf(List.of(columns));
        keys.registerSealer(purpose, this.columns);
    }

    /**
     * 잠근 값을 두는 열({@code 스키마.테이블.열}).
     */
    public Set<String> columns() {
        return columns;
    }

    /**
     * 키의 용도 이름.
     */
    public String purpose() {
        return purpose;
    }

    /**
     * 지금 마스터 키로 잠근다.
     *
     * @param column
     *            잠근 값을 저장할 열({@code 스키마.테이블.열}). 만들 때 적은 열이어야 한다
     * @param context
     *            값이 놓일 자리(예: {@code report-contact:42}). 풀 때 같은 값을 줘야 한다
     * @param plain
     *            잠글 글
     * @throws IllegalArgumentException
     *             만들 때 적지 않은 열일 때
     */
    public String seal(String column, String context, String plain) {
        if (!columns.contains(column)) {
            throw new IllegalArgumentException("Sealer(용도 " + purpose + ")를 만들 때 지정하지 않은 열입니다: " + column
                    + ". Sealer에 열을 추가하고, 마스터 키를 변경할 때 다시 잠그도록 RekeyTargetProvider에도 등록하세요");
        }
        return encrypt(context, plain);
    }

    private String encrypt(String context, String plain) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(serverKeys.keyId()), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] joined = ByteBuffer.allocate(iv.length + sealed.length)
                    .put(iv)
                    .put(sealed)
                    .array();
            return prefix(serverKeys.keyId()) + Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(joined);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM으로 잠그지 못했습니다", e);
        }
    }

    /**
     * 푼다. 예전 마스터 키로 잠근 값도 그 키가 설정에 있으면 풀린다.
     *
     * @return 푼 글. 모르는 모양이거나 그 지문의 키가 설정에 없거나 값이 맞지 않으면(깨졌거나 다른 자리의 값) 빈 값
     */
    public Optional<String> open(String context, String sealed) {
        Matcher matcher = SEALED.matcher(sealed);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        SecretKeySpec key = keys.get(matcher.group(1));
        if (key == null) {
            serverKeys.warnUnknownKeyId(matcher.group(1));
            return Optional.empty();
        }
        byte[] joined;
        try {
            joined = Base64.getUrlDecoder()
                    .decode(matcher.group(2));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (joined.length <= IV_BYTES) {
            return Optional.empty();
        }
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, joined, 0, IV_BYTES));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(joined, IV_BYTES, joined.length - IV_BYTES);
            return Optional.of(new String(plain, StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            return Optional.empty();
        }
    }

    /**
     * 예전 마스터 키로 잠근 값을 지금 키로 다시 잠근다.
     *
     * @param context
     *            잠글 때 준 자리
     * @param sealed
     *            잠근 값
     * @return 지금 키로 다시 잠근 값. 이미 지금 키의 값이면 받은 그대로이고, 풀지 못하면 빈 값
     */
    public Optional<String> reseal(String context, String sealed) {
        if (sealed.startsWith(prefix(serverKeys.keyId()))) {
            return Optional.of(sealed);
        }
        return open(context, sealed).map(plain -> encrypt(context, plain));
    }

    /**
     * 설정에 있는 예전 마스터 키의 지문. {@link RekeyTarget}의 구현이 다시 잠글 값을 찾을 때 쓴다.
     */
    public Set<String> previousKeyIds() {
        return serverKeys.previousKeyIds();
    }

    /**
     * 잠근 값에 적힌 마스터 키의 지문.
     *
     * @return 지문. 잠근 값의 모양이 아니면 빈 값
     */
    public static Optional<String> keyIdOf(String sealed) {
        Matcher matcher = SEALED.matcher(sealed);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    /**
     * 그 지문의 마스터 키로 잠근 값의 앞머리({@code k2.<지문>.}). 앞머리로 값을 찾는 SQL에 쓴다.
     */
    public static String prefix(String keyId) {
        return VERSION + "." + keyId + ".";
    }

    @Override
    public String toString() {
        return "Sealer[****]";
    }
}
