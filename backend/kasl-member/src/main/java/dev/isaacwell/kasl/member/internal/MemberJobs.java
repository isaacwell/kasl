package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberFeature;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongPredicate;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 모듈의 예약 작업.
 *
 * <ul>
 * <li>처리하지 않은 승인 신청: 30일 뒤 파기하고 신청자에게 알린다.
 * <li>장기 미이용: 파기 30일 전에 메일로 알리고, 그 뒤로도 로그인하지 않으면 파기한다.
 * <li>탈퇴 회원 콘텐츠의 야간 정리.
 * <li>끝난 세션, 기한이 지난 로그인 유지, 쓰거나 기한이 지난 링크 토큰, 기한이 지난 초대와 인증 코드, 오래된 로그인 IP 기록 정리.
 * <li>복원 뒤 다시 적용이 비밀번호를 지운 회원에게 재설정 안내.
 * <li>복원 뒤 보호자의 동의 기록이 없는 "만 14세 미만 확인됨" 회원에게 새 기한 안내.
 * <li>"만 14세 미만 확인됨"으로 표시된 뒤 기한(기본 5일) 안에 보호자 동의가 없는 계정 파기.
 * </ul>
 *
 * <p>
 * 예약 진입점은 {@code run…} 메소드이고(잠금이 걸린다), 일을 하는 메소드는 처리한 수를 돌려주며 테스트가 직접 부를 수 있게 공개다(통합 테스트에서는 스케줄러가 꺼져 있다). 한 번에 정해진 수만
 * 처리하고 남은 것은 다음 실행이 잇는다.
 */
public class MemberJobs {

    private static final Logger log = LoggerFactory.getLogger(MemberJobs.class);

    private static final int BATCH = 500;

    private static final AuditActor ACTOR = AuditActor.system("member-purge");

    private final MemberRepository members;

    private final MemberWithdrawals withdrawals;

    private final MemberSessions sessions;

    private final MemberKeepLogins keepLogins;

    private final MemberAccounts accounts;

    private final MemberTokens tokens;

    private final MemberEmailChanges emailChanges;

    private final MemberLoginIps loginIps;

    private final MemberMails mails;

    private final MemberGuardians guardians;

    private final MemberDormantHolds dormantHolds;

    private final AuditLog auditLog;

    private final MemberProperties properties;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param members
     *            회원 저장소
     * @param withdrawals
     *            파기
     * @param sessions
     *            회원 세션
     * @param keepLogins
     *            로그인 유지
     * @param accounts
     *            회원 서비스(복원 뒤 재설정 안내)
     * @param tokens
     *            링크 토큰과 초대
     * @param emailChanges
     *            이메일 변경 요청
     * @param loginIps
     *            로그인한 적이 있는 IP
     * @param mails
     *            메일
     * @param guardians
     *            "만 14세 미만 확인됨" 계정
     * @param dormantHolds
     *            장기 미이용 파기에서 건너뛰는 회원과 그 알림
     * @param auditLog
     *            감사 로그
     * @param properties
     *            설정
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberJobs(MemberRepository members, MemberWithdrawals withdrawals, MemberSessions sessions,
            MemberKeepLogins keepLogins, MemberAccounts accounts, MemberTokens tokens, MemberEmailChanges emailChanges,
            MemberLoginIps loginIps, MemberMails mails,
            MemberGuardians guardians, MemberDormantHolds dormantHolds, AuditLog auditLog,
            MemberProperties properties, TransactionTemplate transaction, Clock clock) {
        this.guardians = guardians;
        this.dormantHolds = dormantHolds;
        this.emailChanges = emailChanges;
        this.loginIps = loginIps;
        this.members = members;
        this.withdrawals = withdrawals;
        this.sessions = sessions;
        this.keepLogins = keepLogins;
        this.accounts = accounts;
        this.tokens = tokens;
        this.mails = mails;
        this.auditLog = auditLog;
        this.properties = properties;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 예약 실행(매시 17분): {@link #purgeExpired()}를 잠금 안에서 부른다.
     */
    @Scheduled(cron = "0 17 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.expired.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runPurgeExpired() {
        purgeExpired();
    }

    /**
     * 매시 17분: 끝난 세션, 기한이 지난 로그인 유지, 쓰지 못하게 된 링크 토큰·초대와 인증 코드, 오래된 로그인 IP 기록을 정리한다. 로그인 유지를 끈 사이트에서는 남은 로그인 유지를 모두 지우고,
     * 지운 것이 있으면 감사 기록 하나({@code member.keep-login.end}, {@code scope: disabled}, 건수)를 남긴다.
     */
    public void purgeExpired() {
        transaction.executeWithoutResult(status -> {
            sessions.purgeExpired();
            keepLogins.purgeExpired();
            int disabled = keepLogins.purgeDisabled();
            if (disabled > 0) {
                auditLog.record(AuditEntry.builder(MemberAuditAction.KEEP_LOGIN_END)
                        .actor(ACTOR)
                        .detail("scope", "disabled")
                        .detail("count", disabled)
                        .build());
            }
            tokens.purgeExpired();
            emailChanges.purgeExpired();
            dormantHolds.autoDelete(loginIps::purgeOld);
        });
    }

    /**
     * 예약 실행(5분마다): {@link #sendResetNotices()}를 잠금 안에서 부른다.
     */
    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.reset-notice", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runSendResetNotices() {
        sendResetNotices();
    }

    /**
     * 5분마다: 복원 뒤 다시 적용이 비밀번호를 지운 회원에게 재설정 링크가 든 안내를 보낸다. 예약 작업은 앱의 일반 모드에서만 돌므로 안내는 사이트가 다시 열린 뒤에 나간다.
     *
     * @return 보낸 안내의 수
     */
    public int sendResetNotices() {
        return accounts.sendResetNotices();
    }

    /**
     * 예약 실행(5분마다): {@link #sendGuardianNotices()}를 잠금 안에서 부른다.
     */
    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.guardian-notice", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runSendGuardianNotices() {
        sendGuardianNotices();
    }

