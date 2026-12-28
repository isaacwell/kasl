package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.sales.TradeRecords;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 파기: 탈퇴, 강제 탈퇴, 가입 거절, 자동 파기가 모두 여기를 거친다.
 *
 * <p>
 * 파기는 한 트랜잭션에서 끝난다: 회원 콘텐츠를 가진 기능({@link MemberContentHandler})이 회원과의 연결을 끊고, 사이트의 부가 정보({@code MemberExtension})를 지우고,
 * 회원 행을 지운다. 세션, 토큰, 동의 기록, 통지 수신 기록은 외래 키가 함께 지운다. 회원 행을 야간 작업까지 남겨 두지 않는다. "삭제"를 고른 글의 내용 교체와 파일 삭제만 야간
 * 작업({@link #purgeContent()})이 한다.
 */
public class MemberWithdrawals {

    /** 다시 적용 기록의 종류: 회원 파기. */
    public static final String REPLAY_DESTROY = "member.destroy";

    /** 야간 정리 작업의 이름(실패 상태의 키). */
    public static final String CONTENT_PURGE_JOB = "content-purge";

    private static final Logger log = LoggerFactory.getLogger(MemberWithdrawals.class);

    private final MemberRepository members;

    private final List<MemberContentHandler> handlers;

    private final MemberExtensions extensions;

    private final ReplayLog replayLog;

    private final AuditLog auditLog;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final Supplier<@Nullable RetentionHolds> retentionHolds;

    private final Supplier<@Nullable TradeRecords> tradeRecords;

    /**
     * @param members
     *            회원 저장소
     * @param handlers
     *            회원 콘텐츠를 가진 기능들
     * @param extensions
     *            사이트 부가 정보
     * @param replayLog
     *            다시 적용 기록
     * @param auditLog
     *            감사 로그
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param retentionHolds
     *            자동 삭제 보류
     * @param tradeRecords
     *            거래 기록의 보관. 물건이나 유료 서비스를 팔지 않는 사이트이면 {@code null}
     */
    public MemberWithdrawals(MemberRepository members, List<MemberContentHandler> handlers,
            MemberExtensions extensions, ReplayLog replayLog, AuditLog auditLog, JdbcClient jdbcClient,
            TransactionTemplate transaction, Clock clock,
            Supplier<@Nullable RetentionHolds> retentionHolds, Supplier<@Nullable TradeRecords> tradeRecords) {
        this.members = members;
        this.handlers = List.copyOf(handlers);
        this.extensions = extensions;
        this.replayLog = replayLog;
        this.auditLog = auditLog;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
        this.retentionHolds = retentionHolds;
        this.tradeRecords = tradeRecords;
    }

    /**
     * 관리자가 그 회원을 파기할 수 있는지: 회원 상세 화면이 가입 거절·강제 탈퇴를 누르기 전에 본다.
     */
    public AdminPurgeCheck adminDestroyCheck(long memberId) {
        RetentionHolds holds = retentionHolds.get();
        return holds == null ? AdminPurgeCheck.FREE : holds.adminDeletionCheck(MemberFeature.MEMBER_TYPE, memberId);
    }

    /**
     * 관리자가 회원을 파기하기 전(강제 탈퇴, 가입 거절)에 자동 삭제 보류에 묻는다. "기타"인 보류가 걸려 있으면 까닭을 감사 로그에 남긴다(까닭이 없으면 400). 영장·법원 명령이나 법령상 보존 의무의
     * 보류는 막지 않는다: 걸 때 회원의 사본을 떠 두었다. 부른 쪽의 트랜잭션 안에서 파기보다 먼저 부른다.
     *
     * @param reason
     *            관리자가 적은 까닭. 없으면 {@code null}
     */
    public void confirmAdminDestroy(long memberId, @Nullable String reason) {
        RetentionHolds holds = retentionHolds.get();
        if (holds != null) {
            holds.confirmAdminDeletion(MemberFeature.MEMBER_TYPE, memberId, reason);
        }
    }

    /**
     * 회원을 파기한다. 본인 탈퇴, 강제 탈퇴, 가입 거절, 자동 파기가 모두 같다. 부른 쪽의 트랜잭션 안에서 쓴다. 감사 기록은 부른 쪽이 사유에 맞는 종류로 남긴다.
     *
     * <p>
     * 자동 삭제 보류가 걸린 회원도 본인 탈퇴는 평소대로 파기한다: 영장·법원 명령이나 법령상 보존 의무의 보류는 걸 때 회원과 그 회원이 쓴 것의 사본을 보존 스키마에 떠 두었고, 탈퇴 경로는 보류를 보지
     * 않는다(같은 주소로 다시 가입할 수 있고 보류가 드러나지 않는다). "기타" 근거의 보류는 본인 탈퇴를 막지 않는다.
     *
     * <p>
     * 물건이나 유료 서비스를 파는 사이트에서는 먼저 그 회원의 거래 기록을 분리해 보관한다(전자상거래법 제6조). 복원 뒤에 파기를 다시 적용할 때도 이 메소드를 거치므로 분리도 함께 다시 된다.
     *
     * @return 지웠으면 참, 이미 없는 회원이면 거짓
     */
    public boolean destroy(long memberId, MemberContentChoice choice) {
        TradeRecords trades = tradeRecords.get();
        if (trades != null) {
            // 회원 콘텐츠를 가진 기능이 회원과의 연결을 끊기 전에 옮긴다
            trades.separate(memberId);
        }
        for (MemberContentHandler handler : handlers) {
            // "보호자 동의 필요"로 가렸던 표시를 거둔다: KEEP이면 글이 남고, DELETE이면 이어지는 detach가 바로 뺀다
            handler.showAuthorContent(memberId);
            handler.detach(memberId, choice);
        }
        extensions.deleteAll(memberId);
        boolean deleted = members.delete(memberId);
        if (deleted) {
            // 복원 뒤에 다시 적용해야 지운 회원이 되살아나지 않는다. 회원을 식별하는 값은 내부 id뿐이다.
            replayLog.record(REPLAY_DESTROY, ReplayTarget.of(MemberFeature.MEMBER_TYPE, memberId), Map.of("choice",
                    choice.name()));
        }
        return deleted;
    }

    /**
     * "보호자 동의 필요"가 된 회원의 글을 모든 기능의 공개 화면에서 가린다. 상태를 바꾸는 트랜잭션 안에서 부른다.
     */
    public void hideContent(long memberId) {
        for (MemberContentHandler handler : handlers) {
            handler.hideAuthorContent(memberId);
        }
    }

    /**
     * {@link #hideContent}로 가린 글을 다시 보인다(보호자 동의, 표시 되돌리기). 상태를 바꾸는 트랜잭션 안에서 부른다.
     */
    public void showContent(long memberId) {
        for (MemberContentHandler handler : handlers) {
            handler.showAuthorContent(memberId);
        }
    }

    /**
     * 야간 작업: "삭제"를 고른 회원의 글을 정리한다. 기능 하나가 실패해도 나머지는 계속하고, 실패는 상태에 남겨 관리자 화면에 알린다(다음 날 다시 시도한다).
     *
     * @return 정리한 글의 수
     */
    public int purgeContent() {
        int purged = 0;
        boolean failed = false;
        for (MemberContentHandler handler : handlers) {
            try {
                Integer count = transaction.execute(status -> {
                    int handled = handler.purgeDetached();
                    if (handled > 0) {
                        auditLog.record(AuditEntry.builder(MemberAuditAction.CONTENT_PURGE)
                                .actor(AuditActor.system("member-content-purge"))
                                .detail("handler", handler.key())
                                .detail("count", handled)
                                .build());
                    }
                    return handled;
                });
                purged += count == null ? 0 : count;
            } catch (RuntimeException e) {
                failed = true;
                log.error("탈퇴 회원 콘텐츠 정리에 실패했습니다: {}", handler.key(), e);
                transaction.executeWithoutResult(status -> auditLog.record(AuditEntry
                        .builder(MemberAuditAction.CONTENT_PURGE_FAILURE)
                        .actor(AuditActor.system("member-content-purge"))
                        .detail("handler", handler.key())
                        .build()));
            }
        }
        boolean hadFailure = failed;
        transaction.executeWithoutResult(status -> setJobFailed(CONTENT_PURGE_JOB, hadFailure));
        return purged;
    }

    /**
     * 야간 정리가 마지막으로 실패한 뒤 아직 성공하지 못했는지. 점검 알림이 본다.
     */
    public Optional<Integer> contentPurgeFailures() {
        return jdbcClient
                .sql("SELECT failure_count FROM kasl.member_job_state WHERE job = :job AND failed_at IS NOT NULL")
                .param("job", CONTENT_PURGE_JOB)
                .query(Integer.class)
                .optional();
    }

    private void setJobFailed(String job, boolean failed) {
        @Nullable
        Timestamp failedAt = failed ? Timestamp.from(clock.instant()) : null;
        jdbcClient.sql("""
                INSERT INTO kasl.member_job_state AS s (job, failed_at, failure_count)
                VALUES (:job, :failedAt, :count)
                ON CONFLICT (job) DO UPDATE
                   SET failed_at = :failedAt,
                       failure_count = CASE WHEN :count = 0 THEN 0 ELSE s.failure_count + 1 END
                """)
                .param("job", job)
                .param("failedAt", failedAt)
                .param("count", failed ? 1 : 0)
                .update();
    }
}
