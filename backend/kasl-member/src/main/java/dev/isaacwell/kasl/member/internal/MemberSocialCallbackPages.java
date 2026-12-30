package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 소셜 제공자가 돌려보내는 화면({@code /member/social/callback/:provider})의 첫 HTML.
 *
 * <p>
 * 내용 없는 HTML 템플릿이다: 제목은 라우트의 것, 서버 본문과 초기 데이터는 없고 {@code noindex}다. 주소의 {@code code}·{@code state}는 화면이 읽어
 * {@code /api/member/auth/social/…/callback}으로 보낸다.
 *
 * <p>
 * 모듈이 내놓는 주소라 프론트의 라우트 목록에 없어도 앱이 시작한다({@link #routeRequired()}). 사이트가 등록한 {@code SocialLoginProvider}의 이름이 아니면 404다:
 * 소셜 로그인을 쓰지 않는 사이트에서는 이 주소가 통째로 없다.
 */
public class MemberSocialCallbackPages implements PublicPageProvider {

    /** 돌아오는 화면의 주소 패턴. 프론트의 {@code createMemberRoutes}가 같은 글자로 라우트를 둔다. */
    public static final String PATTERN = "/member/social/callback/:provider";

    private final MemberSocials socials;

    /**
     * @param socials
     *            등록된 제공자의 이름을 아는 서비스
     */
    public MemberSocialCallbackPages(MemberSocials socials) {
        this.socials = socials;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATTERN);
    }

    @Override
    public boolean routeRequired() {
        return false;
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        if (!socials.providers()
                .contains(request.param("provider"))) {
            return Optional.empty();
        }
        return Optional.of(new PublicPage(PageMeta.ofRoute()
                .withNoindex(), null, List.of(), Set.of()));
    }
}
