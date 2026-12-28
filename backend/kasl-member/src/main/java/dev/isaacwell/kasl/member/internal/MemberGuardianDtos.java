package dev.isaacwell.kasl.member.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 만 14세 미만의 그 자리 보호자 동의 API의 요청과 응답.
 */
public final class MemberGuardianDtos {

    private MemberGuardianDtos() {
    }

    /**
     * 보호자 동의를 받는 까닭(로그인하지 않은 화면의 것).
     */
    public enum GuardianPurpose {

        /** 만 14세 미만 가입: 아동의 가입 정보를 받기 전에 동의를 받는다. */
        SIGNUP,

        /** "만 14세 미만 확인됨"으로 표시된 계정: 로그인한 뒤 동의 화면에서 동의를 받아 계정을 되살린다. */
        RESTORE
    }

    /**
     * 보호자의 휴대폰 본인인증을 시작하는 요청. 보호자가 화면의 확인 문구를 모두 직접 체크했을 때만 보낸다.
     *
     * @param purpose
     *            까닭
     * @param provider
     *            본인인증 업체의 이름
     * @param statementVersion
     *            보호자가 체크한 확인 문구의 버전. 지금 버전({@code signup-options}의 {@code guardianStatementVersion})과 같아야 한다
     */
    public record MemberGuardianStartRequest(@NotNull GuardianPurpose purpose,
            @NotBlank @Size(max = 30) String provider, @NotBlank @Size(max = 20) String statementVersion) {
    }

    /**
     * 보호자의 본인인증 결과. 업체가 돌려준 값을 풀지 않고 그대로 보낸다.
     *
     * @param purpose
     *            까닭(시작한 요청의 것과 같아야 한다)
     * @param provider
     *            본인인증 업체의 이름
     * @param response
     *            업체가 돌려준 값(이름 → 값)
     */
    public record MemberGuardianVerifyRequest(@NotNull GuardianPurpose purpose,
            @NotBlank @Size(max = 30) String provider,
            @NotNull @Size(max = 20) Map<@Size(max = 100) String, @Size(max = 8000) String> response) {

        /**
         * 업체의 값이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberGuardianVerifyRequest[purpose=" + purpose + ", provider=" + provider + ", response=****]";
        }
    }

    /**
     * 보호자 동의의 결과.
     *
     * @param purpose
     *            까닭
     * @param validUntil
     *            가입({@code SIGNUP})이면 이 브라우저에서 아동의 가입을 마쳐야 하는 기한. 아니면 {@code null}
     * @param status
     *            되살리기({@code RESTORE})면 계정의 새 상태({@code ACTIVE}). 아니면 {@code null}
     */
    public record MemberGuardianResult(GuardianPurpose purpose, @Nullable Instant validUntil,
            @Nullable MemberStatus status) {
    }

    /**
     * 만 14세가 되기 전의 아동 회원이 선택 항목에 동의할 때 보호자의 본인인증을 시작하는 요청.
     *
     * @param item
     *            동의할 선택 항목의 이름
     * @param provider
     *            본인인증 업체의 이름
     * @param statementVersion
     *            보호자가 체크한 확인 문구의 버전
     */
    public record MemberGuardianItemStartRequest(@NotBlank @Size(max = 100) String item,
            @NotBlank @Size(max = 30) String provider, @NotBlank @Size(max = 20) String statementVersion) {
    }

    /**
     * 내 정보의 "아동 가입" 표시. 아동으로 가입했거나 "만 14세 미만 확인됨" 뒤 보호자가 동의한 계정에만 있다.
     *
     * @param consentedAt
     *            보호자가 동의한 시각
     * @param turned14At
     *            본인이 "만 14세가 되었습니다"로 바꾼 시각. 바꾸기 전이면 {@code null}이고, 그동안 선택 항목의 동의는 보호자가 함께 한다
     */
    public record MemberChildState(Instant consentedAt, @Nullable Instant turned14At) {
    }

    /**
     * 관리자 화면의 법정대리인 동의 단계.
     */
    public enum GuardianConsentStage {

        /** "만 14세 미만 확인됨"으로 표시되어 보호자 동의를 기다린다. 기한이 지나면 파기한다. */
        REQUIRED,

        /** 보호자가 동의했다("아동 가입"). */
        CONSENTED
    }

    /**
     * 관리자 화면의 법정대리인 동의 상태. 보호자의 DI는 내보내지 않는다.
     *
     * @param stage
     *            단계
     * @param requestedAt
     *            표시한 시각(동의를 기다리면) 또는 행을 만든 시각
     * @param expiresAt
     *            동의를 기다리면 그 기한(지나면 파기), 동의했으면 {@code null}
     * @param consentedAt
     *            동의한 시각. 기다리는 중이면 {@code null}
     * @param provider
     *            동의를 확인한 본인인증 업체. 기다리는 중이면 {@code null}
     * @param basis
     *            동의한 때({@code signup} 가입 때, {@code restore} "만 14세 미만 확인됨" 뒤). 기다리는 중이면 {@code null}
     * @param statementVersion
     *            보호자가 체크한 확인 문구의 버전. 기다리는 중이면 {@code null}
     * @param turned14At
     *            본인이 "만 14세가 되었습니다"로 바꾼 시각
     */
    public record MemberGuardianState(GuardianConsentStage stage, Instant requestedAt, @Nullable Instant expiresAt,
            @Nullable Instant consentedAt, @Nullable String provider, @Nullable String basis,
            @Nullable String statementVersion, @Nullable Instant turned14At) {
    }
}
