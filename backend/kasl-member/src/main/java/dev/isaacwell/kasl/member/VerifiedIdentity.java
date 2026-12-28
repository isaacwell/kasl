package dev.isaacwell.kasl.member;

import org.jspecify.annotations.Nullable;

/**
 * 본인인증 업체가 돌려준 결과를 서버에서 복호화·검증한 값.
 *
 * <p>
 * 회원 모듈은 이 가운데 사이트가 설정에서 고른 항목만 보관한다. DI는 원문이 아니라 HMAC 값으로 둔다. 생년월일과 주민등록번호는 이 형식에 자리가 없다(제24조의2): 성인 여부는 업체 연동이 판정해
 * 참·거짓으로만 넘긴다(어느 법의 기준으로 성인을 가르는지는 사이트의 요구에 달려 있어 회원 모듈이 계산하지 않는다).
 *
 * @param di
 *            중복가입확인정보(사이트마다 다른 값)
 * @param ci
 *            연계정보(모든 서비스에서 같은 값). 업체가 주지 않았으면 {@code null}. 회원 모듈은 아직 보관하지 않는다
 * @param name
 *            성명. 업체가 주지 않았으면 {@code null}
 * @param adult
 *            성인인지. 업체 연동이 판정하지 않았으면 {@code null}
 */
public record VerifiedIdentity(String di, @Nullable String ci, @Nullable String name, @Nullable Boolean adult) {

    /**
     * 값이 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "VerifiedIdentity[****]";
    }
}
