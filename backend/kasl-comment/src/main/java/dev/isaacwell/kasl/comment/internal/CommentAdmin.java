package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.comment.internal.CommentMails.Moderation;
import dev.isaacwell.kasl.comment.internal.CommentDtos.CommentReceipt;
import dev.isaacwell.kasl.comment.internal.CommentGuards.BlockRequest;
import dev.isaacwell.kasl.comment.internal.CommentGuards.BlockView;
import dev.isaacwell.kasl.comment.internal.CommentGuards.Verdict;
import dev.isaacwell.kasl.comment.internal.CommentMemberLinks.MemberAuthor;
import dev.isaacwell.kasl.comment.internal.CommentNotices.ModerationNotice;
import dev.isaacwell.kasl.comment.internal.CommentRepository.AdminFilter;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.comment.internal.CommentRepository.ThreadRow;
import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.moderation.ReportEdits;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 댓글의 관리자 쪽. 볼 수 있는 댓글은 댓글 메뉴 권한과 그 글의 메뉴 보기 권한이 함께 있는 것만이다(최고관리자는 모두). 응답에는 IP 해시·회원 id·비밀번호 해시·이메일이 없다. 신고
 * 조치(임시조치·불법촬영물)는 여기서 하지 않고 신고 메뉴에서 한다.
 */
public class CommentAdmin {

    private final CommentSettings settings;

    private final CommentRepository repository;

    private final Comments comments;

    private final Supplier<CommentMemberLinks> members;

    private final CommentGuards guards;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final CommentRetention retention;

    private final CommentNotices notices;

    private final ReportLookup reports;

    /**
     * @param settings
     *            대상과 설정
     * @param repository
     *            댓글 테이블
     * @param comments
     *            쓰기 공통(관리자 답글)
     * @param members
     *            회원 연결
     * @param guards
     *            도배 방지(막은 방문자)
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param retention
     *            자동 삭제 보류(관리자의 삭제를 묻는다)
     * @param notices
     *            알림 메일(승인한 댓글의 알림, 숨기거나 지운 사실과 이유)
     * @param reports
     *            신고 기능(숨긴 것을 글쓴이에게 알렸다고 넘긴다)
     */
    public CommentAdmin(CommentSettings settings, CommentRepository repository, Comments comments,
            Supplier<CommentMemberLinks> members, CommentGuards guards, AuditLog auditLog,
            ReplayLog replayLog, TransactionTemplate transaction, Clock clock, CommentRetention retention,
            CommentNotices notices, ReportLookup reports) {
        this.settings = settings;
        this.repository = repository;
        this.comments = comments;
        this.members = members;
        this.guards = guards;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.transaction = transaction;
        this.clock = clock;
        this.retention = retention;
        this.notices = notices;
        this.reports = reports;
    }

    /**
     * 목록. 승인 대기는 오래된 순, 그 밖은 최근 순이다.
     *
     * @param status
     *            상태(없으면 모두)
     * @param ownerType
     *            글의 종류(글별 보기)
     * @param ownerId
     *            글의 id(글별 보기)
     * @param sameVisitorOf
     *            이 댓글과 같은 방문자가 쓴 댓글만(IP 해시가 남은 동안)
     * @param query
     *            검색어(없으면 모두). 내용이나 작성자 닉네임의 일부, 숫자만이면 댓글 번호도. 어디에도 기록하지 않는다
     */
    public PageResponse<CommentAdminView> list(AdminPrincipal admin, @Nullable String status,
            @Nullable String ownerType, @Nullable Long ownerId, @Nullable Long sameVisitorOf, @Nullable String query,
            PageRequestParams page) {
        List<String> types = allowedTypes(admin);
        String ipHash = null;
        if (sameVisitorOf != null) {
            CommentRow origin = visible(admin, sameVisitorOf);
            ipHash = origin.ipHash();
            if (ipHash == null) {
                return PageResponse.of(List.of(), page, 0);
            }
        }
        AdminFilter filter = new AdminFilter(types, status, ownerType, ownerId, ipHash, SearchPattern.contains(query)
                .orElse(null), numberOf(query),
                members.get()
                        .available());
        PageResponse<CommentAdminView> result = transaction.execute(tx -> {
            List<CommentRow> rows = repository.adminList(filter, page.offset(), page.size());
            long total = repository.adminCount(filter);
            return PageResponse.of(views(rows), page, total);
        });
        if (result == null) {
            throw new IllegalStateException("댓글을 읽지 못했습니다");
        }
        return result;
    }

