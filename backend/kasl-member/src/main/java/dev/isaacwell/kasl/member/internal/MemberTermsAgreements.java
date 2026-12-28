package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.internal.MemberExceptions.TermsChangedException;
import dev.isaacwell.kasl.policy.PolicyDocument;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 회원이 동의한 이용약관의 버전을 지금 시행 중인 버전과 비교한다.
 *
 * <p>
 * 가입은 이용약관에 동의하는 계약이다. 동의한 버전과 시각을 회원 행에 적으므로, 시행 중인 약관이 없으면 가입을 받지 않고({@link #requireCurrent()}) 화면이 보여 준 버전이 지금 버전이
 * 아니면 다시 확인하게 한다({@link #require(int)}). 가입한 뒤에 회원에게 불리한 변경이 시행되면 다시 동의를 받는다({@link #agreementRequired(int)}).
 */
public class MemberTermsAgreements {

    private final ObjectProvider<PolicyDocuments> documents;

    private final MemberRepository members;

    /**
     * @param documents
     *            이용약관 문서. 문서 기능이 꺼진 앱에서는 없다
     * @param members
     *            회원(동의한 버전)
     */
    public MemberTermsAgreements(ObjectProvider<PolicyDocuments> documents, MemberRepository members) {
        this.documents = documents;
        this.members = members;
    }

    /**
     * 지금 시행 중인 이용약관. 없으면 비어 있다.
     */
    public Optional<PolicyDocument> current() {
        PolicyDocuments policy = documents.getIfAvailable();
        return policy == null ? Optional.empty() : policy.current(PolicyKind.TERMS);
    }

    /**
     * 시행 예정인 이용약관 가운데 회원에게 불리한 변경이 있는 버전. 없으면 비어 있다.
     */
    public Optional<PolicyDocument> upcomingAdverse() {
        PolicyDocuments policy = documents.getIfAvailable();
        return policy == null ? Optional.empty() : policy.upcomingAdverseTerms();
    }

    /**
     * 시행 중인 이용약관이 있는지 본다. 가입의 앞 단계(인증 코드 요청, 보호자 본인인증)가 부른다: 동의할 약관이 없으면 개인정보부터 받지 않는다.
     *
     * @return 시행 중인 버전 번호
     * @throws TermsRequiredException
     *             시행 중인 이용약관이 없을 때
     */
    public int requireCurrent() {
        return current().orElseThrow(TermsRequiredException::new)
                .version();
    }

    /**
     * 동의한 버전이 지금 시행 중인 버전인지 본다. 회원을 만드는 모든 경로는 이것으로 회원에 적을 버전을 얻는다: 화면이 보여 준 약관과 기록되는 약관이 늘 같다.
     *
     * @param agreedVersion
     *            화면이 보여 주고 동의받은 버전 번호
     * @return 회원에 적을 버전 번호
     * @throws TermsRequiredException
     *             시행 중인 이용약관이 없을 때
     * @throws TermsChangedException
     *             화면을 연 뒤에 새 버전이 시행됐을 때
     */
    public int require(int agreedVersion) {
        int current = requireCurrent();
        if (current != agreedVersion) {
            throw new TermsChangedException();
        }
        return current;
    }

    /**
     * 그 버전에 동의한 회원이 다시 동의해야 하는지: 그 뒤에 회원에게 불리한 변경이 있는 버전이 시행됐다. 시행 예정인 버전은 세지 않는다. 문서 기능이 꺼진 앱에서는 거짓이다.
     *
     * @param agreedVersion
     *            회원이 동의한 버전 번호
     */
    public boolean agreementRequired(int agreedVersion) {
        return reconsentVersion()
                .filter(version -> version > agreedVersion)
                .isPresent();
    }

    /**
     * 그 회원이 바뀐 약관에 다시 동의해야 하는지. 로그인한 회원의 요청마다 회원 세션 필터가 부른다. 다시 동의를 요구하는 버전이 없으면(대부분의 사이트) 질의 하나로 끝나고, 있으면 회원의 버전을 함께
     * 읽는다.
     *
     * <p>
     * 값을 캐시하지 않는다: 여러 서버 가운데 어느 것이 약관을 시행하거나 동의를 받아도 바로 다음 요청부터 모든 서버가 같은 답을 낸다.
     */
    public boolean agreementRequiredOf(long memberId) {
        Optional<Integer> required = reconsentVersion();
        return required.isPresent() && members.termsVersion(memberId)
                .filter(agreed -> agreed < required.get())
                .isPresent();
    }

    private Optional<Integer> reconsentVersion() {
        PolicyDocuments policy = documents.getIfAvailable();
        return policy == null ? Optional.empty() : policy.termsReconsentVersion();
    }
}
