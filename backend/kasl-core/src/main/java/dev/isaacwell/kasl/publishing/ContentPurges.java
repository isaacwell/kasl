package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.HeldPurgeHandler.HeldPurgeContent;
import dev.isaacwell.kasl.publishing.internal.ContentPurgeHoldStore;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 글의 영구 삭제를 알리고({@link ContentPurgedEvent}), 영구 삭제 전에 확인 장치에 묻는다({@link ContentPurgeGuard}).
 *
 * <p>
 * 휴지통({@code Trash})은 영구 삭제할 때 스스로 부른다. <b>휴지통 없이 글을 바로 지우는 기능</b>은 지우는 트랜잭션에서 이렇게 한다.
 *
 * <pre>
 * if (purges.hold(owner, ContentPurgeCause.AUTHOR)) { // 본인의 삭제가 아니면 그 까닭(ADMIN, SYSTEM)
 *     // 지운 것처럼 보이게만 하고(목록·상세에서 빼고) 내용은 남긴다. 마무리는 HeldPurgeHandler.finishPurge가 한다
 * } else {
 *     // 글을 지우고
 *     purges.purged(owner);
 * }
 * </pre>
 *
 * 확인 장치가 없는 사이트(신고·댓글 모듈을 받지 않은 사이트)에서는 {@link #hold}가 늘 거짓이라 바로 지운다.
 *
 * <p>
 * 영구 삭제를 부른 까닭({@link ContentPurgeCause})은 꼭 밝힌다: 본인의 삭제이면 근거가 "기타"인 자동 삭제 보류가 막지 않는다. 남겨 둔 글에는 까닭을 함께 적어 두고, 장치가 풀린 뒤
 * 다시 물을 때도 그 까닭으로 묻는다.
 */
public class ContentPurges {

    /** 남겨 둔 글의 영구 삭제를 마무리한 감사 기록 {@code content.purge}의 {@code reason}: 남길 이유가 모두 끝났다. */
    public static final String HOLD_RELEASED = "hold-released";

    private static final Logger log = LoggerFactory.getLogger(ContentPurges.class);

    private final ApplicationEventPublisher events;

    private final Supplier<List<ContentPurgeGuard>> guards;

    private final Supplier<List<HeldPurgeHandler>> handlers;

    private final AuditLog auditLog;

    private final ContentPurgeHoldStore holds;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param events
     *            Spring 이벤트를 내는 곳
     * @param guards
     *            영구 삭제 전의 확인 장치. 쓸 때마다 꺼낸다(장치가 이 빈을 주입받아도 빈이 순환하지 않는다)
     * @param handlers
     *            남겨 둔 글의 마무리를 맡는 쪽(휴지통, 직접 지우는 기능). 쓸 때마다 꺼낸다
     * @param auditLog
     *            감사 로그
     * @param holds
     *            남겨 둔 글의 표
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public ContentPurges(ApplicationEventPublisher events, Supplier<List<ContentPurgeGuard>> guards,
            Supplier<List<HeldPurgeHandler>> handlers, AuditLog auditLog, ContentPurgeHoldStore holds,
            TransactionTemplate transaction, Clock clock) {
        this.events = events;
        this.guards = guards;
        this.handlers = handlers;
        this.auditLog = auditLog;
        this.holds = holds;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 글을 영구 삭제했다고 알린다. 지운 트랜잭션 안에서 부른다.
     *
     * @param owner
     *            지운 글
     */
    public void purged(Owner owner) {
        events.publishEvent(new ContentPurgedEvent(owner.type(), owner.id()));
    }

    /**
     * 영구 삭제 직전에 확인 장치에 묻는다. 지우는 트랜잭션에서, <b>글의 행을 잠그거나 고치기 전에</b> 부른다(장치가 자기 행을 먼저 잠근다).
     *
     * <ul>
     * <li>거짓: 막는 장치가 없다. 글을 지우고 {@link #purged}를 부른다.
     * <li>참: 내용을 남겨야 한다. <b>글의 행·본문·첨부를 지우지 않는다.</b> 방문자와 작성자에게는 지운 글과 똑같이 보이게 한다. 글 밖에 딸린 것(댓글 묶음 등)은 지운 때처럼 정리되도록
     * {@link ContentPurgedEvent}를 여기서 낸다(딸린 것 가운데 남길 것은 그 모듈이 가린다). 장치가 모두 풀리면 {@link HeldPurgeHandler#finishPurge}가
     * 불린다.
     * </ul>
     *
     * 자동 삭제({@link ContentPurgeCause#SYSTEM})는 백업에서 복원한 뒤 며칠 동안 언제나 참이다({@link #autoPurgePaused}). 그동안은 딸린 것도 정리하지 않고,
     * 기간이 지나면 매시 작업이 다시 물어 마무리한다.
     *
     * <p>
     * 여러 번 불러도 결과가 같다(보존을 시작한 시각과 감사 기록은 처음 한 번). 이미 남겨 둔 글에 본인의 삭제가 다시 오면 적어 둔 까닭을 본인의 삭제로 바꾼다(본인이 삭제를 요청한 사실은 사라지지
     * 않는다).
     *
     * @param owner
     *            영구 삭제하려는 글
     * @param cause
     *            영구 삭제를 부른 까닭. 작성자가 자기 글을 지우는 경로(본인 삭제, 탈퇴의 "내 글 삭제", 그 다시 적용과 야간 정리)는 {@link ContentPurgeCause#AUTHOR}
     * @return 내용을 남겨야 하면 참
     * @throws IllegalStateException
     *             남겨야 하는데 그 종류의 마무리를 맡는 {@link HeldPurgeHandler}가 없을 때(휴지통을 쓰지 않는 기능이 등록하지 않았다)
     */
    public boolean hold(Owner owner, ContentPurgeCause cause) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            boolean paused = cause == ContentPurgeCause.SYSTEM && autoPurgePaused();
            if (!anyGuardHolds(owner, cause) && !paused) {
                return Boolean.FALSE;
            }
            if (handler(owner).isEmpty()) {
                throw new IllegalStateException("남겨 둔 글의 영구 삭제를 마무리할 HeldPurgeHandler가 없습니다: " + owner.type());
            }
            if (holds.insert(owner, cause, clock.instant())) {
                // 누가 요청했는지(관리자, 보관 기간 만료, 작성자)와 내용은 남기지 않는다: 대상뿐이다
                auditLog.record(AuditEntry.builder(ContentAuditAction.PURGE_HOLD)
                        .actor(AuditActor.system("purge-hold"))
                        .target(owner.type(), owner.id())
                        .build());
            }
            if (!paused) {
                // 쉬는 동안에는 알리지 않는다: 댓글 같은 딸린 것에도 사라진 보류가 있었을 수 있다. 마무리할 때 함께 지워진다
                events.publishEvent(new ContentPurgedEvent(owner.type(), owner.id()));
            }
            return Boolean.TRUE;
        }));
    }

    /**
     * 지금 영구 삭제하면 {@link #hold}가 참일지 미리 본다. 아무것도 적거나 잠그지 않는다.
     *
     * @param owner
     *            영구 삭제하려는 글
     * @param cause
     *            영구 삭제를 부르려는 까닭
     */
    public boolean wouldHold(Owner owner, ContentPurgeCause cause) {
        for (ContentPurgeGuard guard : guards.get()) {
            if (guard.wouldHoldPurge(owner, cause)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 기간이 지나 저절로 하는 영구 삭제를 지금 쉬는지({@link ContentPurgeGuard#pausesAutoPurge}). 백업에서 복원한 뒤 며칠이다. 휴지통 비우기가 돌기 전에 본다.
     */
    public boolean autoPurgePaused() {
        return guards.get()
                .stream()
                .anyMatch(ContentPurgeGuard::pausesAutoPurge);
    }

    /**
     * 남길 까닭 하나가 사라졌다고 알린다. 확인 장치가 자기 일이 끝난 트랜잭션에서 부른다(신고 처리가 끝났다 등). 그 글이 남겨 둔 글이고 이제 아무 장치도 막지 않으면 영구 삭제를 마무리한다. 장치에는
     * 남겨 둘 때 적어 둔 까닭({@link ContentPurgeCause})으로 다시 묻는다. 남겨 둔 글이 아니거나 다른 장치가 아직 막으면 아무것도 하지 않는다.
     *
     * <p>
     * 처리기({@link HeldPurgeHandler})가 이번에 지웠다고 답하면 감사 기록 {@code content.purge}(까닭 {@code hold-released})를 여기서 하나 남긴다: 파기
     * 기록에 들어가고, 처리기(휴지통, 사이트의 기능)가 기록을 잊어도 빠지지 않는다.
     *
     * @param owner
     *            글
     * @return 이번에 영구 삭제를 마무리했으면 참
     */
    public boolean release(Owner owner) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Optional<ContentPurgeCause> cause = holds.lock(owner);
            if (cause.isEmpty() || (cause.get() == ContentPurgeCause.SYSTEM && autoPurgePaused())
                    || anyGuardHolds(owner, cause.get())) {
                return Boolean.FALSE;
            }
            boolean purged = handler(owner).map(found -> found.finishPurge(owner))
                    .orElse(false);
            if (purged) {
                // 대상 이름(제목)은 남기지 않는다: 남겨 둔 글은 신고가 걸렸던 글이라 제목 자체가 피해일 수 있고, 사이트 기능의 글은
                // 회원 쪽 글이다(화면은 볼 때 AuditNameSource로 지금 이름을 찾는다). heldContent는 신고 상세에만 쓴다
                auditLog.record(AuditEntry.builder(ContentAuditAction.PURGE)
                        .target(owner.type(), owner.id())
                        .detail("reason", HOLD_RELEASED)
                        .build());
            }
            holds.delete(owner);
            return purged;
        }));
    }

    /**
     * 남겨 둔 글을 모두 다시 물어 마무리할 수 있는 것을 마무리한다. 매시 작업이 부른다: 장치의 알림({@link #release})을 놓쳐도(신고가 걸린 댓글의 행이 먼저 사라졌다 등) 글이 끝없이 남지
     * 않는다. 글 하나마다 트랜잭션을 따로 열고, 하나가 실패해도 나머지를 본다.
     *
     * @return 영구 삭제를 마무리한 글의 수
     */
    public int releaseSettled() {
        int released = 0;
        for (Owner owner : holds.all()) {
            try {
                if (release(owner)) {
                    released++;
                }
            } catch (RuntimeException e) {
                log.warn("남겨 둔 글의 영구 삭제를 마무리하지 못했습니다: {}", owner, e);
            }
        }
        return released;
    }

    /**
     * 영구 삭제가 요청됐지만 남겨 둔 글인지.
     */
    public boolean isHeld(Owner owner) {
        return holds.heldSince(owner)
                .isPresent();
    }

    /**
     * 그 종류에서 남겨 둔 글과 보존을 시작한 시각(휴지통 목록의 표시).
     *
     * @param type
     *            콘텐츠 종류
     */
    public Map<Long, Instant> heldOf(String type) {
        return holds.heldOf(type);
    }

    /**
     * 남겨 둔 글의 내용. 그 글을 봐야 판단할 수 있는 관리자 화면(신고 상세)이 읽는다: 그 글 자신의 신고, 그 글에 달린 댓글의 신고(원본 글의 맥락). 남겨 둔 글이 아니면 비어 있다(살아 있는 글은
     * 기능의 화면에서 본다).
     */
    public Optional<HeldPurgeContent> heldContent(Owner owner) {
        if (!isHeld(owner)) {
            return Optional.empty();
        }
        return handler(owner).flatMap(found -> Optional.ofNullable(found.heldContent(owner)));
    }

    /**
     * 관리자가 이 글을 직접 영구 삭제하려 할 때 모든 장치의 답 가운데 가장 강한 것. 관리 화면이 버튼을 누르기 전에 본다.
     */
    public AdminPurgeCheck adminPurgeCheck(Owner owner) {
        AdminPurgeCheck check = AdminPurgeCheck.FREE;
        for (ContentPurgeGuard guard : guards.get()) {
            check = check.strongest(guard.adminPurgeCheck(owner));
        }
        return check;
    }

    /**
     * 관리자의 영구 삭제 요청을 모든 장치에 확인한다. 막는 장치가 있으면 그 예외가 그대로 나간다(409, 까닭이 없으면 400). {@link #hold}에
     * {@link ContentPurgeCause#ADMIN}으로 묻기 전에 부른다.
     *
     * @param reason
     *            관리자가 적은 까닭. 없으면 {@code null}
     */
    public void confirmAdminPurge(Owner owner, @Nullable String reason) {
        for (ContentPurgeGuard guard : guards.get()) {
            guard.confirmAdminPurge(owner, reason);
        }
    }

    /** 모든 장치에 묻는다(하나가 참이어도 나머지에 묻는다: 장치마다 요청을 받은 사실을 적는다). */
    private boolean anyGuardHolds(Owner owner, ContentPurgeCause cause) {
        boolean holds = false;
        for (ContentPurgeGuard guard : guards.get()) {
            holds |= guard.holdsPurge(owner, cause);
        }
        return holds;
    }

    private Optional<HeldPurgeHandler> handler(Owner owner) {
        return handlers.get()
                .stream()
                .filter(found -> found.handles(owner.type()))
                .findFirst();
    }
}
