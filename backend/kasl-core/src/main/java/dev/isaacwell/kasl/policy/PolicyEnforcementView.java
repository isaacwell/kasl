package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyFactView;
import dev.isaacwell.kasl.policy.internal.PolicyChecklist;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 초안을 시행하는 화면이 쓰는 값: 본문, 먼저 채울 것, 필수 항목마다 시스템이 판정한 결과, 관리자에게 물을 것, 시행일의 권장 값.
 *
 * @param id
 *            행의 id
 * @param kind
 *            문서의 종류
 * @param version
 *            버전 번호
 * @param lockVersion
 *            동시 수정을 막는 값. 시행 요청에 그대로 보낸다
 * @param renderedHtml
 *            마지막으로 저장한 본문의 출력본
 * @param previousVersion
 *            비교할 직전 버전의 번호. 없으면 {@code null}
 * @param replacesCurrent
 *            시행하면 시행 중이던 버전이 이전 버전이 되는지
 * @param termsAudience
 *            이용약관이 누구에게 적용되는지. 다른 문서면 {@code null}
 * @param blockers
 *            채우기 전에는 시행할 수 없는 것. 비어 있으면 시행할 수 있다
 * @param items
 *            필수 항목마다의 판정(화면에 보일 차례). 법이 정한 필수 항목이 없는 문서(아동용 안내)는 빈 목록
 * @param processorName
 *            개인정보처리자의 지금 이름과 본문에 그 이름이 있는지. 이름을 정하지 않은 사이트면 {@code null}
 * @param questions
 *            시스템이 판정하지 못해 관리자에게 묻는 것
 * @param overseas
 *            처리방침을 시행하면 공개 폼이 방문자에게 안내할 국외 이전. 처리방침이 아니면 {@code null}
 * @param reviewToken
 *            판정의 표시. 시행 요청에 그대로 보낸다
 * @param recommendedEffectiveDate
 *            지금 시행한다면 권장하는 가장 이른 시행일. 이보다 이른 날도 고를 수 있지만 사유를 적어야 한다
 * @param adverseEarliestEffectiveDate
 *            회원에게 불리한 변경이 있다고 답한다면 정할 수 있는 가장 이른 시행일. 그 답을 묻는 이용약관의 새 버전에만 있다
 * @param majorRecommendedEffectiveDate
 *            중대한 변경이 있다고 답한다면 권장하는 가장 이른 시행일. 그 답을 묻는 처리방침의 새 버전에만 있다
 * @param noticeRequired
 *            권장하는 가장 이른 시행일보다 이르게 정할 수 없고, 바꾸는 이유를 방문자에게 알려야 하는지. 물건이나 유료 서비스를 파는 사이트의 이용약관을 바꿀 때다
 * @param approvalRequired
 *            승인 기록이 꼭 있어야 하는 문서인지
 */