    /** 검색어가 숫자뿐이면 댓글 번호. */
    private static @Nullable Long numberOf(@Nullable String query) {
        return SearchPattern.normalize(query)
                .filter(text -> text.matches("[0-9]{1,18}"))
                .map(Long::valueOf)
                .orElse(null);
    }

    /** 댓글 하나. */
    public CommentAdminView get(AdminPrincipal admin, long id) {
        CommentRow row = visible(admin, id);
        return views(List.of(row)).getFirst();
    }

    /**
     * 동작 하나(승인·숨김·되돌림·삭제). 버전을 대조한다. 숨기거나 지우면 사유가 필수이고, 글쓴이에게 사실과 사유를 메일로 알린다. 숨긴 것을 알린 댓글을 공개하면 그것도 알린다.
     *
     * @throws InvalidInputException
     *             숨기거나 지우는데 사유가 없을 때({@code reason})
     * @throws ConflictException
     *             버전이 다르거나 그 상태에서 할 수 없는 동작
     */
    public CommentAdminView act(AdminPrincipal admin, long id, CommentActionRequest request) {
        visible(admin, id);
        requireReason(request.action(), request.reason());
        transaction.executeWithoutResult(tx -> {
            Optional<ModerationNotice> notice = apply(id, request.action(), request.reason(), request.version(),
                    request.holdReason(), true);
            sendModerated(request.action(), request.reason(), notice.stream()
                    .toList());
        });
        return get(admin, id);
    }

    /** 관리자가 숨기거나 지우면 글쓴이에게 이유를 알려야 하므로 사유 없이 하지 못한다. */
    private static void requireReason(Action action, @Nullable Reason reason) {
        if (action.closing() && reason == null) {
            throw InvalidInputException.of("reason", "kasl.comment.error.reason-required");
        }
    }

    private void sendModerated(Action action, @Nullable Reason reason, List<ModerationNotice> notices) {
        @Nullable
        Moderation moderation = switch (action) {
            case HIDE -> Moderation.HIDDEN;
            case UNHIDE -> Moderation.SHOWN;
            case DELETE -> Moderation.DELETED;
            case APPROVE -> null;
        };
        if (moderation != null) {
            this.notices.sendModerated(moderation, reason == null || action == Action.UNHIDE ? null : reason.name(),
                    notices);
        }
    }

    /**
     * 개인정보 노출 점검에서 가린다: 숨김과 같고 사유는 개인정보 노출이다. 글쓴이는 자기 화면에서 가린 이유를 보고 고치므로 메일을 보내지 않는다. 권한은 노출 점검 메뉴가 본다(댓글 메뉴의 권한이 없어도
     * 된다). 부른 쪽의 트랜잭션 안에서 돈다.
     *
     * @return 되돌릴 때 비교할 값: 가리기 전의 상태와 가린 뒤의 버전({@code PENDING:12})
     * @throws ConflictException
     *             공개·승인 대기가 아닌 댓글
     */
    public String hideForExposure(long id) {
        CommentRow row = lockRow(id);
        apply(id, Action.HIDE, Reason.PERSONAL_DATA, null, null, false);
        return row.status() + ":" + (row.version() + 1);
    }