    /**
     * 5분마다: 복원 뒤 다시 적용이 기한을 새로 잡은 "만 14세 미만 확인됨" 회원에게 새 기한과, 이미 동의했더라도 보호자가 다시 동의해야 한다는 것을 알린다. 예약 작업은 앱의 일반 모드에서만 돌므로
     * 기한은 사이트가 다시 열린 뒤부터 잰다. 알리기 전에는 {@link #purgeGuardianRequired()}가 그 계정을 지우지 않는다.
     *
     * @return 알린 회원의 수
     */
    public int sendGuardianNotices() {
        boolean available = guardians.available();
        int sent = 0;
        for (long memberId : guardians.dueNotices(BATCH)) {
            Instant deadline = guardians.requiredDeadline(clock.instant());
            Boolean done = transaction.execute(status -> {
                Optional<MemberRow> member = members.findById(memberId);
                if (member.isEmpty() || !guardians.takeNotice(memberId, deadline)) {
                    return Boolean.FALSE;
                }
                auditLog.record(AuditEntry.builder(MemberAuditAction.UNDER_14_MARK)
                        .actor(AuditActor.system())
                        .target(MemberFeature.MEMBER_TYPE, memberId)
                        .subjectRef(MemberFeature.subjectRef(memberId))
                        .detail("reason", "replay-restored")
                        .detail("deadline", deadline.toString())
                        .detail("guardianConsentAvailable", available)
                        .build());
                mails.guardianRequiredAgain(member.get()
                        .email(),
                        member.get()
                                .locale(),
                        deadline, available);
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(done)) {
                sent++;
            }
        }
        return sent;
    }

    /**
     * 예약 실행(매일 03:20): {@link #purgeUnprocessedApprovals()}를 잠금 안에서 부른다. ShedLock은 값을 돌려주는 메소드를 잠그지 못하므로 예약 진입점은 돌려주는
     * 값이 없다.
     */
    @Scheduled(cron = "0 20 3 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.approval.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void runPurgeUnprocessedApprovals() {
        purgeUnprocessedApprovals();
    }

    /**
     * 매일 03:20: 처리하지 않은 승인 신청을 파기하고 신청자에게 알린다.
     *
     * @return 파기한 신청 수
     */
    public int purgeUnprocessedApprovals() {
        Instant before = KstTime.toDateTime(clock.instant())
                .minus(properties.approvalRetention())
                .toInstant();
        return purge(members.findByStatusChangedBefore(MemberStatus.APPROVAL_PENDING, before, BATCH),
                id -> members.lockIfStatusChangedBefore(id, MemberStatus.APPROVAL_PENDING, before),
                "approval-unprocessed", true, MemberContentChoice.KEEP);
    }

    /**
     * 예약 실행(매일 03:30): {@link #processDormant()}를 잠금 안에서 부른다. ShedLock은 값을 돌려주는 메소드를 잠그지 못하므로 예약 진입점은 돌려주는 값이 없다.
     */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.dormant", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void runProcessDormant() {
        processDormant();
    }

