package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.DescriptionRequiredException;
import dev.isaacwell.kasl.files.DescriptionGaps;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * 글의 공개 상태를 바꾸는 한 곳.
 *
 * <pre>
 * &#64;Transactional
 * public NoticeDetail publish(long id) {
 *     Notice notice = repository.findById(id)
 *             .orElseThrow(NotFoundException::new);
 *     publishing.change(notice, PublishStatus.PUBLISHED);
 *     return NoticeDetail.from(notice);
 * }
 * </pre>
 *
 * <p>
 * 한 번의 호출이 함께 하는 일:
 * <ul>
 * <li>공개할 때: 설명이 끝나지 않은 이미지가 있으면 거부한다({@link DescriptionRequiredException}, 409). 이미지만 빼고 공개하지 않는다.
 * <li>연결된 파일의 공개 범위를 맞춘다({@code StoredFiles.setOwnerVisibility}). 공개에서 내려간 파일은 커밋 뒤에 캐시에서 지워진다.
 * <li>감사 기록을 남긴다.
 * <li>공개·예약을 내리는 변경은 복원 뒤 다시 적용 기록에 남긴다. 백업을 복원해도 내린 글이 다시 공개되지 않는다.
 * <li>{@link PublishStatusChangedEvent}를 낸다.
 * </ul>
 * 기능 코드는 엔티티의 상태를 직접 바꿀 수 없고(바꾸는 메소드가 없다), 파일 공개 범위·감사·다시 적용 기록을 따로 부르지 않는다.
 */
@Transactional
public class Publishing {

    /** 다시 적용 기록의 종류: 공개 해제. 값에 내린 상태({@code status})가 있다. */
    public static final String REPLAY_UNPUBLISH = "content.unpublish";

    private final ContentTypes types;

    private final FileOwnerTypes ownerTypes;

    private final StoredFileOperations files;

    private final ContentTables tables;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ApplicationEventPublisher events;

    private final Clock clock;

    /**
     * @param types
     *            등록된 콘텐츠 종류
     * @param ownerTypes
     *            등록된 파일 소유자 종류. 파일을 쓰지 않는 종류는 파일 공개 범위를 건드리지 않는다
     * @param files
     *            파일
     * @param tables
     *            예약 공개 실패 기록
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param events
     *            상태 변경 알림을 낼 곳
     * @param clock
     *            현재 시각의 출처
     */
    public Publishing(ContentTypes types, FileOwnerTypes ownerTypes, StoredFileOperations files, ContentTables tables,
            AuditLog auditLog, ReplayLog replayLog, ApplicationEventPublisher events, Clock clock) {
        this.types = types;
        this.ownerTypes = ownerTypes;
        this.files = files;
        this.tables = tables;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.events = events;
        this.clock = clock;
    }

    /**
     * 공개 상태를 바꾼다. 이미 그 상태면 아무것도 하지 않는다.
     *
     * @param entity
     *            저장된(id가 있는) 글
     * @param target
     *            바꿀 상태. 예약({@code SCHEDULED})은 시각이 필요하므로 {@link #schedule}로 건다
     * @throws DescriptionRequiredException
     *             공개하려는데 설명이 끝나지 않은 이미지가 있을 때
     */
    public void change(Publishable entity, PublishStatus target) {
        if (target == PublishStatus.SCHEDULED) {
            throw new IllegalArgumentException("예약 공개는 schedule(entity, 시각)으로 하세요");
        }
        PublishStatus from = entity.getStatus();
        if (from == target) {
            return;
        }
        ContentType<?> type = types.require(entity);
        long id = requireId(entity);
        if (target == PublishStatus.PUBLISHED) {
            requireDescribed(type, id);
            Instant publishedAt = entity.getPublishedAt();
            entity.applyStatus(target, publishedAt == null ? clock.instant() : publishedAt, null);
        } else {
            entity.applyStatus(target, entity.getPublishedAt(), null);
        }
        settle(type, entity, id, from, target, null);
    }

    /**
     * 예약 공개를 건다. 그 시각이 되면 예약 작업이 {@code change(entity, PUBLISHED)}와 같은 경로로 공개한다. 그 전에는 글도 파일도 비공개다.
     *
     * <p>
     * 설명이 끝나지 않은 이미지가 있어도 예약은 걸 수 있다(그 시각까지 채우면 된다). 그때도 남아 있으면 공개하지 않고 {@link #blockedSchedules}에 남긴다.
     *
     * @throws InvalidInputException
     *             시각이 지금보다 뒤가 아닐 때
     */
    public void schedule(Publishable entity, Instant publishAt) {
        if (!publishAt.isAfter(clock.instant())) {
            throw InvalidInputException.of("publishAt", "kasl.publishing.error.schedule-in-past");
        }
        ContentType<?> type = types.require(entity);
        long id = requireId(entity);
        PublishStatus from = entity.getStatus();
        Instant previous = entity.getScheduledAt();
        entity.applyStatus(PublishStatus.SCHEDULED, entity.getPublishedAt(), publishAt);
        settle(type, entity, id, from, PublishStatus.SCHEDULED, publishAt);
        // 공개 중인 글을 예약으로 돌리거나 예약을 뒤로 미룬 것도 닫는 변경이다: 복원하면 그 글이 다시 공개되거나
        // 앞선 시각에 공개된다. 다시 적용은 예약을 되살리지 않고 임시 글로 내린다(다시 예약하는 것은 관리자가 한다)
        boolean postponed = from == PublishStatus.SCHEDULED && previous != null && publishAt.isAfter(previous);
        if (from == PublishStatus.PUBLISHED || postponed) {
            replayLog.record(REPLAY_UNPUBLISH, ReplayTarget.of(type.type(), id),
                    Map.of("status", PublishStatus.DRAFT.name(), "rescheduled", true));
        }
    }

