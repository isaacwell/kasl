package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.internal.ReportObjectionAdmin.ReportObjectionSettingsRequest;
import dev.isaacwell.kasl.moderation.internal.ReportObjectionAdmin.ReportObjectionSettingsView;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 게시자의 의견을 받는 방법의 관리 API. 최고관리자 전용이다. 방법과 날수를 함께 검사해야 해서 범용 설정 API로는 볼 수만 있다.
 */
@RestController
@SuperAdminOnly
public class ReportObjectionSettingsController {

    /** 관리 API의 주소. */
    public static final String PATH = "/api/admin/report-objection-settings";

    private final ReportObjectionAdmin admin;

    /**
     * @param admin
     *            의견을 받는 방법의 폼
     */
    public ReportObjectionSettingsController(ReportObjectionAdmin admin) {
        this.admin = admin;
    }

    /** 지금 값. */
    @GetMapping(PATH)
    ReportObjectionSettingsView get() {
        return admin.view();
    }

    /** 값을 변경한다. 화면이 읽은 뒤 다른 사람이 먼저 변경했으면 409다. */
    @PutMapping(PATH)
    ReportObjectionSettingsView update(@Valid @RequestBody ReportObjectionSettingsRequest request) {
        return admin.update(request);
    }
}
