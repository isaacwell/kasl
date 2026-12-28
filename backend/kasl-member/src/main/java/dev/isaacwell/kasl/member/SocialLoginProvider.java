package dev.isaacwell.kasl.member;

import java.net.URI;
import java.util.Optional;

/**
 * 소셜 로그인 제공자(카카오, 네이버 등)의 연결 지점.
 *
 * <p>
 * 제공자마다 구현 하나를 빈으로 등록한다. 회원 모듈은 state 보관과 대조, 계정 연결, 세션 시작을 맡고, 구현은 제공자와의 통신(인가 주소 만들기, 코드를 식별자로 바꾸기)만 한다. 제공자에게는 식별자만
 * 요청한다(동의 항목을 늘리지 않는다).
 */
public interface SocialLoginProvider {

    /**
     * 제공자의 이름(주소의 {@code {provider}}). 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다(예: {@code kakao}).
     */
    String key();

    /**
     * 사용자를 보낼 제공자의 인가 주소.
     *
     * @param state
     *            회원 모듈이 만든 일회용 값. 그대로 싣는다
     * @param redirectUri
     *            제공자가 사용자를 돌려보낼 이 사이트의 주소
     */
    URI authorizationUri(String state, URI redirectUri);

    /**
     * 돌아온 인가 코드를 제공자에게 보내 사용자의 식별자로 바꾼다.
     *
     * @return 사용자. 코드가 틀렸거나 제공자가 거부했으면 빈 값
     */
    Optional<SocialIdentity> exchange(String code, URI redirectUri);
}
