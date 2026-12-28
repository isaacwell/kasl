package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.auth.internal.PasskeyVerificationException;
import dev.isaacwell.kasl.auth.internal.PasskeyVerificationException.Reason;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier.Assertion;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier.AssertionResult;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier.PasskeyData;
import dev.isaacwell.kasl.core.ModuleApi;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * 패스키(WebAuthn)의 서버 쪽 일 가운데 계정과 무관한 부분: 옵션 만들기와 응답 검증.
 *
 * <p>
 * 관리자 인증이 쓰는 것과 같은 검증기(origin 정확 일치, RP ID, 사용자 확인 필수, 서명, 서명 횟수)를 선택 모듈도 쓸 수 있게 내놓은 것이다(회원의 선택 패스키). 계정 찾기, 잠금, 세션,
 * challenge 보관은 부르는 쪽이 맡는다: challenge는 한 번만 쓰고 용도와 대상 계정을 함께 적어 둔다.
 */
@ModuleApi
public final class PasskeyRelyingParty {

    /** 옵션을 내준 뒤 응답을 기다리는 시간. 브라우저에 알려 주는 제한 시간과 같다. */
    public static final Duration TIMEOUT = Duration.ofMinutes(5);

    private static final int CHALLENGE_BYTES = 32;

    private final PasskeyVerifier verifier;

    private final String rpId;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param verifier
     *            검증기
     * @param rpId
     *            RP ID(사이트의 등록 도메인)
     */
    public PasskeyRelyingParty(PasskeyVerifier verifier, String rpId) {
        this.verifier = verifier;
        this.rpId = rpId;
    }

    /**
     * 새 challenge(무작위 32바이트). 부르는 쪽이 서버에 보관하고 한 번만 쓴다.
     */
    public byte[] newChallenge() {
        byte[] challenge = new byte[CHALLENGE_BYTES];
        random.nextBytes(challenge);
        return challenge;
    }

    /**
     * 등록 옵션({@code navigator.credentials.create()}의 {@code publicKey}). 찾을 수 있는 패스키(resident key)와 사용자 확인을 요구한다.
     *
     * @param challenge
     *            {@link #newChallenge()}의 값
     * @param userHandle
     *            계정마다 고정된 무작위 값. 개인정보(이메일 등)를 넣지 않는다
     * @param userName
     *            인증기에 보이는 계정 이름
     * @param displayName
     *            인증기에 보이는 표시 이름
     * @param excludeCredentialIds
     *            이 계정에 이미 등록된 패스키(같은 인증기를 두 번 등록하지 않게)
     */
    public Map<String, Object> creationOptions(byte[] challenge, byte[] userHandle, String userName,
            String displayName, List<byte[]> excludeCredentialIds) {
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("rp", Map.of("id", rpId, "name", rpId));
        options.put("user", Map.of("id", encode(userHandle), "name", userName, "displayName", displayName));
        options.put("challenge", encode(challenge));
        options.put("pubKeyCredParams",
                List.of(Map.of("type", "public-key", "alg", -7), Map.of("type", "public-key", "alg", -257)));
        options.put("timeout", TIMEOUT.toMillis());
        options.put("excludeCredentials", descriptors(excludeCredentialIds));
        options.put("authenticatorSelection",
                Map.of("residentKey", "required", "requireResidentKey", true, "userVerification", "required"));
        options.put("attestation", "none");
        return options;
    }

    /**
     * 서명 요청 옵션({@code navigator.credentials.get()}의 {@code publicKey}).
     *
     * @param challenge
     *            {@link #newChallenge()}의 값
     * @param allowCredentialIds
     *            쓸 수 있는 패스키. 계정 이름 없이 시작하는 로그인은 빈 목록
     */
    public Map<String, Object> requestOptions(byte[] challenge, List<byte[]> allowCredentialIds) {
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("challenge", encode(challenge));
        options.put("timeout", TIMEOUT.toMillis());
        options.put("rpId", rpId);
        options.put("allowCredentials", descriptors(allowCredentialIds));
        options.put("userVerification", "required");
        return options;
    }

    /**
     * 등록 응답({@code PublicKeyCredential.toJSON()})을 검증한다.
     *
     * @return 저장할 패스키 값. 응답을 읽을 수 없거나 검증에 실패했으면 빈 값
     */
    public Optional<StoredPasskey> verifyRegistration(byte[] challenge, JsonNode credential) {
        byte[] attestationObject = decode(credential.path("response"), "attestationObject");
        byte[] clientDataJson = decode(credential.path("response"), "clientDataJSON");
        if (attestationObject == null || clientDataJson == null) {
            return Optional.empty();
        }
        try {
            PasskeyData data = verifier.verifyRegistration(challenge, attestationObject, clientDataJson);
            return Optional.of(new StoredPasskey(data.credentialId(), data.publicKey(), data.aaguid(), data.signCount(),
                    data.uvInitialized(), data.backupEligible(), data.backupState()));
        } catch (PasskeyVerificationException e) {
            return Optional.empty();
        }
    }

