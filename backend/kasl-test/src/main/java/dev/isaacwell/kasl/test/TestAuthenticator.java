package dev.isaacwell.kasl.test;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 테스트용 패스키 인증기. 브라우저({@code navigator.credentials})와 인증기를 합친 역할이다.
 *
 * <p>
 * JDK만으로 P-256 키 쌍을 만들고 실제 등록 응답({@code fmt=none})과 ES256 서명을 만든다. 서버 쪽 코드는 건드리지 않으므로 테스트가 운영과 같은 검증 경로를 통과한다. 인증을 우회하는
 * 설정이 없으니 운영에 잘못 켜질 것도 없다.
 *
 * <p>
 * 설정을 바꿔 거부돼야 하는 응답을 만들 수 있다: 다른 origin, 사용자 확인(UV) 없음, 다른 RP ID, 다른 키로 한 서명, 되감긴 서명 횟수, 다른 user handle.
 *
 * <pre>
 * TestAuthenticator authenticator = new TestAuthenticator();
 * String credential = authenticator.create(optionsJson); // 등록 옵션의 publicKey JSON
 * String assertion = authenticator.get(optionsJson); // 로그인 옵션의 publicKey JSON
 * </pre>
 */
public final class TestAuthenticator {

    /** 테스트 앱의 사이트 주소({@link KaslTestDatabase#appProperties()}의 {@code kasl.site.base-url}). */
    public static final String DEFAULT_ORIGIN = "https://www.example.org";

    /** 테스트 앱의 RP ID({@code kasl.auth.rp-id}). */
    public static final String DEFAULT_RP_ID = "example.org";

    private static final int FLAG_UP = 0x01;

    private static final int FLAG_UV = 0x04;

    private static final int FLAG_AT = 0x40;

    private static final int COORDINATE_BYTES = 32;

    private final JsonMapper json = JsonMapper.builder()
            .build();

    private final SecureRandom random = new SecureRandom();

    private final List<Passkey> passkeys = new ArrayList<>();

    private String origin = DEFAULT_ORIGIN;

    private boolean userPresent = true;

    private boolean userVerified = true;

    private @Nullable String rpIdOverride;

    private @Nullable KeyPair signingKeyOverride;

    private byte @Nullable [] userHandleOverride;