    /**
     * 관리자 API가 받은 상태 변경 요청을 적용한다: 버전을 대조하고 {@link #change}나 {@link #schedule}을 부른다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 글을 고쳤을 때
     * @throws InvalidInputException
     *             예약인데 시각이 없거나 지났을 때
     */
    public void apply(Publishable entity, PublishStatusRequest request) {
        if (entity.getVersion() != request.version()) {
            throw new ConflictException();
        }
        if (request.status() == PublishStatus.SCHEDULED) {
            Instant publishAt = request.publishAt();
            if (publishAt == null) {
                throw InvalidInputException.of("publishAt", "kasl.publishing.error.schedule-time-required");
            }
            schedule(entity, publishAt);
        } else {
            change(entity, request.status());
        }
    }

    /**
     * 공개 중인 글을 고친 뒤에 부른다: 고치면서 설명이 끝나지 않은 이미지가 생겼으면 거부한다. 공개가 아닌 글에는 아무것도 하지 않는다.
     *
     * <p>
     * 본문의 이미지는 {@code HtmlBodies.save}가 이미 본다. 대표 이미지처럼 {@code StoredFiles.link}로 직접 붙이는 자리가 있는 기능이 저장 끝에 부른다.
     *
     * @throws DescriptionRequiredException
     *             공개 중인 글에 설명이 끝나지 않은 이미지가 있을 때
     */
    public void verify(Publishable entity) {
        if (entity.getStatus() == PublishStatus.PUBLISHED) {
            requireDescribed(types.require(entity), requireId(entity));
        }
    }

    /**
     * 이 글을 지금 공개하려 하면 걸릴, 설명이 끝나지 않은 이미지의 수. 0이면 공개할 수 있다. 화면이 공개 버튼 옆에 미리 알리거나, 예약 작업이 공개 전에 본다.
     */
    @Transactional(readOnly = true)
    public int missingDescriptions(Publishable entity) {
        ContentType<?> type = types.require(entity);
        if (ownerTypes.find(type.type())
                .isEmpty()) {
            return 0;
        }
        DescriptionGaps gaps = files.descriptionGaps(Owner.of(type.type(), requireId(entity)));
        return gaps.requested() + gaps.undecided();
    }

    /**
     * 예약 시각이 됐지만 공개하지 못한 글들. 대시보드가 알린다.
     */
    @Transactional(readOnly = true)
    public List<BlockedSchedule> blockedSchedules() {
        return tables.blocked();
    }

    /**
     * 글 하나의 제목(대시보드의 예약 공개 실패 목록이 쓴다). 글이 없으면 {@code null}.
     */
    @Transactional(readOnly = true)
    public @Nullable String titleOf(ContentType<?> type, long id) {
        return tables.title(type, id)
                .orElse(null);
    }

    private void settle(ContentType<?> type, Publishable entity, long id, PublishStatus from, PublishStatus to,
            @Nullable Instant scheduledAt) {
        if (ownerTypes.find(type.type())
                .isPresent()) {
            files.setOwnerVisibility(Owner.of(type.type(), id),
                    to == PublishStatus.PUBLISHED && type.openToPublic(id)
                            ? OwnerVisibility.PUBLIC
                            : OwnerVisibility.PRIVATE);
        }
        tables.clearBlocked(type.type(), id);
        boolean closing = from == PublishStatus.PUBLISHED || from == PublishStatus.SCHEDULED;
        if (closing && to != PublishStatus.PUBLISHED && to != PublishStatus.SCHEDULED) {
            replayLog.record(REPLAY_UNPUBLISH, ReplayTarget.of(type.type(), id), Map.of("status", to.name()));
        }
        ContentAuditAction action = switch (to) {
            case PUBLISHED -> ContentAuditAction.PUBLISH;
            case SCHEDULED -> ContentAuditAction.SCHEDULE;
            case DRAFT, HIDDEN -> ContentAuditAction.UNPUBLISH;
        };
        AuditEntry.Builder entry = AuditEntry.builder(action)
                .target(type.type(), id, type.titleOf(entity))
                .detail("from", from.name())
                .detail("to", to.name());
        if (scheduledAt != null) {
            entry.detail("scheduled_at", scheduledAt.toString());
        }
        auditLog.record(entry.build());
        events.publishEvent(new PublishStatusChangedEvent(type.type(), id, from, to));
    }

    private void requireDescribed(ContentType<?> type, long id) {
        if (ownerTypes.find(type.type())
                .isEmpty()) {
            return;
        }
        DescriptionGaps gaps = files.descriptionGaps(Owner.of(type.type(), id));
        if (gaps.blocksPublishing()) {
            throw new DescriptionRequiredException(gaps.requested() + gaps.undecided());
        }
    }

    private static long requireId(Publishable entity) {
        Long id = entity.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 글의 공개 상태는 바꿀 수 없습니다(먼저 저장하세요)");
        }
        return id;
    }
}
