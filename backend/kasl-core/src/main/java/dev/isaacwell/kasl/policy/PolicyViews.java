package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceBlockerType;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforcementRecord;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 처리방침·내부 관리계획·아동용 개인정보 안내의 응답 타입 모음.
 */
@ModuleApi
public final class PolicyViews {

    private PolicyViews() {
    }

    /**
     * 버전 목록의 한 줄. 종류별 목록이 곧 수정 이력이다.
     *
     * @param id
     *            행의 id
     * @param kind
     *            문서의 종류
     * @param version
     *            버전 번호
     * @param status
     *            상태
     * @param effectiveFrom
     *            시행 시각. 초안이면 {@code null}
     * @param effectiveTo
     *            다음 버전이 시행된 시각. 이전 버전에만 있다
     * @param majorChange
     *            중대한 변경인지
     * @param reconsentRequired
     *            동의를 다시 받아야 하는 변경인지
     * @param approval
     *            승인 기록
     * @param createdAt
     *            만든 시각
     * @param updatedAt
     *            마지막으로 고친 시각
     * @param lockVersion
     *            동시 수정을 막는 값
     * @param readiness
     *            초안을 시행할 수 있는지. 초안이 아니면 {@code null}
     * @param changedSettings
     *            이 버전을 만든 뒤 달라져 문서에 반영해야 하는 사이트 설정의 이름표. 고쳐야 할 버전이 아니면 빈 목록
     */
    public record PolicyDocumentSummary(long id, PolicyKind kind, int version, PolicyStatus status,
            @Nullable Instant effectiveFrom, @Nullable Instant effectiveTo, boolean majorChange,
            boolean reconsentRequired, @Nullable PolicyApproval approval, Instant createdAt, Instant updatedAt,
            long lockVersion, @Nullable PolicyDraftReadiness readiness, List<String> changedSettings) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyDocumentSummary {
            changedSettings = List.copyOf(changedSettings);
        }
    }

    /**
     * 초안을 시행할 수 있는지.
     *
     * @param blockers
     *            채우기 전에는 시행할 수 없는 까닭. 비어 있으면 시행할 수 있다
     * @param placeholders
     *            본문에 남은 {@code [작성 필요: …]} 자리의 수
     */
    public record PolicyDraftReadiness(List<PolicyEnforceBlockerType> blockers, int placeholders) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyDraftReadiness {
            blockers = List.copyOf(blockers);
        }
    }

    /**
     * 버전 하나의 상세(편집 화면과 인쇄 화면).
     *
     * @param id
     *            행의 id
     * @param kind
     *            문서의 종류
     * @param version
     *            버전 번호
     * @param status
     *            상태
     * @param effectiveFrom
     *            시행 시각. 초안이면 {@code null}
     * @param effectiveTo
     *            다음 버전이 시행된 시각. 이전 버전에만 있다
     * @param bodyHtml
     *            저장본(에디터에 넣는 값)
     * @param renderedHtml
     *            출력본(미리보기와 인쇄에 쓰는 값)
     * @param placeholders
     *            본문에 남은 {@code [작성 필요: …]} 자리의 수. 0이어야 시행할 수 있다
     * @param majorChange
     *            중대한 변경인지
     * @param reconsentRequired
     *            동의를 다시 받아야 하는 변경인지
     * @param approval
     *            승인 기록
     * @param facts
     *            설정 요약(본문을 만들거나 시행할 때의 값)과 지금 값의 비교
     * @param outdated
     *            설정 요약이 지금의 설정과 다른지("갱신 필요")
     * @param previousVersion
     *            비교할 직전 버전의 번호(이 버전보다 앞서 시행된 버전). 없으면 {@code null}
     * @param createdBy
     *            만든 관리자의 id
     * @param createdAt
     *            만든 시각
     * @param updatedAt
     *            마지막으로 고친 시각
     * @param lockVersion
     *            동시 수정을 막는 값. 수정·시행 요청에 그대로 보낸다
     * @param processorName
     *            이 버전의 처리자 이름(설정 요약에 저장한 사실. 복사한 초안은 시행하기 전까지 직전 버전의 이름). 처리방침의 제목에 쓴다. 없으면 {@code null}
     * @param processorNameMissing
     *            지금의 처리자 이름이 본문에 없는지(직전 버전을 복사했거나 이름을 바꾼 뒤). 화면이 "갱신이 필요합니다"를 알린다
     * @param missingContacts
     *            지금 비어 있어 새 템플릿에 작성할 자리로 남는 법정 최소의 공용 값({@code processorName}, {@code officerIdentity},
     *            {@code officerContact}, {@link PolicyContacts#missingRequired()}). 화면이 사이트 설정으로 가는 링크를 보인다
     * @param currentProcessorName
     *            지금의 처리자 이름(사이트 설정). 시행하면 이 이름이 버전의 제목에 붙는다. 없으면 {@code null}
     * @param renameFrom
     *            "이름만 바꾼 새 버전" 도우미가 바꿀 옛 이름: 직전 버전의 처리자 이름이 지금 이름과 다르고 이 초안의 본문에 그 이름이 있으면 그 이름. 아니면 {@code null}
     * @param composed
     *            초안 작성 도우미로 본문을 만든 적이 있는지(전체 바꾸기·항목 넣기). 처음 만든 빈 초안은 거짓이고, 복사한 초안은 시행 중인 버전을 따른다
     * @param enforcement
     *            시행할 때 시스템이 확인한 것과 관리자가 확인한 것. 초안이면 {@code null}
     * @param pending
     *            시행 중인 버전이면 같은 문서의 초안이나 시행 예정인 버전. 달라진 설정을 새 버전으로 반영하라고 할지, 이미 반영해 두었다고 할지 화면이 이것으로 정한다. 없거나 시행 중인 버전이
     *            아니면 {@code null}
     */
    public record PolicyDocumentDetail(long id, PolicyKind kind, int version, PolicyStatus status,
            @Nullable Instant effectiveFrom, @Nullable Instant effectiveTo, String bodyHtml, RenderedHtml renderedHtml,
            int placeholders, boolean majorChange, boolean reconsentRequired, @Nullable PolicyApproval approval,
            List<PolicyFactView> facts, boolean outdated, @Nullable Integer previousVersion,
            @Nullable Long createdBy, Instant createdAt,
            Instant updatedAt,
            long lockVersion, @Nullable String processorName, boolean processorNameMissing,
            List<String> missingContacts, @Nullable String currentProcessorName, @Nullable String renameFrom,
            boolean composed, @Nullable PolicyEnforcementRecord enforcement, @Nullable TermsAudience termsAudience,
            @Nullable PolicyPendingVersion pending) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyDocumentDetail {
            facts = List.copyOf(facts);
            missingContacts = List.copyOf(missingContacts);
        }
    }

    /**
     * 아직 시행 중이 아닌 버전(초안이나 시행 예정). 한 종류에 하나만 있다.
     *
     * @param id
     *            행의 id
     * @param version
     *            버전 번호
     * @param status
     *            {@code DRAFT}나 {@code SCHEDULED}
     * @param effectiveFrom
     *            시행 예정 시각. 초안이면 {@code null}
     * @param changedFacts
     *            그 버전의 설정 요약과 지금의 설정이 다른 사실의 수. 0이면 달라진 설정이 그 버전에 반영되어 있다
     */
    public record PolicyPendingVersion(long id, int version, PolicyStatus status, @Nullable Instant effectiveFrom,
            int changedFacts) {
    }

    /**
     * 사이트 설정이 달라져 문서를 고쳐야 하는지의 판정 ({@link PolicyDocuments#update}).
     *
     * @param changedFacts
     *            고쳐야 할 버전(시행 예정인 버전이 있으면 그 버전, 없으면 시행 중인 버전)과 지금의 설정이 다른 사실의 수
     * @param pending
     *            초안이나 시행 예정인 버전. 없으면 {@code null}
     */
    public record PolicyUpdate(int changedFacts, @Nullable PolicyPendingVersion pending) {

        /** 관리자가 할 일이 있는지("갱신 필요"). */
        public boolean needed() {
            return changedFacts > 0;
        }
    }

    /**
     * 설정 요약의 사실 하나와 지금 값.
     *
     * @param key
     *            사실의 이름
     * @param label
     *            화면에 보이는 이름표({@link PolicyFactLabels#label})
     * @param value
     *            요약의 값(본문을 만들거나 시행할 때). 그때 없던 사실이면 {@code null}
     * @param valueLabel
     *            {@code value}를 읽는 말로 바꾼 것
     * @param currentValue
     *            지금의 값. 지금은 없는 사실이면 {@code null}
     * @param currentValueLabel
     *            {@code currentValue}를 읽는 말로 바꾼 것
     * @param changed
     *            두 값이 다르고, 그래서 이 문서의 글을 고쳐야 하는지. 값이 달라도 이 문서에 적지 않는 설정이면 거짓이다
     */
    public record PolicyFactView(String key, String label, @Nullable String value, @Nullable String valueLabel,
            @Nullable String currentValue, @Nullable String currentValueLabel, boolean changed) {
    }

    /**
     * 직전 버전과의 비교에 쓸 두 본문. 비교표 자체는 화면이 만든다.
     *
     * @param kind
     *            문서의 종류. 화면의 제목에 문서 이름을 적는다
     * @param previous
     *            직전 버전. 첫 버전이면 {@code null}
     * @param target
     *            이 버전
     */
    public record PolicyComparison(PolicyKind kind, @Nullable PolicyComparisonSide previous,
            PolicyComparisonSide target) {
    }

    /**
     * 비교의 한쪽.
     *
     * @param id
     *            행의 id
     * @param version
     *            버전 번호
     * @param status
     *            상태
     * @param effectiveFrom
     *            시행 시각
     * @param renderedHtml
     *            출력본
     */
    public record PolicyComparisonSide(long id, int version, PolicyStatus status, @Nullable Instant effectiveFrom,
            RenderedHtml renderedHtml) {
    }

    /**
     * 방문자에게 보이는 시행 중인 처리방침({@code /privacy})이나 이용약관({@code /terms}, {@link PublicTermsView}).
     *
     * @param version
     *            버전 번호
     * @param effectiveFrom
     *            시행 시각
     * @param renderedHtml
     *            본문의 출력본
     * @param previousVersions
     *            이전 버전과 적용 기간(최근 것부터)
     * @param upcoming
     *            예고 중인 다음 버전. 없으면 {@code null}
     * @param processorName
     *            이 버전의 처리자 이름. 제목을 "〈이름〉 개인정보 처리방침"으로 적는다(작성지침 권장, 이용약관도 같다). 없으면 {@code null}
     */
    public record PublicPolicyView(int version, Instant effectiveFrom, RenderedHtml renderedHtml,
            List<PublicPolicyPeriod> previousVersions, @Nullable PublicPolicyUpcoming upcoming,
            @Nullable String processorName) {
    }

    /**
     * 이전 버전의 적용 기간.
     *
     * @param version
     *            버전 번호
     * @param effectiveFrom
     *            시행 시각
     * @param effectiveTo
     *            다음 버전이 시행된 시각
     */
    public record PublicPolicyPeriod(int version, Instant effectiveFrom, Instant effectiveTo) {
    }

    /**
     * 예고 중인 다음 버전.
     *
     * @param version
     *            버전 번호
     * @param effectiveFrom
     *            시행 예정 시각
     * @param majorChange
     *            중대한 변경인지
     * @param reconsentRequired
     *            시행되면 동의를 다시 받아야 하는 변경인지
     * @param changeReason
     *            방문자에게 알리는 바꾸는 이유. 없으면 {@code null}
     */
    public record PublicPolicyUpcoming(int version, Instant effectiveFrom, boolean majorChange,
            boolean reconsentRequired, @Nullable String changeReason) {
    }

    /**
     * 방문자에게 보이는 처리방침이나 이용약관의 버전 하나(시행 중, 이전, 예고 중).
     *
     * @param version
     *            버전 번호
     * @param status
     *            상태({@code CURRENT}, {@code ARCHIVED}, {@code SCHEDULED})
     * @param effectiveFrom
     *            시행 시각(예고 중이면 시행 예정 시각)
     * @param effectiveTo
     *            다음 버전이 시행된 시각. 이전 버전에만 있다
     * @param renderedHtml
     *            본문의 출력본
     * @param majorChange
     *            직전 버전에서 중대한 변경이 있었는지
     * @param reconsentRequired
     *            시행되면 동의를 다시 받아야 하는 변경인지. 회원이 없는 사이트의 이용약관은 불리한 변경이어도 {@code false}다
     * @param changeReason
     *            방문자에게 알리는 바꾸는 이유. 없으면 {@code null}
     * @param currentVersion
     *            지금 시행 중인 버전의 번호(예고 중인 버전과 비교할 대상). 시행 중인 버전이 없으면 {@code null}
     * @param previousVersion
     *            변경 전후를 비교할 직전 버전의 번호(이 버전보다 앞서 시행된 버전). 첫 버전이면 {@code null}
     * @param processorName
     *            이 버전의 처리자 이름(제목에 쓴다). 없으면 {@code null}
     */
    public record PublicPolicyVersionView(int version, PolicyStatus status, Instant effectiveFrom,
            @Nullable Instant effectiveTo, RenderedHtml renderedHtml, boolean majorChange, boolean reconsentRequired,
            @Nullable String changeReason, @Nullable Integer currentVersion, @Nullable Integer previousVersion,
            @Nullable String processorName) {
    }

    /**
     * 처리방침이나 이용약관의 버전 하나와 직전 버전의 공개 비교(표준 개인정보 보호지침 제21조의 변경 전후 비교 공개). 비교표 자체는 화면이 두 본문으로 만든다.
     *
     * @param previous
     *            직전 버전(이 버전보다 앞서 시행된 버전)
     * @param target
     *            이 버전(시행 중, 이전, 예고 중)
     */
    public record PublicPolicyComparisonView(PublicPolicyComparisonSide previous, PublicPolicyComparisonSide target) {
    }

    /**
     * 공개 비교의 한쪽.
     *
     * @param version
     *            버전 번호
     * @param status
     *            상태({@code CURRENT}, {@code ARCHIVED}, {@code SCHEDULED}. 초안은 없다)
     * @param effectiveFrom
     *            시행 시각(예고 중이면 시행 예정 시각)
     * @param renderedHtml
     *            본문의 출력본(목차 없음)
     */
    public record PublicPolicyComparisonSide(int version, PolicyStatus status, Instant effectiveFrom,
            RenderedHtml renderedHtml) {
    }

    /**
     * 이용약관의 공개 응답. 회원 모듈이 있지만 아직 시행한 버전이 없으면 {@code current: null}이다: 화면은 "준비 중"을 보인다(푸터의 링크가 404로 가지 않게).
     *
     * @param current
     *            시행 중인 버전, 이전 버전의 목록, 예고 중인 다음 버전. 시행 중인 버전이 없으면 {@code null}
     */
    public record PublicTermsView(@Nullable PublicPolicyView current) {
    }

    /**
     * 모든 관리자가 읽는 시행 중인 내부 관리계획. 초안·이전 버전·승인 기록과 설정 요약은 싣지 않는다(최고관리자의 관리 화면에만 있다).
     *
     * @param version
     *            버전 번호
     * @param effectiveFrom
     *            시행 시각
     * @param renderedHtml
     *            본문의 출력본
     */
    public record InternalPlanView(int version, Instant effectiveFrom, RenderedHtml renderedHtml) {
    }

    /**
     * 번호가 붙은 절 하나(내부 관리계획의 호).
     *
     * @param title
     *            번호를 뗀 제목
     * @param renderedHtml
     *            제목을 뺀 본문의 출력본
     */
    public record PolicyNumberedSection(String title, RenderedHtml renderedHtml) {
    }

    /**
     * 시행 중인 내부 관리계획을 묻는 응답. 아직 시행한 버전이 없는 것도 정상 상태라 404가 아니라 {@code current: null}로 답한다 (메뉴에 있는 화면이 실패한 호출을 내지 않게).
     *
     * @param current
     *            시행 중인 버전. 없으면 {@code null}
     * @param omittedAt
     *            내부 관리계획을 생략한다고 기록한 시각. 최고관리자가 아닌 관리자가 계획을 빠뜨린 것으로 오해하지 않게 알린다. 생략하지 않았거나, 시행 중이거나 시행을 예약한 계획이 있으면
     *            {@code null}
     */
    public record InternalPlanCurrent(@Nullable InternalPlanView current, @Nullable Instant omittedAt) {
    }

    /**
     * 이 사이트의 관리 화면에 보일 문서 종류와 아동용 안내의 점검 상태.
     *
     * @param kinds
     *            만들 수 있는 문서 종류(화면에 보일 순서). 아동용 개인정보 안내는 만 14세 미만 가입을 켠 사이트에만, 이용약관은 회원 모듈이 있거나 신고·임시조치를 하는 콘텐츠가 있는
     *            사이트에만 있다
     * @param childPrivacyCheck
     *            처리방침이 바뀌어 아동용 안내가 맞는지 확인해야 할 때의 상태. 확인할 것이 없으면 {@code null}
     * @param termsAudience
     *            이용약관이 누구에게 적용되는지(화면의 설명이 다르다). 이용약관을 만들 수 없는 사이트면 {@code null}
     * @param guestCommentsBlocked
     *            비회원 댓글을 켰는데 그것을 다루는 이용약관이 시행 중이 아니라 받지 않고 있는지
     * @param privacyGaps
     *            켠 기능 가운데 시행 중인 처리방침이 다루지 않아 받지 않고 있는 것. 시행 중인 처리방침이 없으면 비어 있다
     */
    public record PolicyKindsView(List<PolicyKind> kinds, @Nullable ChildPrivacyCheck childPrivacyCheck,
            @Nullable TermsAudience termsAudience, boolean guestCommentsBlocked, List<PrivacyPolicyGap> privacyGaps) {
    }

    /**
     * 처리방침의 새 버전이 시행 예정이 되었거나 시행된 뒤 아직 맞는지 확인하지 않은 아동용 안내. 아동용 안내의 새 버전을 처리방침의 시행일과 같은 날이나 그 전으로 예약·시행하거나, 관리자가 "확인함"을
     * 누르거나, 처리방침의 예약이 취소되면 사라진다.
     *
     * @param childVersion
     *            시행 중이거나 시행 예정인 아동용 안내 가운데 가장 최근 버전의 번호
     * @param privacyVersion
     *            아동용 안내가 아직 맞춰 보지 않은 처리방침의 버전 번호(시행 예정인 버전이 있으면 그 버전, 없으면 시행 중인 버전)
     * @param privacyStatus
     *            그 처리방침 버전의 상태({@code SCHEDULED}면 아직 시행 전이라 아동용 안내를 같은 날로 예약할 수 있다, {@code CURRENT}면 이미 시행됨)
     * @param privacyEffectiveFrom
     *            그 처리방침 버전의 시행(예정) 시각
     * @param checkedPrivacyVersion
     *            아동용 안내가 마지막으로 맞춰 본 처리방침의 버전 번호. 처리방침이 없을 때 시행했으면 {@code null}
     */
    public record ChildPrivacyCheck(int childVersion, int privacyVersion, PolicyStatus privacyStatus,
            Instant privacyEffectiveFrom, @Nullable Integer checkedPrivacyVersion) {
    }

    /**
     * 방문자에게 보이는 시행 중인 아동용 개인정보 안내({@code /privacy/children}).
     *
     * @param version
     *            버전 번호
     * @param effectiveFrom
     *            시행 시각
     * @param renderedHtml
     *            본문의 출력본
     */
    public record PublicChildPrivacyCurrent(int version, Instant effectiveFrom, RenderedHtml renderedHtml) {
    }

    /**
     * 아동용 개인정보 안내의 공개 응답. 만 14세 미만 가입을 켰지만 아직 시행한 버전이 없으면 {@code current: null}이다: 화면은 "준비 중"과 처리방침으로 가는 링크를 보인다(회원 화면의
     * 안내 링크가 404로 가지 않게).
     *
     * @param current
     *            시행 중인 버전. 없으면 {@code null}
     */
    public record PublicChildPrivacyView(@Nullable PublicChildPrivacyCurrent current) {
    }
}
