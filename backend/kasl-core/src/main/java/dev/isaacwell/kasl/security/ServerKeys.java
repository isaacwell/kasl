package dev.isaacwell.kasl.security;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 서버 마스터 키에서 <b>용도별 키</b>를 파생한다. 새 운영 비밀 값을 늘리지 않고, 기능마다 다른 키를 쓰게 한다: 한 용도의 키가 다른 용도에서 맞지 않는다.
 *
 * <p>
 * 마스터 키({@code kasl.security.master-key})는 운영 환경에서 꼭 있어야 하는 비밀 값이다. 키는
 * {@code HMAC-SHA256(마스터 키, "kasl-derived-key:" + 용도)}의 32바이트다(HKDF의 확장 단계 한 번과 같은 방식).
 *
 * <p>
 * 마스터 키를 변경할 때는 예전 키({@code kasl.security.previous-master-keys.<라벨>})를 함께 둔다. 키를 구분하는 것은 운영자가 적는 번호가 아니라 키에서 계산한
 * <b>지문</b>({@link #keyId()}, 16진수 8자)이다: 적을 번호가 없으니 번호를 잘못 적는 일도 없다. 지문은 비밀이 아니다(로그, 알림 메일, 잠근 값의 앞머리에 나온다).
 *
 * <ul>
 * <li>{@link Sealer}로 잠근 값은 예전 키로도 풀리고, 매시 예약 작업이 지금 키로 다시 잠근다({@link RekeyTarget}).
 * <li>서명과 키 있는 해시({@link #derive(String)}, {@link KeyedHasher})는 지금 키만 쓴다: 변경하면 예전 키의 서명은 모두 무효가 된다. 유출된 키로 만든 서명이 통하지
 * 않게 하려는 것이다.
 * </ul>
 */
public final class ServerKeys {

    private static final Logger log = LoggerFactory.getLogger(ServerKeys.class);

    private static final String HMAC = "HmacSHA256";

    private static final Pattern PURPOSE = Pattern.compile("[a-z][a-z0-9.-]{2,63}");

    /** 지문을 계산할 때의 글. 파생 키의 글({@code kasl-derived-key:…})과 겹치지 않는다. */
    private static final String KEY_ID_TEXT = "kasl-master-key-id";

    private static final int KEY_ID_BYTES = 4;

    private final String keyId;

    /** 지문마다의 마스터 키. 지금 키가 맨 앞이다. */
    private final Map<String, byte[]> masters;

    /** 이 키로 만든 {@link Sealer}의 용도마다 잠근 값을 두는 열. 열마다 다시 잠글 대상이 등록됐는지 시작할 때 본다. */
    private final Map<String, Set<String>> sealedColumns = new ConcurrentHashMap<>();

    /** 설정에 없는 지문을 만나 이미 경고한 것. */
    private final Set<String> warnedKeyIds = ConcurrentHashMap.newKeySet();

    /**
     * 예전 키가 없는 서버 키.
     *
     * @param master
     *            마스터 키(비밀 값). 로그에 남기지 않는다
     */
    public ServerKeys(String master) {
        this(master, List.of());
    }

    /**
     * @param master
     *            지금 마스터 키(비밀 값). 로그에 남기지 않는다
     * @param previousMasters
     *            예전 마스터 키. 잠근 값을 푸는 데만 쓴다
     * @throws IllegalArgumentException
     *             빈 키가 있거나 지문이 겹칠 때(같은 키를 두 번 준 때)
     */
    public ServerKeys(String master, Collection<String> previousMasters) {
        Map<String, byte[]> byId = new LinkedHashMap<>();
        this.keyId = add(byId, master);
        for (String previous : previousMasters) {
            add(byId, previous);
        }
        this.masters = Collections.unmodifiableMap(byId);
    }

    private static String add(Map<String, byte[]> byId, String master) {
        String id = keyIdOf(master);
        if (byId.putIfAbsent(id, master.getBytes(StandardCharsets.UTF_8)) != null) {
            throw new IllegalArgumentException("같은 마스터 키를 두 번 지정했습니다: 지문 " + id);
        }
        return id;
    }

    /**
     * 마스터 키의 지문(16진수 소문자 8자): {@code HMAC-SHA256(마스터 키, "kasl-master-key-id")}의 앞 4바이트. 비밀이 아니다.
     *
     * @param master
     *            마스터 키
     */
    public static String keyIdOf(String master) {
        if (master.isBlank()) {
            throw new IllegalArgumentException("서버의 마스터 키가 비어 있습니다");
        }
        byte[] full = hmac(master.getBytes(StandardCharsets.UTF_8), KEY_ID_TEXT);
        return HexFormat.of()
                .formatHex(Arrays.copyOf(full, KEY_ID_BYTES));
    }

    /**
     * 지금 키의 지문.
     */
    public String keyId() {
        return keyId;
    }

    /**
     * 설정에 있는 예전 키의 지문.
     */
    public Set<String> previousKeyIds() {
        Set<String> previous = new LinkedHashSet<>(masters.keySet());
        previous.remove(keyId);
        return Collections.unmodifiableSet(previous);
    }

    /**
     * 설정에 있는 모든 키의 지문. 지금 키가 맨 앞이다.
     */
    public Set<String> keyIds() {
        return masters.keySet();
    }

    /**
     * 지금 키에서 파생한 용도의 키.
     *
     * @param purpose
     *            용도의 이름(예: {@code kasl.ai.conversation.admin}). 소문자, 숫자, {@code .}, {@code -}
     * @return 32바이트 키(부를 때마다 새 배열)
     */
    public byte[] derive(String purpose) {
        return derive(keyId, purpose).orElseThrow();
    }

    /**
     * 지문으로 고른 키에서 파생한 용도의 키. 잠근 값을 푸는 데만 쓴다.
     *
     * @param id
     *            마스터 키의 지문
     * @param purpose
     *            용도의 이름
     * @return 32바이트 키. 그 지문의 키가 설정에 없으면 빈 값
     */
    public Optional<byte[]> derive(String id, String purpose) {
        if (!PURPOSE.matcher(purpose)
                .matches()) {
            throw new IllegalArgumentException("키의 용도 이름이 맞지 않습니다: " + purpose);
        }
        byte[] master = masters.get(id);
        return master == null ? Optional.empty() : Optional.of(hmac(master, "kasl-derived-key:" + purpose));
    }

    /**
     * 지금까지 만들어진 {@link Sealer}의 용도마다 잠근 값을 두는 열(이름순). 다시 잠글 대상({@link RekeyTarget})이 열마다 등록됐는지 보는 데 쓴다.
     */
    public Map<String, Set<String>> sealedColumns() {
        Map<String, Set<String>> copy = new TreeMap<>();
        sealedColumns.forEach((purpose, columns) -> copy.put(purpose, Collections.unmodifiableSet(new TreeSet<>(
                columns))));
        return Collections.unmodifiableMap(copy);
    }

    void registerSealer(String purpose, Set<String> columns) {
        sealedColumns.computeIfAbsent(purpose, key -> ConcurrentHashMap.newKeySet())
                .addAll(columns);
    }

    /** 설정에 없는 지문의 값을 만났다. 지문마다 한 번만 남긴다. */
    void warnUnknownKeyId(String id) {
        if (warnedKeyIds.add(id)) {
            log.warn("지문 {}의 마스터 키로 잠근 값을 풀지 못했습니다: 그 키가 설정에 없습니다(kasl.security.previous-master-keys)", id);
        }
    }

    private static byte[] hmac(byte[] key, String text) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다", e);
        }
    }

    @Override
    public String toString() {
        return "ServerKeys[****]";
    }
}
