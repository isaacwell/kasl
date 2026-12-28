package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 처리방침이나 내부 관리계획의 버전 하나({@code kasl.policy_document}의 한 행).
 *
 * @param id
 *            행의 id
 * @param kind
 *            문서의 종류
 * @param version
 *            종류 안의 버전 번호(1부터)
 * @param status
 *            상태
 * @param effectiveFrom
 *            시행 시각. 초안이면 {@code null}
 * @param effectiveTo
 *            다음 버전이 시행된 시각. 이전 버전에만 있다
 * @param bodyHtml
 *            정화한 저장본
 * @param sanitizerVersion
 *            저장할 때의 정화 규칙 버전
 * @param facts
 *            본문을 만들 때의 설정 요약(복사한 초안은 시행 중인 버전의 요약, 시행하면 그때의 값. 사실의 이름 → 값)
 * @param majorChange
 *            중대한 변경인지(처리방침의 예고 일수가 달라진다)
 * @param reconsentRequired
 *            이 버전부터 동의를 다시 받아야 하는 변경인지
 * @param changeReason
 *            방문자에게 알리는 바꾸는 이유(물건이나 유료 서비스를 파는 사이트의 이용약관). 받지 않았으면 {@code null}
 * @param approval
 *            승인 기록. 없으면 {@code null}
 * @param createdBy
 *            만든 관리자의 id
 * @param createdAt
 *            만든 시각
 * @param updatedBy
 *            마지막으로 고친 관리자의 id. 예약 작업이 시행했으면 그 전의 값 그대로다
 * @param updatedAt
 *            마지막으로 고친 시각
 * @param lockVersion
 *            동시 수정을 막는 값
 */
@ModuleApi
public record PolicyDocument(long id, PolicyKind kind, int version, PolicyStatus status,
        @Nullable Instant effectiveFrom, @Nullable Instant effectiveTo, String bodyHtml, int sanitizerVersion,
        Map<String, String> facts, boolean majorChange, boolean reconsentRequired, @Nullable String changeReason,
        @Nullable PolicyApproval approval,
        @Nullable Long createdBy, Instant createdAt, @Nullable Long updatedBy, Instant updatedAt, long lockVersion) {

    /**
     * 맵을 바뀌지 않게 복사한다.
     */
    public PolicyDocument {
        facts = Map.copyOf(facts);
    }
}
