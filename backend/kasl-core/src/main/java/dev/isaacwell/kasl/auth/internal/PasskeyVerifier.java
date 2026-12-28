package dev.isaacwell.kasl.auth.internal;

import org.jspecify.annotations.Nullable;

/**
 * 패스키 응답의 검증.
 *
 * <p>
 * 검증 라이브러리(WebAuthn4J)를 이 인터페이스 뒤에 둔다. 계정, 잠금, 세션, challenge 보관은 부르는 쪽이 맡고, 여기서는 "이 응답이 이 challenge와 이 공개 키에 맞는가"만 본다:
 * origin 정확 일치, RP ID, 사용자 확인(UV) 표시, 서명, 서명 횟수.
 */
public interface PasskeyVerifier {

    /**
     * 등록 응답을 검증한다.
     *
     * @param challenge
     *            서버가 내준 challenge
     * @param attestationObject
     *            인증기의 등록 응답
     * @param clientDataJson
     *            브라우저가 만든 클라이언트 데이터
     * @return 저장할 패스키 값
     * @throws PasskeyVerificationException
     *             검증에 실패했을 때
     */
    PasskeyData verifyRegistration(byte[] challenge, byte[] attestationObject, byte[] clientDataJson);

    /**
     * 서명 응답을 검증한다.
     *
     * @param challenge
     *            서버가 내준 challenge
     * @param stored
     *            저장된 패스키 값
     * @param assertion
     *            인증기의 서명 응답
     * @return 갱신할 값
     * @throws PasskeyVerificationException
     *             검증에 실패했을 때
     */
    AssertionResult verifyAssertion(byte[] challenge, PasskeyData stored, Assertion assertion);

    /**
     * 저장하는 패스키 값({@code admin_credential}의 검증용 열).
     */
    final class PasskeyData {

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
        public PasskeyData(byte[] credentialId, byte[] publicKey, byte[] aaguid, long signCount, boolean uvInitialized,
                boolean backupEligible, boolean backupState) {
            this.credentialId = credentialId.clone();
            this.publicKey = publicKey.clone();
            this.aaguid = aaguid.clone();
            this.signCount = signCount;
            this.uvInitialized = uvInitialized;
            this.backupEligible = backupEligible;
            this.backupState = backupState;
        }

        public byte[] credentialId() {
            return credentialId.clone();
        }

        public byte[] publicKey() {
            return publicKey.clone();
        }

        public byte[] aaguid() {
            return aaguid.clone();
        }

        public long signCount() {
            return signCount;
        }

        public boolean uvInitialized() {
            return uvInitialized;
        }

        public boolean backupEligible() {
            return backupEligible;
        }

        public boolean backupState() {
            return backupState;
        }
    }

    /**
     * 인증기의 서명 응답.
     */
    final class Assertion {

        private final byte[] credentialId;

        private final byte @Nullable [] userHandle;

        private final byte[] authenticatorData;

        private final byte[] clientDataJson;

        private final byte[] signature;

        /**
         * @param credentialId
         *            credential id
         * @param userHandle
         *            응답에 담긴 user handle. 없으면 {@code null}
         * @param authenticatorData
         *            인증기 데이터
         * @param clientDataJson
         *            브라우저가 만든 클라이언트 데이터
         * @param signature
         *            서명
         */
        public Assertion(byte[] credentialId, byte @Nullable [] userHandle, byte[] authenticatorData,
                byte[] clientDataJson, byte[] signature) {
            this.credentialId = credentialId.clone();
            this.userHandle = userHandle == null ? null : userHandle.clone();
            this.authenticatorData = authenticatorData.clone();
            this.clientDataJson = clientDataJson.clone();
            this.signature = signature.clone();
        }

        public byte[] credentialId() {
            return credentialId.clone();
        }

        public byte @Nullable [] userHandle() {
            return userHandle == null ? null : userHandle.clone();
        }

        public byte[] authenticatorData() {
            return authenticatorData.clone();
        }

        public byte[] clientDataJson() {
            return clientDataJson.clone();
        }

        public byte[] signature() {
            return signature.clone();
        }
    }

    /**
     * 서명 검증 뒤 갱신할 값.
     *
     * @param signCount
     *            새 서명 횟수
     * @param backupState
     *            지금 동기화돼 있는지
     */
    record AssertionResult(long signCount, boolean backupState) {
    }
}
