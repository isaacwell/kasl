package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyViews.PublicChildPrivacyCurrent;
import dev.isaacwell.kasl.policy.PolicyViews.PublicChildPrivacyView;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.context.MessageSource;

/**
 * 아동용 개인정보 안내의 첫 HTML: {@code /privacy/children}.
 *
 * <p>
 * 시행 중인 버전이 있으면 그 본문을 보인다. 만 14세 미만 가입을 켰지만 아직 시행한 버전이 없으면 "준비 중"과 처리방침으로 가는 링크를 보이고 색인하지 않는다(회원 화면의 안내 링크가 404로 가지
 * 않게). 켜지 않은 사이트는 404다(서비스가 {@code NotFoundException}을 던진다). 처리방침({@link PolicyPublicPages})과 따로 둔 제공자라, 프론트의 라우트 목록에 이
 * 주소가 없어도 앱이 시작한다({@link #routeRequired()}): 그때 이 주소는 404이고 sitemap에도 없다.
 */
public class ChildPrivacyPublicPages implements PublicPageProvider {

    /** 아동용 개인정보 안내의 주소. 처리방침의 14세 미만 항목과 회원 화면의 안내가 이 주소로 링크한다. */
    public static final String PATH = PolicyPublicPages.PATH + "/children";

    private final PolicyDocuments documents;

    private final MessageSource messages;

    /**
     * @param documents
     *            문서 서비스
     * @param messages
     *            문구 사전
     */
    public ChildPrivacyPublicPages(PolicyDocuments documents, MessageSource messages) {
        this.documents = documents;
        this.messages = messages;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public boolean routeRequired() {
        return false;
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        Locale locale = request.locale();
        String title = text("kasl.policy.public.child-title", locale);
        PublicChildPrivacyView view = documents.currentChildPrivacy(locale);
        PublicChildPrivacyCurrent current = view.current();
        if (current == null) {
            // 준비 중: 같은 빈 화면이 색인되지 않게 한다.
            PageBody body = PageBody.titled(title)
                    .withText(text("kasl.policy.public.child-preparing", locale))
                    .withLink(PolicyPublicPages.PATH, text("kasl.policy.public.title", locale));
            return Optional.of(PublicPage.of(PageMeta.titled(title)
                    .withNoindex(), body)
                    .withData(request.apiUrl(PolicyPublicController.CHILD), view));
        }
        PageBody body = PageBody.titled(title)
                .withDate(current.effectiveFrom())
                .withHtml(current.renderedHtml())
                .withLink(PolicyPublicPages.PATH, text("kasl.policy.public.title", locale));
        return Optional.of(PublicPage.of(PageMeta.titled(title), body)
                .withData(request.apiUrl(PolicyPublicController.CHILD), view));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return documents.current(PolicyKind.CHILD_PRIVACY)
                .map(current -> List.of(SitemapEntry.of(PATH, current.effectiveFrom())))
                .orElse(List.of());
    }

    private String text(String key, Locale locale) {
        return messages.getMessage(key, null, locale);
    }
}
