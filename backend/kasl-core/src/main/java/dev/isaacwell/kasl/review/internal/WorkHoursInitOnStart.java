package dev.isaacwell.kasl.review.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

/**
 * 앱이 뜬 뒤 기관 근무 시간의 처음 값을 한 번 넣는다. 설정 파일({@code kasl.review.anomaly.*})의 근무 시간은 이때의 처음 값으로만 쓰고, 그 뒤 바꾸는 것은 최고관리자의 화면이다.
 * 이미 기준이 있으면 아무것도 하지 않는다. 실패해도 앱은 뜨고 판정은 설정 파일의 값으로 한다(다음 시작이나 첫 변경 때 다시 넣는다).
 */
public class WorkHoursInitOnStart implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(WorkHoursInitOnStart.class);

    private final WorkHours workHours;

    /**
     * @param workHours
     *            기관 근무 시간
     */
    public WorkHoursInitOnStart(WorkHours workHours) {
        this.workHours = workHours;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        try {
            workHours.ensureInitial();
        } catch (RuntimeException e) {
            log.warn("앱 시작 때 기관 근무 시간의 처음 값을 넣지 못했습니다. 첫 변경 때 다시 넣습니다", e);
        }
    }
}