    /**
     * 노출 점검에서 가린 댓글을 가리기 전의 상태로 되돌린다. 승인 대기였으면 승인 대기로 돌린다: 되돌리기가 승인을 대신하지 않고, 답글 알림 같은 승인의 뒤처리도 하지 않는다. 가린 뒤 다른 처리로 버전이
     * 바뀌었으면 되돌리지 않는다. 부른 쪽의 트랜잭션 안에서 돈다.
     *
     * @param before
     *            {@link #hideForExposure}가 돌려준 값. 없으면 공개로 돌린다
     * @throws ConflictException
     *             숨긴 댓글이 아니거나 가린 뒤 바뀌었음
     */
    public void unhideForExposure(long id, @Nullable String before) {
        CommentRow row = lockRow(id);
        if (!row.status()
                .equals("HIDDEN")) {
            throw new ConflictException("kasl.comment.error.not-hidden");
        }
        String restore = "PUBLISHED";
        if (before != null) {
            String[] parts = before.split(":", 2);
            restore = parts[0];
            if (parts.length == 2 && row.version() != Long.parseLong(parts[1])) {
                throw new ConflictException("kasl.comment.error.changed-since-hide");
            }
        }
        if (!restore.equals("PENDING")) {
            apply(id, Action.UNHIDE, Reason.PERSONAL_DATA, null, null, false);
            return;
        }
        repository.setStatus(id, "PENDING", clock.instant());
        repository.recount(row.threadId());
        auditLog.record(AuditEntry.builder(CommentAuditAction.UNHIDE)
                .target(CommentFeature.TYPE, id)
                .detail("ownerType", row.ownerType())
                .detail("ownerId", row.ownerId())
                .detail("reason", Reason.PERSONAL_DATA.name())
                .detail("status", "PENDING")
                .build());
    }

