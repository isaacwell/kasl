package org.example.demo.seminar;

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
 * 세미나 참가 신청 화면의 첫 HTML: 폼 정의를 초기 데이터로 넘긴다. 문의하기 화면({@code ContactPublicPages})과 같은 방법이다.
 */
@Component
class SeminarPublicPages implements PublicPageProvider {

    /** 화면의 주소. */
    static final String PATH = "/seminar";

    private final FormSubmissions submissions;

    SeminarPublicPages(FormSubmissions submissions) {
        this.submissions = submissions;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        return Optional.of(PublicPage.dataOnly()
                .withData(request.apiUrl(PublicForm.publicApiPath(SeminarFeature.FORM)),
                        submissions.describe(SeminarFeature.FORM, request.locale())));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return List.of(SitemapEntry.of(PATH, null));
    }
}
