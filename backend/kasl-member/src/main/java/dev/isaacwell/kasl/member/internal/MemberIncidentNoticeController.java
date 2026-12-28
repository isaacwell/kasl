package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.internal.MemberIncidentChannel.MemberNoticePreview;
import dev.isaacwell.kasl.member.internal.MemberIncidentChannel.MemberNoticeRequest;
import dev.isaacwell.kasl.member.internal.MemberIncidentChannel.MemberNoticeTargetRequest;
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
 * 회원에게 보내는 유출 통지 API ({@code /api/admin/privacy-incidents/{id}/member-notices}). 최고관리자 전용이고 재인증이 필요하다. 응답에는 회원의 개인정보가
 * 없고 건수와 문안만 있다. 메일 발송이 없는 구성이면 경로가 없어 404다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class MemberIncidentNoticeController {

    private static final String BASE = "/api/admin/privacy-incidents/{id}/" + MemberIncidentChannel.PATH;

    private final Supplier<@Nullable MemberIncidentChannel> channel;

    /**
     * @param channel
     *            회원 메일 경로. 메일 발송이 없는 구성이면 {@code null}을 준다
     */
    public MemberIncidentNoticeController(Supplier<@Nullable MemberIncidentChannel> channel) {
        this.channel = channel;
    }

    private MemberIncidentChannel channel() {
        MemberIncidentChannel found = channel.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 대상 수를 미리 본다(메일 주소는 내놓지 않는다). */
    @PostMapping(BASE + "/preview")
    MemberNoticePreview preview(@PathVariable long id, @Valid @RequestBody MemberNoticeTargetRequest body) {
        return channel().preview(id, body);
    }

    /** 보낸다. 통지 하나가 사고에 더해진다. */
    @PostMapping(BASE)
    PrivacyIncident send(@PathVariable long id, @Valid @RequestBody MemberNoticeRequest body) {
        return channel().send(id, body);
    }
}