    private CommentRow lockRow(long id) {
        CommentRow found = repository.find(id)
                .orElseThrow(NotFoundException::new);
        repository.lockThread(found.threadId());
        return repository.lock(id)
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 일괄 처리(한 번에 {@value CommentFeature#BULK_LIMIT}건). 버전은 대조하지 않고 건마다 결과를 돌려준다. 감사 기록은 하나씩 처리한 때와 같이 바꾼 댓글마다 한 건이 남고,
     * 묶음의 기록은 따로 남기지 않는다. 숨기거나 지우면 사유가 필수이고, 같은 글쓴이의 것은 한 통으로 묶어 알린다.
     *
     * @throws InvalidInputException
     *             숨기거나 지우는데 사유가 없을 때({@code reason}), 한도를 넘었을 때({@code ids})
     */
    public List<BulkResult> bulk(AdminPrincipal admin, BulkRequest request) {
        if (request.ids()
                .size() > CommentFeature.BULK_LIMIT) {
            throw InvalidInputException.of("ids", "kasl.comment.error.bulk-limit", CommentFeature.BULK_LIMIT);
        }
        requireReason(request.action(), request.reason());
        List<BulkResult> results = new ArrayList<>();
        List<ModerationNotice> moderated = new ArrayList<>();
        try {
            for (Long id : request.ids()
                    .stream()
                    .distinct()
                    .toList()) {
                try {
                    visible(admin, id);
                    Optional<ModerationNotice> notice = transaction.execute(tx -> apply(id, request.action(), request
                            .reason(), null, null, true));
                    if (notice != null) {
                        notice.ifPresent(moderated::add);
                    }
                    results.add(new BulkResult(id, true, null));
                } catch (ApiException e) {
                    results.add(new BulkResult(id, false, e.code()));
                }
            }
        } finally {
            // 건마다 따로 커밋하므로, 중간에 예상하지 못한 오류로 멈춰도 이미 처리한 것은 알린다
            sendModerated(request.action(), request.reason(), moderated);
        }
        return results;
    }

    /**
     * @param holdReason
     *            자동 삭제 보류(근거 "기타")가 덮는 댓글을 지울 때 관리자가 적은 까닭. 일괄 처리는 받지 않는다
     * @param notifying
     *            숨기거나 지우거나 숨김을 풀 때 글쓴이에게 알릴지(개인정보 노출 점검의 가리기는 알리지 않는다)
     * @return 글쓴이에게 보낼 알림. 알리지 않는 동작이거나 보낼 주소가 없으면 비어 있다
     */
    private Optional<ModerationNotice> apply(long id, Action action, @Nullable Reason reason, @Nullable Long version,
            @Nullable String holdReason, boolean notifying) {
        CommentRow found = repository.find(id)
                .orElseThrow(NotFoundException::new);
        if (notifying && action == Action.UNHIDE && found.hideNotified()) {
            // 신고로도 가린 댓글이면 숨김을 풀어도 보이지 않는다: 나중에 신고가 풀려 다시 공개될 때 글쓴이에게 알리게 넘긴다
            reports.authorKnowsHidden(CommentFeature.TYPE, id);
        }
        repository.lockThread(found.threadId());
        CommentRow row = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        if (version != null && version != row.version()) {
            throw new ConflictException();
        }
        // 지우면 주소도 비우므로 먼저 읽는다
        boolean notify = notifying && (action.closing() || (action == Action.UNHIDE && row.hideNotified()));
        Optional<ModerationNotice> notice = notify ? notices.moderationNotice(row) : Optional.empty();
        Instant now = clock.instant();
        String status = row.status();
        switch (action) {
            case APPROVE -> {
                if (!status.equals("PENDING")) {
                    throw new ConflictException("kasl.comment.error.not-pending");
                }
                repository.setStatus(id, "PUBLISHED", now);
                notices.published(row);
            }
            case HIDE -> {
                if (!status.equals("PUBLISHED") && !status.equals("PENDING")) {
                    throw new ConflictException("kasl.comment.error.not-visible");
                }
                repository.setStatus(id, "HIDDEN", now);
                repository.setHideNotified(id, notice.isPresent());
                replayLog.record(Comments.REPLAY_CLOSE, ReplayTarget.of(CommentFeature.TYPE, id), Map.of("action",
                        "hide", "by", "admin"));
            }
            case UNHIDE -> {
                if (!status.equals("HIDDEN")) {
                    throw new ConflictException("kasl.comment.error.not-hidden");
                }
                repository.setStatus(id, "PUBLISHED", now);
                repository.setHideNotified(id, false);
                comments.shown(id);
                if (!CommentReportTarget.visibleToOthers(repository, settings, id)) {
                    // 신고 조치나 닫은 댓글처럼 다른 까닭으로 계속 볼 수 없으면 공개했다고 알리지 않는다
                    notice = Optional.empty();
                }
            }
            case DELETE -> {
                if (status.equals("DELETED")) {
                    throw new ConflictException("kasl.comment.error.deleted");
                }
                // 자동 삭제 보류가 덮는 댓글(직접, 또는 쓴 회원에 걸린 보류): 근거가 "기타"면 까닭을 받는다. 법적 근거면 걸 때 뜬 사본이 있어 막지 않는다
                retention.confirmAdminDeletion(row, holdReason);
                comments.softDelete(id, "admin");
            }
        }
        repository.recount(row.threadId());
        CommentAuditAction audit = switch (action) {
            case APPROVE -> CommentAuditAction.APPROVE;
            case HIDE -> CommentAuditAction.HIDE;
            case UNHIDE -> CommentAuditAction.UNHIDE;
            case DELETE -> CommentAuditAction.DELETE;
        };
        auditLog.record(AuditEntry.builder(audit)
                .target(CommentFeature.TYPE, id)
                .detail("ownerType", row.ownerType())
                .detail("ownerId", row.ownerId())
                .detail("reason", reason == null ? null : reason.name())
                .detail("authorNotified", notify ? notice.isPresent() : null)
                .build());
        return notice;
    }

    /**
     * 글의 댓글을 닫거나 연다(공개 상태와 관계없이). 닫으면 새 댓글·답글을 받지 않고, {@code HIDE_ALL}이면 기존 댓글도 공개 목록에서 숨긴다. 숨김은 삭제가 아니다: 댓글의 상태·보관·신고는
     * 그대로이고 다시 열면 다시 보인다. 닫을 때는 이유가 필수다.
     *
     * @throws InvalidInputException
     *             닫는데 이유가 비었다({@code reason})
     */
    public ThreadView setClosed(AdminPrincipal admin, String ownerType, long ownerId, ClosedRequest request) {
        CommentTarget target = settings.target(ownerType)
                .orElseThrow(NotFoundException::new);
        requireMenu(admin, target);
        CommentClosedMode mode = request.mode();
        String reason = request.reason() == null
                ? null
                : request.reason()
                        .strip();
        if (reason != null && reason.isEmpty()) {
            reason = null;
        }
        if (mode != CommentClosedMode.OPEN && reason == null) {
            throw InvalidInputException.of("reason", "kasl.comment.error.close-reason");
        }
        String given = reason;
        ThreadView view = transaction.execute(tx -> {
            Instant now = clock.instant();
            ThreadRow thread = repository.lockOrCreateThread(ownerType, ownerId, now);
            repository.setClosed(thread.id(), mode, given, now, admin.id());
            boolean closing = mode != CommentClosedMode.OPEN;
            AuditEntry.Builder entry = AuditEntry.builder(closing
                    ? CommentAuditAction.THREAD_CLOSE
                    : CommentAuditAction.THREAD_OPEN)
                    .target(ownerType, ownerId);
            if (closing) {
                entry.detail("mode", mode.name())
                        .detail("reason", given);
            } else {
                entry.detail("previousMode", thread.closedMode()
                        .name())
                        .detail("previousReason", thread.closedReason())
                        .detail("reason", given);
            }
            auditLog.record(entry.build());
            boolean accepting = accepting(target, ownerId);
            return closing
                    ? new ThreadView(ownerType, ownerId, true, mode, given, now, thread.publicCount(), accepting)
                    : new ThreadView(ownerType, ownerId, false, CommentClosedMode.OPEN, null, null,
                            thread.publicCount(), accepting);
        });
        if (view == null) {
            throw new IllegalStateException("댓글을 닫지 못했습니다");
        }
        return view;
    }

    /** 글의 댓글 묶음의 상태(닫힘, 공개 댓글 수). */
    public ThreadView thread(AdminPrincipal admin, String ownerType, long ownerId) {
        CommentTarget target = settings.target(ownerType)
                .orElseThrow(NotFoundException::new);
        requireMenu(admin, target);
        boolean accepting = accepting(target, ownerId);
        return repository.findThread(ownerType, ownerId)
                .map(thread -> new ThreadView(ownerType, ownerId, thread.closedAt() != null, thread.closedMode(),
                        thread.closedReason(), thread.closedAt(), thread.publicCount(), accepting))
                .orElse(new ThreadView(ownerType, ownerId, false, CommentClosedMode.OPEN, null, null, 0, accepting));
    }

    /** 댓글 설정이 그 글에 댓글을 받게 정했는지. 글이 없으면 거짓이다. */
    private boolean accepting(CommentTarget target, long ownerId) {
        return target.scopeOf(ownerId)
                .map(scope -> settings.effective(target, scope)
                        .audience() != CommentAudience.OFF)
                .orElse(false);
    }

    /**
     * 관리자 답글. 작성자는 사이트가 정한 표시 이름(예: "운영자")으로 보이고, 누가 썼는지는 감사 기록에만 남는다. 검토 없이 공개한다. 글이 닫혀 있어도 쓸 수 있다.
     */
    public CommentReceipt reply(AdminPrincipal admin, long parentId, ReplyRequest request) {
        CommentRow parent = visible(admin, parentId);
        Comments.Context context = comments.openOwner(parent);
        String body = comments.body(request.body());
        CommentReceipt receipt = comments.write(context, parentId, "ADMIN", null, null, null, null, body, new Verdict(
                List.of(), null), CommentReview.IMMEDIATE, null);
        transaction.executeWithoutResult(tx -> auditLog.record(AuditEntry.builder(CommentAuditAction.ADMIN_REPLY)
                .target(CommentFeature.TYPE, receipt.id())
                .detail("parentId", parentId)
                .detail("ownerType", parent.ownerType())
                .detail("ownerId", parent.ownerId())
                .build()));
        return receipt;
    }

    /**
     * 운영자 답글을 고친다. 관리자가 쓴 답글만 고친다: 방문자·회원이 쓴 댓글은 404다(남의 글은 고치지 않고 숨기거나 지운다). 처리 중인 신고가 있으면 409
     * ({@code ReportEdits.CODE})이고 응답의 {@code reportId}로 신고 상세에 잇는다. 신고를 먼저 처리한 뒤 고친다. 버전을 대조한다. 누가 고쳤는지는 감사 기록에만 남는다.
     */
    public CommentAdminView editReply(AdminPrincipal admin, long id, ReplyEditRequest request) {
        CommentRow row = visible(admin, id);
        if (!row.authorKind()
                .equals("ADMIN")
                || row.status()
                        .equals("DELETED")) {
            throw new NotFoundException();
        }
        Comments.Context context = comments.openOwner(row);
        String body = comments.body(request.body());
        comments.edit(id, context, body, new Verdict(List.of(), null), CommentReview.IMMEDIATE, request.version(),
                null, ReportEdits.Editor.ADMIN);
        transaction.executeWithoutResult(tx -> auditLog.record(AuditEntry.builder(CommentAuditAction.ADMIN_REPLY_EDIT)
                .target(CommentFeature.TYPE, id)
                .detail("ownerType", row.ownerType())
                .detail("ownerId", row.ownerId())
                .build()));
        return get(admin, id);
    }

    /**
     * 그 댓글을 쓴 방문자의 비회원 댓글을 막는다(IP 해시, 1~30일).
     */
    public BlockView blockVisitor(AdminPrincipal admin, long id, BlockRequest request) {
        CommentRow row = visible(admin, id);
        BlockView view = transaction.execute(tx -> guards.block(row.ipHash(), request, admin));
        if (view == null) {
            throw new IllegalStateException("방문자를 차단하지 못했습니다");
        }
        return view;
    }

    /** 이 관리자가 댓글을 볼 수 있는 글의 종류. */
    public List<String> allowedTypes(AdminPrincipal admin) {
        return settings.targets()
                .stream()
                .filter(target -> admin.has(target.menu(), PermissionAction.VIEW))
                .map(CommentTarget::type)
                .toList();
    }

    private void requireMenu(AdminPrincipal admin, CommentTarget target) {
        if (!admin.has(target.menu(), PermissionAction.VIEW)) {
            throw new NotFoundException();
        }
    }

    private CommentRow visible(AdminPrincipal admin, long id) {
        CommentRow row = repository.find(id)
                .orElseThrow(NotFoundException::new);
        CommentTarget target = settings.target(row.ownerType())
                .orElseThrow(NotFoundException::new);
        requireMenu(admin, target);
        return row;
    }

    private List<CommentAdminView> views(List<CommentRow> rows) {
        List<Long> ids = rows.stream()
                .map(CommentRow::id)
                .toList();
        Map<Long, MemberAuthor> authors = members.get()
                .authors(ids);
        Map<String, Integer> same = repository.sameVisitorCounts(rows.stream()
                .map(CommentRow::ipHash)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        Map<String, Optional<CommentableView>> owners = new LinkedHashMap<>();
        boolean anyHold = retention.anyActive();
        List<CommentAdminView> views = new ArrayList<>();
        for (CommentRow row : rows) {
            Optional<CommentableView> owner = owners.computeIfAbsent(row.ownerType() + ":" + row.ownerId(),
                    key -> settings.target(row.ownerType())
                            .flatMap(target -> target.lookup(row.ownerId())));
            MemberAuthor member = authors.get(row.id());
            // 잠가 둔 댓글은 여기서도 지운 댓글이다: 내용과 작성자는 신고 상세에서만 본다
            String name = row.deleteHeld() ? null : switch (row.authorKind()) {
                case "GUEST" -> row.nickname();
                case "MEMBER" -> member == null ? null : member.nickname();
                default -> null;
            };
            String ipHash = row.deleteHeld() ? null : row.ipHash();
            // 처리 중인 신고: 신고 메뉴로 가는 링크이자 고치기를 막는 까닭이다
            Optional<Long> pending = comments.editBlockingReportId(row.id());
            views.add(new CommentAdminView(row.id(), row.ownerType(), row.ownerId(), owner.map(CommentableView::title)
                    .orElse(null),
                    owner.map(CommentableView::publicPath)
                            .orElse(null),
                    row.parentId(), row.authorKind(), name, row.deleteHeld() ? null : row.body(), row.status(),
                    Comments.state(row), row
                            .reportBlocked(),
                    row.reportRemoved(), pending.isPresent(), row.flagReasons(),
                    row.flagWord(), ipHash == null ? 0 : same.getOrDefault(ipHash, 0), ipHash != null, row
                            .createdAt(),
                    row.editedAt(), row.threadClosedAt() != null, row.version(), anyHold && !row.status()
                            .equals("DELETED") ? retention.adminDeletionCheck(row) : AdminPurgeCheck.FREE,
                    pending
                            .isPresent(),
                    pending.orElse(null)));
        }
        return views;
    }

    /** 관리자의 동작. */
    public enum Action {
        /** 승인(공개). */
        APPROVE,
        /** 숨김(되돌릴 수 있다). */
        HIDE,
        /** 숨김 되돌림. */
        UNHIDE,
        /** 삭제(내용을 비운다). */
        DELETE;

        /** 댓글을 닫는 동작인지(사유가 필수이고 글쓴이에게 알린다). */
        boolean closing() {
            return this == HIDE || this == DELETE;
        }
    }

    /** 동작의 사유. 숨기거나 지울 때는 필수이고 글쓴이에게도 알린다. 감사 기록에는 이 이름만 남는다(사람이 쓴 글은 남기지 않는다). */
    public enum Reason {
        /** 광고·도배. */
        SPAM,
        /** 욕설·비방. */
        ABUSE,
        /** 개인정보 노출. */
        PERSONAL_DATA,
        /** 권리 침해(명예훼손·사생활·저작권 등). */
        RIGHTS,
        /** 주제와 무관. */
        OFF_TOPIC,
        /** 앞의 사유에 들지 않는 금지 행위(도용·사칭, 불법 정보, 운영 방해 등). 이용약관이 없는 사이트도 쓰므로 문구에서 약관을 말하지 않는다. */
        OTHER
    }

    /**
     * 동작 하나.
     *
     * @param action
     *            동작
     * @param reason
     *            사유. 숨기거나 지울 때 필수
     * @param version
     *            읽은 버전. 비우면 대조하지 않는다
     * @param holdReason
     *            삭제할 때, 근거가 "기타"인 자동 삭제 보류가 덮는 댓글이면 꼭 적는 까닭. 감사 로그에 남는다
     */
    public record CommentActionRequest(@NotNull Action action, @Nullable Reason reason, @Nullable Long version,
            @Nullable @Size(max = 500) String holdReason) {
    }

    /**
     * 일괄 처리.
     *
     * @param ids
     *            댓글 id(최대 {@value CommentFeature#BULK_LIMIT}개)
     * @param action
     *            동작
     * @param reason
     *            사유. 숨기거나 지울 때 필수
     */
    public record BulkRequest(@NotEmpty @Size(max = CommentFeature.BULK_LIMIT) List<Long> ids,
            @NotNull Action action, @Nullable Reason reason) {
    }

    /**
     * 일괄 처리의 건마다 결과.
     *
     * @param id
     *            댓글 id
     * @param ok
     *            했는지
     * @param error
     *            못 했으면 오류 코드({@code conflict}, {@code not-found} 등)
     */
    public record BulkResult(long id, boolean ok, @Nullable String error) {
    }

    /**
     * 관리자 답글.
     *
     * @param body
     *            본문
     */
    public record ReplyRequest(@NotBlank @Size(max = 6000) String body) {
    }

    /**
     * 운영자 답글 고치기.
     *
     * @param body
     *            새 본문
     * @param version
     *            화면이 본 버전(다르면 409)
     */
    public record ReplyEditRequest(@NotBlank @Size(max = 6000) String body, @NotNull Long version) {
    }

    /**
     * 글의 댓글 묶음.
     *
     * @param ownerType
     *            글의 종류
     * @param ownerId
     *            글의 id
     * @param closed
     *            닫혔는지(새 댓글·답글을 받지 않는다)
     * @param mode
     *            닫은 방식. 열렸으면 {@code OPEN}
     * @param reason
     *            닫은 이유. 열렸으면 {@code null}
     * @param closedAt
     *            닫은 시각. 열렸으면 {@code null}
     * @param publicCount
     *            공개 댓글 수(숨겼어도 센 값. 공개 화면에는 0으로 보인다)
     * @param accepting
     *            댓글 설정이 그 글에 댓글을 받게 정했는지. 거짓이면 닫거나 열어도 방문자 화면에 댓글이 없다
     */
    public record ThreadView(String ownerType, long ownerId, boolean closed, CommentClosedMode mode,
            @Nullable String reason, @Nullable Instant closedAt, int publicCount, boolean accepting) {
    }

    /**
     * 댓글 닫기·다시 열기.
     *
     * @param mode
     *            {@code OPEN}(다시 열기), {@code NEW_ONLY}(새 댓글만 막기), {@code HIDE_ALL}(기존 댓글도 숨기기)
     * @param reason
     *            이유. 닫을 때 필수(500자까지), 다시 열 때는 선택
     */
    public record ClosedRequest(@NotNull CommentClosedMode mode, @Nullable @Size(max = 500) String reason) {
    }

    /**
     * 관리자 화면의 댓글 하나. IP 해시·회원 id·비밀번호 해시·이메일은 없다.
     *
     * @param id
     *            댓글 id
     * @param ownerType
     *            글의 종류
     * @param ownerId
     *            글의 id
     * @param title
     *            글의 제목(공개가 아닌 글이면 {@code null})
     * @param publicPath
     *            글의 공개 경로(공개가 아닌 글이면 {@code null})
     * @param parentId
     *            답글이면 원 댓글
     * @param authorKind
     *            {@code GUEST}, {@code MEMBER}, {@code ADMIN}
     * @param authorName
     *            비회원 닉네임, 회원의 지금 닉네임(탈퇴했으면 {@code null}). 관리자 답글은 {@code null}
     * @param body
     *            본문(지운 댓글은 {@code null})
     * @param status
     *            {@code PENDING}, {@code PUBLISHED}, {@code HIDDEN}, {@code DELETED}
     * @param publicState
     *            공개 목록에서의 상태({@code BLOCKED} 등 신고 조치 포함)
     * @param reportBlocked
     *            신고 조치로 막혔는지
     * @param reportRemoved
     *            신고로 지웠는지
     * @param underReport
     *            처리 중인 신고가 있는지(신고 메뉴로 가는 링크)
     * @param flagReasons
     *            승인 대기로 보낸 까닭
     * @param flagWord
     *            걸린 금지어
     * @param sameVisitorCount
     *            같은 방문자(IP 해시)가 쓴 댓글 수. 해시를 비웠으면 0
     * @param visitorKnown
     *            IP 해시가 남아 있는지("이 방문자 막기"를 쓸 수 있다)
     * @param createdAt
     *            쓴 시각
     * @param editedAt
     *            고친 시각
     * @param threadClosed
     *            글의 댓글이 닫혔는지
     * @param version
     *            버전
     * @param purgeCheck
     *            관리자가 지울 수 있는지(자동 삭제 보류): 막힘이면 삭제할 수 없고, "기타"면 까닭을 받는다
     * @param editBlockedByReport
     *            처리 중인 신고가 있어 고칠 수 없는지. 고치기 단추를 누르기 전에 알린다(운영자 답글만 고친다)
     * @param pendingReportId
     *            처리 중인 신고 가운데 가장 최근 것의 id(신고 상세로 가는 링크). 없으면 {@code null}
     */
    public record CommentAdminView(long id, String ownerType, long ownerId, @Nullable String title,
            @Nullable String publicPath, @Nullable Long parentId, String authorKind, @Nullable String authorName,
            @Nullable String body, String status, String publicState, boolean reportBlocked, boolean reportRemoved,
            boolean underReport, List<String> flagReasons, @Nullable String flagWord, int sameVisitorCount,
            boolean visitorKnown, Instant createdAt, @Nullable Instant editedAt, boolean threadClosed, long version,
            AdminPurgeCheck purgeCheck, boolean editBlockedByReport, @Nullable Long pendingReportId) {
    }
}
