package org.example.demo.contact;

import dev.isaacwell.kasl.forms.FormSubmissions;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 문의하기 화면의 첫 HTML: 안내 글은 프리렌더한 파일 그대로 두고, 폼 정의를 초기 데이터로 넘긴다(화면이 폼 정의를 다시 부르지 않는다).
 *
 * <p>
 * 초기 데이터의 주소는 화면이 부르는 공개 API 주소({@code /api/public/forms/contact})와 같고, 값은 그 API와 같은 서비스
 * 메소드({@code FormSubmissions.describe})에서 얻는다. 프론트의 가짜 서버({@code frontend/e2e/fake-providers.ts}의 {@code contact})가 같은
 * 모양을 흉내 낸다.
 */
@Component
class ContactPublicPages implements PublicPageProvider {

    /** 화면의 주소. */
    static final String PATH = "/contact";

    private final FormSubmissions submissions;

    ContactPublicPages(FormSubmissions submissions) {
        this.submissions = submissions;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        return Optional.of(PublicPage.dataOnly()
                .withData(request.apiUrl(PublicForm.publicApiPath(ContactFeature.FORM)),
                        submissions.describe(ContactFeature.FORM, request.locale())));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return List.of(SitemapEntry.of(PATH, null));
    }
}
