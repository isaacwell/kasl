package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.exposure.ExposureDetector;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberDetail;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteView;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberStats;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSummary;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTerminationPeriod;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsAgreement;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsRecord;
import dev.isaacwell.kasl.policy.PolicyDocument;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 관리: 목록·상세, 승인·거절, 초대, 정지·해제, 강제 탈퇴.
 *
 * <p>
 * 목록은 이메일을 가려 낸다. 원문은 상세에만 있고 그 열람은 코어가 감사 로그에 남긴다. 내려받기는 없다. 승인·거절·정지·강제 탈퇴는 감사 로그에 남기고 결과를 메일로 알린다.
 */
public class MemberAdminService {

    /** 다시 적용 기록의 종류: 회원 정지. */
    public static final String REPLAY_SUSPEND = "member.suspend";

    /** 다시 적용 기록의 종류: "만 14세 미만 확인됨" 표시. 기록에는 기한({@code deadline})만 둔다. */
    public static final String REPLAY_UNDER_14_MARK = "member.under-14.mark";

    /** 다시 적용 기록의 종류: "만 14세 미만 확인됨" 표시의 되돌리기. */
    public static final String REPLAY_UNDER_14_REVERT = "member.under-14.revert";

    /** 다시 적용 기록의 종류: 바뀐 이용약관에 다시 동의한 것의 취소. 기록에는 취소한 버전({@code termsVersion})만 둔다. */
    public static final String REPLAY_TERMS_CANCEL = "member.terms.agree-cancel";

    /** 초대 링크의 유효 시간. 관리자 초대와 같다. 처리방침의 초대 행에도 적는다. */
    public static final Duration INVITE_VALIDITY = Duration.ofDays(2);

    private static final Duration STATS_WINDOW = Duration.ofDays(30);

    /** 메일 한도 초기화의 감사 기록 대상 종류. */
    static final String MAIL_LIMIT_TYPE = "member-mail-limit";

    private final RateLimiter rateLimiter;

    private final MemberMailLimitKeys mailLimitKeys;

    private final MemberRepository members;

    private final MemberTokens tokens;

    private final MemberSessions sessions;

    private final MemberConsents consents;

    private final MemberExtensions extensions;

    private final MemberWithdrawals withdrawals;

    private final MemberGuardians guardians;

    private final MemberTermsAgreements termsAgreements;

    private final MemberMails mails;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final MemberProperties properties;

    private final KaslLocales locales;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final ExposureDetector exposureDetector;

    /**
     * @param members
     *            회원 저장소
     * @param tokens
     *            링크 토큰과 초대
     * @param sessions
     *            회원 세션
     * @param consents
     *            동의 기록
     * @param extensions
     *            사이트 부가 정보
     * @param withdrawals
     *            파기
     * @param guardians
     *            법정대리인 동의 상태와 "만 14세 미만 확인됨"
     * @param termsAgreements
     *            바뀐 이용약관에 다시 동의해야 하는지
     * @param mails
     *            메일
     * @param auditLog
     *            감사 로그
     * @param rateLimiter
     *            횟수 제한기(메일 한도 초기화)
     * @param mailLimitKeys
     *            주소마다의 메일 한도의 키
     * @param replayLog
     *            다시 적용 기록
     * @param properties
     *            설정
     * @param locales
     *            켠 언어
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberAdminService(MemberRepository members, MemberTokens tokens, MemberSessions sessions,
            MemberConsents consents, MemberExtensions extensions, MemberWithdrawals withdrawals,
            MemberGuardians guardians, MemberTermsAgreements termsAgreements, MemberMails mails,
            AuditLog auditLog, ReplayLog replayLog, RateLimiter rateLimiter, MemberMailLimitKeys mailLimitKeys,
            MemberProperties properties, KaslLocales locales, TransactionTemplate transaction, Clock clock) {
        this.guardians = guardians;
        this.termsAgreements = termsAgreements;
        this.rateLimiter = rateLimiter;
        this.mailLimitKeys = mailLimitKeys;
        this.members = members;
        this.tokens = tokens;
        this.sessions = sessions;
        this.consents = consents;
        this.extensions = extensions;
        this.withdrawals = withdrawals;
        this.mails = mails;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.properties = properties;
        this.locales = locales;
        this.transaction = transaction;
        this.clock = clock;
        this.exposureDetector = new ExposureDetector(clock);
    }

    /**
     * 이메일을 가린다: 앞의 두 글자({@code @} 앞이 세 글자 이하면 한 글자)와 도메인만 남긴다({@code ho***@example.org}). 방법은
     * {@link DataSubjectCandidate#maskEmail}과 같다.
     */
    public static String mask(String email) {
        String masked = DataSubjectCandidate.maskEmail(email);
        return masked == null ? "***" : masked;
    }

