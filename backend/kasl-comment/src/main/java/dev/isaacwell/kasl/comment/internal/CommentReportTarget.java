package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.comment.internal.CommentMemberLinks.MemberAuthor;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.security.Sealer;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import dev.isaacwell.kasl.publishing.ContentVisibility;

/**
 * 댓글을 신고 모듈(kasl-moderation)의 신고 기능에 등록한다 (종류 {@value CommentFeature#TYPE}). 접수·임시조치 기간·처리 기록·통지는 신고 기능이 하고, 여기서는 댓글을
 * 막고(자리 문구 "사이트 운영자가 확인하는 동안 가린 댓글입니다", 정보통신망법 제44조의2 ②의 공시) 풀고 지운다. 게시자 통지는 회원 댓글은 회원 메일로, 비회원 댓글은 남긴 통지용 이메일로 하고, 둘 다
 * 없으면 공시만 한다(제44조의2 ①). 작성자가 지웠지만 처리 중인 신고가 있어 잠가 둔 댓글은 신고 상세에 내용을 내주고, 신고 처리가 끝나면 비운다.
 */
public class CommentReportTarget implements ReportTarget {

    private final CommentRepository repository;

    private final CommentSettings settings;

    private final Supplier<CommentMemberLinks> members;

    private final Sealer sealer;

    private final Supplier<@Nullable ContentPurges> purges;

    private final CommentRetention retention;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param repository
     *            댓글 테이블
     * @param settings
     *            대상(글의 공개 경로·언어)
     * @param members
     *            회원 연결(게시자가 회원인지)
     * @param sealer
     *            통지용 이메일의 암호화
     * @param purges
     *            코어의 영구 삭제 확인: 댓글의 신고가 끝나면 남겨 둔 원본 글을 마무리하라고 알리고, 남겨 둔 원본 글의 내용을 읽는다. 쓸 때 꺼낸다
     * @param retention
     *            자동 삭제 보류: 보류 중인 댓글은 신고가 끝나도 비우지 않는다
     * @param auditLog
     *            감사 로그(잠가 둔 댓글을 비우면 파기 기록에 남긴다)
     * @param clock
     *            현재 시각의 출처
     */
    public CommentReportTarget(CommentRepository repository, CommentSettings settings,
            Supplier<CommentMemberLinks> members, Sealer sealer, Supplier<@Nullable ContentPurges> purges,
            CommentRetention retention, AuditLog auditLog, Clock clock) {
        this.purges = purges;
        this.retention = retention;
        this.auditLog = auditLog;
        this.repository = repository;
        this.settings = settings;
        this.members = members;
        this.sealer = sealer;
        this.clock = clock;
    }

    @Override
    public String type() {
        return CommentFeature.TYPE;
    }

    /** 댓글은 공개 글과 회원만 보는 글의 것이 한 종류에 섞여 있다: 종류로는 공개이고 글마다 {@link #reportableBy}로 가른다. */
    @Override
    public ContentVisibility visibility() {
        return ContentVisibility.publicContent();
    }

    /**
     * 댓글은 작성자(회원, 비밀번호를 아는 비회원)와 관리자(운영자 답글)가 고친다. 모든 경로가 {@code Comments.edit}에서 {@code ReportEdits.check}를 거친다.
     */
    @Override
    public ReportEditPolicy editPolicy() {
        return ReportEditPolicy.guarded();
    }

    @Override
    public String nameKey() {
        return "kasl.type.comment";
    }

    /** 신고할 수 있는 댓글: 지우지 않았고 상태가 공개이거나 신고 조치로 막힌 것. */
    @Override
    public boolean exists(long targetId) {
        return repository.find(targetId)
                .filter(row -> !row.status()
                        .equals("DELETED")
                        && (row.status()
                                .equals("PUBLISHED") || row.reportBlocked()))
                .isPresent();
    }

    /**
     * 회원만 보는 글의 댓글은 그 글을 볼 수 있는 회원만 신고한다. 비회원과 볼 수 없는 회원에게는 없는 댓글과 같다(신고 모듈이 같은 400으로 답한다).
     *
     * <p>
     * 탈퇴하며 삭제를 고른 회원의 댓글({@code detached})은 받지 않는다: 다시 공개되지 않고 그날 밤 내용을 비우는데, 신고를 받으면 처리가 끝날 때까지 내용이 남는다. 보호자 동의를 기다리느라
     * 가린 댓글({@code author_hidden})은 받는다: 동의하면 다시 공개되므로, 가려지기 전에 본 사람의 신고와 불법촬영물 등의 신고를 잃지 않게 한다. 관리자가 기관의 요청 등을 등록하는 것은
     * {@link #exists}만 본다.
     */
    @Override
    public boolean reportableBy(long targetId, @Nullable Long reporterMemberId) {
        return exists(targetId) && repository.find(targetId)
                .filter(row -> !row.detached())
                .flatMap(row -> settings.target(row.ownerType())
                        .map(target -> target.viewableBy(row.ownerId(), reporterMemberId)))
                .orElse(false);
    }

