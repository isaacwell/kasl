package dev.isaacwell.kasl.policy;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHILD;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PLAN;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PRIVACY;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.TERMS;

import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import java.util.Map;
import java.util.Set;

/**
 * 초안 템플릿의 작성할 자리({@code [작성 필요: …]})를 어디에서 채우는지의 분류표. 자리의 메시지 키는 {@code kasl.policy.template.} 뒤다(이용약관은 {@code terms.}로
 * 시작하고 이름의 문구는 {@code kasl.terms.template.blank.*}).
 *
 * <ul>
 * <li><b>질문</b>: 초안 작성 도우미의 답이 채운다. 질문의 정의({@link PolicyQuestions.Definition#keys()})에 있어 여기에 적지 않는다.
 * <li><b>관리 화면의 설정</b>({@link #SETTINGS}): 비어 있으면 답으로 초안을 만들지 않고 어디에서 채우는지 알린다.
 * <li><b>화면에서 채울 수 없음</b>({@link #ELSEWHERE}): 서버 설정 파일, 코드의 정의, 편집기에서만 채운다. 관리자가 도우미에서 할 수 있는 일이 없으므로 막지 않고 초안에 남긴다(시행
 * 때 막힌다).
 * </ul>
 *
 * 템플릿에 자리를 더하면 셋 가운데 하나에 넣는다({@code PolicyPlaceholdersTest}가 빠진 자리를 잡는다).
 */
final class PolicyPlaceholders {

    /** 관리 화면의 설정이 채우는 자리. */
    static final Map<String, PolicyMissingSetting> SETTINGS = Map.ofEntries(
            Map.entry(PRIVACY + "intro.name.commercial", PolicyMissingSetting.PROCESSOR_NAME),
            Map.entry(PRIVACY + "intro.name.nonprofit", PolicyMissingSetting.PROCESSOR_NAME),
            Map.entry(PRIVACY + "officer.officer-blank", PolicyMissingSetting.OFFICER),
            Map.entry(PRIVACY + "contact.officer-contact", PolicyMissingSetting.OFFICER_CONTACT),
            Map.entry(CHILD + "help.contact", PolicyMissingSetting.OFFICER_CONTACT),
            Map.entry(PRIVACY + "rights.restricted-undecided", PolicyMissingSetting.ACCESS_NOTICE),
            Map.entry(PRIVACY + "third-party.recipient.retention-blank", PolicyMissingSetting.RECIPIENT_RETENTION),
            Map.entry(PRIVACY + "additional-use.factor-blank", PolicyMissingSetting.RECIPIENT_FACTORS),
            Map.entry(PRIVACY + "third-party.payment-agent-blank", PolicyMissingSetting.PAYMENT_RECIPIENT),
            Map.entry(TERMS + "contact", PolicyMissingSetting.OFFICER_CONTACT),
            Map.entry(TERMS + "site-name", PolicyMissingSetting.SITE_NAME),
            Map.entry(TERMS + "sales-contact", PolicyMissingSetting.BUSINESS_INFO));

    /** 화면에서 채울 수 없는 자리. */
    static final Set<String> ELSEWHERE = Set.of(
            // 서버 설정 파일: 백업 보관 날수(kasl.legal.backup-retention-days)
            PRIVACY + "destruction.backup", CHILD + "destruction.backup",
            // 서버 설정 파일: 보관 기간을 정한 이유(kasl.legal.*-retention-reason)
            PRIVACY + "processing.retention-reason-blank", PLAN + "13.review-records-reason-blank",
            // 서버 설정 파일이나 모듈의 구성: 신고·요청·댓글 기록의 보관 기간
            PRIVACY + "processing.rights-report.retention", PRIVACY + "processing.legal-request.retention",
            PRIVACY + "processing.report.retention-blank", PRIVACY + "processing.comment.ip-retention-blank",
            CHILD + "retention.comment-blank", CHILD + "retention.report-blank",
            // 서버 설정 파일: AI 서비스 제공 업체(kasl.ai.transfer.*)
            PRIVACY + "entrustment.ai.trustee", PRIVACY + "overseas.ai.recipient", PRIVACY + "overseas.ai.contact",
            PRIVACY + "overseas.ai.country", PRIVACY + "overseas.ai.retention", PRIVACY + "overseas.ai.basis",
            PRIVACY + "ai.provider-terms", CHILD + "overseas.ai-where",
            // 코드의 정의: 공개 양식, 본인확인 구성, 거래 기록의 항목
            PRIVACY + "processing.form.basis", PRIVACY + "processing.form.purpose", PRIVACY + "processing.form.items",
            PRIVACY + "processing.form.retention", PRIVACY + "processing.identity.items-blank",
            PRIVACY + "processing.identity.purpose-blank", PRIVACY + "processing.sales.items",
            // 편집기: 어느 화면에도 칸이 없다
            PRIVACY + "children.methods", PRIVACY + "processing.identity.purpose-ci",
            PRIVACY + "overseas.recipient.where",
            PRIVACY + "overseas.recipient.refusal");

    /**
     * 질문이 채우는 다른 자리와 함께 없어지는 자리: 수탁자, 표에 없는 처리의 행을 채우면 그 행의 다른 칸도 함께 바뀌고, AI 학습 활용을 제3자 제공으로 적으면 그 근거를 꼭 받는다.
     */
    static final Set<String> WITH_QUESTION = Set.of(PRIVACY + "entrustment.other.task",
            PRIVACY + "processing.other.purpose", PRIVACY + "processing.other.items",
            PRIVACY + "processing.other.retention",
            PRIVACY + "third-party.ai-provided.basis-blank");

    private PolicyPlaceholders() {
    }
}