@ModuleApi
public record PolicyEnforcementView(long id, PolicyKind kind, int version, long lockVersion, RenderedHtml renderedHtml,
        @Nullable Integer previousVersion, boolean replacesCurrent, @Nullable TermsAudience termsAudience,
        List<PolicyEnforceBlocker> blockers, List<PolicyEnforceItem> items,
        @Nullable PolicyEnforceProcessorName processorName, List<PolicyEnforceQuestion> questions,
        @Nullable PolicyOverseasView overseas, String reviewToken,
        LocalDate recommendedEffectiveDate, @Nullable LocalDate adverseEarliestEffectiveDate,
        @Nullable LocalDate majorRecommendedEffectiveDate, boolean noticeRequired, boolean approvalRequired) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicyEnforcementView {
        blockers = List.copyOf(blockers);
        items = List.copyOf(items);
        questions = List.copyOf(questions);
    }

    /** 채우기 전에는 시행할 수 없는 까닭. */
    public enum PolicyEnforceBlockerType {

        /** 본문에 {@code [작성 필요: …]} 자리가 남았다. */
        PLACEHOLDERS,

        /** 본문이 비었다. */
        EMPTY_BODY,

        /** 처리방침의 국외 이전 질문에 모두 답하지 않았다. */
        OVERSEAS_ANSWERS
    }

    /**
     * 채우기 전에는 시행할 수 없는 것 하나.
     *
     * @param type
     *            까닭
     * @param places
     *            작성할 자리가 남은 항목들(본문 차례). 다른 까닭이면 빈 목록
     */
    public record PolicyEnforceBlocker(PolicyEnforceBlockerType type, List<PolicyFillInPlace> places) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyEnforceBlocker {
            places = List.copyOf(places);
        }
    }

    /**
     * 작성할 자리가 남은 항목 하나.
     *
     * @param heading
     *            항목의 제목. 첫 제목 앞의 머리말이면 빈 글자
     * @param count
     *            남은 자리의 수
     * @param firstIndex
     *            그 항목의 첫 자리가 본문 전체에서 몇 번째인지(0부터). 초안의 그 자리로 가는 데 쓴다
     */
    public record PolicyFillInPlace(String heading, int count, int firstIndex) {
    }

    /** 필수 항목 하나의 판정. */
    public enum PolicyItemResult {

        /** 본문에 있다: 지금 설정과 답으로 만든 내용 그대로다. */
        SAME,

        /** 본문에 있다: 제목과 내용이 있지만 직접 고쳤거나, 만든 뒤 답이나 설정이 달라졌다. */
        KEPT,

        /** 해당하지 않는다: 사이트 설정이나 도우미의 답으로 안다. */
        NOT_APPLICABLE,

        /** 판정하지 못해 관리자에게 묻는다. */
        ASK
    }

    /**
     * 필수 항목 하나. 항목의 이름, 근거 조문, 해당하지 않는 까닭은 화면의 문구 사전에 이름으로 있다.
     *
     * @param id
     *            항목 이름({@link PolicyChecklist})
     * @param result
     *            판정
     */
    public record PolicyEnforceItem(String id, PolicyItemResult result) {
    }

    /**
     * 개인정보처리자의 지금 이름.
     *
     * @param name
     *            이름
     * @param inBody
     *            본문에 그 이름이 있고 직전 버전의 옛 이름은 남아 있지 않은지. 아니면 관리자에게 묻는다
     */
    public record PolicyEnforceProcessorName(String name, boolean inBody) {
    }

    /** 관리자에게 묻는 것의 종류. */
    public enum PolicyEnforceQuestionType {

        /** 필수 항목이 본문에 있는지 판정하지 못했다. */
        ITEM,

        /** 본문의 개인정보처리자 이름이 지금 이름과 같은지. */
        PROCESSOR_NAME,

        /** 초안을 만든 뒤 달라진 사이트 설정을 본문에 반영했는지. */
        FACTS,

        /** 다시 만들면 바뀌는데 손대지 않은 항목을 지금 본문대로 시행할지. */
        STALE,

        /** 새로 필요해졌거나 이 초안에서 지운 항목을 적지 않아도 되는지. */
        SECTION,

        /** 비회원이 쓴 댓글에 적용하는 내용을 본문에 적었는지. */
        GUEST_SECTION,

        /** 위탁에 관한 두 답이 어긋날 때 본문이 실제와 같은지. */
        AGENCY_MISMATCH,

        /** 본문의 국외 이전 항목이 공개 폼이 안내할 내용과 같은지. */
        OVERSEAS_MATCH
    }

    /** 묻는 까닭. 종류만으로 까닭이 정해지는 질문에는 없다. */
    public enum PolicyEnforceReason {

        /** 본문에서 찾지 못했다. */
        MISSING,

        /** 제목은 있는데 아래에 내용이 없다. */
        EMPTIED,

        /** 표에 필요한 열이 없다. {@code details}에 열의 이름이 있다. */
        COLUMN,

        /** 서버가 있는 국가의 이름이 없다. {@code details}에 국가의 이름이 있다. */
        COUNTRY,

        /** 중요한 내용을 굵게 표시한 곳이 없는 조항이 있다. {@code details}에 조항의 제목이 있다. */
        NOT_EMPHASIZED,

        /** 직접 고치거나 더한 조항이 있다. {@code details}에 조항의 제목이 있다(머리말이면 빈 글자). */
        EDITED,

        /** 개인정보처리자의 옛 이름이 남아 있다. {@code details}에 옛 이름이 있다. */
        OLD_NAME,

        /** 사이트 설정이 달라져 새로 필요해진 항목이다. */
        NEW,

        /** 직전 버전(첫 버전이면 도우미가 만든 초안)에 있던 항목이다. */
        REMOVED
    }

    /**
     * 관리자에게 묻는 것 하나.
     *
     * @param id
     *            질문 이름. 시행 요청의 {@code answers}에 이 이름으로 답한다. 필수 항목이면 {@code item:<항목>}, 빠진 항목이면 {@code section:<제목>}
     * @param type
     *            종류
     * @param options
     *            고를 수 있는 답
     * @param item
     *            필수 항목의 이름. 다른 종류면 {@code null}
     * @param reason
     *            묻는 까닭. 종류만으로 정해지면 {@code null}
     * @param details
     *            까닭에 딸린 글(제목, 열, 국가, 이름)
     * @param facts
     *            달라진 사이트 설정. 다른 종류면 빈 목록
     */
    public record PolicyEnforceQuestion(String id, PolicyEnforceQuestionType type, List<PolicyEnforceAnswer> options,
            @Nullable String item, @Nullable PolicyEnforceReason reason, List<String> details,
            List<PolicyFactView> facts) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyEnforceQuestion {
            options = List.copyOf(options);
            details = List.copyOf(details);
            facts = List.copyOf(facts);
        }
    }

    /**
     * 시행한 버전의 기록: 시행할 때 시스템이 확인한 것과 시행한 관리자가 확인한 것.
     *
     * @param items
     *            시스템이 판정한 필수 항목(그때의 화면 차례). 관리자에게 물은 항목은 없다
     * @param processorName
     *            그때의 개인정보처리자 이름과, 시스템이 본문에서 그 이름을 확인했는지. 이름을 정하지 않았으면 {@code null}
     * @param answers
     *            관리자가 답한 것(그때의 화면 차례)
     */
    public record PolicyEnforcementRecord(List<PolicyEnforceItem> items,
            @Nullable PolicyEnforceProcessorName processorName, List<PolicyEnforceRecordAnswer> answers) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyEnforcementRecord {
            items = List.copyOf(items);
            answers = List.copyOf(answers);
        }
    }

    /**
     * 시행한 관리자가 답한 것 하나.
     *
     * @param type
     *            질문의 종류
     * @param answer
     *            답
     * @param item
     *            필수 항목의 이름. 다른 종류면 {@code null}
     * @param details
     *            물을 때 보인 글: 조항·항목의 제목, 달라진 설정의 이름표
     */
    public record PolicyEnforceRecordAnswer(PolicyEnforceQuestionType type, PolicyEnforceAnswer answer,
            @Nullable String item, List<String> details) {

        /** 목록을 고칠 수 없게 복사한다. */
        public PolicyEnforceRecordAnswer {
            details = List.copyOf(details);
        }
    }
}
