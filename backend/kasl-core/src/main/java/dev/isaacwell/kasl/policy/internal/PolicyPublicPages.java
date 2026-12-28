package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyView;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.Locale;
import org.springframework.context.MessageSource;

/**
 * 처리방침의 첫 HTML: {@code /privacy}(시행 중인 버전과 이전 버전의 목록), {@code /privacy/:version}(이전 버전과 예고 중인 버전),
 * {@code /privacy/:version/comparison}(그 버전과 직전 버전의 비교).
 *
 * <p>
 * 아직 시행한 처리방침이 없으면 {@code /privacy}는 404가 아니라 "준비 중"(색인 제외)이다.
 */
public class PolicyPublicPages extends VersionedPolicyPages {

    /** 처리방침의 주소. 공개 폼의 처리방침 링크와 같은 값이다. */
    public static final String PATH = "/privacy";

    private final PolicyDocuments documents;

    /**
     * @param documents
     *            문서 서비스
     * @param messages
     *            문구 사전
     */
    public PolicyPublicPages(PolicyDocuments documents, MessageSource messages) {
        super(documents, messages, PolicyKind.PRIVACY_POLICY, PATH, "kasl.policy.public.",
                PolicyPublicController.VERSIONS, documents::privacyPolicyVersion, documents::privacyPolicyComparison);
        this.documents = documents;
    }

    @Override
    PublicPage current(PublicPageRequest request) {
        Locale locale = request.locale();
        if (documents.current(PolicyKind.PRIVACY_POLICY)
                .isEmpty()) {
            // 아직 시행한 버전이 없으면 404가 아니라 "준비 중"을 보이고 색인하지 않는다: 모든 페이지의 푸터와 가입·문의·댓글 양식이
            // 이 주소로 링크한다(아동용 안내와 같은 방식). 공개 API는 그대로 404이고 화면이 그것을 "준비 중"으로 그린다.
            return preparing(locale);
        }
        PublicPolicyView view = documents.currentPrivacyPolicy(locale);
        return inForce(view, locale).withData(request.apiUrl(PolicyPublicController.CURRENT), view);
    }
}