    /**
     * 회원 목록(최근 가입 순).
     *
     * @param status
     *            상태로 거르기
     * @param query
     *            검색어. 닉네임의 일부이거나 이메일 전체
     */
    public PageResponse<MemberSummary> list(@Nullable MemberStatus status, @Nullable String query,
            PageRequestParams page) {
        Optional<String> normalized = SearchPattern.normalize(query);
        String pattern = SearchPattern.contains(query)
                .orElse(null);
        String exactEmail = normalized.filter(text -> text.contains("@"))
                .map(text -> text.toLowerCase(Locale.ROOT))
                .orElse(null);
        // 이메일 모양이 아닌 검색어는 닉네임에서만 찾는다(이메일의 일부로는 찾지 않는다: 목록이 주소를 캐는 데 쓰이지 않게).
        Instant now = clock.instant();
        List<MemberSummary> items = members.page(status, pattern, exactEmail, page)
                .stream()
                .map(member -> new MemberSummary(member.id(), mask(member.email()), member.nickname(),
                        member.status(), member.lockedAt(now), member.createdAt(), member.lastLoginAt(),
                        member.version()))
                .toList();
        return PageResponse.of(items, page, members.count(status, pattern, exactEmail));
    }

    /**
     * 회원 상세. 이메일 원문이 들어 있다.
     *
     * @throws NotFoundException
     *             없는 회원일 때
     */
    public MemberDetail get(long id) {
        MemberRow member = members.findById(id)
                .orElseThrow(NotFoundException::new);
        Instant now = clock.instant();
        MemberExtensions.Stored extra = extensions.read(member.id());
        List<String> sensitive = extra.sensitive();
        if (!sensitive.isEmpty()) {
            // 민감정보는 관리자가 볼 때마다 따로 남긴다. 값은 넣지 않고 어느 칸을 봤는지만 적는다.
            transaction.executeWithoutResult(status -> auditLog.record(AuditEntry.builder(
                    MemberAuditAction.SENSITIVE_VIEW)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("fields", sensitive)
                    .build()));
        }
        return new MemberDetail(member.id(), member.email(), member.nickname(), member.locale(), member.status(),
                member.statusChangedAt(), member.lockedAt(now) ? member.lockedUntil() : null,
                member.emailVerifiedAt(), member.createdAt(), member.lastLoginAt(), member.policyVersion(),
                new MemberTermsAgreement(member.termsVersion(), member.termsAgreedAt(), termsAgreements
                        .agreementRequired(member.termsVersion()),
                        termsAgreements.current()
                                .map(PolicyDocument::version)
                                .orElse(null),
                        members.pastTerms(member.id())),
                member.dormantNoticeAt(),
                consents.states(member.id(), KaslLocales.ADMIN_LOCALE), extra.values(), extra.unreadable(), member
                        .version(),
                guardians.state(member.id())
                        .orElse(null),
                withdrawals.adminDestroyCheck(member.id()), approvalExpiresAt(member), guardians.available(),
                properties.guardianRequiredDeadline()
                        .toMinutes(),
                member.suspendedAt(), member.identityCheck(),
                new MemberTerminationPeriod(MemberTerminations.OPINION_PERIOD.toDays(),
                        MemberTerminations.suspendedDays(member, now), MemberTerminations.opinionPeriodPassed(member,
                                now)),
                member.twoStepEnabledAt());
    }

    /**
     * 승인 대기 신청이 자동으로 삭제되는 때. 야간 작업({@link MemberJobs#purgeUnprocessedApprovals()})과 같은 기준이다.
     */
    private @Nullable Instant approvalExpiresAt(MemberRow member) {
        if (member.status() != MemberStatus.APPROVAL_PENDING) {
            return null;
        }
        return KstTime.toDateTime(member.statusChangedAt())
                .plus(properties.approvalRetention())
                .toInstant();
    }

