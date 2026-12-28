package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.exposure.ExposureSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 댓글을 밤마다의 개인정보 노출 점검에 내준다 (종류 {@value CommentFeature#TYPE}). 공개·승인 대기 댓글의 본문을 보고, [숨김]은 댓글 숨김(사유: 개인정보 노출)이다. [숨김 해제]는
 * 숨기기 전의 상태(승인 대기면 승인 대기)로 돌린다.
 */
public class CommentExposureSource implements ExposureSource {

    private final CommentRepository repository;

    private final CommentAdmin admin;

    /**
     * @param repository
     *            댓글 테이블
     * @param admin
     *            숨김과 되돌림
     */
    public CommentExposureSource(CommentRepository repository, CommentAdmin admin) {
        this.repository = repository;
        this.admin = admin;
    }

    @Override
    public String type() {
        return CommentFeature.TYPE;
    }

    @Override
    public String nameKey() {
        return "kasl.type.comment";
    }

    @Override
    public List<Item> scan(long afterId, int limit) {
        List<Item> items = new ArrayList<>();
        for (Map.Entry<Long, String> row : repository.exposureBodies(afterId, limit)) {
            items.add(new Item(row.getKey(), null, Map.of("body", row.getValue())));
        }
        return items;
    }

    @Override
    public String hide(long id) {
        return admin.hideForExposure(id);
    }

    @Override
    public void unhide(long id, @Nullable String before) {
        admin.unhideForExposure(id, before);
    }

    /** 지운 댓글과 없는 댓글은 없어진 것, 숨긴 댓글은 가려진 것, 그 밖(공개, 승인 대기)은 보이는 것이다. */
    @Override
    public TargetState state(long id) {
        return repository.find(id)
                .map(row -> switch (row.status()) {
                    case "DELETED" -> TargetState.GONE;
                    case "HIDDEN" -> TargetState.HIDDEN;
                    default -> TargetState.VISIBLE;
                })
                .orElse(TargetState.GONE);
    }

    @Override
    public ExposureDeletion deletion() {
        return ExposureDeletion.onScreen(id -> "/comments/" + id);
    }

    /** 댓글 관리 화면은 숨김·삭제만 하고 다른 사람의 댓글을 고치지 않는다. */
    @Override
    public boolean adminEditable() {
        return false;
    }
}