    /**
     * 서명 응답을 저장된 패스키로 검증한다.
     *
     * @param stored
     *            {@link #credentialId(JsonNode)}로 찾은 저장 값
     */
    public AssertionCheck verifyAssertion(byte[] challenge, StoredPasskey stored, JsonNode credential) {
        JsonNode response = credential.path("response");
        byte[] credentialId = decode(credential, "rawId");
        byte[] authenticatorData = decode(response, "authenticatorData");
        byte[] clientDataJson = decode(response, "clientDataJSON");
        byte[] signature = decode(response, "signature");
        if (credentialId == null || authenticatorData == null || clientDataJson == null || signature == null) {
            return AssertionCheck.failed("malformed", false);
        }
        PasskeyData data = new PasskeyData(stored.credentialId(), stored.publicKey(), stored.aaguid(),
                stored.signCount(), stored.uvInitialized(), stored.backupEligible(), stored.backupState());
        try {
            AssertionResult result = verifier.verifyAssertion(challenge, data, new Assertion(credentialId, decode(
                    response, "userHandle"), authenticatorData, clientDataJson, signature));
            return new AssertionCheck(true, null, false, result.signCount(), result.backupState());
        } catch (PasskeyVerificationException e) {
            return AssertionCheck.failed(e.reason()
                    .code(), e.reason() == Reason.SIGN_COUNT);
        }
    }

    /**
     * 응답이 가리키는 패스키의 id. 읽을 수 없으면 빈 값.
     */
    public static Optional<byte[]> credentialId(JsonNode credential) {
        return Optional.ofNullable(decode(credential, "rawId"));
    }

    /**
     * 서명 응답에 담긴 user handle. 없으면 빈 값.
     */
    public static Optional<byte[]> userHandle(JsonNode credential) {
        return Optional.ofNullable(decode(credential.path("response"), "userHandle"));
    }

    private static List<Map<String, Object>> descriptors(List<byte[]> credentialIds) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (byte[] credentialId : credentialIds) {
            result.add(Map.of("type", "public-key", "id", encode(credentialId)));
        }
        return result;
    }

    private static byte @Nullable [] decode(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isString()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder()
                    .decode(value.asString());
            return decoded.length == 0 ? null : decoded;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String encode(byte[] value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value);
    }

    /**
     * 저장하는 패스키 값. 관리자의 {@code admin_credential}과 같은 항목이다.
     */
    public static final class StoredPasskey {

        private final byte[] credentialId;

        private final byte[] publicKey;

        private final byte[] aaguid;

        private final long signCount;

        private final boolean uvInitialized;

        private final boolean backupEligible;

        private final boolean backupState;

        /**
         * @param credentialId
         *            credential id
         * @param publicKey
         *            COSE 공개 키(CBOR)
         * @param aaguid
         *            인증기 종류 표시
         * @param signCount
         *            서명 횟수
         * @param uvInitialized
         *            등록할 때 사용자 확인을 했는지
         * @param backupEligible
         *            동기화될 수 있는 패스키인지
         * @param backupState
         *            지금 동기화돼 있는지
         */
        public StoredPasskey(byte[] credentialId, byte[] publicKey, byte[] aaguid, long signCount,
                boolean uvInitialized, boolean backupEligible, boolean backupState) {
            this.credentialId = credentialId.clone();
            this.publicKey = publicKey.clone();
            this.aaguid = aaguid.clone();
            this.signCount = signCount;
            this.uvInitialized = uvInitialized;
            this.backupEligible = backupEligible;
            this.backupState = backupState;
        }

        /** credential id. */
        public byte[] credentialId() {
            return credentialId.clone();
        }

        /** COSE 공개 키(CBOR). */
        public byte[] publicKey() {
            return publicKey.clone();
        }

        /** 인증기 종류 표시. */
        public byte[] aaguid() {
            return aaguid.clone();
        }

        /** 서명 횟수. */
        public long signCount() {
            return signCount;
        }

        /** 등록할 때 사용자 확인을 했는지. */
        public boolean uvInitialized() {
            return uvInitialized;
        }

        /** 동기화될 수 있는 패스키인지. */
        public boolean backupEligible() {
            return backupEligible;
        }

        /** 지금 동기화돼 있는지. */
        public boolean backupState() {
            return backupState;
        }
    }

    /**
     * 서명 검증의 결과.
     *
     * @param verified
     *            검증을 통과했는지
     * @param failure
     *            실패 사유의 고정된 이름(감사 로그용). 통과했으면 {@code null}
     * @param signCountRegressed
     *            서명 횟수가 되감겼는지(복제 의심). 부르는 쪽이 그 패스키를 더 쓰지 못하게 한다
     * @param signCount
     *            갱신할 서명 횟수
     * @param backupState
     *            갱신할 동기화 상태
     */
    public record AssertionCheck(boolean verified, @Nullable String failure, boolean signCountRegressed,
            long signCount, boolean backupState) {

        static AssertionCheck failed(String failure, boolean signCountRegressed) {
            return new AssertionCheck(false, failure, signCountRegressed, 0, false);
        }
    }
}