    /**
     * 회원 수 집계.
     */
    public MemberStats stats() {
        Map<MemberStatus, Long> byStatus = members.countByStatus();
        long total = byStatus.values()
                .stream()
                .mapToLong(Long::longValue)
                .sum();
        return new MemberStats(total, byStatus, members.countCreatedSince(clock.instant()
                .minus(STATS_WINDOW)),
                tokens.pendingInvites()
                        .size());
    }

    /**
     * 그때부터 가입 신청한 회원 수(대시보드의 "이번 주").
     */
    public long joinedSince(Instant since) {
        return members.countCreatedSince(since);
    }

    /**
     * 승인 대기 중인 회원 수. 점검 알림이 본다.
     */
    public long approvalPendingCount() {
        Long count = members.countByStatus()
                .get(MemberStatus.APPROVAL_PENDING);
        return count == null ? 0 : count;
    }

    /**
     * 가입을 승인한다. 결과를 메일로 알린다.
     */
    public MemberDetail approve(long id, long version) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberRow member = requireStatus(id, MemberStatus.APPROVAL_PENDING);
            if (!members.changeStatus(id, MemberStatus.APPROVAL_PENDING, MemberStatus.ACTIVE, version, now)) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(MemberAuditAction.APPROVE)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .build());
            mails.approvalResult(member.email(), member.locale(), true);
        });
        return get(id);
    }

    /**
     * 가입을 거절한다. 신청 정보를 바로 파기하고 결과를 메일로 알린다.
     */
    public void reject(long id, long version, @Nullable String reason) {
        transaction.executeWithoutResult(status -> {
            MemberRow member = requireStatus(id, MemberStatus.APPROVAL_PENDING);
            if (member.version() != version) {
                throw new ConflictException();
            }
            withdrawals.confirmAdminDestroy(id, reason);
            auditLog.record(AuditEntry.builder(MemberAuditAction.REJECT)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("reason", reason)
                    .build());
            mails.approvalResult(member.email(), member.locale(), false);
            withdrawals.destroy(id, MemberContentChoice.KEEP);
        });
    }

    /**
     * 회원을 정지한다. 그 회원의 세션을 모두 끝내고 사유와 이의를 내는 방법을 메일로 알린다.
     *
     * @param reason
     *            감사 로그에 남기는 사유
     * @param memberNotice
     *            회원에게 알리는 사유
     */
    public MemberDetail suspend(long id, long version, String reason, String memberNotice) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberRow member = requireStatus(id, MemberStatus.ACTIVE);
            if (!members.changeStatus(id, MemberStatus.ACTIVE, MemberStatus.SUSPENDED, version, now)) {
                throw new ConflictException();
            }
            sessions.endAll(id, null);
            // 정지 전에 요청한 이메일 변경의 인증 코드는 정지를 푼 뒤에도 쓸 수 없게 한다.
            members.deleteEmailChanges(id);
            auditLog.record(AuditEntry.builder(MemberAuditAction.SUSPEND)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("reason", reason)
                    .detail("memberNoticeSent", true)
                    .build());
            // 닫는 변경이라 복원 뒤에 다시 적용한다.
            replayLog.record(REPLAY_SUSPEND, ReplayTarget.of(MemberFeature.MEMBER_TYPE, id), Map.of());
            mails.suspended(member.email(), member.locale(), memberNotice);
        });
        return get(id);
    }

    /**
     * 한 주소의 메일 발송 한도를 초기화한다. 감사 로그에는 주소 대신 한도의 키(주소의 키 있는 해시)를 남기고, 회원의 주소면 정보주체 참조({@code member:<id>})를 붙인다.
     *
     * @throws InvalidInputException
     *             이메일 모양이 아닐 때
     */
    public void resetMailLimit(String rawEmail, String reason) {
        String email = MemberAccounts.normalizeEmail(rawEmail);
        String key = mailLimitKeys.of(email);
        transaction.executeWithoutResult(status -> {
            MemberAccounts.MAIL_POLICIES.forEach(policy -> rateLimiter.reset(policy, key));
            AuditEntry.Builder entry = AuditEntry.builder(MemberAuditAction.MAIL_LIMIT_RESET)
                    .target(MAIL_LIMIT_TYPE, null)
                    .detail("addressKey", key)
                    .detail("reason", reason);
            members.findByEmail(email)
                    .ifPresent(member -> entry.subjectRef(MemberFeature.subjectRef(member.id())));
            auditLog.record(entry.build());
        });
    }

    /**
     * 정지를 풀고 다시 로그인할 수 있다는 것을 메일로 알린다. 복원 뒤 본인 확인이 필요하다는 표시가 붙은 정지에는 보내지 않는다: 이메일 주소가 이전 값으로 돌아간 계정이라 그 주소가 본인의 것이 아닐 수
     * 있다. 화면이 본인에게 직접 알리라고 안내한다.
     */
    public MemberDetail resume(long id, long version, @Nullable String reason) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberRow member = requireStatus(id, MemberStatus.SUSPENDED);
            boolean mailable = !member.identityCheck();
            // 복원 뒤 본인 확인이 필요하다는 표시도 함께 풀린다
            if (!members.changeStatus(id, MemberStatus.SUSPENDED, MemberStatus.ACTIVE, version, now)) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(MemberAuditAction.RESUME)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("reason", reason)
                    .detail("memberNoticeSent", mailable)
                    .build());
            if (mailable) {
                mails.resumed(member.email(), member.locale());
            }
        });
        return get(id);
    }

    /**
     * 메일함도 패스키도 쓸 수 없어 로그인하지 못하는 회원의 2단계 로그인을 끈다. 회원의 이메일로 알린다: 다른 사람이 관리자를 속였으면 회원이 알아챌 수 있다. 복원 뒤 본인 확인이 필요하다는 표시가 붙은
     * 계정에는 보내지 않는다({@link #resume}과 같은 까닭). 열려 있는 세션은 그대로 둔다. 복원 뒤에 다시 적용하지 않는다(켜진 쪽이 더 닫힌 쪽이다).
     *
     * @param reason
     *            끄는 사유(감사 로그)
     * @param verification
     *            요청한 사람이 회원 본인인지 확인한 방법(감사 로그)
     * @throws InvalidInputException
     *             사유나 확인한 방법에 주민등록번호 등 신분증의 번호나 카드번호 형식이 있을 때. 감사 로그는 고치거나 지울 수 없어 남기기 전에 막는다
     * @throws ConflictException
     *             2단계 로그인을 사용하지 않는 회원이거나 그사이 바뀐 회원일 때
     */
    public MemberDetail disableTwoStep(long id, long version, String reason, String verification) {
        exposureDetector.refuseIdNumber("reason", reason);
        exposureDetector.refuseIdNumber("verification", verification);
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            if (!members.lock(id)) {
                throw new NotFoundException();
            }
            MemberRow member = members.findById(id)
                    .orElseThrow(NotFoundException::new);
            if (member.version() != version || !members.setTwoStep(id, null, now)) {
                throw new ConflictException();
            }
            boolean mailable = !member.identityCheck();
            auditLog.record(AuditEntry.builder(MemberAuditAction.TWO_STEP_DISABLE)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("by", "admin")
                    .detail("reason", reason)
                    .detail("verification", verification)
                    .detail("memberNoticeSent", mailable)
                    .build());
            if (mailable) {
                // IP는 싣지 않는다: 관리자의 것이다
                mails.twoStepDisabledByAdmin(member.email(), member.locale(), now);
            }
        });
        return get(id);
    }

    /**
     * 바뀐 이용약관에 다시 동의한 것을 취소하고 그 전에 동의한 버전과 시각으로 되돌린다. 미성년자가 법정대리인의 동의 없이 한 동의는 본인이나 법정대리인이 취소할 수 있고(민법 제5조, 제140조) 취소하면
     * 처음부터 없던 것이 된다(제141조). 계약의 권리라 회원의 상태를 가리지 않는다. 불리한 변경이 시행된 뒤면 다음 요청부터 다시 동의할 때까지 회원 기능이 막힌다.
     *
     * <p>
     * 고른 재동의 뒤에 한 재동의도 함께 취소한다: 뒤 버전의 약관은 앞 버전의 변경을 담고 있어, 앞의 동의만 없던 것으로 하면 취소한 변경에 여전히 동의한 상태가 된다. 가입할 때의 동의는 가입 계약
     * 자체라 여기서 취소하지 않고 탈퇴로 처리한다.
     *
     * <p>
     * 회원에게 메일로 알린다. 복원 뒤 본인 확인이 필요하다는 표시가 붙은 계정에는 보내지 않는다({@link #resume}과 같은 까닭).
     *
     * @param version
     *            화면이 읽었던 회원의 버전
     * @param agreedVersion
     *            화면이 읽었던, 지금 동의한 약관 버전. 화면을 연 뒤 회원이 더 새 버전에 동의했으면 취소하지 않는다
     * @param termsVersion
     *            취소할 재동의의 약관 버전
     * @param requestedBy
     *            취소를 요청한 사람
     * @param verification
     *            요청한 사람을 확인한 방법(감사 로그)
     * @throws InvalidInputException
     *             확인한 방법에 주민등록번호 등 신분증의 번호나 카드번호 형식이 있을 때. 감사 로그는 고치거나 지울 수 없어 남기기 전에 막는다(개인정보 보호법 제24조, 제24조의2)
     * @throws ConflictException
     *             취소할 재동의가 없거나 가입할 때의 동의이거나 그사이 바뀐 회원일 때
     */
    public MemberDetail cancelTermsAgreement(long id, long version, int agreedVersion, int termsVersion,
            MemberTermsCancelRequester requestedBy, String verification) {
        exposureDetector.refuseIdNumber("verification", verification);
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            if (!members.lock(id)) {
                throw new NotFoundException();
            }
            MemberRow member = members.findById(id)
                    .orElseThrow(NotFoundException::new);
            List<MemberTermsRecord> past = members.pastTerms(id);
            if (past.isEmpty()) {
                throw new ConflictException("kasl.member.error.terms-cancel-none");
            }
            if (member.version() != version || member.termsVersion() != agreedVersion) {
                throw new ConflictException();
            }
            if (past.getLast()
                    .version() == termsVersion) {
                throw new ConflictException("kasl.member.error.terms-cancel-signup");
            }
            List<Integer> cancelled = Stream.concat(past.stream()
                    .map(MemberTermsRecord::version), Stream.of(member.termsVersion()))
                    .filter(agreed -> agreed >= termsVersion)
                    .sorted()
                    .toList();
            if (!cancelled.contains(termsVersion)) {
                throw new ConflictException();
            }
            MemberTermsRecord restored = restoredBy(past, termsVersion).orElseThrow(ConflictException::new);
            members.restoreTerms(id, restored.version(), now);
            boolean mailable = !member.identityCheck();
            auditLog.record(AuditEntry.builder(MemberAuditAction.TERMS_AGREE_CANCEL)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("cancelledVersions", cancelled)
                    .detail("restoredVersion", restored.version())
                    .detail("requestedBy", requestedBy.name())
                    .detail("verification", verification)
                    .detail("memberNoticeSent", mailable)
                    .build());
            // 회원 기능을 다시 막는 닫는 변경이라 복원 뒤에 다시 적용한다
            replayLog.record(REPLAY_TERMS_CANCEL, ReplayTarget.of(MemberFeature.MEMBER_TYPE, id), Map.of(
                    "termsVersion", termsVersion));
            if (mailable) {
                mails.termsAgreementCancelled(member.email(), member.locale(), cancelled, restored, member
                        .status() == MemberStatus.ACTIVE && termsAgreements.agreementRequired(restored.version()));
            }
        });
        return get(id);
    }

    /** 그 버전부터의 재동의를 취소하면 돌아갈 동의: 그 버전보다 앞서 한 것 가운데 마지막. */
    private static Optional<MemberTermsRecord> restoredBy(List<MemberTermsRecord> past, int termsVersion) {
        return past.stream()
                .filter(agreed -> agreed.version() < termsVersion)
                .findFirst();
    }

    /**
     * 회원을 "만 14세 미만 확인됨"으로 표시한다: 나이를 속이고 가입한 활성 계정을 바로 멈추고 보호자 동의를 기다린다. 세션과 로그인 유지를 끊고, 회원의 이메일로 기한과 방법을 알린다(이 사이트가
     * 보호자 동의를 받을 수 없으면 기한에 삭제된다고 알린다). 기한이 지나도록 동의가 없으면 예약 작업이 계정째 파기한다.
     *
     * @throws ConflictException
     *             활성 상태가 아니거나 이미 아동 가입인 회원, 그사이 바뀐 회원일 때
     */
    public MemberDetail markUnder14(long id, long version, String reason) {
        Instant now = clock.instant();
        Instant deadline = guardians.requiredDeadline(now);
        boolean available = guardians.available();
        transaction.executeWithoutResult(status -> {
            MemberRow member = requireStatus(id, MemberStatus.ACTIVE);
            guardians.markRequired(id, now, deadline);
            if (!members.changeStatus(id, MemberStatus.ACTIVE, MemberStatus.GUARDIAN_REQUIRED, version, now)) {
                throw new ConflictException();
            }
            closeRequired(id);
            auditLog.record(AuditEntry.builder(MemberAuditAction.UNDER_14_MARK)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("reason", reason)
                    .detail("deadline", deadline.toString())
                    .detail("guardianConsentAvailable", available)
                    .build());
            // 닫는 변경이라 복원 뒤에 다시 적용한다: 정지가 아닌 따로의 종류로 남겨 같은 기한의 표시로 되살린다
            replayLog.record(REPLAY_UNDER_14_MARK, ReplayTarget.of(MemberFeature.MEMBER_TYPE, id), Map.of("deadline",
                    deadline.toString()));
            mails.guardianRequired(member.email(), member.locale(), deadline, available);
        });
        return get(id);
    }

    /**
     * "만 14세 미만 확인됨" 표시를 되돌린다. 기한 안에만 된다. 계정은 다시 활성이 된다.
     *
     * @throws ConflictException
     *             표시된 회원이 아니거나 기한이 지났거나 그사이 바뀐 회원일 때
     */
    public MemberDetail revertUnder14(long id, long version, String reason) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberRow member = requireStatus(id, MemberStatus.GUARDIAN_REQUIRED);
            if (!guardians.clearRequired(id, now)) {
                throw new ConflictException();
            }
            if (!members.changeStatus(id, MemberStatus.GUARDIAN_REQUIRED, MemberStatus.ACTIVE, version, now)) {
                throw new ConflictException();
            }
            withdrawals.showContent(id);
            // 복원 뒤 표시를 다시 적용하면 되돌리기도 다시 적용해야 정상으로 끝난다
            replayLog.record(REPLAY_UNDER_14_REVERT, ReplayTarget.of(MemberFeature.MEMBER_TYPE, id), Map.of());
            auditLog.record(AuditEntry.builder(MemberAuditAction.UNDER_14_REVERT)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("reason", reason)
                    .build());
            mails.guardianRequiredCleared(member.email(), member.locale());
        });
        return get(id);
    }

    /**
     * 강제 탈퇴(이용계약의 해지). 사유를 회원의 이메일로 알리고 계정과 딸린 정보를 바로 파기한다.
     *
     * @param reason
     *            감사 로그에 남기는 사유
     * @param memberNotice
     *            회원에게 알리는 사유
     * @param earlyReason
     *            정지하고 의견을 받는 기간({@link MemberTerminations#OPINION_PERIOD})이 지나기 전에 처리하는 사유
     * @throws InvalidInputException
     *             기간이 지나기 전인데 {@code earlyReason}이 없거나, 지났는데 있을 때
     */
    public void forceWithdraw(long id, String reason, MemberContentChoice choice, String memberNotice,
            @Nullable String earlyReason) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberRow member = members.findById(id)
                    .orElseThrow(NotFoundException::new);
            MemberTerminations.requireEarlyReason(member, earlyReason, now);
            // "기타"인 보류가 걸려 있으면 까닭을 감사 로그에 남긴다. 법령 근거의 보류는 걸 때 사본을 떠 두었으므로 막지 않는다
            withdrawals.confirmAdminDestroy(id, reason);
            auditLog.record(AuditEntry.builder(MemberAuditAction.FORCE_WITHDRAW)
                    .target(MemberFeature.MEMBER_TYPE, id)
                    .subjectRef(MemberFeature.subjectRef(id))
                    .detail("reason", reason)
                    .detail("contentChoice", choice.name())
                    .detail("suspendedDays", MemberTerminations.suspendedDays(member, now))
                    .detail("earlyReason", earlyReason)
                    .detail("memberNoticeSent", true)
                    .build());
            // 파기하면 주소를 알 수 없다: 그 전에 대기열에 넣는다
            mails.forceWithdrawn(member.email(), member.locale(), memberNotice, choice);
            withdrawals.destroy(id, choice);
        });
    }

    /**
     * 다시 적용: 회원 정지. 정지했을 때 이미 알렸으므로 메일을 보내지 않는다.
     *
     * @return 정지했으면 참, 없는 회원이거나 이미 활성 상태가 아니면 거짓
     */
    public boolean suspendForReplay(long id) {
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            boolean changed = members.changeStatus(id, MemberStatus.ACTIVE, MemberStatus.SUSPENDED, null, now);
            if (changed) {
                sessions.endAll(id, null);
                members.deleteEmailChanges(id);
            }
            return changed;
        }));
    }

    /**
     * 다시 적용: 바뀐 이용약관에 다시 동의한 것의 취소. 기록을 쓴 뒤에 다시 동의한 것은 취소하지 않는다. 메일은 보내지 않는다(취소할 때 보냈다).
     *
     * @param termsVersion
     *            기록에 남은 취소한 버전
     * @param recordedAt
     *            기록을 쓴 시각
     * @return 되돌렸으면 참. 없는 회원이거나 그 버전에 동의한 상태가 아니면 거짓
     */
    public boolean cancelTermsForReplay(long id, int termsVersion, Instant recordedAt) {
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            if (!members.lock(id)) {
                return false;
            }
            Optional<MemberTermsRecord> restored = members.findById(id)
                    .filter(member -> member.termsVersion() >= termsVersion && !member.termsAgreedAt()
                            .isAfter(recordedAt))
                    .flatMap(member -> restoredBy(members.pastTerms(id), termsVersion));
            restored.ifPresent(agreed -> members.restoreTerms(id, agreed.version(), now));
            return restored.isPresent();
        }));
    }

    /**
     * 다시 적용: "만 14세 미만 확인됨" 표시. 다시 표시하고 세션·이메일 변경을 끊고 글을 가린다. 표시한 뒤에 보호자가 동의했는지는 기록에 없어 알 수 없으므로, 기한은 다시 적용의 마무리가 새로
     * 잡고({@link MemberGuardians#renewRequiredAfterRestore}) 앱이 다시 열린 뒤 회원에게 메일로 알린다.
     *
     * @param deadline
     *            기록에 남은 기한
     * @return 표시했으면 참. 없는 회원, 활성이 아닌 회원(이미 표시됐거나 정지 등), 아동 가입 회원이면 거짓
     */
    public boolean markUnder14ForReplay(long id, Instant deadline) {
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Optional<MemberRow> member = members.findById(id);
            if (member.isEmpty() || member.get()
                    .status() != MemberStatus.ACTIVE || guardians.state(id)
                            .isPresent()) {
                return false;
            }
            guardians.markRequired(id, now, deadline);
            if (!members.changeStatus(id, MemberStatus.ACTIVE, MemberStatus.GUARDIAN_REQUIRED, null, now)) {
                status.setRollbackOnly();
                return false;
            }
            closeRequired(id);
            return true;
        }));
    }

    /**
     * 다시 적용: "만 14세 미만 확인됨" 표시의 되돌리기. 기한은 보지 않는다(되돌린 때는 기한 안이었다). 메일은 보내지 않는다.
     *
     * @return 되돌렸으면 참. 없는 회원이거나 "보호자 동의 필요"가 아니면 거짓
     */
    public boolean revertUnder14ForReplay(long id) {
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            if (!guardians.clearRequiredForReplay(id) || !members.changeStatus(id, MemberStatus.GUARDIAN_REQUIRED,
                    MemberStatus.ACTIVE, null, now)) {
                status.setRollbackOnly();
                return false;
            }
            withdrawals.showContent(id);
            return true;
        }));
    }

    /** "보호자 동의 필요"가 된 회원의 이용을 멈춘다: 세션과 이메일 변경을 끊고 글을 가린다. */
    private void closeRequired(long id) {
        sessions.endAll(id, null);
        // 앞서 요청한 이메일 변경의 인증 코드는 계정이 되살아난 뒤에도 쓸 수 없게 한다(정지와 같다)
        members.deleteEmailChanges(id);
        // 글 노출을 멈추고 보관만 한다
        withdrawals.hideContent(id);
    }

    /**
     * 다시 적용: 회원 파기.
     *
     * @return 지웠으면 참, 이미 없는 회원이면 거짓
     */
    public boolean destroyForReplay(long id, MemberContentChoice choice) {
        return Boolean.TRUE.equals(transaction.execute(status -> withdrawals.destroy(id, choice)));
    }

    /**
     * 다시 적용: 회원 파기. 기록을 쓴 시각보다 <b>뒤에 가입한</b> 회원은 지우지 않는다.
     *
     * <p>
     * 기록은 회원을 id로만 가리킨다. 복원한 DB로 앱이 돈 뒤에는 앱이 돌기 전 기록의 id를 새 회원이 받았을 수 있다. 실행기가 그런 기록을 막지만, 사람이 그 제한을 풀고 적용할 때에도 남의 계정을
     * 파기하지 않게 처리기에서 한 번 더 본다: 파기된 회원은 그 기록보다 먼저 만들어졌어야 한다.
     *
     * @param recordedAt
     *            기록을 쓴 시각
     * @return 지웠으면 참. 이미 없는 회원이거나 기록 뒤에 만든 회원이면 거짓
     */
    public boolean destroyForReplay(long id, MemberContentChoice choice, Instant recordedAt) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Instant createdAt = members.findById(id)
                    .map(MemberRow::createdAt)
                    .orElse(null);
            if (createdAt == null || createdAt.isAfter(recordedAt)) {
                return false;
            }
            return withdrawals.destroy(id, choice);
        }));
    }

    // ---- 초대 ----

    /**
     * 초대 메일을 보낸다. 가입 방식이 {@code invite}일 때만 된다. 이미 회원인 주소면 아무것도 보내지 않지만 응답은 같다.
     *
     * @param invitedBy
     *            초대한 관리자의 id
     */
    public void invite(String rawEmail, @Nullable String rawLocale, long invitedBy) {
        if (properties.signupMode() != SignupMode.INVITE) {
            throw new ConflictException("kasl.member.error.invite-mode-off");
        }
        String email = MemberAccounts.normalizeEmail(rawEmail);
        String locale = rawLocale == null || rawLocale.isBlank()
                ? locales.defaultLocale()
                        .toLanguageTag()
                : locales.find(rawLocale)
                        .orElseThrow(() -> InvalidInputException.of("locale", "kasl.member.error.locale-invalid"))
                        .toLanguageTag();
        transaction.executeWithoutResult(status -> {
            if (members.findByEmail(email)
                    .isPresent()) {
                return;
            }
            MemberTokens.IssuedInvite invite = tokens.invite(email, locale, invitedBy, INVITE_VALIDITY);
            auditLog.record(AuditEntry.builder(MemberAuditAction.INVITE)
                    .target("member-invite", invite.id())
                    .subjectRef("member-invite:" + invite.id())
                    .build());
            mails.sendInvite(email, locale, invite.issued(), sent -> {
                if (!sent) {
                    transaction.executeWithoutResult(inner -> tokens.deleteInvite(invite.id()));
                }
            });
        });
    }

    /**
     * 기한이 남은 초대.
     */
    public List<MemberInviteView> invites() {
        return tokens.pendingInvites()
                .stream()
                .map(invite -> new MemberInviteView(invite.id(), mask(invite.email()), invite.locale(),
                        invite.createdAt(), invite.expiresAt()))
                .toList();
    }

    /**
     * 초대를 취소한다.
     *
     * @throws NotFoundException
     *             없는 초대일 때
     */
    public void cancelInvite(long id) {
        transaction.executeWithoutResult(status -> {
            if (!tokens.deleteInvite(id)) {
                throw new NotFoundException();
            }
            auditLog.record(AuditEntry.builder(MemberAuditAction.INVITE_CANCEL)
                    .target("member-invite", id)
                    .subjectRef("member-invite:" + id)
                    .build());
        });
    }

    private MemberRow requireStatus(long id, MemberStatus expected) {
        MemberRow member = members.findById(id)
                .orElseThrow(NotFoundException::new);
        if (member.status() != expected) {
            throw new ConflictException();
        }
        return member;
    }
}
