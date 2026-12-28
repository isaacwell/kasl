package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.CommentableView;
import dev.isaacwell.kasl.comment.internal.CommentRepository.CommentRow;
import dev.isaacwell.kasl.privacy.WithdrawnContent;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 탈퇴한 회원이 남긴 댓글을 정보주체 요구로 지운다. 회원 모듈이 있을 때만 등록한다.
 *
 * <p>
 * 탈퇴한 회원의 댓글은 {@code author_kind = MEMBER}인데 작성자 연결({@code kasl.comment_member_author})이 없는 댓글이다. 지우는 일은 관리자 삭제와 같은 자동
 * 삭제 보류 확인을 거친 뒤, 작성자 쪽의 삭제처럼 처리 중인 신고가 있으면 내용을 잠가 둔다. 다시 적용 기록은 {@code by: privacy}로 남는다.
 */
public class CommentWithdrawnContent implements WithdrawnContent {

    private static final Pattern ANCHOR = Pattern.compile("#comment-(\\d{1,18})$");

    private static final int TITLE_LENGTH = 80;

    private final CommentRepository repository;

    private final CommentSettings settings;

    private final Supplier<CommentMemberLinks> members;

    private final Comments comments;

    private final CommentRetention retention;

    /**
     * @param repository
     *            댓글 테이블
     * @param settings
     *            댓글을 받는 글의 종류
     * @param members
     *            회원 작성자 연결
     * @param comments
     *            댓글의 삭제
     * @param retention
     *            자동 삭제 보류
     */
    public CommentWithdrawnContent(CommentRepository repository, CommentSettings settings,
            Supplier<CommentMemberLinks> members, Comments comments, CommentRetention retention) {
        this.repository = repository;
        this.settings = settings;
        this.members = members;
        this.comments = comments;
        this.retention = retention;
    }

    @Override
    public String type() {
        return CommentFeature.TYPE;
    }

    @Override
    public String labelKey() {
        return "kasl.comment.retention-type";
    }

    @Override
    public Optional<Item> find(long id) {
        return withdrawn(id).map(row -> {
            Optional<CommentTarget> target = settings.target(row.ownerType());
            String path = target.flatMap(found -> found.lookup(row.ownerId()))
                    .map(CommentableView::publicPath)
                    .map(owner -> owner + "#comment-" + row.id())
                    .orElse(null);
            boolean erased = row.status()
                    .equals("DELETED") || row.detached();
            return new Item(row.id(), erased ? "" : excerpt(row.body()), path, row.createdAt(), target.map(
                    CommentTarget::menu)
                    .orElse(null), erased);
        });
    }

    @Override
    public Optional<Long> idFromPath(String path) {
        Matcher matcher = ANCHOR.matcher(path);
        return matcher.find() ? Optional.of(Long.parseLong(matcher.group(1))) : Optional.empty();
    }

    @Override
    public AdminPurgeCheck eraseCheck(long id) {
        return repository.find(id)
                .map(retention::adminDeletionCheck)
                .orElse(AdminPurgeCheck.FREE);
    }

    @Override
    public Erasure erase(long id, @Nullable String holdReason) {
        CommentRow row = withdrawn(id).orElseThrow(() -> new IllegalStateException("탈퇴한 회원의 댓글이 아닙니다: " + id));
        if (row.status()
                .equals("DELETED")) {
            return Erasure.ERASED;
        }
        // 자동 삭제 보류가 덮는 댓글: 근거가 "기타"면 까닭을 받는다. 법적 근거면 걸 때 뜬 사본이 있어 막지 않는다. 관리자 삭제의 규칙이다
        retention.confirmAdminDeletion(row, holdReason);
        return comments.softDelete(id, "privacy") ? Erasure.HELD : Erasure.ERASED;
    }

    private Optional<CommentRow> withdrawn(long id) {
        return repository.find(id)
                .filter(row -> row.authorKind()
                        .equals("MEMBER"))
                .filter(row -> members.get()
                        .memberOf(row.id())
                        .isEmpty());
    }

    private static String excerpt(@Nullable String body) {
        if (body == null) {
            return "";
        }
        String flat = body.strip()
                .replaceAll("\\s+", " ");
        return flat.length() <= TITLE_LENGTH ? flat : flat.substring(0, TITLE_LENGTH) + "…";
    }
}