    /**
     * 매일 03:30: 장기 미이용 회원에게 파기를 미리 알리고, 알린 뒤 기간이 지나도록 로그인하지 않은 회원을 파기한다. 사이트가 끈 경우에는 아무것도 하지 않는다.
     *
     * <p>
     * 처리 중인 신고의 당사자(신고한 회원, 신고된 글을 쓴 회원)는 파기하지 않고 건너뛴다: 안내 시각은 그대로 두므로 신고가 끝난 뒤의 실행이 파기한다. 정지된 회원에게는 안내하지 않고 파기하지도
     * 않는다(파기하면 정지의 근거와 재가입 방지가 함께 사라진다). 건너뛴 회원이 있으면 점검 알림이 뜨고 운영 알림 메일로 알린다({@link MemberDormantHolds}). 당사자는 목록을 읽기
     * 전에 한 번 읽는다: 그 뒤에 접수된 신고의 당사자는 이번 실행에서 가려내지 못한다(신고 접수와 삭제가 겹치는 경합과 같다).
     *
     * @return 파기한 회원 수
     */
    public int processDormant() {
        MemberProperties.Dormant dormant = properties.dormant();
        if (!dormant.enabled()) {
            return 0;
        }
        Instant now = clock.instant();
        // 알린 날부터 안내 기간이 지나면 파기한다. 먼저 파기하고 나서 새로 알린다(방금 알린 회원을 같은 실행에서 지우지 않게).
        Instant noticedBefore = KstTime.toDateTime(now)
                .minus(dormant.notice())
                .toInstant();
        Set<Long> reportParties = dormantHolds.reportParties();
        List<MemberRow> due = members.findDormantNoticedBefore(noticedBefore, BATCH + reportParties.size())
                .stream()
                .filter(member -> !reportParties.contains(member.id()))
                .limit(BATCH)
                .toList();
        int purged = purge(due, id -> members.lockIfDormantNoticedBefore(id, noticedBefore), "dormant", false,
                MemberContentChoice.KEEP);
        Instant inactiveBefore = KstTime.toDateTime(now)
                .minus(dormant.period())
                .plus(dormant.notice())
                .toInstant();
        LocalDate purgeOn = KstTime.toDateTime(now)
                .plus(dormant.notice())
                .toLocalDate();
        for (MemberRow member : members.findDormantCandidates(inactiveBefore, BATCH)) {
            transaction.executeWithoutResult(status -> {
                // 목록을 읽은 뒤에 로그인한 회원에게는 알리지 않는다: 조건을 다시 보는 UPDATE가 적었을 때만 메일을 보낸다.
                if (!members.markDormantNotice(member.id(), inactiveBefore, now)) {
                    return;
                }
                mails.dormantNotice(member.email(), member.locale(), purgeOn);
                auditLog.record(AuditEntry.builder(MemberAuditAction.DORMANT_NOTICE)
                        .actor(ACTOR)
                        .target(MemberFeature.MEMBER_TYPE, member.id())
                        .subjectRef(MemberFeature.subjectRef(member.id()))
                        .detail("purgeOn", purgeOn.toString())
                        .build());
            });
        }
        dormantHolds.alert();
        return purged;
    }

    /**
     * 예약 실행(매일 04:10): {@link #purgeWithdrawnContent()}를 잠금 안에서 부른다. ShedLock은 값을 돌려주는 메소드를 잠그지 못하므로 예약 진입점은 돌려주는 값이
     * 없다.
     */
    @Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.content.purge", lockAtMostFor = "PT1H", lockAtLeastFor = "PT1M")
    public void runPurgeWithdrawnContent() {
        purgeWithdrawnContent();
    }

    /**
     * 매일 04:10: "삭제"를 고르고 탈퇴한 회원의 글을 정리한다. 실패하면 점검 알림에 뜨고 다음 날 다시 시도한다.
     *
     * @return 정리한 글의 수
     */
    public int purgeWithdrawnContent() {
        return withdrawals.purgeContent();
    }

