package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.comment.internal.CommentRepository.ThreadRow;
import dev.isaacwell.kasl.exposure.Exposures;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurgeGuard;
import dev.isaacwell.kasl.publishing.ContentPurgedEvent;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글의 수명:
 *
 * <ul>
 * <li>글이 영구 삭제되면(휴지통 비우기, 기간 만료, 다시 적용, 휴지통 없이 지우는 기능) 그 글의 댓글 묶음을 통째로 지운다(코어 {@link ContentPurgedEvent}, 지운 트랜잭션 안).
 * 처리 중인 신고나 근거가 "기타"인 자동 삭제 보류가 걸린 댓글만은 지운 것으로 하되 내용을 잠가 두고, 그 이유가 끝나면 비운다.
 * <li>처리 중인 신고가 걸린 댓글이 달린 <b>원본 글</b>은 코어가 영구 삭제하지 않고 남겨 두게 한다({@link #holdsPurge}): 관리자가 댓글의 맥락을 보고 판단한다. 코어는 글을 남겨 둘
 * 때도 같은 알림을 내므로 댓글 쪽의 정리(신고나 보류가 걸린 댓글만 잠가 두고 나머지를 지운다)는 그대로다. 자동 삭제 보류가 걸린 댓글은 원본 글을 붙잡지 않는다: 글은 평소처럼 지워지고 댓글 쪽에는 글의
 * 종류·id·공개 주소·지운 시각만 남는다.
 * <li>매시 45분: 보류가 끝난 잠가 둔 댓글의 내용과 기한이 지난 작성자 IP 해시를 비우고(실행 간격만큼 앞당김), 기한이 지난 방문자 막기, 삭제 확인 링크, 이메일 인증 코드를 지운다.
 * <li>매일 04:20: 답글이 모두 빠진 자리 행을 지우고(처리 중인 신고나 자동 삭제 보류가 걸린 것 제외), 공개 댓글 수를 다시 센다.
 * <li>다시 적용: 닫는 변경({@code comment.close}: 작성자·관리자·정보주체 요구의 삭제, 관리자 숨김, 묶음 파기)을 복원 뒤 다시 건다.
 * </ul>
 */
public class CommentLifecycle implements ReplayHandler, ContentPurgeGuard {

    private static final Logger log = LoggerFactory.getLogger(CommentLifecycle.class);

    /** 매시 정리의 실행 간격. 기한을 이만큼 앞당겨 실제 보관이 정한 기간을 넘지 않게 한다. */
    static final Duration PURGE_INTERVAL = Duration.ofHours(1);

    private final CommentRepository repository;

    private final CommentGuards guards;

    private final CommentEmailCodes emailCodes;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ReportLookup reports;

    private final CommentRetention retention;

    private final CommentProperties properties;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final Supplier<@Nullable Exposures> exposures;

    /**
     * @param repository
     *            댓글 테이블
     * @param guards
     *            도배 방지(막기 정리)
     * @param emailCodes
     *            비회원의 이메일 인증 코드(기한 지난 것 정리)
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param reports
     *            처리 중인 신고 조회
     * @param retention
     *            자동 삭제 보류
     * @param properties
     *            설정(IP 해시 보관 기간)
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param exposures
     *            개인정보 노출 점검. 묶음을 지우면 그 댓글의 점검 행도 지운다. 없으면 {@code null}을 준다
     */
    public CommentLifecycle(CommentRepository repository, CommentGuards guards, CommentEmailCodes emailCodes,
            AuditLog auditLog, ReplayLog replayLog, ReportLookup reports, CommentRetention retention,
            CommentProperties properties, JdbcClient jdbcClient,
            TransactionTemplate transaction, Clock clock, Supplier<@Nullable Exposures> exposures) {
        this.exposures = exposures;
        this.retention = retention;
        this.repository = repository;
        this.guards = guards;
        this.emailCodes = emailCodes;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.reports = reports;
        this.properties = properties;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 원본 글의 영구 삭제 전 확인 ({@link ContentPurgeGuard}): 그 글에 달린 댓글 가운데 처리 중인 신고가 걸린 것이 있으면 글을 남겨 두게 한다. 글 자신에는 신고가 없어도 그렇다.
     * 댓글의 신고가 끝날 때마다 {@link CommentReportTarget#finishDeletion}이 코어에 알려 다시 묻게 한다.
     *
     * <p>
     * 자동 삭제 보류가 걸린 댓글은 원본 글을 남기게 하지 않는다: 댓글의 보류는 그 댓글만 붙잡는다. 영장·요청서가 원글도 덮으면 관리자가 원글에 직접 보류를 건다(보류 화면이 그렇게 안내한다). 원글이
     * 지워지면 보류가 걸린 댓글은 잠가 두고, 원글의 종류·id·공개 주소·지운 시각만 남는다.
     */
    @Override
    public boolean holdsPurge(Owner owner, ContentPurgeCause cause) {
        Optional<ThreadRow> thread = repository.findThread(owner.type(), owner.id());
        if (thread.isEmpty()) {
            return false;
        }
        Set<Long> reported = reports.pendingTargetIds(CommentFeature.TYPE);
        if (reported.isEmpty()) {
            return false;
        }
        return repository.threadRows(thread.get()
                .id())
                .stream()
                .anyMatch(row -> reported.contains(row.id()));
    }

    /** {@link #holdsPurge}가 아무것도 적지 않으므로 같은 답이다. */
    @Override
    public boolean wouldHoldPurge(Owner owner, ContentPurgeCause cause) {
        return holdsPurge(owner, cause);
    }

    /**
     * 글이 영구 삭제되면(또는 영구 삭제가 요청됐지만 코어가 남겨 두면) 그 글의 댓글 묶음을 지운다. 지운 트랜잭션 안에서 불린다(지우기가 실패하면 글의 삭제도 되돌아간다).
     */
    @EventListener
    public void onPurged(ContentPurgedEvent event) {
        purgeThread(event.type(), event.id(), true);
    }

    /**
     * 묶음을 지운다. 처리 중인 신고나 자동 삭제 보류가 걸린 댓글은 지우지 않고 잠가 둔다: 지운 것으로 하되 내용은 남긴다. 신고 처리가 끝나면
     * {@link CommentReportTarget#finishDeletion}이, 보류가 끝나면 매시 정리가 비운다. 잠가 둔 답글의 원 댓글은 내용을 비운 자리 행으로 남긴다(원 댓글을 지우면 답글이
     * 함께 지워진다). 남은 묶음은 글이 없어 어느 화면에도 나오지 않고, 댓글이 모두 빠지면 매일 정리가 지운다.
     */
    private boolean purgeThread(String type, long id, boolean record) {
        Optional<ThreadRow> thread = repository.findThread(type, id);
        if (thread.isEmpty()) {
            return false;
        }
        long threadId = thread.get()
                .id();
        Set<Long> reported = reports.pendingTargetIds(CommentFeature.TYPE);
        // 자동 삭제 보류가 걸린 댓글도 신고 처리 중인 댓글처럼 잠가 둔다
        Set<Long> retained = retention.heldIds();
        List<CommentRow> rows = repository.threadRows(threadId);
        forgetExposures(rows);
        Instant now = clock.instant();
        Set<Long> keep = new LinkedHashSet<>();
        List<Long> newlyHeld = new ArrayList<>();
        Set<Long> parents = new LinkedHashSet<>();
        // 신고 기능의 행을 댓글보다 먼저 잠근다(신고 처리와 같은 순서)
        for (CommentRow row : rows) {
            if (row.deleteHeld()) {
                // 처리 중인 신고도 남길 보류도 없는 잠가 둔 댓글은 묶음과 함께 지운다(보류 때문에 미뤘던 마무리)
                if (!reported.contains(row.id()) && retentionReleased(row, retained)) {
                    continue;
                }
                keep.add(row.id());
            } else if (!row.status()
                    .equals("DELETED") && retained.contains(row.id())) {
                keep.add(row.id());
                newlyHeld.add(row.id());
            } else if (!row.status()
                    .equals("DELETED") && reported.contains(row.id()) && reports.holdDeletion(CommentFeature.TYPE,
                            row
                                    .id(),
                            ReportLookup.DeletionCause.OWNER_PURGED)) {
                keep.add(row.id());
                newlyHeld.add(row.id());
            } else {
                continue;
            }
            Long parentId = row.parentId();
            if (parentId != null) {
                parents.add(parentId);
            }
        }
        int count;
        if (keep.isEmpty()) {
            count = repository.deleteThread(type, id);
        } else {
            repository.lockThread(threadId);
            for (Long held : newlyHeld) {
                repository.holdDelete(held, false, now);
            }
            for (CommentRow row : rows) {
                if (parents.contains(row.id()) && !keep.contains(row.id()) && !row.status()
                        .equals("DELETED")) {
                    repository.softDelete(row.id(), false, now);
                }
            }
            keep.addAll(parents);
            count = repository.deleteThreadExcept(threadId, keep);
            repository.markOwnerPurged(threadId, now);
            repository.recount(threadId);
            if (count == 0 && newlyHeld.isEmpty()) {
                // 이미 글이 지워져 잠가 둔 댓글만 남은 묶음이다(다시 불림): 바뀐 것이 없다
                return false;
            }
        }
        auditLog.record(AuditEntry.builder(CommentAuditAction.THREAD_PURGE)
                .target(type, id)
                .detail("count", count)
                .detail("held", newlyHeld.isEmpty() ? null : newlyHeld.size())
                .build());
        if (record) {
            replayLog.record(Comments.REPLAY_CLOSE, ReplayTarget.of(type, id), Map.of("action", "purge"));
        }
        return true;
    }

    /** 지울 댓글의 노출 점검 행을 함께 지운다: 남으면 다음 밤 점검까지 없는 댓글이 점검 목록과 알림 건수에 들고, 누르면 오류가 난다. 이미 지운 댓글의 행은 지울 때 지웠다. */
    private void forgetExposures(List<CommentRow> rows) {
        Exposures exposureChecks = exposures.get();
        if (exposureChecks == null) {
            return;
        }
        for (CommentRow row : rows) {
            if (!row.status()
                    .equals("DELETED")) {
                exposureChecks.targetDeleted(Owner.of(CommentFeature.TYPE, row.id()));
            }
        }
    }

    /**
     * 매시 정리: 작성 뒤 {@code kasl.comment.ip-hash-retention}이 지난 IP 해시를 비운다(실행 간격만큼 앞당김). 기한이 지난 방문자 막기, 삭제 확인 링크, 이메일 인증
     * 코드를 지운다.
     *
     * <p>
     * 처리 중인 신고(접수, 차단)가 걸린 댓글의 IP 해시는 기한이 지나도 비우지 않는다: 관리자가 신고를 판단할 때 같은 작성자의 다른 댓글을 묶어 보고 그 방문자를 막는 데 쓰는 값이라, 처리가 늦어진
     * 신고일수록 먼저 사라지면 안 된다. 신고가 끝나면 다음 실행이 비운다. 근거가 "기타"인 자동 삭제 보류가 걸린 댓글의 것도 보류가 끝날 때까지 남긴다. 백업에서 복원한 뒤 며칠은 사라진 보류를 다시
     * 등록할 시간을 두느라 IP 해시와 보류 때문에 잠가 둔 내용을 비우지 않는다. 막기·링크·인증 코드의 정리와 작성자가 지운 댓글은 기다리지 않는다.
     *
     * @return 비운 IP 해시의 수
     */
    public int purgeHourly() {
        Instant before = clock.instant()
                .minus(properties.ipHashRetention())
                .plus(PURGE_INTERVAL);
        Set<Long> retained = retention.heldIds();
        if (!retained.isEmpty()) {
            log.info("자동 삭제 보류가 걸린 댓글 {}건은 기한이 지나도 IP 해시와 잠가 둔 내용을 지우지 않습니다", retained.size());
        }
        boolean paused = retention.autoDeletionPaused();
        finishRetentionReleased(retained);
        Integer cleared = transaction.execute(status -> {
            Set<Long> keep = new HashSet<>(reports.pendingTargetIds(CommentFeature.TYPE));
            keep.addAll(retained);
            int hashes = paused ? 0 : repository.clearIpHashes(before, keep);
            guards.purgeExpiredBlocks();
            emailCodes.purgeExpired();
            jdbcClient.sql("DELETE FROM kasl.comment_delete_token WHERE expires_at <= :now")
                    .param("now", Timestamp.from(clock.instant()))
                    .update();
            return hashes;
        });
        return cleared == null ? 0 : cleared;
    }

    /**
     * 자동 삭제 보류 때문에 미뤘던 마무리: 잠가 둔 댓글 가운데 보류가 끝났고(해제·만료) 처리 중인 신고도 없는 것의 내용을 비운다. 작성자가 지운 댓글은 근거가 "기타"인 보류가 남아 있어도 비운다.
     * 보류가 걸린 적이 없는 잠가 둔 댓글은 건드리지 않는다: 신고 처리의 마무리를 놓친 것이라 신고 모듈의 매일 점검이 찾아 알린다.
     */
    private void finishRetentionReleased(Set<Long> retained) {
        Set<Long> reported = reports.pendingTargetIds(CommentFeature.TYPE);
        for (long id : repository.deleteHeldIds()) {
            if (reported.contains(id)) {
                continue;
            }
            transaction.executeWithoutResult(status -> repository.find(id)
                    .filter(row -> row.deleteHeld() && retentionReleased(row, retained) && !reports.hasPendingReport(
                            CommentFeature.TYPE, id))
                    .ifPresent(row -> {
                        repository.lockThread(row.threadId());
                        repository.softDelete(id, false, clock.instant());
                        repository.recount(row.threadId());
                        // 보류가 끝나 잠가 둔 내용을 비웠다: 자동 삭제(글의 영구 삭제·보관 기간)를 미룬 것이라
                        // 미뤄 둔 파기다(개인정보 보호법 제21조 제1항). 파기 기록에 든다
                        auditLog.record(AuditEntry.builder(CommentAuditAction.HELD_PURGE)
                                .target(CommentFeature.TYPE, id)
                                .detail("reason", RetentionHoldOperations.HOLD_ENDED)
                                .build());
                    }));
        }
    }

    /**
     * 보류 때문에 잠가 둔 댓글을 이제 비워도 되는지: 보류가 걸린 적이 있고 지금은 남길 보류가 없다. 작성자가 지운 댓글은 근거가 "기타"인 보류를 남길 까닭으로 보지 않는다. 보류가 걸린 적이 없는 잠가
     * 둔 댓글은 신고 처리의 몫이라 거짓이다.
     *
     * @param retained
     *            자동 삭제를 건너뛸 댓글의 id({@link CommentRetention#heldIds})
     */
    private boolean retentionReleased(CommentRow row, Set<Long> retained) {
        if (!retention.everCovered(row)) {
            return false;
        }
        if (row.deleteHeldByAuthor()) {
            // 본인이 지운 댓글은 "기타" 근거의 보류가 남기지 않는다
            return true;
        }
        // 백업에서 복원한 뒤 며칠: 끝난 것으로 보이는 보류가 백업 뒤에 연장한 것일 수 있다
        return !retained.contains(row.id()) && !retention.covers(row) && !retention.autoDeletionPaused();
    }

    /**
     * 매일 정리: 답글이 모두 빠진 자리 행을 지운다(처리 중인 신고나 자동 삭제 보류가 걸린 행은 남긴다). 글이 영구 삭제된 뒤 잠가 둔 댓글 때문에 남았던 묶음은 댓글이 모두 빠지면 지운다. 공개 댓글
     * 수를 다시 센다.
     *
     * @return 지운 자리 행의 수
     */
    public int cleanupDaily() {
        Integer deleted = transaction.execute(status -> {
            // 자동 삭제 보류가 걸려 잠가 둔 댓글도 자리 행처럼 보이므로(지운 상태) 함께 남긴다
            Set<Long> keep = new HashSet<>(reports.pendingTargetIds(CommentFeature.TYPE));
            keep.addAll(retention.heldIds());
            if (retention.autoDeletionPaused()) {
                // 백업에서 복원한 뒤 며칠: 잠가 둔 댓글의 보류가 사라졌을 수 있다
                keep.addAll(repository.deleteHeldIds());
            }
            int removed = repository.deletePlaceholders(keep);
            repository.deleteEmptyPurgedThreads();
            repository.recountAll();
            return removed;
        });
        return deleted == null ? 0 : deleted;
    }

    // ---- 다시 적용 ----

    @Override
    public String kind() {
        return Comments.REPLAY_CLOSE;
    }

    @Override
    public ReplayResult apply(ReplayRecord record) {
        Object action = record.payload()
                .get("action");
        if ("purge".equals(action)) {
            long ownerId;
            try {
                ownerId = Long.parseLong(record.target()
                        .id());
            } catch (NumberFormatException e) {
                return ReplayResult.skipped("글의 id가 숫자가 아닙니다");
            }
            Boolean purged = transaction.execute(status -> purgeThread(record.target()
                    .type(), ownerId, false));
            return Boolean.TRUE.equals(purged) ? ReplayResult.applied() : ReplayResult.skipped("삭제할 댓글 묶음이 남아 있지 않습니다");
        }
        long commentId;
        try {
            commentId = Long.parseLong(record.target()
                    .id());
        } catch (NumberFormatException e) {
            return ReplayResult.skipped("댓글 id가 숫자가 아닙니다");
        }
        if (CommentNotices.REPLAY_REMOVE_EMAIL.equals(action)) {
            // 백업에서 되살아난 이메일을 다시 지운다(본인이 지운 주소)
            transaction.executeWithoutResult(status -> repository.removeGuestEmail(commentId));
            return ReplayResult.applied();
        }
        if (CommentNotices.REPLAY_REPLY_NOTICE_OFF.equals(action)) {
            transaction.executeWithoutResult(status -> repository.setReplyNotice(commentId, false));
            return ReplayResult.applied();
        }
        Boolean applied = transaction.execute(status -> {
            Optional<CommentRow> row = repository.find(commentId);
            if (row.isEmpty() || row.get()
                    .status()
                    .equals("DELETED")) {
                return false;
            }
            // 작성자의 삭제는 복원 뒤에도 같은 규칙을 따른다: 처리 중인 신고가 있으면 비우지 않고 잠가 둔다
            boolean byAuthor = !"hide".equals(action) && "author".equals(record.payload()
                    .get("by"));
            // 탈퇴 회원 글의 정보주체 요구로 지운 댓글도 처리 중인 신고가 있으면 잠가 둔다
            boolean authorSide = byAuthor || (!"hide".equals(action) && "privacy".equals(record.payload()
                    .get("by")));
            boolean hold = authorSide && reports.holdDeletion(CommentFeature.TYPE, commentId,
                    ReportLookup.DeletionCause.AUTHOR);
            repository.lockThread(row.get()
                    .threadId());
            if ("hide".equals(action)) {
                if (row.get()
                        .status()
                        .equals("HIDDEN")) {
                    return false;
                }
                repository.setStatus(commentId, "HIDDEN", clock.instant());
            } else if (hold) {
                repository.holdDelete(commentId, authorSide, clock.instant());
            } else {
                repository.softDelete(commentId, false, clock.instant());
            }
            repository.recount(row.get()
                    .threadId());
            return true;
        });
        return Boolean.TRUE.equals(applied) ? ReplayResult.applied() : ReplayResult.skipped("없거나 이미 닫힌 댓글");
    }
}