    @Override
    public @Nullable Long authorMemberId(long targetId) {
        return members.get()
                .memberOf(targetId)
                .orElse(null);
    }

    @Override
    public @Nullable NoticeContact authorNoticeContact(long targetId) {
        Optional<CommentRow> row = repository.find(targetId);
        if (row.isEmpty()) {
            return null;
        }
        String sealed = row.get()
                .guestEmail();
        if (sealed == null) {
            return null;
        }
        Optional<String> email = sealer.open(Comments.emailContext(targetId), sealed);
        if (email.isEmpty()) {
            return null;
        }
        String locale = owner(row.get()).map(CommentableView::locale)
                .orElse("");
        return new NoticeContact(email.get(), locale);
    }

    @Override
    public void block(long targetId) {
        repository.find(targetId)
                .ifPresent(row -> {
                    repository.lockThread(row.threadId());
                    repository.setReportBlocked(targetId, true);
                    repository.recount(row.threadId());
                });
    }

    @Override
    public void unblock(long targetId) {
        repository.find(targetId)
                .ifPresent(row -> {
                    repository.lockThread(row.threadId());
                    repository.setReportBlocked(targetId, false);
                    repository.recount(row.threadId());
                });
    }

    /** 공개 목록과 같은 조건: 댓글의 내용이 보이고, 그 글의 댓글을 모두 숨기지 않았고, 원본 글이 공개이고 댓글을 받는 글이다. */
    @Override
    public boolean visibleToOthers(long targetId) {
        return visibleToOthers(repository, settings, targetId);
    }

    static boolean visibleToOthers(CommentRepository repository, CommentSettings settings, long targetId) {
        return repository.find(targetId)
                .filter(CommentRow::shownInFull)
                .filter(row -> repository.findThread(row.threadId())
                        .filter(thread -> !thread.hidesAll())
                        .isPresent())
                .flatMap(row -> settings.target(row.ownerType())
                        .flatMap(target -> target.lookup(row.ownerId())
                                .map(view -> settings.effective(target, view.scope())
                                        .audience() != CommentAudience.OFF)))
                .orElse(false);
    }

    /** 신고로 지운다: 내용을 그 자리에서 비우고 자리 문구는 "신고로 삭제된 댓글입니다"다. */
    @Override
    public void remove(long targetId) {
        repository.find(targetId)
                .ifPresent(row -> {
                    repository.lockThread(row.threadId());
                    repository.softDelete(targetId, true, clock.instant());
                    repository.recount(row.threadId());
                });
    }

    /**
     * 신고 처리가 모두 끝났다: 작성자가 지웠지만 잠가 둔 댓글이면 내용을 비운다. 해제로 끝나도 되살리지 않는다. 이 댓글 때문에 원본 글의 영구 삭제가 미뤄졌을 수 있으므로 코어에 알린다: 그 글의 다른
     * 댓글과 글 자신에도 처리 중인 신고가 없으면 코어가 원본 글의 영구 삭제를 마무리한다.
     */
    @Override
    public void finishDeletion(long targetId) {
        Optional<CommentRow> found = repository.find(targetId);
        if (found.isEmpty()) {
            return;
        }
        CommentRow row = found.get();
        // 근거가 "기타"인 자동 삭제 보류가 걸린 댓글은 비우지 않는다: 보류가 끝나면 매시 정리가 비운다. 작성자가 지운 댓글은
        // 그런 보류가 남기지 않는다. 영장·법령 근거의 보류는 걸 때 사본을 떠 두었다
        if (row.deleteHeld() && !retention.keepsLocked(row)) {
            repository.lockThread(row.threadId());
            repository.softDelete(targetId, false, clock.instant());
            repository.recount(row.threadId());
            // 신고 처리가 끝나 잠가 둔 내용을 비웠다: 파기 기록에 든다
            auditLog.record(AuditEntry.builder(CommentAuditAction.HELD_PURGE)
                    .target(CommentFeature.TYPE, targetId)
                    .detail("reason", ContentPurges.HOLD_RELEASED)
                    .build());
        }
        ContentPurges known = purges.get();
        if (known != null) {
            known.release(Owner.of(row.ownerType(), row.ownerId()));
        }
    }

