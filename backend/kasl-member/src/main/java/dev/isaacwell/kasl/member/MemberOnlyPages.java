package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 회원만 보는 화면의 첫 HTML 제공자 ({@code docs/recipes/modules.md} "회원만 보는 콘텐츠").
 *
 * <p>
 * 첫 HTML은 로그인 여부와 관계없이 같은 내용이고 쿠키를 보지 않는다. 그래서 회원 공개 화면의 첫 HTML에는 <b>글의 내용을 하나도 넣지 않는다</b>: 제목은 라우트의 제목만, 서버 본문과 초기
 * 데이터는 없고, {@code noindex}다. sitemap에도 넣지 않는다. 화면은 뜬 뒤에 {@code /api/member/**}의 API로 내용을 받고, 그 API가 401이면 로그인
 * 화면({@link MemberFeature#LOGIN_PAGE})으로 보낸다.
 *
 * <pre>
 * &#64;Bean
 * PublicPageProvider memberPostPages() {
 *     return MemberOnlyPages.of("/member-posts", "/member-posts/:id");
 * }
 * </pre>
 */
public final class MemberOnlyPages implements PublicPageProvider {

    private final List<String> patterns;

    private final boolean routeRequired;

    private MemberOnlyPages(List<String> patterns, boolean routeRequired) {
        if (patterns.isEmpty()) {
            throw new IllegalArgumentException("회원 공개 화면의 주소 패턴이 하나 이상 있어야 합니다");
        }
        this.patterns = List.copyOf(patterns);
        this.routeRequired = routeRequired;
    }

    /**
     * 그 주소들을 회원 공개 화면으로 등록한다.
     *
     * @param patterns
     *            프론트 라우트의 {@code path}와 같은 글자(예: {@code /member-posts/:id})
     */
    public static MemberOnlyPages of(String... patterns) {
        return new MemberOnlyPages(List.of(patterns), true);
    }

    /**
     * 프론트의 라우트 목록에 이 주소가 없어도 앱이 시작하게 한다(그때 이 주소는 404다). 선택 모듈이 내놓는 주소나, 화면이 아직 없는 견본에 쓴다.
     */
    public MemberOnlyPages optional() {
        return new MemberOnlyPages(patterns, false);
    }

    @Override
    public List<String> patterns() {
        return patterns;
    }

    @Override
    public boolean routeRequired() {
        return routeRequired;
    }

    /**
     * 내용 없는 HTML 템플릿. 글이 있는지 없는지도 여기서는 답하지 않는다(없는 글의 주소도 같은 HTML 템플릿이다): 비회원이 주소로 글의 존재를 알아내지 못하게 한다.
     */
    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        return Optional.of(new PublicPage(PageMeta.ofRoute()
                .withNoindex(), null, List.of(), Set.of()));
    }
}