    /**
     * 예약 실행(매시 50분): {@link #purgeGuardianRequired()}를 잠금 안에서 부른다. ShedLock은 값을 돌려주는 메소드를 잠그지 못하므로 예약 진입점은 돌려주는 값이 없다.
     */
    @Scheduled(cron = "0 50 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.guardian.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runPurgeGuardianRequired() {
        purgeGuardianRequired();
    }

    /**
     * 매시 50분: "만 14세 미만 확인됨"으로 표시된 뒤 기한이 지나도록 보호자 동의가 없는 계정을 파기한다(감사 {@code member.purge}, {@code reason:
     * guardian-unconfirmed}, {@code content: DELETE}). 알림 메일은 보내지 않는다(표시할 때 기한을 알렸다).
     *
     * <p>
     * 그 회원의 글도 함께 파기한다: 보호자 동의를 끝내 받지 못한 아동의 정보이고 글에 아동의 개인정보가 담겼을 수 있어, 본인이 고르지 않은 파기의 "글은 남기고 작성자만 지운다"를 쓰지 않는다. 글은
     * 파기하는 트랜잭션에서 공개·관리자 화면에서 빠지고(탈퇴의 "삭제"와 같다), 파기한 계정이 있으면 야간을 기다리지 않고 바로 내용과 파일을 지운다(감사
     * {@code member.content.purge}에 기능과 건수만).
     *
     * @return 파기한 계정 수
     */
    public int purgeGuardianRequired() {
        Instant now = clock.instant();
        List<MemberRow> targets = guardians.expiredRequired(now, BATCH)
                .stream()
                .map(members::findById)
                .flatMap(Optional::stream)
                .toList();
        int purged = purge(targets, id -> guardians.lockExpiredRequired(id, now), "guardian-unconfirmed", false,
                MemberContentChoice.DELETE);
        if (purged > 0) {
            withdrawals.purgeContent();
        }
        return purged;
    }

    /**
     * 목록의 회원을 한 명씩 자기 트랜잭션에서 파기한다.
     *
     * <p>
     * 목록은 트랜잭션 밖에서 읽은 것이라, 지울 차례가 오기 전에 그 회원이 승인됐거나 로그인했거나 보호자 동의를 받았을 수 있다. 그래서 파기하는 트랜잭션의 첫 문장으로 조건을 다시 보고 행을
     * 잠근다({@code stillDue}). 대상이 아니게 된 회원은 건너뛴다: 기록도 메일도 남기지 않는다.
     *
     * @param stillDue
     *            회원 id를 받아, 파기 조건을 다시 확인하고 그 행을 잠그는 조회. 대상이 아니면 거짓
     * @param content
     *            그 회원의 글. 본인이 고르지 않은 파기는 남기고 작성자만 지운다. 기한 안에 보호자 동의가 없는 아동 계정만 지운다
     */
    private int purge(List<MemberRow> targets, LongPredicate stillDue, String reason, boolean notifyApplicant,
            MemberContentChoice content) {
        // 자동 삭제 보류가 걸린 회원은 어떤 까닭의 자동 파기도 건너뛴다. 보류가 끝나면 다음 실행이 파기한다
        return dormantHolds.autoDelete(held -> purge(targets, held, stillDue, reason, notifyApplicant, content));
    }

    private int purge(List<MemberRow> targets, Set<Long> held, LongPredicate stillDue, String reason,
            boolean notifyApplicant, MemberContentChoice content) {
        int purged = 0;
        int skipped = 0;
        for (MemberRow member : targets) {
            if (held.contains(member.id())) {
                skipped++;
                continue;
            }
            Boolean deleted = transaction.execute(status -> {
                if (!stillDue.test(member.id())) {
                    return false;
                }
                auditLog.record(AuditEntry.builder(MemberAuditAction.PURGE)
                        .actor(ACTOR)
                        .target(MemberFeature.MEMBER_TYPE, member.id())
                        .subjectRef(MemberFeature.subjectRef(member.id()))
                        .detail("reason", reason)
                        .detail("content", content.name())
                        .detail("since", member.statusChangedAt()
                                .atOffset(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString())
                        .build());
                if (notifyApplicant) {
                    mails.approvalExpired(member.email(), member.locale());
                }
                return withdrawals.destroy(member.id(), content);
            });
            if (Boolean.TRUE.equals(deleted)) {
                purged++;
            }
        }
        if (skipped > 0) {
            log.info("자동 삭제 보류가 걸린 회원 {}명은 파기하지 않았습니다({})", skipped, reason);
        }
        return purged;
    }
}
