package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurgeGuard;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.retention.internal.AccessLogRequestWriter;
import dev.isaacwell.kasl.retention.internal.HoldSnapshotRepository;
import dev.isaacwell.kasl.retention.internal.RetentionHoldAuditAction;
import dev.isaacwell.kasl.retention.internal.RetentionHoldNotices;
import dev.isaacwell.kasl.retention.internal.RetentionHoldRepository;
import dev.isaacwell.kasl.security.internal.IpRange;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 자동 삭제 보류의 구현 ({@code docs/recipes/modules.md} "법적 보류와 사이트의 자동 삭제 작업"). 사이트에는 {@link RetentionHolds}만 공개하고, 관리자 화면과 예약
 * 작업, 다른 모듈은 이 타입을 주입받는다.
 *
 * <p>
 * 수사기관·법원의 보전 요청이나 분쟁 대응처럼, 보유 기간이 지나도 지우면 안 되는 대상을 최고관리자가 등록한다. 보류는 대상(종류와 id), 까닭, 근거 번호, <b>만료일</b>을 가진다: 만료일은 꼭 있어야
 * 하고(기한 없는 보관을 만들지 않는다) 늘릴 수 있다. 근거가 영장·법원 명령이나 법령상 보존 의무이면 등록할 때 대상의 그때 내용을 보존 스키마({@code kasl_retained})에 사본으로 뜨고,
 * 해제·만료 때 지운다. 운영 데이터는 평소대로 처리된다: 자동 삭제도 관리자의 삭제도 막지 않는다. 근거가 "기타"이면 사본을 뜨지 않고, 보류가 살아 있는 동안 <b>자동으로 지우는 작업이 그 대상을
 * 건너뛴다</b>(해제하거나 만료되면 다음 실행부터 평소처럼 지운다). 운영 데이터의 내려받기 기능은 없다: 법적 근거의 사본만 최고관리자가 열고 수사기관 제출용으로 내보낸다.
 *
 * <p>
 * <b>자동 삭제 작업</b>이 지우기 전에 묻는 것.
 *
 * <ul>
 * <li>대상 하나: {@link #holds(String, long)}, 여러 개를 한 번에 거를 때: {@link #heldIds(String)}.
 * <li>회원이 쓴 것(댓글, 신고): {@link #covers}. 그 대상에 직접 걸린 보류와, 쓴 회원에 걸린 보류(기간 안에 쓴 것)를 함께 본다.
 * <li>코어의 영구 삭제 확인({@code ContentPurges.hold})을 거치는 글: 이 빈이 확인 장치({@link ContentPurgeGuard})로 등록돼 있다.
 * </ul>
 *
 * <p>
 * <b>본인의 수정·삭제·탈퇴</b>: 보류를 보지 않는다. 기능은 본인의 요청을 평소대로 처리하고, 법적 근거의 보류가 덮는 내용은 걸 때 뜬 사본으로 남는다. 본인의 응답과 화면이 보류가 없을 때와 같으므로
 * 보류가 드러나지 않는다. 근거가 "기타"인 보류도 본인의 삭제를 막지 않는다: 자동 삭제만 멈춘다(코어의 영구 삭제 확인을 거치는 글도 같다).
 *
 * <p>
 * <b>관리자의 삭제</b>: 막지 않는다. 근거가 "기타"인 보류가 덮으면 까닭을 받아 감사 로그에 남긴다. 코어의 영구 삭제 확인을 거치는 자동 삭제(보관 기간 만료 등)는 근거가 "기타"인 보류가 걸린 글을
 * 남긴다. 만료일의 상한과 알림 시점은 법이 정한 값이 아니라 KASL이 고른 값이라 {@code ComplianceDefaults}가 아니라 여기에 둔다.
 */
@ModuleApi
public class RetentionHoldOperations implements RetentionHolds, RetentionHolds.Held, ContentPurgeGuard {

    /** 회원을 가리키는 종류의 이름. 회원 모듈의 대상 종류와 같다. */
    public static final String MEMBER_TYPE = "member";

    /** 감사 기록의 대상 종류. */
    public static final String TARGET = "retention-hold";

    /** 방문자 접속 로그 보전의 종류. 대상은 하나의 글이 아니라 기간(과 IP)이라 대상의 번호는 0이다. 서버 작업이 그 기간의 로그를 접속 로그 파기와 따로 둔다. */
    public static final String ACCESS_LOG_TYPE = "access-log";

    /**
     * 만료일을 오늘부터 이보다 멀리 잡을 수 없다(등록, 연장 모두). 이것이 <b>보관 필요성의 재확인 주기</b>다: 보류는 적어도 1년마다 사람이 까닭을 적어 연장해야 이어지고(연장마다 감사 기록),
     * 연장의 횟수와 전체 기간에는 상한이 없다. 잊힌 보류가 끝없이 남지 않게 한다.
     */
    public static final Period MAX_PERIOD = Period.ofYears(1);

    /** 근거가 "기타"인 새 보류의 만료일 기본값. 화면이 오늘부터 이만큼 뒤를 채워 둔다. 진행 중인 분쟁·조사가 더 이어지면 까닭을 적어 연장한다. */
    public static final Period OTHER_DEFAULT_PERIOD = Period.ofDays(90);

    /** 만료 며칠 전부터 알릴지. */
    public static final int ALERT_DAYS_BEFORE = 7;

    /** 만료가 다가온 보류가 남아 있는 동안 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(3);

    /** 운영 알림 메일의 종류. 메일 종류는 {@code ops.retention-hold-expiring}이다. */
    public static final String ALERT_KIND = "retention-hold-expiring";

    /** 살아 있는 보류의 상한. 넘으면 등록을 받지 않는다. 대상을 나누며 이어 건 보류({@link #carryOver})는 상한에 걸리지 않지만 수에는 들어간다. */
    public static final int MAX_ACTIVE = 1000;

    /**
     * 감사 기록의 {@code reason}: 보류가 끝나 파기했다. 근거가 "기타"인 보류 때문에 잠가 두었던 것을 보류가 끝나 지운 기능이 쓴다(댓글의 {@code comment.held-purge}).
     */
    public static final String HOLD_ENDED = "hold-ended";

    /** 감사 기록 {@code retention.hold.snapshot-destroy}의 {@code reason}: 보류를 해제해 사본을 지웠다. */
    public static final String SNAPSHOT_RELEASED = "snapshot-released";

    /** 감사 기록 {@code retention.hold.snapshot-destroy}의 {@code reason}: 보류가 만료돼 매시 작업이 사본을 지웠다. */
    public static final String SNAPSHOT_EXPIRED = "snapshot-expired";

    /**
     * 끝난 보류의 기록을 두는 기간. 법에서 온 값이 아니다: 끝난 보류의 기록을 보관하라는 조문이 없어 할 일이 끝나면 지운다(개인정보 보호법 제21조 ①). 끝난 행에 기대는 정리(보류 때문에 잠가 둔
     * 댓글)가 여러 번 돌고, 잘못 해제한 것을 알아채 다시 등록할 만큼만 둔다. 끝난 때와 마지막으로 고친 때 가운데 늦은 때부터 센다.
     */
    public static final Duration ENDED_RECORD_GRACE = Duration.ofDays(7);

    /** 감사 기록 {@code retention.hold.purge}의 {@code reason}: 해제한 보류의 기록을 지웠다. */
    public static final String RECORD_RELEASED = "hold-record-released";

    /** 감사 기록 {@code retention.hold.purge}의 {@code reason}: 만료된 보류의 기록을 지웠다. */
    public static final String RECORD_EXPIRED = "hold-record-expired";

    /** 운영 알림 메일의 종류: 백업에서 복원해 법적 보류를 다시 확인해야 한다. 메일 종류는 {@code ops.retention-hold-restored}다. */
    public static final String RESTORED_ALERT_KIND = "retention-hold-restored";

    /** 복원한 뒤 확인하는 동안 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration RESTORED_MAIL_INTERVAL = Duration.ofDays(1);

    private static final String RESTORED_MAIL = "kasl.mail.ops.retention-hold-restored.";

    private static final Duration SLACK = Duration.ofHours(1);

    private static final String MAIL = "kasl.mail.ops.retention-hold-expiring.";

    private static final Logger log = LoggerFactory.getLogger(RetentionHoldOperations.class);

    private final RetentionHoldRepository repository;

    private final HoldSnapshotRepository snapshots;

    private final Supplier<@Nullable FileVault> fileVault;

    private final Function<ContentType<?>, HoldSnapshotSource> contentSnapshots;

    private final TransactionTemplate transaction;

    private final Supplier<List<RetentionHoldType>> registeredTypes;

    private final Supplier<List<ContentType<?>>> contentTypes;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Supplier<RetentionSiteProfile> profile;

    private final @Nullable AccessLogRequestWriter accessLogRequests;

    private final RestoredHoldGrace grace;

    private final Clock clock;

    /**
     * @param repository
     *            저장소
     * @param snapshots
     *            보류 시점 사본의 저장소
     * @param fileVault
     *            사본의 파일을 암호화해 복사하는 것. 쓸 때마다 꺼낸다. 없으면(서버 키가 없는 구성) 파일이 있는 사본을 뜨지 못해 등록이 실패한다
     * @param contentSnapshots
     *            콘텐츠 종류의 사본을 내주는 쪽을 만드는 것
     * @param transaction
     *            사본 파기 하나마다 여는 트랜잭션
     * @param registeredTypes
     *            영역과 모듈이 등록한 대상 종류. 쓸 때마다 꺼낸다
     * @param contentTypes
     *            콘텐츠 종류(코어의 영구 삭제 확인을 거친다). 쓸 때마다 꺼낸다
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param profile
     *            사이트의 운영 주체(화면의 안내와 근거 법령의 필수 여부). 쓸 때마다 꺼낸다
     * @param accessLogRequests
     *            접속 로그 보전 요청을 서버 작업에 넘기는 파일. 없으면(서버 작업이 없는 환경) 접속 로그 보전을 받지 않는다
     * @param grace
     *            백업에서 복원한 뒤 자동 삭제를 멈추는 기간
     * @param clock
     *            현재 시각의 출처
     */
    public RetentionHoldOperations(RetentionHoldRepository repository, HoldSnapshotRepository snapshots,
            Supplier<@Nullable FileVault> fileVault, Function<ContentType<?>, HoldSnapshotSource> contentSnapshots,
            TransactionTemplate transaction, Supplier<List<RetentionHoldType>> registeredTypes,
            Supplier<List<ContentType<?>>> contentTypes, AuditLog auditLog, AuditContextProvider contextProvider,
            @Nullable RepeatedOpsAlerts opsAlerts, Supplier<RetentionSiteProfile> profile,
            @Nullable AccessLogRequestWriter accessLogRequests, RestoredHoldGrace grace, Clock clock) {
        this.repository = repository;
        this.snapshots = snapshots;
        this.fileVault = fileVault;
        this.contentSnapshots = contentSnapshots;
        this.transaction = transaction;
        this.registeredTypes = registeredTypes;
        this.contentTypes = contentTypes;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.opsAlerts = opsAlerts;
        this.profile = profile;
        this.accessLogRequests = accessLogRequests;
        this.grace = grace;
        this.clock = clock;
    }

    // ---- 자동 삭제 작업이 묻는 것 ----

    /**
     * 그 대상의 자동 삭제를 건너뛸지: 근거가 "기타"인 살아 있는 보류가 걸려 있다. 근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 걸 때 사본을 떠 두었으므로 원본은 기간대로 지운다(자동 삭제
     * 판단에 세지 않는다).
     */
    public boolean holds(String targetType, long targetId) {
        return repository.ofTarget(targetType, targetId, true, today())
                .stream()
                .anyMatch(RetentionHoldOperations::skipsAutoDeletion);
    }

    @Override
    public int autoDelete(ToIntFunction<Held> deletion) {
        return autoDeletionPaused() ? 0 : deletion.applyAsInt(this);
    }

    /**
     * 백업에서 복원한 뒤 사라진 보류를 다시 등록할 때까지 자동 삭제를 쉬어야 하는지. 한 작업에서 일부만 쉬는 모듈이 묻는다. 작업 전체를 쉬면 {@link #autoDelete}를 쓴다.
     */
    public boolean autoDeletionPaused() {
        return grace.pausesPurge();
    }

    /** 지금 걸린 보류를 그대로 돌려준다(화면도 쓴다). 자동 삭제는 {@link #autoDelete}나 {@link #autoDeletionPaused}를 함께 쓴다. */
    @Override
    public Set<Long> heldIds(String targetType) {
        return Set.copyOf(repository.activeTargetIds(targetType, RetentionHoldBasis.OTHER, today()));
    }

    /**
     * 회원이 쓴 것(댓글, 신고 등)의 자동 삭제를 건너뛸지: 근거가 "기타"인 보류가 그 대상에 직접 걸렸거나, 쓴 회원에 걸려 그 기간 안에 쓴 것이다. 쓴 회원을 모르면 ({@code null}: 탈퇴해
     * 연결이 끊겼다) 그 대상에 직접 걸린 보류만 본다.
     *
     * @param targetType
     *            대상의 종류
     * @param targetId
     *            대상의 id
     * @param authorMemberId
     *            쓴 회원의 id. 회원이 쓴 것이 아니면 {@code null}
     * @param createdAt
     *            쓴 시각
     */
    public boolean covers(String targetType, long targetId, @Nullable Long authorMemberId, Instant createdAt) {
        return covered(targetType, targetId, authorMemberId, createdAt, true);
    }

    /**
     * {@link #covers}와 같되, 이미 끝난(해제·만료) 보류까지 본다. 근거가 "기타"인 보류 때문에 남겨 둔 것을 보류가 끝난 뒤에 지우는 쪽이 "보류 때문에 남겼던 것"을 가리는 데 쓴다(댓글의
     * 잠가 둔 내용).
     */
    public boolean everCovered(String targetType, long targetId, @Nullable Long authorMemberId, Instant createdAt) {
        return covered(targetType, targetId, authorMemberId, createdAt, false);
    }

    @Override
    public List<MemberScope> memberScopes() {
        return repository.ofType(MEMBER_TYPE, true, today())
                .stream()
                .filter(RetentionHoldOperations::skipsAutoDeletion)
                .map(hold -> new MemberScope(hold.targetId(), periodStart(hold), periodEnd(hold, hold.createdAt())))
                .toList();
    }

    /**
     * 코어의 영구 삭제 전 확인 ({@link ContentPurgeGuard}). 근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 걸 때 사본을 떠 두었으므로 어떤 까닭의 삭제도 붙잡지 않는다. 근거가
     * "기타"인 보류만 본다.
     *
     * <ul>
     * <li>본인의 삭제({@link ContentPurgeCause#AUTHOR})와 관리자의 영구 삭제({@link ContentPurgeCause#ADMIN}): 붙잡지 않는다. 관리자는
     * {@link #confirmAdminPurge}에서 까닭을 적어 확인했다.
     * <li>그 밖의 삭제(보관 기간 만료, 다시 적용): 그 글에 근거가 "기타"인 살아 있는 보류가 있으면 남긴다. 보류가 끝나면 코어의 매시
     * 작업({@code ContentPurges.releaseSettled})이 다시 물어 영구 삭제를 마무리한다.
     * </ul>
     */
    @Override
    public boolean holdsPurge(Owner owner, ContentPurgeCause cause) {
        if (cause.byAuthor() || cause == ContentPurgeCause.ADMIN) {
            return false;
        }
        return holds(owner.type(), owner.id());
    }

    /** 백업에서 복원한 뒤 며칠: 보관 기간이 지난 글의 보류가 사라졌을 수 있다. */
    @Override
    public boolean pausesAutoPurge() {
        return grace.pausesPurge();
    }

    /** 자동 삭제이면 복원한 뒤 쉬는 며칠도 본다. 미리 보는 것이라 쉬는 날을 세기 시작하지 않는다. */
    @Override
    public boolean wouldHoldPurge(Owner owner, ContentPurgeCause cause) {
        return (cause == ContentPurgeCause.SYSTEM && grace.until() != null) || holdsPurge(owner, cause);
    }

    @Override
    public AdminPurgeCheck adminPurgeCheck(Owner owner) {
        return adminDeletionCheck(owner.type(), owner.id());
    }

    @Override
    public void confirmAdminPurge(Owner owner, @Nullable String reason) {
        confirmAdminDeletion(owner.type(), owner.id(), reason);
    }

    // ---- 관리자의 직접 삭제 ----

    @Override
    public AdminPurgeCheck adminDeletionCheck(String targetType, long targetId) {
        return adminDeletionCheck(targetType, targetId, null, null);
    }

    @Override
    public AdminPurgeCheck adminDeletionCheck(String targetType, long targetId, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt) {
        return skippingHolds(targetType, targetId, authorMemberId, writtenAt, true).isEmpty()
                ? AdminPurgeCheck.FREE
                : AdminPurgeCheck.REASON_REQUIRED;
    }

    @Override
    @Transactional
    public void confirmAdminDeletion(String targetType, long targetId, @Nullable String reason) {
        confirmAdminDeletion(targetType, targetId, null, null, reason);
    }

    @Override
    @Transactional
    public void confirmAdminDeletion(String targetType, long targetId, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt, @Nullable String reason) {
        List<RetentionHold> active = skippingHolds(targetType, targetId, authorMemberId, writtenAt, true);
        if (active.isEmpty()) {
            return;
        }
        String checked = reason == null || reason.isBlank() ? null : reason.strip();
        if (checked == null || checked.length() > 500) {
            throw InvalidInputException.of("reason", "kasl.retention.error.admin-delete-reason");
        }
        for (RetentionHold hold : active) {
            auditLog.record(entry(RetentionHoldAuditAction.ADMIN_DELETE, hold).detail("basis", hold.basis()
                    .name())
                    .detail("reason", checked)
                    .detail("deleted_type", targetType)
                    .detail("deleted_id", targetId)
                    .build());
        }
    }

    // ---- 관리 ----

    /**
     * 보류를 걸 수 있는 대상의 종류: 영역과 모듈이 등록한 것과 콘텐츠 종류. 이름순.
     */
    public List<RetentionHoldType> types() {
        Map<String, RetentionHoldType> found = new LinkedHashMap<>();
        for (ContentType<?> content : contentTypes.get()) {
            found.put(content.type(), RetentionHoldType.builtIn(content.type(), content.labelKey(),
                    contentSnapshots.apply(content)));
        }
        for (RetentionHoldType registered : registeredTypes.get()) {
            found.put(registered.type(), registered);
        }
        if (accessLogRequests != null) {
            // 서버 작업이 요청 파일을 읽는 환경에서만 받는다: 받기만 하고 지키지 못하는 보류를 만들지 않는다
            found.put(ACCESS_LOG_TYPE, RetentionHoldType.builtIn(ACCESS_LOG_TYPE, "kasl.retention.type.access-log",
                    null));
        }
        return found.values()
                .stream()
                .sorted((left, right) -> left.type()
                        .compareTo(right.type()))
                .toList();
    }

    /**
     * 목록의 한 쪽. 살아 있는 것 먼저, 만료일이 이른 것부터.
     *
     * @param includeEnded
     *            해제했거나 만료된 보류도 볼지
     */
    public List<RetentionHold> list(boolean includeEnded, long offset, int limit) {
        return repository.list(includeEnded, today(), offset, limit);
    }

    /**
     * 목록의 전체 수.
     */
    public long count(boolean includeEnded) {
        return repository.count(includeEnded, today());
    }

    /**
     * 오늘(한국 시간). 보류가 살아 있는지를 가르는 기준이다.
     */
    public LocalDate today() {
        return KstTime.today(clock);
    }

    /**
     * 보류를 등록한다. 같은 대상에 여러 보류를 걸 수 있다(요청이 여럿일 수 있다): 하나라도 살아 있으면 지우지 않는다.
     *
     * <p>
     * 근거가 영장·법원 명령이나 법령상 보존 의무이면 같은 트랜잭션에서 대상의 그때 내용을 보존 스키마에 사본으로 뜬다: 대상 자신과, 회원 보류면 그 회원이 보류 기간에 쓴 것(종류마다
     * {@link MemberAuthored#by}로 정한 것)을. 파일은 원본을 건드리지 않고 암호화해 복사한다. 하나라도 실패하면 등록 전체가 되돌려진다. 근거가 "기타"인 보류는 사본을 뜨지 않는다.
     *
     * <p>
     * 회원 보류의 기간은 등록한 날을 넘지 못한다(모든 근거): 보류는 등록한 때까지 쓴 것을 덮는다. 기간을 비우면 처음부터 등록한 때까지다. 그 뒤의 자료가 필요하면 새 보류를 건다.
     *
     * @throws InvalidInputException
     *             모르는 종류, 지난 만료일, 상한을 넘는 만료일, 회원이 아닌 대상의 기간, 뒤집힌 기간, 등록한 날 뒤의 기간, 사본을 뜰 대상이 없음(400)
     * @throws ConflictException
     *             살아 있는 보류가 상한에 닿았을 때(409)
     */
    @Transactional
    public RetentionHold register(Draft draft) {
        RetentionHoldType type = types().stream()
                .filter(known -> known.type()
                        .equals(draft.targetType()))
                .findFirst()
                .orElseThrow(() -> InvalidInputException.of("targetType", "kasl.retention.error.unknown-type"));
        boolean accessLog = ACCESS_LOG_TYPE.equals(type.type());
        if (accessLog != (draft.logScope() != null)) {
            throw InvalidInputException.of("logFrom", accessLog
                    ? "kasl.retention.error.log-range"
                    : "kasl.retention.error.log-not-allowed");
        }
        long targetId = accessLog ? 0 : draft.targetId();
        if (!accessLog && targetId <= 0) {
            throw InvalidInputException.of("targetId", "kasl.retention.error.target-id");
        }
        RetentionHold.LogScope logScope = accessLog ? checkLogScope(draft.logScope()) : null;
        LocalDate from = draft.periodFrom();
        LocalDate to = draft.periodTo();
        LocalDate today = today();
        checkPeriod(type, from, to, today);
        String reason = requireText(draft.reason(), "reason", 500);
        String reference = draft.reference() == null || draft.reference()
                .isBlank() ? null : requireText(draft.reference(), "reference", 200);
        RetentionHold.Legal legal = checkLegal(draft, type, reference, today);
        RetentionHold.Investigation investigation = checkInvestigation(draft, legal);
        if (investigation.disclosure() != null) {
            // 보전요청의 비밀유지는 운영자가 고른 공개 여부에서 나온다(본인에게 알림이 아니면 비밀)
            legal = new RetentionHold.Legal(legal.reasonType(), legal.legalBasis(), legal.issuedOn(), investigation
                    .disclosure()
                    .secret(), legal.consentItems());
        }
        RetentionHold.Notice notice = checkNotice(draft.notice(), legal);
        requireExpiry(draft.expiresOn(), today);
        if (!accessLog) {
            type.lockTarget(targetId);
        }
        if (repository.count(false, today) >= MAX_ACTIVE) {
            throw new ConflictException("kasl.retention.error.too-many", MAX_ACTIVE);
        }
        AuditActor actor = contextProvider.current()
                .actor();
        Instant now = clock.instant();
        long id = repository.insert(type.type(), targetId, from, to, draft.basis(), reason, reference,
                draft.expiresOn(), legal, notice, logScope, investigation,
                actor.type() == AuditActorType.ADMIN ? actor.id() : null, repository.recorderName(actor), now);
        RetentionHold hold = repository.find(id)
                .orElseThrow();
        SnapshotTally tally = !accessLog && hold.basis()
                .snapshots() ? captureSnapshots(hold, type, now) : null;
        auditLog.record(entry(RetentionHoldAuditAction.REGISTER, hold).detail("basis", hold.basis()
                .name())
                .detail("snapshots", tally == null ? null : tally.counts())
                .detail("snapshot_files", tally == null ? null : tally.files())
                .detail("snapshot_bytes", tally == null ? null : tally.bytes())
                .detail("reason", reason)
                .detail("reference", reference)
                .detail("period_from", from == null ? null : from.toString())
                .detail("period_to", to == null ? null : to.toString())
                .detail("reason_type", legal.reasonType() == null
                        ? null
                        : legal.reasonType()
                                .name())
                .detail("legal_basis", legal.legalBasis())
                .detail("issued_on", legal.issuedOn() == null
                        ? null
                        : legal.issuedOn()
                                .toString())
                .detail("secrecy", legal.secrecy())
                .detail("consent_items", legal.consentItems()
                        .isEmpty()
                                ? null
                                : legal.consentItems()
                                        .stream()
                                        .map(RetentionConsentItem::name)
                                        .sorted()
                                        .toList())
                .detail("log_from", logScope == null
                        ? null
                        : logScope.from()
                                .toString())
                .detail("log_to", logScope == null
                        ? null
                        : logScope.to()
                                .toString())
                .detail("log_ip", logScope == null ? null : logScope.ip())
                .detail("scope", investigation.scope())
                .detail("access_handling", investigation.accessHandling())
                .detail("investigator_notice_plan", investigation.noticePlan())
                .detail("release_contact_requested", investigation.releaseContactRequested())
                .detail("disclosure", investigation.disclosure() == null
                        ? null
                        : investigation.disclosure()
                                .name())
                .detail("consent_notice", investigation.consentNotice() == null
                        ? null
                        : investigation.consentNotice()
                                .name())
                .detail("choice_reason", investigation.choiceReason())
                .build());
        if (accessLog) {
            accessLogChanged();
        }
        return hold;
    }

    @Override
    @Transactional
    public List<Long> carryOver(String targetType, long from, long to) {
        RetentionHoldType type = types().stream()
                .filter(known -> known.type()
                        .equals(targetType))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("등록되지 않은 보류의 종류입니다: " + targetType));
        Instant now = clock.instant();
        List<Long> copied = repository.copyActive(targetType, from, to, now, today());
        for (long id : copied) {
            RetentionHold hold = repository.find(id)
                    .orElseThrow();
            SnapshotTally tally = hold.basis()
                    .snapshots() ? captureSnapshots(hold, type, now) : null;
            auditLog.record(entry(RetentionHoldAuditAction.REGISTER, hold).detail("basis", hold.basis()
                    .name())
                    .detail("carried_from", from)
                    .detail("snapshots", tally == null ? null : tally.counts())
                    .detail("snapshot_files", tally == null ? null : tally.files())
                    .detail("snapshot_bytes", tally == null ? null : tally.bytes())
                    .detail("reason", hold.reason())
                    .detail("reference", hold.reference())
                    .build());
        }
        return copied;
    }

    /**
     * 만료일을 바꾼다(연장). 해제한 보류는 바꿀 수 없다(새로 등록한다). 이미 만료된 보류는 근거가 "기타"일 때만 다시 살릴 수 있다: 영장·법원 명령, 법령상 보존 의무의 보류는 만료되면 사본을
     * 지우므로 다시 살리지 않고 새로 등록한다(새 등록이 그때의 사본을 뜬다). 백업에서 복원한 뒤 며칠은 사본이 남아 있으면 다시 살릴 수 있다: 백업 뒤에 연장한 것을 다시 연장한다. 연장은 사본을 다시
     * 뜨지 않는다.
     *
     * @throws NotFoundException
     *             없는 보류일 때(404)
     * @throws ConflictException
     *             버전이 맞지 않거나, 해제한 보류이거나, 만료된 법적 근거의 보류일 때(409)
     */
    @Transactional
    public RetentionHold extend(long id, LocalDate expiresOn, String reason, long version) {
        RetentionHold hold = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        String checked = requireText(reason, "reason", 500);
        if (hold.releasedAt() != null) {
            throw new ConflictException("kasl.retention.error.released");
        }
        if (hold.basis()
                .snapshots() && !extendable(List.of(hold)).contains(id)) {
            throw new ConflictException("kasl.retention.error.expired-snapshot");
        }
        requireExpiry(expiresOn, today());
        if (repository.updateExpiry(id, expiresOn, clock.instant(), version) == 0) {
            throw new ConflictException();
        }
        RetentionHold updated = repository.find(id)
                .orElseThrow();
        auditLog.record(entry(RetentionHoldAuditAction.EXTEND, updated).detail("reason", checked)
                .detail("expires_on_before", hold.expiresOn()
                        .toString())
                .build());
        if (ACCESS_LOG_TYPE.equals(hold.targetType())) {
            accessLogChanged();
        }
        return updated;
    }

    /**
     * 화면이 만료일 변경을 내줄 보류: 살아 있는 것. 백업에서 복원한 뒤 며칠은 만료된 것도 든다(백업 뒤에 연장한 것이 만료로 돌아왔을 수 있다). 근거가 영장·법원 명령이나 법령상 보존 의무이면 사본이
     * 남아 있어야 한다.
     *
     * @return 그 보류들의 id
     */
    public Set<Long> extendable(Collection<RetentionHold> candidates) {
        LocalDate today = today();
        boolean restored = grace.until() != null;
        Set<Long> withSnapshots = restored ? Set.copyOf(snapshots.holdIdsWithSnapshots()) : Set.of();
        return candidates.stream()
                .filter(hold -> hold.activeOn(today) || (restored && hold.releasedAt() == null && (!hold.basis()
                        .snapshots() || withSnapshots.contains(hold.id()))))
                .map(RetentionHold::id)
                .collect(Collectors.toSet());
    }

    /**
     * 보류를 해제한다. 다음 실행부터 그 대상을 평소처럼 지운다. 그 보류의 사본은 같은 트랜잭션에서 지우고, 암호문 파일은 커밋 뒤에 지운다.
     *
     * @throws NotFoundException
     *             없는 보류일 때(404)
     * @throws ConflictException
     *             버전이 맞지 않거나 이미 해제한 보류일 때(409)
     */
    @Transactional
    public RetentionHold release(long id, String reason, long version) {
        RetentionHold hold = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        String checked = requireText(reason, "reason", 500);
        if (hold.releasedAt() != null) {
            throw new ConflictException("kasl.retention.error.released");
        }
        AuditActor actor = contextProvider.current()
                .actor();
        if (repository.release(id, repository.recorderName(actor), clock.instant(), version) == 0) {
            throw new ConflictException();
        }
        RetentionHold updated = repository.find(id)
                .orElseThrow();
        auditLog.record(entry(RetentionHoldAuditAction.RELEASE, updated).detail("reason", checked)
                .build());
        destroySnapshots(updated, SNAPSHOT_RELEASED, false);
        if (ACCESS_LOG_TYPE.equals(hold.targetType())) {
            accessLogChanged();
        }
        return updated;
    }

    // ---- 보류 시점 사본 ----

    /**
     * 그 보류의 사본(내용 없이). 뜬 순서대로. 보류가 끝났으면(사본을 지웠으면) 비어 있다.
     */
    public List<RetainedSnapshot> snapshots(long holdId) {
        return snapshots.ofHold(holdId);
    }

    /**
     * 사본 하나를 연다 (최고관리자). 사유 없이 연다: 열람 제한 사본({@link RetainedSnapshot#restricted()})은 열리지 않는다(400). 화면은
     * {@link #openSnapshot(long, long, String)}을 쓴다.
     *
     * @throws NotFoundException
     *             그 보류의 사본이 아닐 때(지웠거나 다른 보류의 것)
     * @throws InvalidInputException
     *             열람 제한 사본일 때
     */
    @Transactional
    public RetainedSnapshot.Content openSnapshot(long holdId, long snapshotId) {
        return openSnapshot(holdId, snapshotId, null);
    }

    /**
     * 사본 하나를 연다 (최고관리자). 열 때마다 감사 로그 {@code retention.hold.view-snapshot}에 남긴다(누가, 어느 보류의 어느 대상, 칸 수, 사유. 내용은 남기지 않는다).
     * 불법촬영물 등 신고로 열람을 제한한 사본은 사유가 꼭 있어야 한다(성폭력처벌법 제14조 ④: 소지·시청 자체가 죄가 될 수 있어 여는 사람과 까닭을 남긴다).
     *
     * @param reason
     *            여는 사유. 열람 제한 사본이면 꼭 있고, 그 밖에는 있으면 감사 로그에 남긴다(500자까지)
     * @throws NotFoundException
     *             그 보류의 사본이 아닐 때(지웠거나 다른 보류의 것)
     * @throws InvalidInputException
     *             열람 제한 사본인데 사유가 없거나, 사유가 500자를 넘을 때
     */
    @Transactional
    public RetainedSnapshot.Content openSnapshot(long holdId, long snapshotId, @Nullable String reason) {
        RetainedSnapshot snapshot = findSnapshot(holdId, snapshotId);
        String checked = checkSnapshotReason(snapshot, reason);
        List<RetainedField> fields = openFields(snapshotId);
        List<RetainedSnapshot.File> files = snapshots.files(snapshotId)
                .stream()
                .map(HoldSnapshotRepository.StoredFile::file)
                .toList();
        auditLog.record(AuditEntry.builder(RetentionHoldAuditAction.VIEW_SNAPSHOT)
                .target(TARGET, holdId, snapshot.targetType() + ":" + snapshot.targetId())
                .detail("hold_id", holdId)
                .detail("snapshot_id", snapshotId)
                .detail("target_type", snapshot.targetType())
                .detail("target_id", snapshot.targetId())
                .detail("fields", fields.size())
                .detail("files", files.size())
                .detail("restricted", snapshot.restricted() ? Boolean.TRUE : null)
                .detail("reason", checked)
                .build());
        return new RetainedSnapshot.Content(snapshot, fields, files);
    }

    /**
     * 사본의 파일 하나를 풀어 준다 (최고관리자). 저장하지 않는다: 부르는 쪽은 응답을 {@code no-store}로 보낸다. 열 때마다 감사 로그
     * {@code retention.hold.view-snapshot-file}에 남긴다(파일의 SHA-256, 사유). 열람 제한 사본은 사유가 꼭 있어야 하고 화면은 먼저 흐리게 보인다.
     *
     * @param reason
     *            여는 사유. 열람 제한 사본이면 꼭 있다
     * @throws NotFoundException
     *             그 보류의 사본·파일이 아닐 때
     * @throws InvalidInputException
     *             열람 제한 사본인데 사유가 없을 때
     * @throws ConflictException
     *             암호문이 없거나 열리지 않을 때(409)
     */
    @Transactional
    public OpenedSnapshotFile openSnapshotFile(long holdId, long snapshotId, long fileId, @Nullable String reason) {
        RetainedSnapshot snapshot = findSnapshot(holdId, snapshotId);
        String checked = checkSnapshotReason(snapshot, reason);
        HoldSnapshotRepository.StoredFile stored = snapshots.files(snapshotId)
                .stream()
                .filter(candidate -> candidate.file()
                        .id() == fileId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        byte[] content = decrypt(stored);
        auditLog.record(AuditEntry.builder(RetentionHoldAuditAction.VIEW_SNAPSHOT_FILE)
                .target(TARGET, holdId, snapshot.targetType() + ":" + snapshot.targetId())
                .detail("hold_id", holdId)
                .detail("snapshot_id", snapshotId)
                .detail("target_type", snapshot.targetType())
                .detail("target_id", snapshot.targetId())
                .detail("file_id", fileId)
                .detail("sha256", stored.file()
                        .sha256())
                .detail("restricted", snapshot.restricted() ? Boolean.TRUE : null)
                .detail("reason", checked)
                .build());
        return new OpenedSnapshotFile(snapshot, stored.file(), content);
    }

    /**
     * 수사기관 제출용으로 보류의 사본 전체를 푼다 (최고관리자). 파일마다 SHA-256을 다시 계산해 뜰 때의 값과 맞는지 본다. 감사 로그
     * {@code retention.hold.export-snapshot}에 사본 수, 파일 수, 사유를 남긴다. 열람 제한 사본도 넣는다(사유가 꼭 있으므로 그 사유로 연다).
     *
     * @param reason
     *            사유(수사기관, 공문 번호 등). 꼭 있다
     * @throws NotFoundException
     *             없는 보류일 때
     * @throws InvalidInputException
     *             사유가 없거나 500자를 넘거나, 내보낼 사본이 없을 때
     * @throws ConflictException
     *             암호문이 없거나 열리지 않을 때(409)
     */
    @Transactional
    public SnapshotExport exportSnapshots(long holdId, String reason) {
        RetentionHold hold = repository.find(holdId)
                .orElseThrow(NotFoundException::new);
        String checked = reason.strip();
        if (checked.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.retention.error.snapshot-reason");
        }
        if (checked.length() > 500) {
            throw InvalidInputException.of("reason", "kasl.retention.error.snapshot-reason-too-long");
        }
        List<RetainedSnapshot> found = snapshots.ofHold(holdId);
        if (found.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.retention.error.snapshot-export-empty");
        }
        List<ExportedSnapshot> exported = new ArrayList<>();
        int files = 0;
        long bytes = 0;
        for (RetainedSnapshot snapshot : found) {
            List<ExportedFile> contents = new ArrayList<>();
            for (HoldSnapshotRepository.StoredFile stored : snapshots.files(snapshot.id())) {
                byte[] content = decrypt(stored);
                if (!FileVault.sha256(content)
                        .equals(stored.file()
                                .sha256())) {
                    throw new IllegalStateException("사본 파일의 SHA-256이 사본을 만들 때와 다릅니다: " + stored.file()
                            .id());
                }
                contents.add(new ExportedFile(stored.file(), content));
                files++;
                bytes += content.length;
            }
            exported.add(new ExportedSnapshot(snapshot, openFields(snapshot.id()), contents));
        }
        auditLog.record(entry(RetentionHoldAuditAction.EXPORT_SNAPSHOT, hold).detail("snapshots", exported.size())
                .detail("files", files)
                .detail("bytes", bytes)
                .detail("restricted", found.stream()
                        .filter(RetainedSnapshot::restricted)
                        .count())
                .detail("reason", checked)
                .build());
        return new SnapshotExport(hold, exported, clock.instant());
    }

    /**
     * 보류를 등록하면 뜰 사본의 수와 크기를 미리 센다 (등록 화면의 확인 단계). 내용을 읽어 세기만 하고 아무것도 남기지 않는다. 근거가 "기타"이거나 접속 로그 보전이면 뜨지 않으므로 빈 결과다. 회원
     * 보류는 그 회원이 기간 안(끝은 지금까지)에 쓴 것을 함께 센다.
     *
     * @throws InvalidInputException
     *             모르는 종류, 회원이 아닌 대상의 기간, 뒤집힌 기간, 오늘 뒤의 기간, 대상이 없음(400)
     */
    @Transactional(readOnly = true)
    public SnapshotPreview previewSnapshots(String targetType, long targetId, @Nullable LocalDate periodFrom,
            @Nullable LocalDate periodTo, RetentionHoldBasis basis) {
        RetentionHoldType type = types().stream()
                .filter(known -> known.type()
                        .equals(targetType))
                .findFirst()
                .orElseThrow(() -> InvalidInputException.of("targetType", "kasl.retention.error.unknown-type"));
        if (ACCESS_LOG_TYPE.equals(type.type()) || !basis.snapshots()) {
            return new SnapshotPreview(false, Map.of(), 0, 0);
        }
        if (targetId <= 0) {
            throw InvalidInputException.of("targetId", "kasl.retention.error.target-id");
        }
        checkPeriod(type, periodFrom, periodTo, today());
        HoldSnapshotSource source = type.snapshotSource()
                .orElseThrow(
                        () -> new IllegalStateException("보류 종류 " + type.type() + "에 사본을 만드는 HoldSnapshotSource가 없습니다"));
        HoldSnapshot direct = source.snapshot(targetId)
                .orElseThrow(() -> InvalidInputException.of("targetId", "kasl.retention.error.target-not-found"));
        Map<String, Long> counts = new TreeMap<>();
        List<String> fileIds = new ArrayList<>();
        counts.merge(type.type(), 1L, Long::sum);
        direct.files()
                .forEach(file -> fileIds.add(file.fileId()));
        if (type.memberScope()) {
            Instant now = clock.instant();
            Instant from = periodFrom == null ? null : KstTime.startOfDay(periodFrom);
            Instant until = periodEnd(periodTo, now);
            for (RetentionHoldType other : types()) {
                if (other.memberScope()) {
                    continue;
                }
                Optional<HoldSnapshotSource> otherSource = other.snapshotSource();
                if (otherSource.isEmpty() || !(otherSource.get()
                        .memberAuthored() instanceof MemberAuthored.By by)) {
                    continue;
                }
                for (long authoredId : by.finder()
                        .authoredBy(targetId, from, until)) {
                    Optional<HoldSnapshot> authored = otherSource.get()
                            .snapshot(authoredId);
                    if (authored.isPresent()) {
                        counts.merge(other.type(), 1L, Long::sum);
                        authored.get()
                                .files()
                                .forEach(file -> fileIds.add(file.fileId()));
                    }
                }
            }
        }
        FileVault vault = fileVault.get();
        FileVault.Measured measured = vault == null || fileIds.isEmpty()
                ? new FileVault.Measured(0, 0)
                : vault.measure(fileIds);
        return new SnapshotPreview(true, counts, measured.files(), measured.bytes());
    }

    /**
     * 사본의 칸을 읽고 암호화한 칸을 푼다. 풀지 못하면(잠근 마스터 키가 설정에 없다) 그 칸은 빼고 돌려준다.
     */
    private List<RetainedField> openFields(long snapshotId) {
        HoldSnapshotRepository.StoredFields stored = snapshots.fields(snapshotId);
        List<String> sealed = stored.fields()
                .stream()
                .filter(HoldSnapshotRepository.StoredField::sealed)
                .map(HoldSnapshotRepository.StoredField::stored)
                .toList();
        List<String> opened = List.of();
        String keyName = stored.keyName();
        String wrappedKey = stored.wrappedKey();
        FileVault vault = fileVault.get();
        if (!sealed.isEmpty() && keyName != null && wrappedKey != null && vault != null) {
            opened = vault.openTexts(keyName, wrappedKey, sealed)
                    .orElse(List.of());
        }
        List<RetainedField> fields = new ArrayList<>();
        int next = 0;
        for (HoldSnapshotRepository.StoredField field : stored.fields()) {
            if (!field.sealed()) {
                fields.add(new RetainedField(field.labelKey(), field.stored()));
            } else if (next < opened.size()) {
                fields.add(RetainedField.secret(field.labelKey(), opened.get(next++)));
            }
        }
        return List.copyOf(fields);
    }

    private RetainedSnapshot findSnapshot(long holdId, long snapshotId) {
        return snapshots.find(snapshotId)
                .filter(found -> found.holdId() == holdId)
                .orElseThrow(NotFoundException::new);
    }

    /** 여는 사유를 본다: 열람 제한 사본이면 꼭 있고, 500자까지. 비었으면 {@code null}. */
    private static @Nullable String checkSnapshotReason(RetainedSnapshot snapshot, @Nullable String reason) {
        String trimmed = reason == null ? "" : reason.strip();
        if (trimmed.length() > 500) {
            throw InvalidInputException.of("reason", "kasl.retention.error.snapshot-reason-too-long");
        }
        if (snapshot.restricted() && trimmed.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.retention.error.snapshot-reason");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private byte[] decrypt(HoldSnapshotRepository.StoredFile stored) {
        FileVault vault = fileVault.get();
        if (vault == null) {
            throw new ConflictException("kasl.retention.error.snapshot-file-unavailable");
        }
        return vault.openPreserved(stored.vaultName(), stored.wrappedKey())
                .orElseThrow(() -> new ConflictException("kasl.retention.error.snapshot-file-unavailable"));
    }

    /**
     * 불법촬영물등 신고로 지운 대상의 사본에 열람 제한 표시를 켠다 (소지 자체가 죄가 될 수 있어 여는 사람과 방법을 좁힌다). 그 대상의 사본과, 사본 파일의 내용(SHA-256)이 주어진 것과 같은 다른
     * 대상의 사본(같은 이미지를 쓰던 글)을 함께 표시한다. 사본의 내용은 바꾸지 않는다. 신고 모듈이 삭제와 같은 트랜잭션에서 부른다.
     *
     * @param sha256s
     *            지운 대상의 파일 내용(SHA-256, 16진수)
     * @return 이번에 표시한 사본의 수
     */
    public int restrictSnapshots(String targetType, long targetId, Collection<String> sha256s) {
        return snapshots.restrict(targetType, targetId, sha256s);
    }

    /**
     * 끝난(만료, 해제) 보류에 남은 사본을 지운다. 매시 작업이 부른다: 만료된 보류의 사본을 지우고, 해제 때 지우지 못한 것과 복원한 DB에 남은 것의 안전망을 겸한다. 백업에서 복원한 뒤 며칠은 만료된
     * 보류의 사본을 지우지 않는다: 백업 뒤에 연장한 보류가 만료된 것으로 돌아왔을 수 있다. 해제한 보류의 사본은 기다리지 않는다. 보류 하나마다 트랜잭션을 따로 열고, 하나가 실패해도 나머지를 본다.
     *
     * @return 사본을 지운 보류의 수
     */
    public int destroyEndedSnapshots() {
        int destroyed = 0;
        boolean paused = autoDeletionPaused();
        for (long holdId : snapshots.holdIdsWithSnapshots()) {
            try {
                Boolean done = transaction.execute(status -> {
                    Optional<RetentionHold> hold = repository.lock(holdId);
                    if (hold.isEmpty() || hold.get()
                            .activeOn(today())
                            || (paused && hold.get()
                                    .releasedAt() == null)) {
                        return false;
                    }
                    return destroySnapshots(hold.get(), hold.get()
                            .releasedAt() == null ? SNAPSHOT_EXPIRED : SNAPSHOT_RELEASED, true);
                });
                if (Boolean.TRUE.equals(done)) {
                    destroyed++;
                }
            } catch (RuntimeException e) {
                log.warn("끝난 보류의 사본을 지우지 못했습니다: 보류 {}", holdId, e);
            }
        }
        return destroyed;
    }

    /**
     * 끝난 지 {@link #ENDED_RECORD_GRACE}이 지나고 남은 일이 없는 보류의 기록을 지운다. 매시 작업이 사본 파기 바로 뒤에 부른다. 사본이 남았거나, 본인에게 알릴 것으로 정했는데 통지
     * 기록이 없거나, 이어진 요구가 종결되지 않은 보류는 그 일을 마칠 때까지 둔다. 요구 기록과 제공 대장은 남고 연결만 비워진다. 보류마다 트랜잭션을 따로 열고, 하나가 실패해도 나머지를 본다.
     *
     * <p>
     * 감사 로그 {@code retention.hold.purge}를 보류마다 한 건 남기고, 행에만 있던 글(수사기관의 답, 본인 통지 기록, 수사기관 통보 메모)을 그때 옮긴다: 끝난 뒤 본인이나
     * 수사기관이 물으면 감사 로그로 답한다.
     *
     * @return 지운 보류의 수
     */
    public int purgeEnded() {
        Instant cutoff = clock.instant()
                .minus(ENDED_RECORD_GRACE);
        LocalDate today = today();
        int purged = 0;
        boolean paused = autoDeletionPaused();
        for (long holdId : repository.purgeableEnded(today, cutoff)) {
            try {
                Boolean done = transaction.execute(status -> purgeRecord(holdId, today, cutoff, paused));
                if (Boolean.TRUE.equals(done)) {
                    purged++;
                }
            } catch (RuntimeException e) {
                log.warn("끝난 보류의 기록을 지우지 못했습니다: 보류 {}", holdId, e);
            }
        }
        return purged;
    }

    private boolean purgeRecord(long holdId, LocalDate today, Instant cutoff, boolean paused) {
        Optional<RetentionHold> locked = repository.lock(holdId);
        if (locked.isEmpty() || (paused && locked.get()
                .releasedAt() == null)) {
            // 복원한 뒤 며칠: 백업 뒤에 연장한 보류가 만료된 것으로 돌아왔을 수 있다
            return false;
        }
        if (repository.deleteEnded(holdId, today, cutoff) == 0) {
            return false;
        }
        RetentionHold hold = locked.get();
        Instant releasedAt = hold.releasedAt();
        RetentionHold.Notice notice = hold.notice();
        Instant sentAt = notice.sentAt();
        LocalDate notifiedOn = hold.agencyNotice()
                .notifiedOn();
        auditLog.record(entry(RetentionHoldAuditAction.PURGE, hold).actor(AuditActor.system("retention-hold-purge"))
                .detail("reason", releasedAt == null ? RECORD_EXPIRED : RECORD_RELEASED)
                .detail("basis", hold.basis()
                        .name())
                .detail("reference", hold.reference())
                .detail("ended_at", (releasedAt == null
                        ? KstTime.startOfDay(hold.expiresOn()
                                .plusDays(1))
                        : releasedAt).toString())
                .detail("notice_permitted", notice.permitted())
                .detail("notice_answer", notice.answer())
                .detail("notice_record", notice.record())
                .detail("notice_sent_at", sentAt == null ? null : sentAt.toString())
                .detail("agency_notified_on", notifiedOn == null ? null : notifiedOn.toString())
                .detail("agency_notice_note", hold.agencyNotice()
                        .note())
                .build());
        return true;
    }

    /**
     * 보류 하나.
     */
    public Optional<RetentionHold> find(long id) {
        return repository.find(id);
    }

    /**
     * 사이트의 운영 주체. 화면이 경우마다 다른 안내를 고른다.
     */
    public RetentionSiteProfile.OperatorKind operatorKind() {
        return profile.get()
                .operatorKind();
    }

    /**
     * 본인 통지의 기록을 고친다: 본인에게 알려도 되는지에 대한 수사기관의 답, "수사기관이 통지해도 된다고 확인함", 통지 기록. 살아 있는 보류는 비밀유지 요청이 없다고 고른 것(영장·법원 명령, 법령상
     * 보존 의무)에서만 받는다. 끝난(해제·만료) 보류는 끝난 뒤에 본인에게 알릴 것으로 정한 것({@link RetentionHold#noticeExpectedAfterEnd})에서 받는다: 알렸는지,
     * 알리지 않았다면 그 까닭을 적어 점검 알림을 닫는다. 감사 로그 {@code retention.hold.notice-record}에 남는다.
     *
     * @throws NotFoundException
     *             없는 보류일 때(404)
     * @throws ConflictException
     *             버전이 맞지 않거나, 비밀유지 요청이 있거나 근거가 "기타"인 살아 있는 보류이거나, 알릴 것으로 정하지 않은 끝난 보류일 때(409)
     */
    @Transactional
    public RetentionHold recordNotice(long id, @Nullable String answer, boolean permitted, @Nullable String record,
            long version) {
        RetentionHold hold = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        if (!hold.activeOn(today())) {
            if (!hold.noticeExpectedAfterEnd()) {
                throw new ConflictException("kasl.retention.error.released");
            }
        } else if (!Boolean.FALSE.equals(hold.legal()
                .secrecy())) {
            throw new ConflictException("kasl.retention.error.notice-secrecy");
        }
        String checkedAnswer = optionalText(answer, "noticeAnswer", 500);
        String checkedRecord = optionalText(record, "noticeRecord", 500);
        if (repository.updateNotice(id, checkedAnswer, permitted, checkedRecord, clock.instant(), version) == 0) {
            throw new ConflictException();
        }
        RetentionHold updated = repository.find(id)
                .orElseThrow();
        // 수사기관의 답과 통지 기록은 운영자가 쓴 글이다: 사람의 정보를 적지 않게 화면이 안내하고, 감사에는 바뀐 것만 남긴다. 글은 끝난 보류의
        // 기록을 지울 때 한 번만 옮긴다(purgeEnded)
        auditLog.record(entry(RetentionHoldAuditAction.NOTICE_RECORD, updated).detail("permitted", permitted)
                .detail("answer_recorded", checkedAnswer != null)
                .detail("notice_recorded", checkedRecord != null)
                .build());
        return updated;
    }

    /**
     * 보전조치의 결과를 수사기관에 통보한 날과 메모를 적는다. 형사소송법 제215조의2 ⑤에 따라 보전요청을 받으면 보전조치를 즉시 취한 뒤 그 결과를 검사나 사법경찰관에게 통보한다. 근거가 법령상 보존
     * 의무인 보류에만 적는다. 이미 한 일의 기록이라 보류가 끝난 뒤에도 적을 수 있다. 감사 로그 {@code retention.hold.agency-notice}에 남는다.
     *
     * @param notifiedOn
     *            통보한 날(한국 시간). 보류를 등록한 날과 오늘 사이다
     * @param note
     *            통보 방법과 받은 기관 같은 짧은 메모. 비우면 {@code null}
     * @throws NotFoundException
     *             없는 보류일 때(404)
     * @throws ConflictException
     *             버전이 맞지 않거나 근거가 법령상 보존 의무가 아닐 때(409)
     */
    @Transactional
    public RetentionHold recordAgencyNotice(long id, LocalDate notifiedOn, @Nullable String note, long version) {
        RetentionHold hold = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        if (hold.basis() != RetentionHoldBasis.STATUTORY) {
            throw new ConflictException("kasl.retention.error.agency-notice-basis");
        }
        if (notifiedOn.isAfter(today()) || notifiedOn.isBefore(KstTime.toDate(hold.createdAt()))) {
            throw InvalidInputException.of("agencyNotifiedOn", "kasl.retention.error.agency-notified-on");
        }
        String checkedNote = optionalText(note, "agencyNote", 500);
        if (repository.updateAgencyNotice(id, notifiedOn, checkedNote, clock.instant(), version) == 0) {
            throw new ConflictException();
        }
        RetentionHold updated = repository.find(id)
                .orElseThrow();
        // 메모는 운영자가 쓴 글이다: 사람의 정보를 적지 않게 화면이 안내하고, 감사에는 통보한 날과 메모를 적었는지만
        // 남긴다. 글은 끝난 보류의 기록을 지울 때 한 번만 옮긴다(purgeEnded)
        auditLog.record(entry(RetentionHoldAuditAction.AGENCY_NOTICE, updated).detail("notified_on", notifiedOn
                .toString())
                .detail("note_recorded", checkedNote != null)
                .build());
        return updated;
    }

    /**
     * 화면에서 본인 통지를 보냈다고 적는다. {@link RetentionHoldNotices}가 메일을 발송 대기에 넣는 같은 트랜잭션에서 부른다.
     *
     * @throws ConflictException
     *             버전이 맞지 않을 때(409)
     */
    @Transactional
    public RetentionHold markNoticeSent(RetentionHold hold) {
        AuditActor actor = contextProvider.current()
                .actor();
        if (repository.markNoticeSent(hold.id(), repository.recorderName(actor), clock.instant(),
                hold.version()) == 0) {
            throw new ConflictException();
        }
        return repository.find(hold.id())
                .orElseThrow();
    }

    /**
     * 끝난 보류 가운데 본인에게 알릴 것으로 정했는데 통지 기록이 없는 것의 수. 점검 알림이 쓴다.
     */
    public int noticeMissingAfterEnd() {
        return repository.countNoticeMissingAfterEnd(today());
    }

    /**
     * 살아 있는 보류 가운데 비밀유지 요청이 없다고 골라 지금 본인에게 알릴 수 있는데 통지 기록이 없는 것의 수. 점검 알림이 쓴다.
     */
    public int noticeMissingActive() {
        return repository.countNoticeMissingActive(today());
    }

    /**
     * 살아 있는 접속 로그 보전. 서버 작업에 넘기는 요청 파일의 내용이다.
     */
    public List<RetentionHold> activeAccessLogHolds() {
        return repository.ofType(ACCESS_LOG_TYPE, true, today());
    }

    /**
     * 접속 로그 보전 요청 파일을 지금의 보류로 다시 쓴다. 매시 작업과 접속 로그 보전의 등록·연장·해제가 부른다. 파일을 쓰지 못하면 다음 실행이 다시 쓴다.
     *
     * <p>
     * 백업에서 복원한 뒤 며칠은 만료된 보전을 끝난 것으로 적지 않는다: 백업 뒤에 연장한 보전이 만료된 것으로 돌아왔을 수 있다. 서버 작업은 어느 쪽에도 없는 번호의 사본을 지우지 않고 떼어 두며, 사본에
     * 적힌 만료일(연장한 날짜)이 지나야 지운다. 해제한 보전은 기다리지 않는다.
     *
     * @return 파일에 적은 보전의 수. 요청 파일을 쓰지 않는 환경이면 -1
     */
    public int writeAccessLogRequests() {
        AccessLogRequestWriter writer = accessLogRequests;
        if (writer == null) {
            return -1;
        }
        List<RetentionHold> active = activeAccessLogHolds();
        Set<Long> activeIds = active.stream()
                .map(RetentionHold::id)
                .collect(Collectors.toSet());
        boolean restored = grace.until() != null;
        writer.write(active, repository.ofType(ACCESS_LOG_TYPE, false, today())
                .stream()
                .filter(hold -> !restored || hold.releasedAt() != null)
                .map(RetentionHold::id)
                .filter(id -> !activeIds.contains(id))
                .toList());
        return active.size();
    }

    // ---- 점검 알림 ----

    /**
     * 사이트가 영리가 아니라고 답했는데 근거가 법령상 보존 의무(형사소송법 제215조의2의 보전요청)인 살아 있는 보류의 수. 보전요청의 상대는 영리 목적의 정보통신서비스 제공자라서, 등록한 뒤 운영 주체의
     * 법적 성격이 바뀌었거나 처음부터 맞지 않았을 수 있다. 운영 주체를 모르면(점검 알림은 운영 주체의 법적 성격이 따로 띄운다) 0이다. 지금 상태에서 셈한다.
     */
    public int statutoryHoldsOnNonCommercialSite() {
        RetentionSiteProfile.OperatorKind kind = operatorKind();
        if (kind == RetentionSiteProfile.OperatorKind.UNKNOWN || !kind.mayNotReceivePreservationRequest()) {
            return 0;
        }
        return repository.countActive(RetentionHoldBasis.STATUTORY, today());
    }

    // ---- 만료 알림 ----

    /**
     * 만료가 {@link #ALERT_DAYS_BEFORE}일 안으로 다가온 살아 있는 보류. 점검 알림과 운영 알림 메일이 쓴다.
     */
    public ExpiringSoon expiringSoon() {
        LocalDate today = today();
        RetentionHoldRepository.Expiring expiring = repository.expiring(today, today.plusDays(ALERT_DAYS_BEFORE));
        return new ExpiringSoon(expiring.count(), expiring.earliest());
    }

    /**
     * 만료가 다가온 보류가 있으면 운영 알림 메일로 알린다. 처음 생겼을 때 한 번, 그 뒤로는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 한 번이다(감사 기록
     * {@code retention.hold.expiry-alert}의 발송 시각으로 판단한다). 매일 작업이 부른다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        ExpiringSoon soon = expiringSoon();
        LocalDate earliest = soon.earliest();
        if (soon.count() == 0 || earliest == null) {
            return false;
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("count", soon.count());
        details.put("earliest", earliest.toString());
        return alerts.sendIfDue(RetentionHoldAuditAction.EXPIRY_ALERT, "retention-hold-alert", ALERT_KIND,
                MAIL_INTERVAL, SLACK, MailTemplate.builder(MAIL + "subject")
                        .paragraph(MAIL + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(MAIL + "count", String.valueOf(soon.count()))
                        .fact(MAIL + "earliest", KstTime.formatDate(earliest, Locale.KOREAN))
                        .paragraph(MAIL + "action")
                        .build(),
                details);
    }

    /** 백업에서 복원한 뒤 사라진 보류를 다시 등록할 마지막 날. 복원하지 않았거나 그날이 지났으면 {@code null}. 최고관리자의 할 일이 쓴다. */
    public @Nullable LocalDate restoredUntil() {
        return grace.until();
    }

    /**
     * 백업에서 복원한 뒤 자동 삭제를 쉬는 동안, 사라진 보류를 다시 등록하라고 운영 알림 메일을 하루에 한 번 보낸다. 매시 작업이 부른다. 쉬는 날을 세기 시작하는 일도 겸한다.
     *
     * @return 이번에 보냈는지
     */
    public boolean alertRestored() {
        if (!autoDeletionPaused()) {
            return false;
        }
        LocalDate until = grace.until();
        RepeatedOpsAlerts alerts = opsAlerts;
        if (until == null || alerts == null || !alerts.enabled()) {
            return false;
        }
        return alerts.sendIfDue(RetentionHoldAuditAction.RESTORED_ALERT, "retention-hold-restored-alert",
                RESTORED_ALERT_KIND, RESTORED_MAIL_INTERVAL, SLACK, MailTemplate.builder(RESTORED_MAIL + "subject")
                        .paragraph(RESTORED_MAIL + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(RESTORED_MAIL + "until", KstTime.formatDate(until, Locale.KOREAN))
                        .paragraph(RESTORED_MAIL + "action")
                        .build(),
                Map.of("until", until.toString()));
    }

    // ---- 내부 ----

    private boolean covered(String targetType, long targetId, @Nullable Long authorMemberId, Instant createdAt,
            boolean activeOnly) {
        return !skippingHolds(targetType, targetId, authorMemberId, createdAt, activeOnly).isEmpty();
    }

    /** 자동 삭제를 건너뛰게 하는 보류인지: 근거가 "기타"다. 법적 근거의 보류는 사본을 떠 두었으므로 원본은 기간대로 지운다. */
    private static boolean skipsAutoDeletion(RetentionHold hold) {
        return !hold.basis()
                .snapshots();
    }

    /**
     * 덮는 보류 가운데 자동 삭제를 건너뛰고 관리자의 삭제에 까닭을 받게 하는 것(근거가 "기타"). 자동 삭제({@link #covers})와 관리자의 직접 삭제가 쓴다.
     */
    private List<RetentionHold> skippingHolds(String targetType, long targetId, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt, boolean activeOnly) {
        return coveringHolds(targetType, targetId, authorMemberId, writtenAt, activeOnly).stream()
                .filter(RetentionHoldOperations::skipsAutoDeletion)
                .toList();
    }

    /**
     * 그 대상을 덮는 보류(근거와 상관없이): 대상에 직접 걸린 것과, 쓴 회원에 걸려 쓴 날을 덮는 것. 자동 삭제와 관리자의 직접 삭제({@link #skippingHolds})가 이 하나의 정의에서
     * 근거로 고른다. 쓴 회원을 모르면({@code null}) 대상에 직접 걸린 것만 본다.
     *
     * @param activeOnly
     *            살아 있는 보류만 볼지(거짓이면 끝난 보류까지)
     */
    private List<RetentionHold> coveringHolds(String targetType, long targetId, @Nullable Long authorMemberId,
            @Nullable Instant writtenAt, boolean activeOnly) {
        LocalDate today = today();
        List<RetentionHold> found = new ArrayList<>(repository.ofTarget(targetType, targetId, activeOnly, today));
        if (authorMemberId != null && writtenAt != null) {
            for (RetentionHold hold : repository.ofTarget(MEMBER_TYPE, authorMemberId, activeOnly, today)) {
                if (hold.coversWritten(writtenAt)) {
                    found.add(hold);
                }
            }
        }
        return found;
    }

    /**
     * 보류를 등록하는 트랜잭션에서 사본을 뜬다. 대상이 없으면 400, 그 밖의 실패는 예외가 그대로 나가 등록이 되돌려진다.
     */
    private SnapshotTally captureSnapshots(RetentionHold hold, RetentionHoldType type, Instant now) {
        HoldSnapshotSource source = type.snapshotSource()
                .orElseThrow(
                        () -> new IllegalStateException("보류 종류 " + type.type() + "에 사본을 만드는 HoldSnapshotSource가 없습니다"));
        HoldSnapshot direct = source.snapshot(hold.targetId(), hold)
                .orElseThrow(() -> InvalidInputException.of("targetId", "kasl.retention.error.target-not-found"));
        SnapshotTally tally = new SnapshotTally();
        storeSnapshot(hold, type.type(), hold.targetId(), RetainedSnapshot.Via.DIRECT, direct, now, tally);
        if (!type.memberScope()) {
            return tally;
        }
        Instant from = periodStart(hold);
        Instant until = periodEnd(hold, now);
        for (RetentionHoldType other : types()) {
            if (other.memberScope()) {
                continue;
            }
            Optional<HoldSnapshotSource> otherSource = other.snapshotSource();
            if (otherSource.isEmpty() || !(otherSource.get()
                    .memberAuthored() instanceof MemberAuthored.By by)) {
                continue;
            }
            for (long targetId : by.finder()
                    .authoredBy(hold.targetId(), from, until)) {
                Optional<HoldSnapshot> authored = otherSource.get()
                        .snapshot(targetId);
                if (authored.isPresent()) {
                    storeSnapshot(hold, other.type(), targetId, RetainedSnapshot.Via.MEMBER, authored.get(), now,
                            tally);
                }
            }
        }
        return tally;
    }

    private void storeSnapshot(RetentionHold hold, String targetType, long targetId, RetainedSnapshot.Via via,
            HoldSnapshot snapshot, Instant now, SnapshotTally tally) {
        List<String> secrets = snapshot.fields()
                .stream()
                .filter(RetainedField::secret)
                .map(RetainedField::value)
                .toList();
        FileVault.SealedTexts sealed = null;
        if (!secrets.isEmpty()) {
            FileVault textVault = fileVault.get();
            if (textVault == null) {
                throw new IllegalStateException("사본의 열을 암호화할 FileVault가 없는 구성입니다(서버 키가 없습니다): " + targetType);
            }
            sealed = textVault.sealTexts(secrets);
        }
        Optional<Long> stored = snapshots.insert(hold.id(), targetType, targetId, via, snapshot.authorMemberId(),
                snapshot.writtenAt(), snapshot.fields(), sealed, now);
        if (stored.isEmpty()) {
            return;
        }
        tally.add(targetType);
        if (snapshot.files()
                .isEmpty()) {
            return;
        }
        FileVault vault = fileVault.get();
        if (vault == null) {
            throw new IllegalStateException("파일을 암호화해 복사할 FileVault가 없는 구성입니다(서버 키가 없습니다): " + targetType);
        }
        List<FileVault.Preserved> preserved = vault.preserve(snapshot.files()
                .stream()
                .map(HoldSnapshot.FileRef::fileId)
                .toList());
        for (FileVault.Preserved file : preserved) {
            snapshots.insertFile(stored.get(), file);
            tally.addFile(file.sizeBytes());
        }
    }

    /**
     * 그 보류의 사본을 지운다: 행과 감싼 키는 이 트랜잭션에서(암호 파기), 암호문은 커밋 뒤에. 감사 로그 {@code retention.hold.snapshot-destroy}에 종류별 건수와 파일의
     * 결과를 남긴다(파기 기록). 사본이 없으면 아무것도 하지 않는다.
     *
     * @param bySystem
     *            매시 작업이 지우는지(감사 기록의 행위자를 시스템으로)
     * @return 지웠으면 참
     */
    private boolean destroySnapshots(RetentionHold hold, String reason, boolean bySystem) {
        Map<String, Long> counts = snapshots.countsByType(hold.id());
        if (counts.isEmpty()) {
            return false;
        }
        List<String> vaultNames = snapshots.vaultNamesOfHold(hold.id());
        FileVault vault = fileVault.get();
        int missing = 0;
        for (String name : vaultNames) {
            if (vault == null || !vault.preservedExists(name)) {
                missing++;
            }
        }
        int deleted = snapshots.deleteOfHold(hold.id());
        if (vault != null) {
            vault.discardPreserved(vaultNames);
        }
        AuditEntry.Builder builder = entry(RetentionHoldAuditAction.SNAPSHOT_DESTROY, hold).detail("reason", reason)
                .detail("basis", hold.basis()
                        .name())
                .detail("count", deleted)
                .detail("snapshots", new TreeMap<>(counts))
                .detail("files_destroyed", vaultNames.size() - missing)
                .detail("files_missing", missing);
        if (bySystem) {
            builder.actor(AuditActor.system("retention-snapshot"));
        }
        auditLog.record(builder.build());
        return true;
    }

    /** 회원 보류의 기간을 본다: 회원 종류만, 순서대로, 등록하는 오늘까지. */
    private static void checkPeriod(RetentionHoldType type, @Nullable LocalDate from, @Nullable LocalDate to,
            LocalDate today) {
        if (!type.memberScope() && (from != null || to != null)) {
            throw InvalidInputException.of("periodFrom", "kasl.retention.error.period-not-allowed");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw InvalidInputException.of("periodTo", "kasl.retention.error.period-order");
        }
        if (to != null && to.isAfter(today)) {
            throw InvalidInputException.of("periodTo", "kasl.retention.error.period-future");
        }
        if (from != null && from.isAfter(today)) {
            throw InvalidInputException.of("periodFrom", "kasl.retention.error.period-future");
        }
    }

    /** 회원 보류가 덮는 처음 시각. 기간을 두지 않았으면 {@code null}(처음부터). */
    private static @Nullable Instant periodStart(RetentionHold hold) {
        LocalDate from = hold.periodFrom();
        return from == null ? null : KstTime.startOfDay(from);
    }

    /**
     * 회원 보류가 덮는 끝 시각(제외): 기간 끝 날의 다음 날 0시와 {@code limit} 바로 뒤 가운데 이른 것 (등록한 때까지 쓴 것을 덮고 그 뒤는 덮지 않는다). {@code limit}과 같은
     * 시각에 쓴 것은 덮도록 DB 시각의 가장 작은 단위(1마이크로초)를 더한다.
     */
    private static Instant periodEnd(RetentionHold hold, Instant limit) {
        return periodEnd(hold.periodTo(), limit);
    }

    private static Instant periodEnd(@Nullable LocalDate to, Instant limit) {
        Instant inclusive = limit.plus(1, ChronoUnit.MICROS);
        if (to == null) {
            return inclusive;
        }
        Instant end = KstTime.startOfDay(to.plusDays(1));
        return end.isBefore(inclusive) ? end : inclusive;
    }

    /**
     * 풀어 낸 사본 파일 하나. 저장하지 않는다.
     */
    public static final class OpenedSnapshotFile {

        private final RetainedSnapshot snapshot;

        private final RetainedSnapshot.File file;

        private final byte[] content;

        OpenedSnapshotFile(RetainedSnapshot snapshot, RetainedSnapshot.File file, byte[] content) {
            this.snapshot = snapshot;
            this.file = file;
            this.content = content.clone();
        }

        /** 사본. */
        public RetainedSnapshot snapshot() {
            return snapshot;
        }

        /** 파일 정보. */
        public RetainedSnapshot.File file() {
            return file;
        }

        /** 원본(복사본). */
        public byte[] content() {
            return content.clone();
        }
    }

    /**
     * 수사기관 제출용으로 푼 보류의 사본 전체.
     *
     * @param hold
     *            보류
     * @param snapshots
     *            사본(뜬 순서대로)
     * @param exportedAt
     *            푼 시각
     */
    public record SnapshotExport(RetentionHold hold, List<ExportedSnapshot> snapshots, Instant exportedAt) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public SnapshotExport {
            snapshots = List.copyOf(snapshots);
        }
    }

    /**
     * 내보낼 사본 하나.
     *
     * @param snapshot
     *            요약
     * @param fields
     *            칸
     * @param files
     *            풀어 낸 파일
     */
    public record ExportedSnapshot(RetainedSnapshot snapshot, List<RetainedField> fields, List<ExportedFile> files) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public ExportedSnapshot {
            fields = List.copyOf(fields);
            files = List.copyOf(files);
        }
    }

    /**
     * 내보낼 파일 하나.
     */
    public static final class ExportedFile {

        private final RetainedSnapshot.File file;

        private final byte[] content;

        ExportedFile(RetainedSnapshot.File file, byte[] content) {
            this.file = file;
            this.content = content.clone();
        }

        /** 파일 정보. */
        public RetainedSnapshot.File file() {
            return file;
        }

        /** 원본(복사본, SHA-256을 대조했다). */
        public byte[] content() {
            return content.clone();
        }
    }

    /**
     * 보류를 등록하면 뜰 사본의 미리 보기.
     *
     * @param snapshots
     *            사본을 뜨는 보류인지(근거가 영장·법원 명령이나 법령상 보존 의무이고 접속 로그 보전이 아니다)
     * @param counts
     *            종류별 사본 수(종류 이름순)
     * @param files
     *            함께 복사할 파일 수
     * @param bytes
     *            그 크기의 합
     */
    public record SnapshotPreview(boolean snapshots, Map<String, Long> counts, int files, long bytes) {

        /**
         * 지도를 바뀌지 않게 복사한다(순서는 지킨다).
         */
        public SnapshotPreview {
            counts = Collections.unmodifiableMap(new LinkedHashMap<>(counts));
        }
    }

    /** 등록할 때 뜬 사본의 집계(감사 기록용). 내용은 담지 않는다. */
    private static final class SnapshotTally {

        private final Map<String, Long> counts = new TreeMap<>();

        private int files;

        private long bytes;

        void add(String targetType) {
            counts.merge(targetType, 1L, Long::sum);
        }

        void addFile(long size) {
            files++;
            bytes += size;
        }

        Map<String, Long> counts() {
            return new TreeMap<>(counts);
        }

        int files() {
            return files;
        }

        long bytes() {
            return bytes;
        }
    }

    /**
     * 근거마다 꼭 받는 것을 본다.
     *
     * <ul>
     * <li>기타: 사유 유형이 꼭 있다(진행 중인 수사·조사·분쟁만). 근거 법령은 적을 수 있다. 비밀유지·발부일·동의 항목은 받지 않는다.
     * <li>영장·법원 명령: 실제로 발부된 것만 받는다. 영장·명령의 번호(근거 번호)나 발부일 가운데 하나가 꼭 있다. 비밀유지 요청이 있는지 꼭 고른다.
     * <li>법령상 보존 의무: 비밀유지 요청이 있는지 꼭 고른다.
     * <li>동의 기반 항목의 "영장·요청서에 포함됨" 표시는 회원 보류(영장·법원 명령, 법령상 보존 의무)에서만 받는다.
     * </ul>
     */
    private RetentionHold.Legal checkLegal(Draft draft, RetentionHoldType type, @Nullable String reference,
            LocalDate today) {
        RetentionHold.Legal legal = draft.legal();
        String legalBasis = optionalText(legal.legalBasis(), "legalBasis", 200);
        RetentionHoldBasis basis = draft.basis();
        if (basis == RetentionHoldBasis.OTHER) {
            if (legal.reasonType() == null) {
                throw InvalidInputException.of("reasonType", "kasl.retention.error.reason-type");
            }
            if (legal.secrecy() != null || legal.issuedOn() != null || !legal.consentItems()
                    .isEmpty()) {
                throw InvalidInputException.of("basis", "kasl.retention.error.other-extra");
            }
            return new RetentionHold.Legal(legal.reasonType(), legalBasis, null, null, Set.of());
        }
        if (legal.reasonType() != null) {
            throw InvalidInputException.of("reasonType", "kasl.retention.error.reason-type-not-allowed");
        }
        // 법령상 보존 의무의 비밀유지는 운영자가 고른 공개 여부(disclosure)에서 나온다
        if (legal.secrecy() == null && basis == RetentionHoldBasis.COURT_ORDER) {
            throw InvalidInputException.of("secrecy", "kasl.retention.error.secrecy");
        }
        LocalDate issuedOn = legal.issuedOn();
        if (issuedOn != null && issuedOn.isAfter(today)) {
            throw InvalidInputException.of("issuedOn", "kasl.retention.error.issued-future");
        }
        if (basis == RetentionHoldBasis.COURT_ORDER && reference == null && issuedOn == null) {
            throw InvalidInputException.of("reference", "kasl.retention.error.court-order-issued");
        }
        if (!legal.consentItems()
                .isEmpty() && !MEMBER_TYPE.equals(type.type())) {
            throw InvalidInputException.of("consentItems", "kasl.retention.error.consent-items-not-allowed");
        }
        return new RetentionHold.Legal(null, legalBasis, issuedOn, legal.secrecy(), legal.consentItems());
    }

    /**
     * 영장·법원 명령과 법령상 보존 의무에서 꼭 받는 것. 수사기관과 맞춘 보전 범위, 열람·탈퇴 요구의 처리 방법, 수사기관의 통지 예정 시기, "끝나면 알려 달라"는 요청. 법령상 보존 의무는 근거
     * 조항(또는 요청서 번호)과, 법이 정하지 않은 자리의 선택(본인에게 드러낼지, 동의 항목을 표시했으면 동의 철회 때 사유를 알릴지)과 그 까닭도 꼭 받는다(기본값이 없다). "기타"는 아무것도 받지
     * 않는다.
     */
    private static RetentionHold.Investigation checkInvestigation(Draft draft, RetentionHold.Legal legal) {
        RetentionHold.Investigation investigation = draft.investigation();
        RetentionHoldBasis basis = draft.basis();
        if (basis == RetentionHoldBasis.OTHER) {
            if (!investigation.equals(RetentionHold.Investigation.none())) {
                throw InvalidInputException.of("basis", "kasl.retention.error.other-extra");
            }
            return investigation;
        }
        String scope = requireText(investigation.scope(), "scope", 500);
        String accessHandling = requireText(investigation.accessHandling(), "accessHandling", 500);
        String noticePlan = requireText(investigation.noticePlan(), "noticePlan", 200);
        if (!investigation.releaseContactRequested()) {
            throw InvalidInputException.of("releaseContactRequested", "kasl.retention.error.release-contact");
        }
        if (basis == RetentionHoldBasis.COURT_ORDER) {
            if (investigation.disclosure() != null || investigation.consentNotice() != null || investigation
                    .choiceReason() != null) {
                throw InvalidInputException.of("disclosure", "kasl.retention.error.disclosure-not-allowed");
            }
            return new RetentionHold.Investigation(scope, accessHandling, noticePlan, true, null, null, null);
        }
        if (legal.legalBasis() == null && (draft.reference() == null || draft.reference()
                .isBlank())) {
            throw InvalidInputException.of("legalBasis", "kasl.retention.error.statutory-basis");
        }
        if (investigation.disclosure() == null) {
            throw InvalidInputException.of("disclosure", "kasl.retention.error.disclosure");
        }
        boolean consentKept = !legal.consentItems()
                .isEmpty();
        if (consentKept && investigation.consentNotice() == null) {
            throw InvalidInputException.of("consentNotice", "kasl.retention.error.consent-notice");
        }
        if (!consentKept && investigation.consentNotice() != null) {
            throw InvalidInputException.of("consentNotice", "kasl.retention.error.consent-notice-not-allowed");
        }
        String choiceReason = requireText(investigation.choiceReason(), "choiceReason", 500);
        return new RetentionHold.Investigation(scope, accessHandling, noticePlan, true, investigation.disclosure(),
                investigation.consentNotice(), choiceReason);
    }

    /** 등록할 때 함께 적는 본인 통지의 기록: 비밀유지 요청이 없다고 고른 보류에서만 받는다. 보낸 시각은 화면에서 보낼 때만 적힌다. */
    private static RetentionHold.Notice checkNotice(RetentionHold.Notice notice, RetentionHold.Legal legal) {
        String answer = optionalText(notice.answer(), "noticeAnswer", 500);
        String record = optionalText(notice.record(), "noticeRecord", 500);
        if (!Boolean.FALSE.equals(legal.secrecy())) {
            if (answer != null || record != null || notice.permitted()) {
                throw InvalidInputException.of("noticeAnswer", "kasl.retention.error.notice-secrecy");
            }
            return RetentionHold.Notice.none();
        }
        return new RetentionHold.Notice(answer, notice.permitted(), record, null, null);
    }

    /** 접속 로그 보전의 범위: 끝이 시작보다 뒤이고, IP는 읽을 수 있는 주소 하나다(서버의 로그와 같은 표기로 바꿔 둔다). */
    private static RetentionHold.LogScope checkLogScope(RetentionHold.@Nullable LogScope scope) {
        if (scope == null || !scope.from()
                .isBefore(scope.to())) {
            throw InvalidInputException.of("logTo", "kasl.retention.error.log-range");
        }
        String ip = scope.ip();
        if (ip == null || ip.isBlank()) {
            return new RetentionHold.LogScope(scope.from(), scope.to(), null);
        }
        InetAddress address = IpRange.parseAddress(ip)
                .orElseThrow(() -> InvalidInputException.of("logIp", "kasl.retention.error.log-ip"));
        return new RetentionHold.LogScope(scope.from(), scope.to(), canonicalIp(address));
    }

    /**
     * 서버의 접속 로그(Caddy)가 쓰는 표기: IPv4는 점 네 개, IPv6는 RFC 5952(소문자, 앞의 0 생략, 가장 긴 0 묶음 하나를 {@code ::}로).
     */
    static String canonicalIp(InetAddress address) {
        if (address instanceof Inet4Address) {
            return address.getHostAddress();
        }
        byte[] bytes = address.getAddress();
        int[] groups = new int[8];
        for (int index = 0; index < 8; index++) {
            groups[index] = ((bytes[index * 2] & 0xFF) << 8) | (bytes[index * 2 + 1] & 0xFF);
        }
        int bestStart = -1;
        int bestLength = 0;
        int start = -1;
        for (int index = 0; index <= 8; index++) {
            if (index < 8 && groups[index] == 0) {
                if (start < 0) {
                    start = index;
                }
            } else if (start >= 0) {
                if (index - start > bestLength) {
                    bestStart = start;
                    bestLength = index - start;
                }
                start = -1;
            }
        }
        if (bestLength < 2) {
            bestStart = -1;
        }
        StringBuilder text = new StringBuilder();
        int index = 0;
        while (index < 8) {
            if (index == bestStart) {
                text.append("::");
                index += bestLength;
                continue;
            }
            if (text.length() > 0 && text.charAt(text.length() - 1) != ':') {
                text.append(':');
            }
            text.append(Integer.toHexString(groups[index]));
            index++;
        }
        return text.toString();
    }

    /** 접속 로그 보전이 바뀌었다: 트랜잭션이 커밋된 뒤 요청 파일을 다시 쓴다(되돌린 변경을 서버 작업에 넘기지 않는다). */
    private void accessLogChanged() {
        if (accessLogRequests == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    rewriteQuietly();
                }
            });
        } else {
            rewriteQuietly();
        }
    }

    private void rewriteQuietly() {
        try {
            writeAccessLogRequests();
        } catch (RuntimeException e) {
            // 매시 작업이 다시 쓴다. 서버 작업의 결과(log-preserve)가 늦어지면 운영 알림이 간다
            log.warn("접속 로그 보전 요청 파일을 쓰지 못했습니다. 매시 작업이 다시 씁니다", e);
        }
    }

    private static @Nullable String optionalText(@Nullable String value, String field, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return requireText(value, field, max);
    }

    private static void requireExpiry(LocalDate expiresOn, LocalDate today) {
        if (expiresOn.isBefore(today)) {
            throw InvalidInputException.of("expiresOn", "kasl.retention.error.expires-past");
        }
        if (expiresOn.isAfter(today.plus(MAX_PERIOD))) {
            throw InvalidInputException.of("expiresOn", "kasl.retention.error.expires-too-far");
        }
    }

    private static String requireText(@Nullable String value, String field, int max) {
        String trimmed = value == null ? "" : value.strip();
        if (trimmed.isEmpty() || trimmed.length() > max) {
            // 키는 필드 이름을 줄표로 이어 쓴다(noticeAnswer → notice-answer)
            String key = field.replaceAll("([A-Z])", "-$1")
                    .toLowerCase(Locale.ROOT);
            throw InvalidInputException.of(field, "kasl.retention.error." + key);
        }
        return trimmed;
    }

    private static AuditEntry.Builder entry(RetentionHoldAuditAction action, RetentionHold hold) {
        return AuditEntry.builder(action)
                .target(TARGET, hold.id(), hold.targetType() + ":" + hold.targetId())
                .detail("target_type", hold.targetType())
                .detail("target_id", hold.targetId())
                .detail("expires_on", hold.expiresOn()
                        .toString());
    }

    /**
     * 등록할 보류.
     *
     * @param targetType
     *            대상의 종류
     * @param targetId
     *            대상의 id. 접속 로그 보전은 보지 않는다(0으로 적는다)
     * @param periodFrom
     *            회원 보류의 기간 시작(포함). 없으면 {@code null}
     * @param periodTo
     *            회원 보류의 기간 끝(포함). 없으면 {@code null}
     * @param basis
     *            근거. 영장·법원 명령과 법령상 보존 의무는 걸 때 사본을 뜬다
     * @param reason
     *            까닭
     * @param reference
     *            근거 문서의 번호(영장 번호, 공문 번호, 사건 번호). 없으면 {@code null}
     * @param expiresOn
     *            만료일
     * @param legal
     *            근거의 세부(사유 유형, 근거 법령, 발부일, 비밀유지, 영장에 포함된 동의 항목)
     * @param notice
     *            본인 통지의 기록(비밀유지 요청이 없을 때만). 보낸 시각은 보지 않는다
     * @param logScope
     *            접속 로그 보전의 범위. 다른 종류는 {@code null}
     * @param investigation
     *            수사기관과 맞춘 것과 운영자의 선택(영장·법원 명령, 법령상 보존 의무)
     */
    public record Draft(String targetType, long targetId, @Nullable LocalDate periodFrom, @Nullable LocalDate periodTo,
            RetentionHoldBasis basis, String reason, @Nullable String reference, LocalDate expiresOn,
            RetentionHold.Legal legal, RetentionHold.Notice notice, RetentionHold.@Nullable LogScope logScope,
            RetentionHold.Investigation investigation) {
    }

    /**
     * 만료가 다가온 보류의 요약.
     *
     * @param count
     *            보류 수
     * @param earliest
     *            가장 이른 만료일. 없으면 {@code null}
     */
    public record ExpiringSoon(int count, @Nullable LocalDate earliest) {
    }

    /** 그 대상들의 살아 있는 보류(등록한 순서). 목록이 한 번에 물을 때 쓴다. */
    public List<RetentionHold> activeHolds(String targetType, Collection<Long> targetIds) {
        return targetIds.isEmpty() ? List.of() : repository.activeOfTargets(targetType, targetIds, today());
    }

    /** 그 보류들 가운데 지금 살아 있는 것. */
    public Set<Long> activeAmong(Collection<Long> holdIds) {
        return holdIds.isEmpty() ? Set.of() : Set.copyOf(repository.activeIds(holdIds, today()));
    }

    /** 대상 하나의 살아 있는 보류. 화면이 "왜 남았는지"를 보일 때 쓴다. */
    public Optional<RetentionHold> activeHold(String targetType, long targetId) {
        return repository.ofTarget(targetType, targetId, true, today())
                .stream()
                .findFirst();
    }
}
