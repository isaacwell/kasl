package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.policy.PolicyViews;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.util.List;

/**
 * 규칙을 어긴 견본: KASL 모듈끼리만 쓰는 타입(@ModuleApi), 그 안의 중첩 타입, 그 표시가 붙은 애너테이션과 메서드를 쓴다. {@link PageResponse}는 사이트가 쓰는 타입이라 위반이
 * 아니다.
 */
public class UsesModuleApi {

    public String typeName(TypeNames names) {
        return names.name("member-post");
    }

    public List<Integer> versions(PolicyViews.PolicyDocumentSummary[] documents) {
        return List.of(documents[0].version());
    }

    public boolean asksConsent(DataSubjectKind kind) {
        return kind.consents()
                .isPresent();
    }

    @SuperAdminOnly
    public void superOnly() {
    }

    public PageResponse<String> page(PageResponse<String> page) {
        return page;
    }
}
