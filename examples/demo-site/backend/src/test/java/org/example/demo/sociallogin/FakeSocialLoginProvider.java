package org.example.demo.sociallogin;

import dev.isaacwell.kasl.member.SocialIdentity;
import dev.isaacwell.kasl.member.SocialLoginProvider;
import java.net.URI;
import java.util.Optional;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 테스트용 소셜 로그인 제공자. 업체의 서버와 통신하지 않는다: 인가 코드 {@code code-<식별자>}를 그 식별자로 바꿔 준다.
 *
 * <p>
 * <b>테스트 소스에만 둔다.</b> 인가 코드를 아는 것만으로 그 계정으로 로그인되므로, 설정으로 켜고 끄게 해 운영 코드에 두면 설정 하나로 누구나 남의 계정에 로그인할 수 있게 된다. 테스트 소스에 있으면
 * 배포하는 앱에 들어가지 않는다.
 */
public final class FakeSocialLoginProvider implements SocialLoginProvider {

    /** 제공자의 이름. 주소({@code /member/social/callback/fake-social})와 회원의 연결 기록에 들어간다. */
    public static final String KEY = "fake-social";

    private static final String CODE_PREFIX = "code-";

    /** 업체가 그 식별자의 사용자에게 내준 것으로 치는 인가 코드. */
    static String codeOf(String userId) {
        return CODE_PREFIX + userId;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public URI authorizationUri(String state, URI redirectUri) {
        return UriComponentsBuilder.fromUriString("https://social.example.net/authorize")
                .queryParam("state", "{state}")
                .queryParam("redirect_uri", "{redirectUri}")
                .encode()
                .buildAndExpand(state, redirectUri)
                .toUri();
    }

    /** 실제 구현은 여기서 업체의 토큰 API를 부르고, 응답에서 사용자 식별자만 꺼낸다. */
    @Override
    public Optional<SocialIdentity> exchange(String code, URI redirectUri) {
        return code.startsWith(CODE_PREFIX)
                ? Optional.of(new SocialIdentity(code.substring(CODE_PREFIX.length())))
                : Optional.empty();
    }
}
