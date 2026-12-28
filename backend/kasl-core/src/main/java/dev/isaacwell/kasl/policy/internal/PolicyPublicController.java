package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyViews.PublicChildPrivacyView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyComparisonView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyVersionView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicTermsView;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 처리방침, 아동용 개인정보 안내, 이용약관의 방문자용 API. 내부 관리계획은 공개하지 않는다.
 */
@RestController
public class PolicyPublicController {

    /** 시행 중인 처리방침의 주소. */
    public static final String CURRENT = "/api/public/privacy-policy";

    /** 버전 하나의 주소(앞부분). 뒤에 버전 번호가 붙는다. */
    public static final String VERSIONS = CURRENT + "/versions";

    /** 시행 중인 아동용 개인정보 안내의 주소. */
    public static final String CHILD = "/api/public/child-privacy";

    /** 시행 중인 이용약관의 주소. */
    public static final String TERMS = "/api/public/terms";

    /** 이용약관의 버전 하나의 주소(앞부분). 뒤에 버전 번호가 붙는다. */
    public static final String TERMS_VERSIONS = TERMS + "/versions";

    /** 버전 하나의 주소 뒤에 붙는, 직전 버전과의 비교. */
    public static final String COMPARISON = "/comparison";

    private final PolicyDocuments documents;

    /**
     * @param documents
     *            문서 서비스
     */
    public PolicyPublicController(PolicyDocuments documents) {
        this.documents = documents;
    }

    /** 시행 중인 처리방침, 이전 버전의 목록(적용 기간), 예고 중인 다음 버전. 시행 중인 처리방침이 없으면 404다. */
    @GetMapping(CURRENT)
    PublicPolicyView current(Locale locale) {
        return documents.currentPrivacyPolicy(locale);
    }

    /**
     * 시행 중인 아동용 개인정보 안내. 만 14세 미만 가입을 켰지만 아직 시행한 버전이 없으면 {@code current: null}이고, 켜지 않은 사이트(시행한 버전도 없음)는 404다.
     */
    @GetMapping(CHILD)
    PublicChildPrivacyView child(Locale locale) {
        return documents.currentChildPrivacy(locale);
    }

    /** 이전 버전이나 예고 중인 버전. 초안과 없는 버전은 404다. */
    @GetMapping(VERSIONS + "/{version}")
    PublicPolicyVersionView version(@PathVariable int version, Locale locale) {
        return documents.privacyPolicyVersion(version, locale);
    }

    /** 처리방침의 버전 하나와 직전 버전(변경 전후 비교). 초안과 없는 버전, 앞선 버전이 없는 첫 버전은 404다. */
    @GetMapping(VERSIONS + "/{version}" + COMPARISON)
    PublicPolicyComparisonView comparison(@PathVariable int version, Locale locale) {
        return documents.privacyPolicyComparison(version, locale);
    }

    /**
     * 시행 중인 이용약관, 이전 버전의 목록(적용 기간), 예고 중인 다음 버전. 회원 모듈이 있지만 아직 시행한 버전이 없으면 {@code current: null}이고, 회원 모듈이 없는 사이트(시행한
     * 버전도 없음)는 404다.
     */
    @GetMapping(TERMS)
    PublicTermsView terms(Locale locale) {
        return documents.currentTerms(locale);
    }

    /** 이용약관의 이전 버전이나 예고 중인 버전. 초안과 없는 버전은 404다. */
    @GetMapping(TERMS_VERSIONS + "/{version}")
    PublicPolicyVersionView termsVersion(@PathVariable int version, Locale locale) {
        return documents.termsVersion(version, locale);
    }

    /** 이용약관의 버전 하나와 직전 버전(변경 전후 비교). 초안과 없는 버전, 앞선 버전이 없는 첫 버전은 404다. */
    @GetMapping(TERMS_VERSIONS + "/{version}" + COMPARISON)
    PublicPolicyComparisonView termsComparison(@PathVariable int version, Locale locale) {
        return documents.termsComparison(version, locale);
    }
}
