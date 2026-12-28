package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.jspecify.annotations.Nullable;

/**
 * 복원 뒤 다시 적용: IP 차단 규칙의 추가와 해제 ({@code docs/manual/operator/06-backup-restore.md} "다시 적용 순서").
 *
 * <p>
 * 복원된 DB에는 백업 뒤에 넣은 차단 규칙이 없다. 기록에 든 대역·적용 범위·만료일로 다시 만든다. 해제도 기록대로 다시 한다: 추가만 다시 적용하면 관리자가 사유를 적고 푼 차단이 되살아난 채 남는다.
 * 기록은 시간순으로 적용되므로 "추가 → 해제"는 끝에 없는 상태가 된다. 여러 번 실행해도 결과가 같다.
 */
public final class IpBlockReplayHandlers {

    private IpBlockReplayHandlers() {
    }

    /**
     * 차단 규칙 추가의 처리기.
     */
    public static ReplayHandler add(IpAccess ipAccess) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return IpAccess.REPLAY_BLOCK_ADD;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                if (!(record.payload()
                        .get("range") instanceof String range)) {
                    return ReplayResult.skipped("기록에 대역이 없습니다");
                }
                IpRuleScope scope;
                Instant expiresAt;
                try {
                    scope = record.payload()
                            .get("scope") instanceof String text ? IpRuleScope.valueOf(text) : IpRuleScope.ADMIN;
                    expiresAt = parseInstant(record.payload()
                            .get("expiresAt"));
                } catch (IllegalArgumentException | DateTimeParseException e) {
                    return ReplayResult.skipped("기록의 적용 범위나 만료일을 읽을 수 없습니다");
                }
                boolean restored;
                try {
                    restored = ipAccess.restoreBlockForReplay(range, scope, expiresAt);
                } catch (IllegalArgumentException e) {
                    return ReplayResult.skipped("기록의 대역을 읽을 수 없습니다");
                }
                return restored ? ReplayResult.applied() : ReplayResult.skipped("이미 있는 차단이거나 만료일이 지났습니다");
            }
        };
    }

    /**
     * 차단 규칙 해제의 처리기.
     */
    public static ReplayHandler remove(IpAccess ipAccess) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return IpAccess.REPLAY_BLOCK_REMOVE;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                if (!(record.payload()
                        .get("range") instanceof String range)) {
                    return ReplayResult.skipped("기록에 대역이 없습니다");
                }
                boolean removed;
                try {
                    removed = ipAccess.removeBlockForReplay(range);
                } catch (IllegalArgumentException e) {
                    return ReplayResult.skipped("기록의 대역을 읽을 수 없습니다");
                }
                return removed ? ReplayResult.applied() : ReplayResult.skipped("이미 없는 차단입니다");
            }
        };
    }

    private static @Nullable Instant parseInstant(@Nullable Object value) {
        return value instanceof String text ? Instant.parse(text) : null;
    }
}