    /**
     * 잠가 둔 댓글(작성자 쪽에서 지웠지만 신고 처리가 끝나지 않아 내용이 남은 댓글)의 id. 신고 기능의 매일 작업이 신고가 이미 끝난 것을 찾아 {@link #finishDeletion}을 다시 부른다.
     */
    @Override
    public List<Long> heldDeletionIds() {
        // 글이 영구 삭제될 때 자동 삭제 보류 때문에 남은 댓글은 뺀다: 놓친 마무리가 아니고, 보류가 끝나면 댓글의 매시 정리가 비운다.
        // 작성자가 지운 댓글은 보류가 남기지 않으므로 늘 넣는다
        return repository.deleteHeldIds()
                .stream()
                .filter(id -> repository.find(id)
                        .filter(row -> row.deleteHeldByAuthor() || !retention.everCovered(row))
                        .isPresent())
                .toList();
    }

    /**
     * 잠가 둔 댓글의 본문과 작성자 이름(비회원 닉네임, 회원의 지금 닉네임). 관리자 신고 상세에만 나간다. 원본 글이 영구 삭제를 요청받아 남겨 둔 글이면 그 제목과 본문을 맥락으로 함께 낸다: 원본 글은
     * 공개 화면에도 관리 화면에도 더 나오지 않는다.
     */
    @Override
    public @Nullable HeldContent heldContent(long targetId) {
        Optional<CommentRow> row = repository.find(targetId)
                .filter(CommentRow::deleteHeld);
        if (row.isEmpty()) {
            return null;
        }
        MemberAuthor member = members.get()
                .authors(List.of(targetId))
                .get(targetId);
        String author = row.get()
                .authorKind()
                .equals("GUEST")
                        ? row.get()
                                .nickname()
                        : member == null ? null : member.nickname();
        Owner owner = Owner.of(row.get()
                .ownerType(),
                row.get()
                        .ownerId());
        ContentPurges known = purges.get();
        HeldContext context = known == null
                ? null
                : known.heldContent(owner)
                        .map(held -> new HeldContext(owner.type(), owner.id(), held.title(), held.body()))
                        .orElse(null);
        return new HeldContent(author, null, row.get()
                .body(), List.of(), context);
    }

    /**
     * 신고 상세의 미리보기: 댓글의 본문(글자 그대로, 댓글은 HTML이 아니다). 댓글에는 이미지·첨부가 없다. 신고할 수 있는 댓글({@link #exists})이고 보호자 동의 대기나 탈퇴로 떼어 낸
     * 것이 아닐 때만 준다. 잠가 둔 댓글은 {@link #heldContent}로 본다.
     */
    @Override
    public @Nullable Preview preview(long targetId) {
        return repository.find(targetId)
                .filter(row -> !row.status()
                        .equals("DELETED")
                        && (row.status()
                                .equals("PUBLISHED") || row.reportBlocked())
                        && !row.deleteHeld() && !row.authorHidden() && !row.detached() && !row.reportRemoved())
                .map(row -> new Preview(row.body() == null ? "" : row.body(), List.of()))
                .orElse(null);
    }

    @Override
    public boolean blockForReplay(long targetId) {
        Optional<CommentRow> row = repository.find(targetId);
        if (row.isEmpty() || row.get()
                .reportBlocked()
                || row.get()
                        .status()
                        .equals("DELETED")) {
            return false;
        }
        block(targetId);
        return true;
    }

    @Override
    public boolean removeForReplay(long targetId) {
        Optional<CommentRow> row = repository.find(targetId);
        if (row.isEmpty() || row.get()
                .status()
                .equals("DELETED")) {
            return false;
        }
        remove(targetId);
        return true;
    }

    /** 댓글이 달린 글의 공개 경로 뒤에 댓글의 앵커를 붙인다(유통 위치). */
    @Override
    public @Nullable String publicPath(long targetId) {
        return repository.find(targetId)
                .flatMap(this::owner)
                .map(view -> view.publicPath() + "#comment-" + targetId)
                .orElse(null);
    }

    /** 댓글이 달린 글의 언어. 언어가 없는 글({@link CommentableView#ofAnyLocale})이면 받는 사람의 언어로 연다. */
    @Override
    public @Nullable Locale pageLocale(long targetId, Locale reader) {
        return repository.find(targetId)
                .flatMap(this::owner)
                .map(view -> view.locale()
                        .isEmpty() ? reader : Locale.forLanguageTag(view.locale()))
                .orElse(null);
    }

    private Optional<CommentableView> owner(CommentRow row) {
        return settings.target(row.ownerType())
                .flatMap(target -> target.lookup(row.ownerId()));
    }
}
