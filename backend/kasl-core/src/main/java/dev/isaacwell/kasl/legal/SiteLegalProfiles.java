package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.legal.internal.LegalReviewAlertType;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 운영 주체의 법적 성격: 일곱 질문의 지금 답과 그 답으로 갈리는 판단.
 *
 * <p>
 * 답은 설정 파일({@code kasl.legal.*})에만 있다. 개발자가 고쳐 배포하면 처리방침 사실({@code legal.*})이 바뀌어 시행 중인 처리방침에 "갱신 필요"가 뜨고, 앱이 시작할 때 바뀐
 * 것을 감사 로그에 남긴다({@code LegalProfileRecorder}).
 */
@ModuleApi
public class SiteLegalProfiles {

    /** 처리방침 사실: 운영 주체의 종류({@link OrganizationType#code()}). */
    public static final String FACT_ORGANIZATION_TYPE = "legal.organization-type";

    /** 처리방침 사실: 회원 정보를 민감정보로 다루는지({@code true}·{@code false}). */
    public static final String FACT_SENSITIVE = "legal.sensitive-membership";

    /** 처리방침 사실: 부가통신사업 신고 여부({@code yes}·{@code no}). */
    public static final String FACT_TELECOM = "legal.telecom-business";

    /** 처리방침 사실: 사전조치의무사업자인지({@code yes}·{@code no}). */
    public static final String FACT_PREVENTIVE_MEASURE = "legal.preventive-measure-operator";

    /** 처리방침 사실: 아청법 제34조 ②의 신고의무 기관인지({@code true}·{@code false}). */
    public static final String FACT_CHILD_PROTECTION = "legal.child-protection";

    private final SiteLegalProfile profile;

    /**
     * @param profile
     *            설정 파일의 답
     */
    public SiteLegalProfiles(SiteLegalProfile profile) {
        this.profile = profile;
    }

    /** 지금의 답(설정 파일의 값. 앱이 도는 동안 바뀌지 않는다). */
    public SiteLegalProfile current() {
        return profile;
    }

    /** 다른 화면이 안내에 쓰는 값. */
    public LegalNotices notices() {
        return LegalNotices.of(current());
    }

    /** 처리방침에 적히는 사실. 답이 바뀌면 시행 중인 처리방침에 "갱신 필요"가 뜬다. */
    public List<PolicyFact> policyFacts() {
        SiteLegalProfile profile = current();
        List<PolicyFact> facts = new ArrayList<>();
        facts.add(PolicyFact.of(FACT_ORGANIZATION_TYPE, profile.organizationType()
                .code()));
        facts.add(PolicyFact.of(FACT_SENSITIVE, Boolean.toString(profile.sensitive())));
        facts.add(PolicyFact.of(FACT_TELECOM, profile.telecomBusiness()
                .name()
                .toLowerCase(Locale.ROOT)));
        facts.add(PolicyFact.of(FACT_CHILD_PROTECTION, Boolean.toString(profile.childProtectionReporter())));
        facts.add(PolicyFact.of(FACT_PREVENTIVE_MEASURE, profile.preventiveMeasureOperator()
                .name()
                .toLowerCase(Locale.ROOT)));
        // 정보통신서비스 제공자인지: 내부 관리계획 14호의 침해사고 신고에 미리 채운다. 제공자가 아니라는 답이 다른 답과 어긋나면 화면의 안내와 같게 제공자로 적는다
        facts.add(PolicyFact.of(PolicyImports.FACT_CISO, profile.providerAnswersConflict() == null
                ? profile.ciso()
                        .name()
                        .toLowerCase(Locale.ROOT)
                        .replace('_', '-')
                : PolicyImports.PROVIDER));
        return facts;
    }

    /**
     * 점검 알림: 정보통신서비스 제공자가 아니라는 답이 부가통신사업자라는 답이나 영리라는 답과 어긋나면 하나.
     */
    public List<ReviewAlert> reviewAlerts() {
        // 부가통신사업자이면 영리인지와 관계없이 답이 틀렸다. 영리만의 알림은 "확인되었으면 그대로 두어도 된다"고 안내하므로 함께 띄우지 않는다
        return switch (current().providerAnswersConflict()) {
            case TELECOM -> List.of(ReviewAlert.of(LegalReviewAlertType.TELECOM_CISO_NOT_PROVIDER, "open"));
            case COMMERCIAL -> List.of(ReviewAlert.of(LegalReviewAlertType.COMMERCIAL_CISO_NOT_PROVIDER, "open"));
            case null -> List.of();
        };
    }
}
