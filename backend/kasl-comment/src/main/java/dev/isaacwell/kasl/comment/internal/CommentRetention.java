package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionHolds;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 댓글의 자동 삭제 보류 (코어 {@link RetentionHolds}). 보류는 댓글 하나에 직접 걸거나(종류 {@code comment}), 회원에 걸어 그 회원이 기간 안에 쓴 댓글을 함께 붙잡는다.
 *
 * <p>
 * 근거가 "기타"인 보류 중인 댓글은 자동으로 지우는 작업이 건너뛴다: 작성자 IP 해시의 기한 정리, 글이 영구 삭제될 때의 묶음 파기(신고 처리 중인 댓글처럼 잠가 둔다. 원본 글은 붙잡지 않고, 글의
 * 종류·id·공개 주소·지운 시각만 남는다), 신고 처리가 끝날 때의 잠가 둔 내용 비우기. 보류가 끝나면 매시 정리가 미뤘던 것을 마무리한다. 근거가 "기타"인 보류는 본인의 삭제를 막지 않는다: 본인이
 * 지웠지만 신고 처리 때문에 잠가 둔 댓글은 신고가 끝나면 보류와 상관없이 비운다({@link #keepsLocked}).
 *
 * <p>
 * 근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 등록하는 순간 댓글의 사본을 보존 스키마에 뜬다({@link CommentHoldSnapshots}). 그 뒤의 본인 수정·삭제·탈퇴, 관리자 삭제, 자동
 * 삭제는 모두 평소대로이고 여기서 보지 않는다.
 */
public class CommentRetention {

    private final Supplier<@Nullable RetentionHoldOperations> holds;

    private final Supplier<CommentMemberLinks> members;

    /**
     * @param holds
     *            자동 삭제 보류. 쓸 때 꺼낸다. 없으면 보류가 없는 것으로 본다
     * @param members
     *            회원 연결(댓글을 쓴 회원)
     */
    public CommentRetention(Supplier<@Nullable RetentionHoldOperations> holds, Supplier<CommentMemberLinks> members) {
        this.holds = holds;
        this.members = members;
    }

    /**
     * 자동 삭제를 건너뛸 댓글의 id: 근거가 "기타"인 보류가 직접 걸린 것과 그런 보류가 걸린 회원이 그 기간에 쓴 것.
     */
    public Set<Long> heldIds() {
        RetentionHoldOperations known = holds.get();
        if (known == null) {
            return Set.of();
        }
        Set<Long> held = new HashSet<>(known.heldIds(CommentFeature.TYPE));
        for (RetentionHolds.MemberScope scope : known.memberScopes()) {
            held.addAll(members.get()
                    .writtenBy(scope.memberId(), scope.from(), scope.until()));
        }
        return Set.copyOf(held);
    }

    /**
     * 백업에서 복원한 뒤 사라진 보류를 다시 등록할 때까지 자동 정리를 쉬어야 하는지. 작성자가 지운 댓글은 기다리지 않는다.
     */
    public boolean autoDeletionPaused() {
        RetentionHoldOperations known = holds.get();
        return known != null && known.autoDeletionPaused();
    }

    /**
     * 그 댓글을 근거가 "기타"인 살아 있는 보류가 덮는지(직접 걸렸거나, 쓴 회원에 걸려 그 기간에 쓴 것).
     */
    public boolean covers(CommentRow row) {
        RetentionHoldOperations known = holds.get();
        return known != null && known.covers(CommentFeature.TYPE, row.id(), author(row), row.createdAt());
    }

    /**
     * {@link #covers}와 같되 끝난 보류까지 본다. 보류 때문에 미뤘던 마무리를 가려내는 데 쓴다.
     */
    public boolean everCovered(CommentRow row) {
        RetentionHoldOperations known = holds.get();
        return known != null && known.everCovered(CommentFeature.TYPE, row.id(), author(row), row.createdAt());
    }

    /**
     * 잠가 둔 댓글을 보류 때문에 계속 남겨야 하는지: 글이 영구 삭제돼 잠가 둔 댓글은 근거가 "기타"인 살아 있는 보류가 덮으면 남긴다. 작성자가 지운 댓글은 남기지 않는다(그런 보류는 본인의 삭제를 막지
     * 않는다. 영장·법령 근거의 보류는 걸 때 사본을 떠 두었다).
     */
    public boolean keepsLocked(CommentRow row) {
        return !row.deleteHeldByAuthor() && covers(row);
    }

    /**
     * 관리자가 그 댓글을 지우려 할 때의 답: 댓글에 직접 걸린 보류와, 쓴 회원에 걸려 쓴 날을 덮는 보류를 자동 삭제와 같은 정의로 본다.
     */
    public AdminPurgeCheck adminDeletionCheck(CommentRow row) {
        RetentionHoldOperations known = holds.get();
        return known == null
                ? AdminPurgeCheck.FREE
                : known.adminDeletionCheck(CommentFeature.TYPE, row.id(), author(row), row.createdAt());
    }

    /**
     * 관리자의 댓글 삭제를 확인한다. "기타" 보류가 덮으면 까닭이 없을 때 400이고 까닭은 감사 로그에 남는다. 영장·법원 명령, 법령상 보존 의무의 보류는 막지 않는다(사본이 있다).
     */
    public void confirmAdminDeletion(CommentRow row, @Nullable String reason) {
        RetentionHoldOperations known = holds.get();
        if (known != null) {
            known.confirmAdminDeletion(CommentFeature.TYPE, row.id(), author(row), row.createdAt(), reason);
        }
    }

    /** 살아 있는 보류가 하나라도 있는지. 목록이 댓글마다 묻기 전에 본다. */
    public boolean anyActive() {
        RetentionHoldOperations known = holds.get();
        return known != null && known.count(false) > 0;
    }

    private @Nullable Long author(CommentRow row) {
        return members.get()
                .memberOf(row.id())
                .orElse(null);
    }
}
