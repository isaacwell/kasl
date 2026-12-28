package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.internal.CommentIncidentChannel.CommentNoticePreview;
import dev.isaacwell.kasl.comment.internal.CommentIncidentChannel.CommentNoticeRequest;
import dev.isaacwell.kasl.comment.internal.CommentIncidentChannel.CommentNoticeTargetRequest;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 비회원 댓글 작성자에게 보내는 유출 통지 API ({@code /api/admin/privacy-incidents/{id}/comment-notices}). 최고관리자 전용이고 재인증이 필요하다. 응답에는
 * 주소가 없고 건수만 있다. 유출 사고 영역이 없는 구성이면 404다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class CommentIncidentNoticeController {

    private static final String BASE = "/api/admin/privacy-incidents/{id}/" + CommentIncidentChannel.PATH;

    private final Supplier<@Nullable CommentIncidentChannel> channel;

    /**
     * @param channel
     *            비회원 댓글 메일 경로. 없는 구성이면 {@code null}을 준다
     */
    public CommentIncidentNoticeController(Supplier<@Nullable CommentIncidentChannel> channel) {
        this.channel = channel;
    }

    private CommentIncidentChannel channel() {
        CommentIncidentChannel found = channel.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 대상 수를 미리 본다(메일 주소는 내놓지 않는다). */
    @PostMapping(BASE + "/preview")
    CommentNoticePreview preview(@PathVariable long id, @Valid @RequestBody CommentNoticeTargetRequest body) {
        return channel().preview(id, body);
    }

    /** 보낸다. 통지 하나가 사고에 더해진다. */
    @PostMapping(BASE)
    PrivacyIncident send(@PathVariable long id, @Valid @RequestBody CommentNoticeRequest body) {
        return channel().send(id, body);
    }
}
