package dev.isaacwell.kasl.member.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 예약 정지 ({@code kasl.member_scheduled_suspension}). 기관 등의 요청(저작권법 제133조의2 ② 계정 정지 명령, 제133조의3 시정권고)으로 정한 기간 정지를 시작 시각에
 * 걸고 끝 시각에 푼다. 통지는 신고 모듈이 예약하기 전에 한다.
 *
 * <ul>
 * <li>시작: 기간 안에 회원이 활성이면 정지하고 세션을 모두 끝낸다(관리자 정지와 같다). 감사 {@code member.suspend}({@code source})와 다시 적용 기록을 남긴다. 시작 시각에
 * 활성이 아니면(다른 까닭의 정지, 보호자 동의 필요, 승인 대기) 끝 시각까지 매시 다시 보고, 그사이 활성이 되면 그때 정지한다({@code started_at}은 실제로 정지한 시각. 다른 예약에서 정지를
 * 넘겨받았으면 그 예약이 정지한 시각).
 * <li>끝: 이 예약이 정지했고 그 뒤 회원의 상태가 바뀌지 않았을 때만 푼다(관리자가 풀었다가 다른 까닭으로 다시 정지했으면 그대로 둔다). 같은 회원의 다른 예약이 기간 안인데 이 정지 때문에 아직 걸리지
 * 못했으면 풀지 않고 그 예약에 정지를 넘긴다. 감사 {@code member.resume}({@code source}). 푼 회원에게 다시 로그인할 수 있다고 메일로 알린다(관리자가 풀 때와 같다).
 * <li>관리자가 정지를 풀면 그때 정지하고 있던 예약만 푼 것이다. 아직 걸리지 않은 다른 예약은 그대로 남아 다음 실행이 정지한다.
 * <li>복원 뒤: 다시 적용 기록에 기간과 근거를 함께 남겨, 백업에 없는 예약도 되살리고 끝 시각에 푼다({@link #startForReplay}).
 * <li>요청이 나뉘면 예약은 정지할 회원의 글이 있는 요청을 따라간다({@link #move}). 다시 적용은 처음 예약한 요청의 번호로 찾으므로 나누기 전의 백업으로 돌아가도 같은 예약을 찾는다.
 * <li>취소: 요청이 철회되면 그 요청의 예약을 끝낸다({@link #cancel}). 이미 정지했으면 끝과 같은 규칙으로 푼다.
 * </ul>
 */
public class MemberScheduledSuspensions {

    private static final AuditActor ACTOR = AuditActor.system("member-scheduled-suspension");

    private final MemberRepository members;

    private final MemberSessions sessions;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final MemberMails mails;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param members
     *            회원 저장소
     * @param sessions
     *            세션
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param mails
     *            회원 메일
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberScheduledSuspensions(MemberRepository members, MemberSessions sessions, AuditLog auditLog,
            ReplayLog replayLog, MemberMails mails, JdbcClient jdbcClient, TransactionTemplate transaction,
            Clock clock) {
        this.members = members;
        this.sessions = sessions;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.mails = mails;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 정지를 예약한다. 부른 쪽의 트랜잭션이 있으면 그 안에서 기록한다.
     *
     * @return 예약했으면 참. 없는 회원이면 거짓
     */
    public boolean schedule(long memberId, Instant startsAt, Instant endsAt, String source, long requestId) {
        return Boolean.TRUE.equals(transaction.execute(status -> insert(memberId, startsAt, endsAt, source,
                requestId) != null));
    }

    /** @return 새 예약의 id. 없는 회원이면 빈 값 */
    private @Nullable Long insert(long memberId, Instant startsAt, Instant endsAt, String source, long requestId) {
        if (members.findById(memberId)
                .isEmpty()) {
            return null;
        }
        Long id = jdbcClient.sql("""
                INSERT INTO kasl.member_scheduled_suspension (member_id, starts_at, ends_at, source, request_id,
                                                              first_request_id, created_at)
                VALUES (:memberId, :startsAt, :endsAt, :source, :requestId, :requestId, :now)
                RETURNING id
                """)
                .param("memberId", memberId)
                .param("startsAt", Timestamp.from(startsAt))
                .param("endsAt", Timestamp.from(endsAt))
                .param("source", source)
                .param("requestId", requestId)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
        auditLog.record(AuditEntry.builder(MemberAuditAction.SUSPENSION_SCHEDULE)
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("source", source)
                .detail("requestId", requestId == 0 ? null : requestId)
                .detail("startsAt", startsAt.toString())
                .detail("endsAt", endsAt.toString())
                .build());
        return id;
    }

    /**
     * 예약 실행(매시 7분): {@link #apply()}를 잠금 안에서 부른다. 정지는 0시(한국 시간)에 시작하도록 예약되므로 늦어도 그날 0시 7분에 걸린다.
     */
    @Scheduled(cron = "0 7 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.scheduled-suspension", lockAtMostFor = "PT10M", lockAtLeastFor = "PT20S")
    public void runApply() {
        apply();
    }

    /**
     * 기간 안인데 아직 정지하지 못한 예약을 걸고(회원이 활성일 때), 끝 시각이 된 예약을 끝낸다.
     *
     * @return 정지하거나 끝낸 예약의 수
     */
    public int apply() {
        Instant now = clock.instant();
        int done = 0;
        for (long id : due("""
                ended_at IS NULL AND started_at IS NULL AND starts_at <= :now AND ends_at > :now
                """, now)) {
            done += start(id, now) ? 1 : 0;
        }
        for (long id : due("ended_at IS NULL AND ends_at <= :now", now)) {
            done += finish(id, now, false) ? 1 : 0;
        }
        return done;
    }

    /**
     * 요청이 철회되어 그 요청의 예약 정지를 거둔다. 아직 시작하지 않은 예약은 걸지 않고, 이 예약이 정지한 회원은 끝 시각과 같은 규칙으로 푼다. 부른 쪽의 트랜잭션이 있으면 그 안에서 처리한다.
     *
     * @return 거둔 예약의 수
     */
    public int cancel(String source, long requestId) {
        Instant now = clock.instant();
        List<Long> ids = jdbcClient.sql("""
                SELECT id FROM kasl.member_scheduled_suspension
                 WHERE source = :source AND request_id = :requestId AND ended_at IS NULL ORDER BY id
                """)
                .param("source", source)
                .param("requestId", requestId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
        int done = 0;
        for (long id : ids) {
            done += finish(id, now, true) ? 1 : 0;
        }
        return done;
    }

    /**
     * 요청의 글이 나뉘어 그 회원의 예약을 새 요청에 잇는다. 부른 쪽의 트랜잭션이 있으면 그 안에서 처리한다.
     *
     * @return 옮긴 예약의 수
     */
    public int move(String source, long fromRequestId, long toRequestId, Set<Long> memberIds) {
        return jdbcClient.sql("""
                UPDATE kasl.member_scheduled_suspension SET request_id = :to
                 WHERE source = :source AND request_id = :from AND member_id IN (:memberIds)
                """)
                .param("to", toRequestId)
                .param("source", source)
                .param("from", fromRequestId)
                .param("memberIds", memberIds)
                .update();
    }

    private List<Long> due(@CompileTimeConstant String condition, Instant now) {
        return jdbcClient.sql("SELECT id FROM kasl.member_scheduled_suspension WHERE " + condition + " ORDER BY id")
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private boolean start(long id, Instant now) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Row row = lock(id, "ended_at IS NULL AND started_at IS NULL");
            if (row == null) {
                return false;
            }
            // 활성이 아니면(다른 까닭의 정지, 보호자 동의 필요, 승인 대기) 다음 실행에서 다시 본다
            if (!members.changeStatus(row.memberId(), MemberStatus.ACTIVE, MemberStatus.SUSPENDED, null, now)) {
                return false;
            }
            sessions.endAll(row.memberId(), null);
            members.deleteEmailChanges(row.memberId());
            // 닫는 변경이라 복원 뒤에 다시 적용한다
            recordForReplay(row);
            auditLog.record(AuditEntry.builder(MemberAuditAction.SUSPEND)
                    .actor(ACTOR)
                    .target(MemberFeature.MEMBER_TYPE, row.memberId())
                    .subjectRef(MemberFeature.subjectRef(row.memberId()))
                    .detail("source", row.source())
                    .detail("requestId", requestId(row))
                    .detail("until", row.endsAt()
                            .toString())
                    .build());
            jdbcClient.sql("""
                    UPDATE kasl.member_scheduled_suspension SET started_at = :now WHERE id = :id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
            return true;
        }));
    }

    private boolean finish(long id, Instant now, boolean cancelled) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Row row = lock(id, "ended_at IS NULL");
            if (row == null) {
                return false;
            }
            Instant startedAt = row.startedAt();
            if (startedAt != null) {
                release(id, row, startedAt, now, cancelled);
            }
            jdbcClient.sql("UPDATE kasl.member_scheduled_suspension SET ended_at = :now WHERE id = :id")
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
            return true;
        }));
    }

    /**
     * 끝나는 예약이 건 정지를 푼다. 기다리는 다른 예약이 있으면 풀지 않고 넘긴다. 그 정지가 이미 끝났으면(관리자가 풀었다) 아무것도 하지 않는다: 기다리는 예약은 다음 실행이 정지한다.
     */
    private void release(long id, Row row, Instant startedAt, Instant now, boolean cancelled) {
        // 잠그는 순서는 정지할 때와 같다: 예약 행 다음에 회원 행
        Long next = lockWaiting(row.memberId(), id, now);
        if (!stillSuspendedSince(row.memberId(), startedAt)) {
            return;
        }
        if (next != null) {
            handOver(next, startedAt);
            return;
        }
        if (members.changeStatus(row.memberId(), MemberStatus.SUSPENDED, MemberStatus.ACTIVE, null, now)) {
            auditLog.record(AuditEntry.builder(MemberAuditAction.RESUME)
                    .actor(ACTOR)
                    .target(MemberFeature.MEMBER_TYPE, row.memberId())
                    .subjectRef(MemberFeature.subjectRef(row.memberId()))
                    .detail("source", row.source())
                    .detail("requestId", requestId(row))
                    .detail("cancelled", cancelled ? Boolean.TRUE : null)
                    .detail("memberNoticeSent", true)
                    .build());
            members.findById(row.memberId())
                    .ifPresent(member -> mails.resumed(member.email(), member.locale()));
        }
    }

    /**
     * 정지를 넘겨받을 예약을 찾아 잠근다: 같은 회원의 기간 안인 예약 가운데 아직 걸리지 않은 것. 이미 시작한 예약은 고르지 않는다: 회원은 활성일 때만 새로 정지되므로, 먼저 시작하고 끝나지 않은 예약은
     * 관리자가 푼 것이다.
     */
    private @Nullable Long lockWaiting(long memberId, long id, Instant now) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.member_scheduled_suspension
                 WHERE member_id = :memberId AND id <> :id AND ended_at IS NULL AND started_at IS NULL
                   AND starts_at <= :now AND ends_at > :now
                 ORDER BY ends_at DESC LIMIT 1 FOR UPDATE
                """)
                .param("memberId", memberId)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional()
                .orElse(null);
    }

    /** 끝나는 예약이 건 정지를 다른 예약에 넘긴다(그 예약의 끝에 푼다). 앞 정지의 기록은 기간이 끝나 다시 적용되지 않으므로 넘겨받은 예약의 기록도 남긴다. */
    private void handOver(long next, Instant startedAt) {
        Row row = lock(next, "ended_at IS NULL");
        if (row != null) {
            recordForReplay(row);
        }
        jdbcClient.sql("UPDATE kasl.member_scheduled_suspension SET started_at = :startedAt WHERE id = :id")
                .param("startedAt", Timestamp.from(startedAt))
                .param("id", next)
                .update();
    }

    /**
     * 이 예약이 건 정지가 그대로 이어지고 있는지(관리자가 풀었거나, 풀었다가 다른 까닭으로 다시 정지했으면 거짓). 복원 뒤 본인 확인이 필요하다는 표시가 붙은 정지는 관리자만 푼다. 회원 행을 잠가,
     * 넘기거나 푸는 사이에 상태가 바뀌지 않게 한다.
     */
    private boolean stillSuspendedSince(long memberId, Instant startedAt) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.member
                 WHERE id = :id AND status = 'SUSPENDED' AND NOT identity_check
                   AND status_changed_at <= :startedAt FOR UPDATE
                """)
                .param("id", memberId)
                .param("startedAt", Timestamp.from(startedAt))
                .query(Long.class)
                .optional()
                .isPresent();
    }

    private void recordForReplay(Row row) {
        replayLog.record(MemberAdminService.REPLAY_SUSPEND, ReplayTarget.of(MemberFeature.MEMBER_TYPE, row.memberId()),
                Map.of("startsAt", row.startsAt()
                        .toString(), "endsAt",
                        row.endsAt()
                                .toString(),
                        "source", row.source(), "requestId", row.firstRequestId()));
    }

    /**
     * 다시 적용: 기간을 정한 정지. 예약이 백업에 없으면 새로 만든다. 요청 번호는 백업에 없던 것이라 새 요청이 다시 쓸 수 있으므로 0으로 둔다(남의 요청을 철회할 때 풀리지 않게). 정지했을 때 이미
     * 알렸으므로 메일을 보내지 않는다.
     *
     * <p>
     * 이 기록은 회원이 활성일 때 정지했거나 앞 예약의 정지를 넘겨받았을 때만 남는다. 그래서 회원이 지금 정지되어 있어도(앞선 기록이나 백업의 정지. 그 뒤 해제한 것은 기록에 없다) 이 예약이 건 정지로
     * 보고, 먼저 시작한 다른 예약은 끝낸다.
     */
    ReplayOutcome startForReplay(long memberId, Instant startsAt, Instant endsAt, String source, long requestId) {
        Instant now = clock.instant();
        if (!endsAt.isAfter(now)) {
            return ReplayOutcome.OVER;
        }
        ReplayOutcome outcome = transaction.execute(status -> {
            Long id = jdbcClient.sql("""
                    SELECT id FROM kasl.member_scheduled_suspension
                     WHERE member_id = :memberId AND source = :source AND first_request_id IN (:requestId, 0)
                       AND starts_at = :startsAt AND ends_at = :endsAt
                     ORDER BY first_request_id DESC, id LIMIT 1
                    """)
                    .param("memberId", memberId)
                    .param("source", source)
                    .param("requestId", requestId)
                    .param("startsAt", Timestamp.from(startsAt))
                    .param("endsAt", Timestamp.from(endsAt))
                    .query(Long.class)
                    .optional()
                    .orElseGet(() -> insert(memberId, startsAt, endsAt, source, 0));
            if (id == null || lock(id, "ended_at IS NULL AND started_at IS NULL") == null) {
                return ReplayOutcome.NOTHING;
            }
            if (members.changeStatus(memberId, MemberStatus.ACTIVE, MemberStatus.SUSPENDED, null, now)) {
                sessions.endAll(memberId, null);
                members.deleteEmailChanges(memberId);
            }
            endStarted(memberId, now);
            // 정지된 회원이 아니면(보호자 동의 필요, 승인 대기) 시작하지 않은 예약으로 두어 매시 다시 본다
            jdbcClient.sql("""
                    UPDATE kasl.member_scheduled_suspension s SET started_at = :now
                      FROM kasl.member m
                     WHERE s.id = :id AND m.id = s.member_id AND m.status = 'SUSPENDED'
                    """)
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
            return ReplayOutcome.APPLIED;
        });
        return outcome == null ? ReplayOutcome.NOTHING : outcome;
    }

    /**
     * 다시 적용: 기간 없는 정지가 기록되어 있으면 그 전에 시작한 예약은 이미 풀린 것이다(회원은 활성일 때만 정지된다). 예약을 끝내, 끝 시각이 기간 없는 정지를 풀지 않게 한다.
     *
     * @param recordedAt
     *            기간 없는 정지를 기록한 시각. 그 뒤에 시작하는 예약은 그대로 둔다
     * @return 끝낸 예약이 있으면 참
     */
    boolean endStartedForReplay(long memberId, Instant recordedAt) {
        return Boolean.TRUE.equals(transaction.execute(status -> endStarted(memberId, recordedAt) > 0));
    }

    private int endStarted(long memberId, Instant startsBefore) {
        return jdbcClient.sql("""
                UPDATE kasl.member_scheduled_suspension SET ended_at = :now
                 WHERE member_id = :memberId AND ended_at IS NULL AND started_at IS NOT NULL
                   AND starts_at <= :startsBefore
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("memberId", memberId)
                .param("startsBefore", Timestamp.from(startsBefore))
                .update();
    }

    /** 감사 로그에 적는 요청 번호. 다시 적용이 만든 예약은 요청 번호를 모른다. */
    private static @Nullable Long requestId(Row row) {
        return row.requestId() == 0 ? null : row.requestId();
    }

    private @Nullable Row lock(long id, @CompileTimeConstant String condition) {
        return jdbcClient.sql("""
                SELECT member_id, starts_at, ends_at, source, request_id, first_request_id, started_at
                  FROM kasl.member_scheduled_suspension WHERE id = :id AND %s FOR UPDATE
                """.formatted(condition))
                .param("id", id)
                .query((result, rowNumber) -> {
                    Timestamp started = result.getTimestamp("started_at");
                    return new Row(result.getLong("member_id"), result.getTimestamp("starts_at")
                            .toInstant(),
                            result.getTimestamp("ends_at")
                                    .toInstant(),
                            result.getString("source"), result.getLong("request_id"),
                            result.getLong("first_request_id"),
                            started == null
                                    ? null
                                    : started.toInstant());
                })
                .optional()
                .orElse(null);
    }

    private record Row(long memberId, Instant startsAt, Instant endsAt, String source, long requestId,
            long firstRequestId,
            @Nullable Instant startedAt) {
    }

    /** 다시 적용의 결과. */
    enum ReplayOutcome {

        /** 정지했거나 예약을 되살렸다. */
        APPLIED,

        /** 정지 기간이 이미 끝났다. */
        OVER,

        /** 없는 회원이거나 이미 적용했다. */
        NOTHING
    }
}
