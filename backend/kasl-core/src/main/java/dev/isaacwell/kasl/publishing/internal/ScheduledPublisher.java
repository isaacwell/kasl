package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.publishing.ContentAuditAction;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishable;
import dev.isaacwell.kasl.publishing.Publishing;
import jakarta.persistence.EntityManager;
import dev.isaacwell.kasl.trash.Trashable;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 예약 공개: 예약 시각이 된 글을 일반 공개와 <b>같은 경로</b>({@code Publishing.change})로 공개한다.
 *
 * <p>
 * 글마다 트랜잭션을 따로 연다. 한 글이 실패해도 나머지는 공개된다. 설명이 끝나지 않은 이미지가 있어 공개하지 못한 글은 예약 상태로 두고 {@code kasl.scheduled_publish_failure}에
 * 한 번 적는다 (감사 기록도 그때 한 번). 다음 실행에서 다시 보므로 관리자가 설명을 채우면 다음 분에 공개된다.
 */
public class ScheduledPublisher {

    private static final Logger log = LoggerFactory.getLogger(ScheduledPublisher.class);

    private final ContentTypes types;

    private final ContentTables tables;

    private final Publishing publishing;

    private final AuditLog auditLog;

    private final EntityManager entityManager;

    private final TransactionTemplate transactions;

    private final Clock clock;

    public ScheduledPublisher(ContentTypes types, ContentTables tables, Publishing publishing, AuditLog auditLog,
            EntityManager entityManager, PlatformTransactionManager transactionManager, Clock clock) {
        this.types = types;
        this.tables = tables;
        this.publishing = publishing;
        this.auditLog = auditLog;
        this.entityManager = entityManager;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 예약 시각이 된 글을 공개한다.
     *
     * @return 공개한 글의 수
     */
    public int publishDue() {
        int published = 0;
        for (ContentType<?> type : types.all()) {
            if (!type.publishable()) {
                continue;
            }
            Instant now = clock.instant();
            for (Long id : tables.dueScheduled(type, now)) {
                try {
                    if (publishIfDue(type, id)) {
                        published++;
                    }
                } catch (RuntimeException e) {
                    log.warn("예약 공개에 실패했습니다: {}#{} ({})", type.type(), id, e.getClass()
                            .getSimpleName());
                }
            }
        }
        return published;
    }

    /**
     * 글 하나를 자기 트랜잭션에서 다시 읽어, 지금도 공개할 예약 글이면 공개한다. 목록을 읽은 뒤에 글이 바뀌었을 수 있으므로(예약 취소, 휴지통 이동) 상태를 모두 다시 본다.
     *
     * @return 공개했으면 참
     */
    public boolean publishIfDue(ContentType<?> type, long id) {
        return Boolean.TRUE.equals(transactions.execute(status -> publish(type, id)));
    }

    private boolean publish(ContentType<?> type, long id) {
        Object found = entityManager.find(type.entityClass(), id);
        if (!(found instanceof Publishable entity) || entity.getStatus() != PublishStatus.SCHEDULED) {
            return false;
        }
        // 휴지통의 글은 엔티티의 @SQLRestriction 때문에 여기까지 오지 않는다. 그 표시를 빠뜨린 엔티티에서도
        // 휴지통의 글이 공개되지 않게 한 번 더 본다
        if (found instanceof Trashable trashable && trashable.getDeletedAt() != null) {
            return false;
        }
        Instant scheduledAt = entity.getScheduledAt();
        if (scheduledAt == null || scheduledAt.isAfter(clock.instant())) {
            return false;
        }
        // 공개를 시도해 예외로 알면 이 트랜잭션이 되돌려져 실패를 적을 수 없다. 먼저 본다.
        int missing = publishing.missingDescriptions(entity);
        if (missing > 0) {
            if (tables.recordBlocked(type.type(), id, clock.instant(), missing)) {
                auditLog.record(AuditEntry.builder(ContentAuditAction.SCHEDULE_BLOCKED)
                        .target(type.type(), id, type.titleOf(entity))
                        .detail("image_count", missing)
                        .build());
            }
            return false;
        }
        publishing.change(entity, PublishStatus.PUBLISHED);
        return true;
    }
}