    /**
     * 새 P-256 키 쌍.
     */
    public static KeyPair newKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("P-256 키 쌍을 만들 수 없습니다", e);
        }
    }

    /**
     * 이 인증기가 가진 패스키(만든 순서).
     */
    public List<Passkey> passkeys() {
        return List.copyOf(passkeys);
    }

    /**
     * 가장 최근에 만든 패스키.
     */
    public Passkey latest() {
        if (passkeys.isEmpty()) {
            throw new IllegalStateException("아직 만든 패스키가 없습니다");
        }
        return passkeys.get(passkeys.size() - 1);
    }

    /**
     * 브라우저가 클라이언트 데이터에 넣는 origin을 바꾼다(다른 하위 도메인에서 만든 응답을 흉내 낸다).
     */
    public TestAuthenticator origin(String newOrigin) {
        this.origin = newOrigin;
        return this;
    }

    /**
     * 사용자 확인(지문·얼굴·PIN) 표시를 켜거나 끈다.
     */
    public TestAuthenticator userVerified(boolean verified) {
        this.userVerified = verified;
        return this;
    }

    /**
     * 사용자 존재(터치) 표시를 켜거나 끈다.
     */
    public TestAuthenticator userPresent(boolean present) {
        this.userPresent = present;
        return this;
    }

    /**
     * 인증기 데이터에 패스키의 RP ID 대신 이 값의 해시를 넣는다. {@code null}이면 원래대로 한다.
     */
    public TestAuthenticator rpIdOverride(@Nullable String rpId) {
        this.rpIdOverride = rpId;
        return this;
    }

    /**
     * 패스키의 개인 키 대신 이 키로 서명한다(틀린 서명). {@code null}이면 원래대로 한다.
     */
    public TestAuthenticator signWith(@Nullable KeyPair keyPair) {
        this.signingKeyOverride = keyPair;
        return this;
    }

    /**
     * 서명 응답에 패스키의 user handle 대신 이 값을 넣는다. {@code null}이면 원래대로 한다.
     */
    public TestAuthenticator userHandleOverride(byte @Nullable [] userHandle) {
        this.userHandleOverride = userHandle == null ? null : userHandle.clone();
        return this;
    }

    /**
     * {@code navigator.credentials.create()}에 해당한다. 새 패스키를 만들고 등록 응답을 돌려준다.
     *
     * @param optionsJson
     *            등록 옵션({@code PublicKeyCredentialCreationOptions}의 JSON)
     * @return {@code PublicKeyCredential.toJSON()}에 해당하는 JSON
     */
    public String create(String optionsJson) {
        JsonNode options = json.readTree(optionsJson);
        Passkey passkey = newPasskey(options.get("rp")
                .get("id")
                .asString(),
                decode(
                        options.get("user")
                                .get("id")
                                .asString()));
        passkeys.add(passkey);

        byte[] clientData = clientData("webauthn.create", options.get("challenge")
                .asString());
        ByteArrayOutputStream authenticatorData = new ByteArrayOutputStream();
        authenticatorData.writeBytes(sha256(rpIdBytes(passkey)));
        authenticatorData.write(flags() | FLAG_AT);
        authenticatorData.writeBytes(uint32(passkey.signCount));
        // AAGUID: 인증기 종류를 밝히지 않는다(모두 0).
        authenticatorData.writeBytes(new byte[16]);
        authenticatorData.write(passkey.credentialId.length >> 8);
        authenticatorData.write(passkey.credentialId.length & 0xff);
        authenticatorData.writeBytes(passkey.credentialId);
        authenticatorData.writeBytes(coseKey((ECPublicKey) passkey.keyPair.getPublic()));

        // attestationObject = {"fmt": "none", "attStmt": {}, "authData": bytes}
        ByteArrayOutputStream attestation = new ByteArrayOutputStream();
        attestation.write(0xA3);
        attestation.writeBytes(cborText("fmt"));
        attestation.writeBytes(cborText("none"));
        attestation.writeBytes(cborText("attStmt"));
        attestation.write(0xA0);
        attestation.writeBytes(cborText("authData"));
        attestation.writeBytes(cborBytes(authenticatorData.toByteArray()));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("attestationObject", encode(attestation.toByteArray()));
        response.put("clientDataJSON", encode(clientData));
        response.put("transports", List.of("internal"));
        return json.writeValueAsString(credential(passkey, response));
    }

    /**
     * {@code navigator.credentials.get()}에 해당한다. 가장 최근에 만든 패스키로 서명한다.
     *
     * @param optionsJson
     *            요청 옵션({@code PublicKeyCredentialRequestOptions}의 JSON)
     * @return {@code PublicKeyCredential.toJSON()}에 해당하는 JSON
     */
    public String get(String optionsJson) {
        return get(optionsJson, latest());
    }

    /**
     * 고른 패스키로 서명한다. 서명할 때마다 그 패스키의 서명 횟수가 1씩 오른다(동기화 패스키는 0으로 둔다).
     */
    public String get(String optionsJson, Passkey passkey) {
        JsonNode options = json.readTree(optionsJson);
        byte[] clientData = clientData("webauthn.get", options.get("challenge")
                .asString());
        if (!passkey.synced) {
            passkey.signCount++;
        }
        ByteArrayOutputStream authenticatorData = new ByteArrayOutputStream();
        authenticatorData.writeBytes(sha256(rpIdBytes(passkey)));
        authenticatorData.write(flags());
        authenticatorData.writeBytes(uint32(passkey.signCount));

        ByteArrayOutputStream signed = new ByteArrayOutputStream();
        signed.writeBytes(authenticatorData.toByteArray());
        signed.writeBytes(sha256(clientData));
        KeyPair signingKey = signingKeyOverride != null ? signingKeyOverride : passkey.keyPair;
        byte[] userHandle = userHandleOverride != null ? userHandleOverride : passkey.userHandle;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("authenticatorData", encode(authenticatorData.toByteArray()));
        response.put("clientDataJSON", encode(clientData));
        response.put("signature", encode(sign(signingKey, signed.toByteArray())));
        response.put("userHandle", encode(userHandle));
        return json.writeValueAsString(credential(passkey, response));
    }

    /**
     * 서버에 등록하지 않은 패스키를 인증기 안에만 만든다(등록되지 않은 키로 로그인을 시도하는 테스트).
     */
    public Passkey createLocalOnly(String rpId) {
        byte[] userHandle = new byte[32];
        random.nextBytes(userHandle);
        Passkey passkey = newPasskey(rpId, userHandle);
        passkeys.add(passkey);
        return passkey;
    }

    private Passkey newPasskey(String rpId, byte[] userHandle) {
        byte[] credentialId = new byte[32];
        random.nextBytes(credentialId);
        return new Passkey(credentialId, newKeyPair(), userHandle, rpId);
    }

    private static Map<String, Object> credential(Passkey passkey, Map<String, Object> response) {
        Map<String, Object> credential = new LinkedHashMap<>();
        credential.put("id", passkey.idBase64());
        credential.put("rawId", passkey.idBase64());
        credential.put("response", response);
        credential.put("type", "public-key");
        credential.put("clientExtensionResults", Map.of());
        credential.put("authenticatorAttachment", "platform");
        return credential;
    }

    private byte[] clientData(String type, String challenge) {
        Map<String, Object> clientData = new LinkedHashMap<>();
        clientData.put("type", type);
        clientData.put("challenge", challenge);
        clientData.put("origin", origin);
        clientData.put("crossOrigin", false);
        return json.writeValueAsBytes(clientData);
    }

    private byte[] rpIdBytes(Passkey passkey) {
        String rpId = rpIdOverride != null ? rpIdOverride : passkey.rpId;
        return rpId.getBytes(StandardCharsets.UTF_8);
    }

    private int flags() {
        int flags = 0;
        if (userPresent) {
            flags |= FLAG_UP;
        }
        if (userVerified) {
            flags |= FLAG_UV;
        }
        return flags;
    }

    /** COSE_Key (EC2, ES256, P-256): {1: 2, 3: -7, -1: 1, -2: x, -3: y}. */
    private static byte[] coseKey(ECPublicKey publicKey) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xA5);
        out.write(0x01);
        out.write(0x02);
        out.write(0x03);
        out.write(0x26);
        out.write(0x20);
        out.write(0x01);
        out.write(0x21);
        out.writeBytes(cborBytes(coordinate(publicKey.getW()
                .getAffineX())));
        out.write(0x22);
        out.writeBytes(cborBytes(coordinate(publicKey.getW()
                .getAffineY())));
        return out.toByteArray();
    }

    private static byte[] coordinate(BigInteger value) {
        byte[] raw = value.toByteArray();
        byte[] fixed = new byte[COORDINATE_BYTES];
        int length = Math.min(raw.length, COORDINATE_BYTES);
        System.arraycopy(raw, raw.length - length, fixed, COORDINATE_BYTES - length, length);
        return fixed;
    }

    private static byte[] cborText(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x60 | bytes.length);
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    private static byte[] cborBytes(byte[] bytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (bytes.length < 24) {
            out.write(0x40 | bytes.length);
        } else if (bytes.length < 256) {
            out.write(0x58);
            out.write(bytes.length);
        } else {
            out.write(0x59);
            out.write(bytes.length >> 8);
            out.write(bytes.length & 0xff);
        }
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    private static byte[] uint32(long value) {
        return new byte[]{(byte) (value >> 24), (byte) (value >> 16), (byte) (value >> 8), (byte) value};
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(input);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private static byte[] sign(KeyPair keyPair, byte[] data) {
        try {
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign(keyPair.getPrivate());
            signature.update(data);
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("서명할 수 없습니다", e);
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    private static byte[] decode(String value) {
        return Base64.getUrlDecoder()
                .decode(value);
    }

    /**
     * 인증기 안의 패스키 하나.
     */
    public static final class Passkey {

        private final byte[] credentialId;

        private final KeyPair keyPair;

        private final byte[] userHandle;

        private final String rpId;

        private long signCount;

        private boolean synced;

        private Passkey(byte[] credentialId, KeyPair keyPair, byte[] userHandle, String rpId) {
            this.credentialId = credentialId;
            this.keyPair = keyPair;
            this.userHandle = userHandle;
            this.rpId = rpId;
        }

        /**
         * credential id.
         */
        public byte[] credentialId() {
            return credentialId.clone();
        }

        /**
         * credential id의 base64url 표기.
         */
        public String idBase64() {
            return encode(credentialId);
        }

        /**
         * 지금까지의 서명 횟수.
         */
        public long signCount() {
            return signCount;
        }

        /**
         * 서명 횟수를 정한다. 저장된 값 이하로 돌리면 복제된 키처럼 보인다.
         */
        public void signCount(long newSignCount) {
            this.signCount = newSignCount;
        }

        /**
         * 동기화 패스키처럼 서명 횟수를 늘 0으로 둔다.
         */
        public void synced(boolean newSynced) {
            this.synced = newSynced;
        }
    }
}
