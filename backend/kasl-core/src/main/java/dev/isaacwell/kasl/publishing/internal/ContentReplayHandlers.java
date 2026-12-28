package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.time.Clock;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * 복원 뒤 다시 적용의 처리기: 공개 해제, 휴지통 이동, 영구 삭제. 백업 뒤에 내리거나 지운 글이 복원된 DB에서 다시 공개돼 있지 않게 한다.
 *
 * <p>
 * 모두 닫는 쪽으로만 움직이고 여러 번 실행해도 결과가 같다. 종류가 등록돼 있지 않거나(기능을 없앴다) 글이 복원된 DB에 없으면 건너뛴다. 기록의 상태 값을 읽을 수 없으면 더 닫힌 쪽(숨김)으로 한다.
 */
public class ContentReplayHandlers {

    private final ContentTypes types;

    private final ContentTables tables;

    private final TrashOperations trash;

    private final StoredFiles files;

    private final FileOwnerTypes ownerTypes;

    private final Clock clock;

    public ContentReplayHandlers(ContentTypes types, ContentTables tables, TrashOperations trash, StoredFiles files,
            FileOwnerTypes ownerTypes, Clock clock) {
        this.types = types;
        this.tables = tables;
        this.trash = trash;
        this.files = files;
        this.ownerTypes = ownerTypes;
        this.clock = clock;
    }

    public ReplayHandler unpublish() {
        return handler(Publishing.REPLAY_UNPUBLISH, this::unpublish);
    }

    public ReplayHandler trash() {
        return handler(TrashOperations.REPLAY_TRASH,
                (type, record) -> type.trashable() && trash.trashForReplay(type, id(record))
                        ? ReplayResult.applied()
                        : ReplayResult.skipped("없거나 이미 휴지통에 있는 글"));
    }

    public ReplayHandler purge() {
        return handler(TrashOperations.REPLAY_PURGE, (type, record) -> trash.purgeForReplay(type, id(record))
                ? ReplayResult.applied()
                : ReplayResult.skipped("없는 글"));
    }

    /**
     * 마무리: 파일 쪽에는 공개로 적혀 있는데 글은 공개가 아닌 소유자를 비공개로 맞춘다. 파일의 공개 상태 재계산과 전체 캐시 퍼지보다 먼저 돈다.
     */
    public ReplayFinisher ownerVisibilitySync() {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "content-visibility-sync";
            }

            @Override
            public void finish(ReplayReport report) {
                for (ContentType<?> type : types.all()) {
                    if (!type.publishable() || ownerTypes.find(type.type())
                            .isEmpty()) {
                        continue;
                    }
                    for (Long id : tables.staleKnownPublic(type)) {
                        files.setOwnerVisibility(Owner.of(type.type(), id), OwnerVisibility.PRIVATE);
                    }
                }
            }
        };
    }

    /**
     * 마무리: 휴지통에 있는 글의 보관 기간을 복원한 때부터 다시 잰다({@link TrashOperations#restartRetention}). 휴지통을 쓰는 모든 종류에 적용된다.
     */
    public ReplayFinisher trashDeadlines() {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "content-trash-deadlines";
            }

            @Override
            public void finish(ReplayReport report) {
                trash.restartRetention();
            }
        };
    }

    private ReplayResult unpublish(ContentType<?> type, ReplayRecord record) {
        if (!type.publishable()) {
            return ReplayResult.skipped("공개 상태가 없는 종류");
        }
        long id = id(record);
        PublishStatus status = PublishStatus.HIDDEN;
        boolean readable = true;
        Object recorded = record.payload()
                .get("status");
        if (PublishStatus.DRAFT.name()
                .equals(recorded)) {
            status = PublishStatus.DRAFT;
        } else if (!PublishStatus.HIDDEN.name()
                .equals(recorded)) {
            readable = false;
        }
        if (tables.unpublish(type, id, status, clock.instant()) == 0) {
            return ReplayResult.skipped("없거나 이미 내린 글");
        }
        if (ownerTypes.find(type.type())
                .isPresent()) {
            files.setOwnerVisibility(Owner.of(type.type(), id), OwnerVisibility.PRIVATE);
        }
        tables.clearBlocked(type.type(), id);
        return readable ? ReplayResult.applied() : ReplayResult.appliedClosed("상태 값을 읽을 수 없어 숨김으로 내림");
    }

    private static long id(ReplayRecord record) {
        return Long.parseLong(record.target()
                .id());
    }

    private ReplayHandler handler(String kind, BiFunction<ContentType<?>, ReplayRecord, ReplayResult> body) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return kind;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                Optional<ContentType<?>> type = types.find(record.target()
                        .type());
                if (type.isEmpty()) {
                    return ReplayResult.skipped("등록되지 않은 콘텐츠 종류");
                }
                try {
                    Long.parseLong(record.target()
                            .id());
                } catch (NumberFormatException e) {
                    return ReplayResult.skipped("대상 id를 읽을 수 없음");
                }
                return body.apply(type.get(), record);
            }
        };
    }
}
