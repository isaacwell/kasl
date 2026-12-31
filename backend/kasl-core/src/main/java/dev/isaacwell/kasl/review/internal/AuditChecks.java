package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditCheckFollowUp;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.audit.internal.AuditActionLabels;
import dev.isaacwell.kasl.audit.internal.AuditCheckSummary;
import dev.isaacwell.kasl.audit.internal.AuditTargetLabels;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.TextInputs;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.review.AuditCheckKind;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckEntry;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckHistory;
import dev.isaacwell.kasl.review.AuditCheckViews.ExplanationRequestRow;
import dev.isaacwell.kasl.review.AuditCheckViews.ExplanationRequestView;
import dev.isaacwell.kasl.review.AuditCheckViews.ExplanationTarget;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 감사 기록의 확인 결과와 사유 확인(소명) (R-SAFE 제8조 ②).
 *
 * <p>
 * 접속기록을 점검하다 이상해 보이는 기록이 있으면 최고관리자가 그 기록에 판단(정당한 업무, 실수로 열람, 부당한 열람, 확인 중), 확인한 내용, 후속 조치를 적는다. 원래 감사 기록은 바꾸지 않고
 * {@code kasl_audit.audit_check}에 그 id로 이어 쌓는다. 고치거나 지우지 않고, 판단이 바뀌면 새 확인 결과를 덧붙인다. 확인 중에는 그 기록의 당사자 관리자에게 사유 확인(소명)을
 * 요청할 수 있다: 그 관리자의 대시보드 "할 일"에 소명 입력이 뜨고, 적은 소명이 이력에 붙는다. 내부 관리계획 견본 제8호의 "보고, 사유 확인(소명), 후속 조치"의 순서다.
 *
 * <p>
 * 적은 것(확인 결과, 요청, 소명)은 모두 내용 그대로 감사 로그에도 남긴다({@code audit.check.*}). 감사 로그는 매일 봉인되고 반출되므로 이 표의 행이 바뀌어도 봉인된 원본과 대조할 수
 * 있다.
 */
public class AuditChecks {

    /** 요청받은 관리자가 한 번에 보는 요청의 수. */
    static final int REQUEST_LIST_LIMIT = 100;

    private final AuditCheckRepository repository;

    private final AuditLog auditLog;

    private final AdminAccounts accounts;

    private final MessageSource messages;

    private final TypeNames typeNames;

