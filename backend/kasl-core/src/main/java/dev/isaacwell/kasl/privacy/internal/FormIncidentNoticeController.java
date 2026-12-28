package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.internal.FormIncidentChannel.FormChoice;
import dev.isaacwell.kasl.privacy.internal.FormIncidentChannel.FormNoticePreview;
import dev.isaacwell.kasl.privacy.internal.FormIncidentChannel.FormNoticeRequest;
import dev.isaacwell.kasl.privacy.internal.FormIncidentChannel.FormNoticeTargetRequest;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 폼 제출자에게 보내는 유출 통지 API. 최고관리자 전용이고 재인증이 필요하다. 폼과 이메일 항목, 제출 기간·상태로 대상을 고르고, 미리 본 뒤 보낸다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class FormIncidentNoticeController {

    private static final String BASE = PrivacyIncidentController.BASE;

    private final Supplier<@Nullable FormIncidentChannel> channel;

    /**
     * @param channel
     *            폼 메일 경로
     */
    public FormIncidentNoticeController(Supplier<@Nullable FormIncidentChannel> channel) {
        this.channel = channel;
    }

    private FormIncidentChannel channel() {
        FormIncidentChannel found = channel.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 고를 수 있는 폼과 이메일 항목. */
    @GetMapping(BASE + "/channels/" + FormIncidentChannel.KEY + "/forms")
    List<FormChoice> forms() {
        return channel().choices(KaslLocales.ADMIN_LOCALE);
    }

    /** 대상 수를 미리 본다(메일 주소는 내놓지 않는다). */
    @PostMapping(BASE + "/{id}/" + FormIncidentChannel.PATH + "/preview")
    FormNoticePreview preview(@PathVariable long id, @Valid @RequestBody FormNoticeTargetRequest body) {
        return channel().preview(id, body);
    }

    /** 보낸다. 통지 하나가 사고에 더해진다. */
    @PostMapping(BASE + "/{id}/" + FormIncidentChannel.PATH)
    PrivacyIncident send(@PathVariable long id, @Valid @RequestBody FormNoticeRequest body) {
        return channel().send(id, body);
    }
}
