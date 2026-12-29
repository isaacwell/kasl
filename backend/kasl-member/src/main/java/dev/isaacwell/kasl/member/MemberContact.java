package dev.isaacwell.kasl.member;

import java.util.Locale;

/**
 * 회원에게 메일을 보낼 때 쓰는 주소와 언어({@link MemberLookup#contact}). {@code MailComposer.compose}에 그대로 넘긴다.
 *
 * <p>
 * 개인정보이므로 보낼 때마다 새로 조회하고 사이트의 테이블, 로그, 감사 기록에 남기지 않는다. 누구에게 보냈는지 적어야 하면 {@link MemberFeature#subjectRef}를 쓴다. API의 응답에도
 * 담지 않는다.
 *
 * @param email
 *            계정의 이메일 주소. 가입하거나 바꿀 때 인증 코드로 확인한 주소다
 * @param locale
 *            회원이 고른 언어. 그 언어를 사이트가 더 제공하지 않으면 기본 언어다
 */
public record MemberContact(String email, Locale locale) {

    /**
     * 이메일이 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "MemberContact[locale=" + locale.toLanguageTag() + "]";
    }
}
