package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.IdentityVerifier;

/**
 * 만 14세 미만의 가입 ({@code kasl.member.under-14}).
 */
public enum Under14Policy {

    /** 가입할 수 없다(기본). */
    BLOCK,

    /**
     * 법정대리인의 동의를 받아 가입한다. 보호자가 가입 화면에서 그 자리에서 확인 문구를 체크하고 휴대폰 본인인증을 마친 뒤에야 아동의 계정을 만든다. 동의는 법정대리인의 휴대폰 본인인증으로 확인하므로
     * 사이트가 본인인증 업체 연동({@link IdentityVerifier} 빈)을 등록해야 한다. 등록하지 않은 사이트는 이 값이어도 만 14세 미만의 가입을 받지 않는다(가입 화면이 그 사실을 알린다).
     */
    GUARDIAN_CONSENT
}
