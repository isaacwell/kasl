package dev.isaacwell.kasl.member;

/**
 * 소셜 로그인 제공자가 확인해 준 사용자.
 *
 * <p>
 * 식별자만 받는다. 이메일은 받더라도 계정을 잇는 데 쓰지 않으므로 이 형식에 두지 않는다.
 *
 * @param providerUserId
 *            제공자가 준 사용자 식별자
 */
public record SocialIdentity(String providerUserId) {

    /**
     * 식별자가 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "SocialIdentity[****]";
    }
}
