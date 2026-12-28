package dev.isaacwell.kasl.auth.internal;

import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.credential.CredentialRecord;
import com.webauthn4j.credential.CredentialRecordImpl;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticationRequest;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.RegistrationRequest;
import com.webauthn4j.data.attestation.AttestationObject;
import com.webauthn4j.data.attestation.authenticator.AAGUID;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.AuthenticatorData;
import com.webauthn4j.data.attestation.authenticator.COSEKey;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.data.extension.authenticator.AuthenticationExtensionAuthenticatorOutput;
import com.webauthn4j.data.extension.authenticator.RegistrationExtensionAuthenticatorOutput;
import com.webauthn4j.server.ServerProperty;
import com.webauthn4j.verifier.exception.BadChallengeException;
import com.webauthn4j.verifier.exception.BadOriginException;
import com.webauthn4j.verifier.exception.BadRpIdException;
import com.webauthn4j.verifier.exception.BadSignatureException;
import com.webauthn4j.verifier.exception.MaliciousCounterValueException;
import com.webauthn4j.verifier.exception.MissingChallengeException;
import com.webauthn4j.verifier.exception.UserNotVerifiedException;
import dev.isaacwell.kasl.auth.internal.PasskeyVerificationException.Reason;
import java.nio.ByteBuffer;
import java.util.List;
import tools.jackson.dataformat.cbor.CBORMapper;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * WebAuthn4J를 직접 불러 패스키 응답을 검증한다.
 *
 * <p>
 * 기기 인증서(attestation)는 검증하지 않는다(동기화 패스키와 보안 키를 모두 받는다). origin은 설정한 주소와 정확히 같아야 하고 사용자 확인(UV)과 사용자 존재(UP) 표시가 꼭 있어야 한다.
 * 서명 횟수가 저장된 값 이하로 되감기면 거부한다(둘 다 0이면 동기화 패스키라 통과).
 */
public final class WebAuthn4jPasskeyVerifier implements PasskeyVerifier {

    private static final List<PublicKeyCredentialParameters> ALGORITHMS = List.of(
            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256),
            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.RS256));

    private static final int AAGUID_BYTES = 16;

    private final WebAuthnManager manager = WebAuthnManager.createNonStrictWebAuthnManager();

    private final CBORMapper cbor = new ObjectConverter().getCborMapper();

    private final String rpId;

    private final Set<Origin> origins;

    /**
     * @param rpId
     *            RP ID
     * @param origins
     *            허용하는 origin(정확히 일치해야 한다)
     */
    public WebAuthn4jPasskeyVerifier(String rpId, Set<String> origins) {
        this.rpId = rpId;
        this.origins = origins.stream()
                .map(Origin::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public PasskeyData verifyRegistration(byte[] challenge, byte[] attestationObject, byte[] clientDataJson) {
        try {
            RegistrationRequest request = new RegistrationRequest(attestationObject, clientDataJson);
            // 뒤의 두 값: 사용자 확인(UV) 필수, 사용자 존재(UP) 필수.
            RegistrationParameters parameters = new RegistrationParameters(serverProperty(challenge), ALGORITHMS, true,
                    true);
            RegistrationData data = manager.verify(request, parameters);
            AttestationObject attestation = data.getAttestationObject();
            if (attestation == null) {
                throw new PasskeyVerificationException(Reason.MALFORMED);
            }
            AuthenticatorData<RegistrationExtensionAuthenticatorOutput> authenticatorData = attestation
                    .getAuthenticatorData();
            AttestedCredentialData attested = authenticatorData.getAttestedCredentialData();
            if (attested == null) {
                throw new PasskeyVerificationException(Reason.MALFORMED);
            }
            // 인증기 종류 표시(16바이트). 표시하지 않는 인증기는 모두 0이다.
            UUID aaguidValue = attested.getAaguid()
                    .getValue();
            byte[] aaguid = aaguidValue == null
                    ? new byte[AAGUID_BYTES]
                    : ByteBuffer.allocate(AAGUID_BYTES)
                            .putLong(aaguidValue.getMostSignificantBits())
                            .putLong(aaguidValue.getLeastSignificantBits())
                            .array();
            return new PasskeyData(attested.getCredentialId(), cbor.writeValueAsBytes(attested.getCOSEKey()), aaguid,
                    authenticatorData.getSignCount(), authenticatorData.isFlagUV(), authenticatorData.isFlagBE(),
                    authenticatorData.isFlagBS());
        } catch (PasskeyVerificationException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new PasskeyVerificationException(reasonOf(e), e);
        }
    }

    @Override
    public AssertionResult verifyAssertion(byte[] challenge, PasskeyData stored, Assertion assertion) {
        try {
            AuthenticationRequest request = new AuthenticationRequest(assertion.credentialId(), assertion.userHandle(),
                    assertion.authenticatorData(), assertion.clientDataJson(), assertion.signature());
            // 뒤의 값들: 허용 키 목록(없음: 키는 부르는 쪽이 이미 골랐다), 사용자 확인(UV) 필수, 사용자 존재(UP) 필수.
            AuthenticationParameters parameters = new AuthenticationParameters(serverProperty(challenge),
                    toRecord(stored), null, true, true);
            AuthenticationData data = manager.verify(request, parameters);
            AuthenticatorData<AuthenticationExtensionAuthenticatorOutput> authenticatorData = data
                    .getAuthenticatorData();
            if (authenticatorData == null) {
                throw new PasskeyVerificationException(Reason.MALFORMED);
            }
            return new AssertionResult(authenticatorData.getSignCount(), authenticatorData.isFlagBS());
        } catch (PasskeyVerificationException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new PasskeyVerificationException(reasonOf(e), e);
        }
    }

    /** 저장된 COSE 공개 키와 서명 횟수만으로 검증용 레코드를 만든다. */
    private CredentialRecord toRecord(PasskeyData stored) {
        COSEKey coseKey = cbor.readValue(stored.publicKey(), COSEKey.class);
        AttestedCredentialData attested = new AttestedCredentialData(new AAGUID(stored.aaguid()),
                stored.credentialId(), coseKey);
        return new CredentialRecordImpl(new NoneAttestationStatement(), stored.uvInitialized(),
                stored.backupEligible(), stored.backupState(), stored.signCount(), attested, null, null, null, null);
    }

    private ServerProperty serverProperty(byte[] challenge) {
        return ServerProperty.builder()
                .origins(origins)
                .rpId(rpId)
                .challenge(new DefaultChallenge(challenge))
                .build();
    }

    private static Reason reasonOf(RuntimeException e) {
        if (e instanceof BadOriginException) {
            return Reason.ORIGIN;
        }
        if (e instanceof BadRpIdException) {
            return Reason.RP_ID;
        }
        if (e instanceof UserNotVerifiedException) {
            return Reason.USER_VERIFICATION;
        }
        if (e instanceof BadSignatureException) {
            return Reason.SIGNATURE;
        }
        if (e instanceof MaliciousCounterValueException) {
            return Reason.SIGN_COUNT;
        }
        if (e instanceof BadChallengeException || e instanceof MissingChallengeException) {
            return Reason.CHALLENGE;
        }
        return Reason.OTHER;
    }
}
