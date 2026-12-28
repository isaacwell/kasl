package dev.isaacwell.kasl.maintenance.internal;

import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 시스템 점검 예정 안내의 공개 API. 안내 기간이면 시작·끝 예정 시각과 내용을, 아니면 {@code notice: null}을 낸다. 모든 공개 페이지의 첫 HTML에 같은 응답이 실려
 * ({@link MaintenanceNoticeLayoutData}) 화면이 뜰 때는 이 API를 부르지 않는다. 안내가 실려 간 화면만 열어 둔 동안 5분마다 다시 묻는다(일정의 변경과 취소를 반영한다).
 * 관리자 화면은 언어 없이 이 주소를 부른다.
 */
@RestController
public class MaintenanceNoticeController {

    /** 공개 API의 주소. */
    public static final String PATH = "/api/public/maintenance-notice";

    private final MaintenanceSchedules schedules;

    /**
     * @param schedules
     *            점검 일정
     */
    public MaintenanceNoticeController(MaintenanceSchedules schedules) {
        this.schedules = schedules;
    }

    /**
     * 지금 보일 시스템 점검 예정 안내.
     *
     * @param locale
     *            보는 화면의 언어(쿼리 {@code locale}, 없으면 기본 언어). 내용은 이 언어로 적은 것만 나온다
     */
    @GetMapping(PATH)
    public MaintenanceNoticeView maintenanceNotice(Locale locale) {
        return new MaintenanceNoticeView(schedules.notice(locale)
                .orElse(null));
    }
}
