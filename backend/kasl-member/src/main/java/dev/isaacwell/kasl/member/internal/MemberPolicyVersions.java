package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyStatus;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentSummary;
import dev.isaacwell.kasl.policy.PrivacyPolicyRequiredException;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 회원이 확인한 처리방침의 버전과 지금 시행 중인 버전을 비교한다.
 *
 * <p>
 * 가입할 때 그때 시행 중인 버전 번호를 회원에 적는다. 시행 중인 처리방침이 없으면 가입을 받지 않는다({@link #require()}). 그 뒤 "다시 동의가 필요한
 * 변경"({@code reconsent_required})이 시행되면 내 정보 응답이 이를 알리고, 회원이 확인하면 버전 번호를 지금 버전으로 고친다.
 */
public class MemberPolicyVersions {

    private static final int LOOK_BACK = PageRequestParams.MAX_SIZE;

    private final ObjectProvider<PolicyDocuments> documents;

    /**
     * @param documents
     *            처리방침 문서. 처리방침 기능이 꺼진 앱에서는 없다
     */
    public MemberPolicyVersions(ObjectProvider<PolicyDocuments> documents) {
        this.documents = documents;
    }

    /**
     * 지금 시행 중인 처리방침의 버전 번호. 없으면 {@code null}.
     */
    public @Nullable String current() {
        PolicyDocuments policy = documents.getIfAvailable();
        return policy == null ? null : policy.currentPrivacyPolicyVersion();
    }

    /**
     * 시행 중인 처리방침이 없어 지금은 가입을 받지 않는지. 가입 화면이 양식 대신 "준비 중"을 그린다.
     */
    public boolean pending() {
        return current() == null;
    }

    /**
     * 가입에 적을 지금 시행 중인 처리방침의 버전 번호. 가입(새 계정을 만드는 모든 경로)은 이것으로 버전을 얻는다: 처리방침을 시행하기 전에는 가입 정보를 받지 않는다 (보호법 제22조 ③·제30조).
     *
     * @throws PrivacyPolicyRequiredException
     *             시행 중인 처리방침이 없을 때
     */
    public String require() {
        return PrivacyPolicyRequiredException.requireVersion(current());
    }

    /**
     * 회원이 확인한 버전 뒤에, 다시 동의가 필요한 변경이 시행됐는지.
     *
     * @param agreedVersion
     *            회원이 확인한 버전 번호. 없으면 {@code null}
     */
    public boolean reconsentRequired(@Nullable String agreedVersion) {
        PolicyDocuments policy = documents.getIfAvailable();
        if (policy == null) {
            return false;
        }
        int agreed = parse(agreedVersion);
        for (PolicyDocumentSummary summary : policy
                .list(PolicyKind.PRIVACY_POLICY, new PageRequestParams(1, LOOK_BACK))
                .items()) {
            boolean enforced = summary.status() == PolicyStatus.CURRENT || summary.status() == PolicyStatus.ARCHIVED;
            if (enforced && summary.version() > agreed && summary.reconsentRequired()) {
                return true;
            }
        }
        return false;
    }

    private static int parse(@Nullable String version) {
        if (version == null) {
            return 0;
        }
        try {
            return Integer.parseInt(version);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
