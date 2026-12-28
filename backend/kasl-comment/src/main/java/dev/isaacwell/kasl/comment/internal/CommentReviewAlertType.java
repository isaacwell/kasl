package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.review.ReviewAlertType;
import org.jspecify.annotations.Nullable;

/**
 * 댓글 모듈의 점검 알림 종류. 메일은 보내지 않는다.
 */
public enum CommentReviewAlertType implements ReviewAlertType {

    /** 승인을 기다리는 댓글이 있다(건수, 가장 오래된 시각). */
    PENDING("comment-pending", CommentFeature.MENU);

    private final String code;

    private final String menu;

    CommentReviewAlertType(String code, String menu) {
        this.code = code;
        this.menu = menu;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.comment.review." + code;
    }

    @Override
    public String link() {
        return menu;
    }

    /** 그 메뉴의 담당자도 본다(승인·설정할 사람이 담당자다). */
    @Override
    public @Nullable String menu() {
        return menu;
    }
}