    /**
     * @param repository
     *            확인 이력 저장소
     * @param auditLog
     *            감사 로그
     * @param accounts
     *            관리자 계정(소명을 요청할 관리자)
     * @param messages
     *            작업의 이름
     * @param typeNames
     *            대상 종류의 이름
     */
    public AuditChecks(AuditCheckRepository repository, AuditLog auditLog, AdminAccounts accounts,
            MessageSource messages, TypeNames typeNames) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.accounts = accounts;
        this.messages = messages;
        this.typeNames = typeNames;
    }

    /**
     * 감사 기록 하나의 확인 이력과 소명을 요청할 수 있는지. 확인 결과에는 사람이 적은 글이 들어 있어 조회한 사실을 감사 로그에 남긴다({@code audit.view}).
     *
     * @param viewer
     *            보는 최고관리자
     * @throws NotFoundException
     *             그런 감사 기록이 없을 때(파기 포함)
     */
    public AuditCheckHistory history(AdminPrincipal viewer, long auditLogId) {
        AuditRecord record = auditLog.findById(auditLogId)
                .orElseThrow(NotFoundException::new);
        List<AuditCheckEntry> entries = repository.history(auditLogId);
        auditLog.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.AUDIT_VIEW)
                .target("audit-log", auditLogId)
                .detail("checks", entries.size())
                .build());
        Target target = target(viewer, record);
        return new AuditCheckHistory(auditLogId, entries, target.target(), target.unavailable());
    }

    /**
     * 확인 결과를 적는다. 같은 트랜잭션에서 내용 그대로 감사 로그({@code audit.check.record})에 남긴다.
     *
     * @throws NotFoundException
     *             그런 감사 기록이 없을 때
     * @throws InvalidInputException
     *             확인한 내용이 없거나, 후속 조치가 틀렸을 때
     */
    @Transactional
    public AuditCheckEntry record(AdminPrincipal admin, long auditLogId, AuditCheckRequest request) {
        if (auditLog.findById(auditLogId)
                .isEmpty()) {
            throw new NotFoundException();
        }
        String note = note(request.note());
        List<AuditCheckFollowUp> followUps = followUps(request.verdict(), request.followUps());
        String other = other(followUps, request.followUpOther());
        long id = repository.insertResult(auditLogId, request.verdict(), note, followUps, other, Reviewer.of(admin));
        auditLog.record(AuditEntry.builder(ReviewAuditAction.AUDIT_CHECK_RECORD)
                .target("audit-log", auditLogId)
                .detail("checkId", id)
                .detail("verdict", request.verdict()
                        .name())
                .detail("note", note)
                .detail("followUps", followUps.stream()
                        .map(Enum::name)
                        .toList())
                .detail("followUpOther", other)
                .build());
        return entry(id);
    }

    /**
     * 그 감사 기록의 당사자 관리자에게 사유 확인(소명)을 요청한다. 같은 트랜잭션에서 감사 로그({@code audit.check.request})에 남긴다.
     *
     * @throws NotFoundException
     *             그런 감사 기록이 없을 때
     * @throws InvalidInputException
     *             요청 내용이 없거나, 소명을 요청할 수 없는 기록일 때(관리자가 한 일이 아님, 내가 한 일, 계정이 없거나 로그인할 수 없음)
     */
    @Transactional
    public AuditCheckEntry requestExplanation(AdminPrincipal admin, long auditLogId, AuditNoteRequest request) {
        AuditRecord record = auditLog.findById(auditLogId)
                .orElseThrow(NotFoundException::new);
        String note = note(request.note());
        Target target = target(admin, record);
        ExplanationTarget subject = target.target();
        if (subject == null) {
            throw InvalidInputException.of("note",
                    "kasl.review.error.explanation-" + Objects.requireNonNull(target.unavailable()));
        }
        long id = repository.insertRequest(auditLogId, note, subject.adminId(), subject.displayName(),
                Reviewer.of(admin));
        auditLog.record(AuditEntry.builder(ReviewAuditAction.AUDIT_CHECK_REQUEST)
                .target("audit-log", auditLogId)
                .detail("requestId", id)
                .detail("adminId", subject.adminId())
                .detail("note", note)
                .build());
        return entry(id);
    }

    /**
     * 요청받은 관리자가 소명을 적는다. 요청 하나에 소명은 하나다. 같은 트랜잭션에서 감사 로그({@code audit.check.explain})에 남긴다.
     *
     * @throws NotFoundException
     *             그런 요청이 없거나 이 관리자가 받은 요청이 아닐 때
     * @throws ConflictException
     *             이미 소명을 적었을 때
     */
    @Transactional
    public AuditCheckEntry explain(AdminPrincipal admin, long requestId, AuditNoteRequest request) {
        AuditCheckEntry found = repository.find(requestId)
                .filter(entry -> entry.kind() == AuditCheckKind.REQUEST)
                .filter(entry -> Objects.equals(entry.subjectAdminId(), admin.id()))
                .orElseThrow(NotFoundException::new);
        String note = note(request.note());
        long id = repository.insertExplanation(found.auditLogId(), requestId, note, Reviewer.of(admin))
                .orElseThrow(() -> new ConflictException("kasl.review.error.explanation-done"));
        auditLog.record(AuditEntry.builder(ReviewAuditAction.AUDIT_CHECK_EXPLAIN)
                .target("audit-log", found.auditLogId())
                .detail("requestId", requestId)
                .detail("note", note)
                .build());
        return entry(id);
    }

    /**
     * 그 관리자가 받은 소명 요청(답하지 않은 것 먼저). 본인이 한 일의 시각·작업·대상만 싣고 접속지와 정보주체는 싣지 않는다.
     */
    @Transactional(readOnly = true)
    public List<ExplanationRequestView> requestsFor(AdminPrincipal admin) {
        List<ExplanationRequestView> views = new ArrayList<>();
        for (ExplanationRequestRow row : repository.requestsFor(admin.id(), REQUEST_LIST_LIMIT)) {
            String action = row.action();
            views.add(new ExplanationRequestView(row.requestId(), row.requestedAt(), row.requestedByName(),
                    row.request(), row.auditLogId(), row.occurredAt(), action == null ? null : actionLabel(action),
                    targetName(row), row.answeredAt(), row.explanation()));
        }
        return views;
    }

    /**
     * 관리자 한 사람의 알림: 받은 소명 요청 가운데 아직 답하지 않은 것이 있으면 건수를 알린다.
     */
    public List<ReviewAlert> alerts(AdminPrincipal admin) {
        int open = repository.countOpenRequests(admin.id());
        if (open == 0) {
            return List.of();
        }
        return List.of(ReviewAlert.counted(CoreReviewAlertType.AUDIT_EXPLANATION_REQUESTED, "open", open));
    }

    /**
     * 감사 로그 목록의 "확인 결과" 칸.
     */
    public Map<Long, AuditCheckSummary> summaries(Collection<Long> auditLogIds) {
        return repository.summaries(auditLogIds);
    }

    private AuditCheckEntry entry(long id) {
        return repository.find(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 확인 이력이 없습니다: " + id));
    }

    /** 소명을 요청할 관리자: 그 기록을 한 관리자. 요청할 수 없으면 까닭. */
    private Target target(AdminPrincipal viewer, AuditRecord record) {
        Long actorId = record.actorId();
        if (record.actorType() != AuditActorType.ADMIN || actorId == null) {
            return new Target(null, "not-admin");
        }
        if (actorId == viewer.id()) {
            // 확인할 다른 최고관리자가 없으면 "다른 최고관리자가 확인해야 한다"는 안내로는 점검을 끝낼 수 없다
            boolean alone = accounts.activeSuperAdmins()
                    .stream()
                    .noneMatch(other -> other.id() != viewer.id() && other.status() == AdminAccountStatus.ACTIVE);
            return new Target(null, alone ? "self-alone" : "self");
        }
        AdminAccount account;
        try {
            account = accounts.get(actorId);
        } catch (NotFoundException e) {
            return new Target(null, "account-missing");
        }
        if (account.status() != AdminAccountStatus.ACTIVE) {
            return new Target(null, "account-inactive");
        }
        return new Target(new ExplanationTarget(account.id(), account.displayName()), null);
    }

    private static String note(String value) {
        String note = value.strip();
        if (note.isEmpty()) {
            throw InvalidInputException.of("note", "kasl.review.error.required");
        }
        if (note.length() > AuditCheckRequest.MAX_NOTE_LENGTH) {
            throw InvalidInputException.of("note", "kasl.review.error.too-long", AuditCheckRequest.MAX_NOTE_LENGTH);
        }
        if (!TextInputs.isMultiline(note)) {
            throw InvalidInputException.of("note", "kasl.review.error.control-characters");
        }
        return note;
    }

    /** 후속 조치: 확인 중이 아니면 하나 이상, "없음"은 혼자만. 고른 순서와 관계없이 enum 순서로 둔다. */
    private static List<AuditCheckFollowUp> followUps(AuditCheckVerdict verdict,
            @Nullable List<AuditCheckFollowUp> chosen) {
        Set<AuditCheckFollowUp> set = EnumSet.noneOf(AuditCheckFollowUp.class);
        if (chosen != null) {
            set.addAll(chosen);
        }
        if (set.isEmpty() && verdict != AuditCheckVerdict.INVESTIGATING) {
            throw InvalidInputException.of("followUps", "kasl.review.error.follow-up-required");
        }
        if (set.contains(AuditCheckFollowUp.NONE) && set.size() > 1) {
            throw InvalidInputException.of("followUps", "kasl.review.error.follow-up-none");
        }
        return List.copyOf(set);
    }

    /** "기타"의 내용: 기타를 골랐으면 꼭 있고, 고르지 않았으면 버린다. */
    private static @Nullable String other(List<AuditCheckFollowUp> followUps, @Nullable String value) {
        if (!followUps.contains(AuditCheckFollowUp.OTHER)) {
            return null;
        }
        String other = value == null ? "" : value.strip();
        if (other.isEmpty()) {
            throw InvalidInputException.of("followUpOther", "kasl.review.error.follow-up-other");
        }
        if (other.length() > AuditCheckRequest.MAX_OTHER_LENGTH) {
            throw InvalidInputException.of("followUpOther", "kasl.review.error.too-long",
                    AuditCheckRequest.MAX_OTHER_LENGTH);
        }
        if (!TextInputs.isSingleLine(other)) {
            throw InvalidInputException.of("followUpOther", "kasl.review.error.single-line");
        }
        return other;
    }

    private @Nullable String targetName(ExplanationRequestRow row) {
        String type = row.targetType();
        if (type == null) {
            return null;
        }
        String typeName = typeNames.name(type);
        String id = row.targetId();
        String name = AuditTargetLabels.name(messages, typeNames, type, id, row.targetLabel());
        if (name != null) {
            return text("kasl.review.explanation.target.named", typeName, name);
        }
        return id == null ? typeName : text("kasl.review.explanation.target.numbered", typeName, id);
    }

    private String text(String key, Object... arguments) {
        String found = messages.getMessage(key, arguments, key, KaslLocales.ADMIN_LOCALE);
        return found == null ? key : found;
    }

    private String actionLabel(String action) {
        return AuditActionLabels.label(messages, action);
    }

    private record Target(@Nullable ExplanationTarget target, @Nullable String unavailable) {
    }
}
