package dev.isaacwell.kasl.audit;

import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 저장된 감사 기록 한 행.
 *
 * @param id
 *            DB가 매긴 id
 * @param occurredAt
 *            DB가 정한 기록 시각
 * @param actorType
 *            행위자 종류
 * @param actorId
 *            행위자 계정 id
 * @param actorName
 *            기록 시점의 행위자 표시 이름
 * @param channel
 *            경로
 * @param action
 *            작업 종류의 코드({@link AuditActionType#code()})
 * @param targetType
 *            대상의 종류
 * @param targetId
 *            대상의 id
 * @param targetLabel
 *            기록 시점의 대상 표시 이름
 * @param subjectRef
 *            처리한 정보주체의 참조
 * @param detail
 *            작업별 상세. 없으면 빈 맵
 * @param ip
 *            방문자 IP
 * @param userAgent
 *            User-Agent
 */
public record AuditRecord(long id, Instant occurredAt, AuditActorType actorType, @Nullable Long actorId,
        @Nullable String actorName, AuditChannel channel, String action, @Nullable String targetType,
        @Nullable String targetId, @Nullable String targetLabel, @Nullable String subjectRef,
        Map<String, @Nullable Object> detail, @Nullable String ip, @Nullable String userAgent) {
}
