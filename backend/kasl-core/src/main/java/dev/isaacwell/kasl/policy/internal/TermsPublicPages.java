package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicTermsView;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.Locale;
import org.springframework.context.MessageSource;

/**
 * 이용약관의 첫 HTML: {@code /terms}(시행 중인 버전과 이전 버전의 목록), {@code /terms/:version}(이전 버전과 예고 중인 버전),
 * {@code /terms/:version/comparison}(그 버전과 직전 버전의 비교).
 *
 * <p>
 * 회원 모듈이나 신고 대상이 있지만 아직 시행한 버전이 없으면 {@code /terms}는 "준비 중"(색인 제외)이고, 둘 다 없는 사이트는 404다(서비스가 {@code NotFoundException}을
 * 던진다). 라우트는 신고 모듈의 프론트가 더하므로 신고 모듈이 없는 사이트의 빌드에는 이 주소가 없다.
 */
public class TermsPublicPages extends VersionedPolicyPages {

    /** 이용약관의 주소. 신고 모듈의 프론트가 푸터에서 이 주소로 링크한다. */
    public static final String PATH = "/terms";

    private final PolicyDocuments documents;

    /**
     * @param documents
     *            문서 서비스
     * @param messages
     *            문구 사전
     */
    public TermsPublicPages(PolicyDocuments documents, MessageSource messages) {
        super(documents, messages, PolicyKind.TERMS, PATH, "kasl.terms.public.",
                PolicyPublicController.TERMS_VERSIONS, documents::termsVersion, documents::termsComparison);
        this.documents = documents;
    }

    @Override
    PublicPage current(PublicPageRequest request) {
        Locale locale = request.locale();
        PublicTermsView view = documents.currentTerms(locale);
        PublicPolicyView current = view.current();
        PublicPage page = current == null ? preparing(locale) : inForce(current, locale);
        return page.withData(request.apiUrl(PolicyPublicController.TERMS), view);
    }

    /** 시행일 옆에 버전 번호를 적는다(화면과 같다): 회원이 내 정보의 "버전 N에 동의했습니다"와 맞춰 본다. */
    @Override
    RenderedHtml inForceHtml(PublicPolicyView view, Locale locale) {
        return PolicyContents.withLeadingText(text("version", locale, view.version()), view.renderedHtml());
    }
}
