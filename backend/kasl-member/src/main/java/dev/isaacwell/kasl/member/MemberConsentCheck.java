package dev.isaacwell.kasl.member;

/**
 * 기능이 동의 항목을 근거로 처리하기 전에 회원의 동의를 확인하는 자리. 회원 모듈이 빈으로 내놓는다.
 *
 * <p>
 * 동의 항목({@link MemberConsentItem})의 문구가 바뀌면(버전을 올리면) 회원은 <b>바뀐 항목만</b> 새 버전에 다시 동의한다. 새 버전에 동의하지 않은 회원의 그 항목은 처리를 멈춘다:
 * 기능은 그 항목을 쓰기 전에 {@link #agreedToCurrent}를 보고, 그 항목 없이 할 수 없는 기능이면 {@link #requireCurrent}로 그 기능만 막는다. 로그인과 다른 기능은 막지
 * 않는다(선택 동의를 이유로 서비스를 거부할 수 없다, 개인정보 보호법 제22조 ⑤). 회원이 아무것도 하지 않은 것을 동의로 보지 않는다(시행령 제17조).
 */
public interface MemberConsentCheck {

    /**
     * 그 항목의 지금 버전에 동의한 상태인지. 이전 버전에만 동의했거나 철회했으면 거짓이다.
     *
     * @param memberId
     *            회원의 id
     * @param item
     *            항목의 이름
     */
    boolean agreedToCurrent(long memberId, String item);

    /**
     * 그 항목의 지금 버전에 동의하지 않았으면 403 {@code consent-required}로 그 기능만 막는다.
     *
     * @throws MemberConsentRequiredException
     *             지금 버전에 동의하지 않았을 때
     */
    default void requireCurrent(long memberId, String item) {
        if (!agreedToCurrent(memberId, item)) {
            throw new MemberConsentRequiredException(item);
        }
    }
}
