package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.retention.internal.RestoredHoldGraceRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 백업에서 복원한 뒤, 법적 보류를 묻는 자동 삭제를 잠시 멈추는 기간 ({@code kasl.retention_hold_grace}).
 *
 * <p>
 * 백업 뒤에 등록하거나 연장한 보류(최고관리자의 법적 보류, 기관 요청 기록의 분쟁·소송 보류)는 복원으로 사라지고 다시 적용 기록에도 없다. 그대로 두면 앱이 다시 열린 뒤 처음 도는 작업이 보류하던 자료를
 * 되돌릴 수 없게 지운다. 어느 자료에 보류가 있었는지는 알 수 없으므로 기간이 지나 지우는 것을 모두 멈추고, 관리자에게 보류를 다시 등록하게 한다.
 *
 * <p>
 * <b>길이</b>: 앱이 다시 열린 날과 그 뒤 {@link #DAYS}일이다. 보유 기간이 지난 개인정보는 지체 없이 파기해야 하고(개인정보 보호법 제21조 ①), 그 기준은 정당한 사유가 없으면 5일
 * 안이다(표준 개인정보 보호지침 제10조 ①). 사라진 보류를 확인하는 것은 정당한 사유이지만 그 사유로도 5일을 다 쓰지 않는다. 사흘이면 금요일이나 토요일에 다시 열어도 다음 근무일이 들어간다.
 *
 * <p>
 * 멈추는 것은 기간이 지나 저절로 지우는 것뿐이다. 본인이 요구한 삭제, 관리자가 직접 하는 삭제, 신고 처리의 삭제, 다시 적용 기록의 삭제는 이 기간을 보지 않는다.
 *
 * <p>
 * 사이트의 기능은 이 클래스를 쓰지 않는다: {@link RetentionHolds#autoDelete}가 대신 묻는다.
 */
@ModuleApi
public class RestoredHoldGrace {

    /** 앱이 다시 열린 날 뒤로 더 기다리는 날수. 다시 열린 날을 더해도 5일을 넘지 않는다. */
    public static final int DAYS = 3;

    private final RestoredHoldGraceRepository repository;

    private final Clock clock;

    /**
     * @param repository
     *            표시의 저장소
     * @param clock
     *            현재 시각의 출처
     */
    public RestoredHoldGrace(RestoredHoldGraceRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * 복원 뒤: 자동 삭제를 멈춘다. 날은 앱이 다시 열린 뒤 처음 도는 자동 삭제 작업이 세기 시작한다({@link #pausesPurge()}): 복원하고 며칠 뒤에 앱을 열 수도 있다.
     */
    void startAfterRestore() {
        repository.restart();
    }

    /** 마무리 작업: 자동 삭제를 멈춰, 사라진 보류를 관리자가 다시 등록할 시간을 둔다. */
    public ReplayFinisher replayFinisher() {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "retention-holds";
            }

            @Override
            public void finish(ReplayReport report) {
                startAfterRestore();
            }
        };
    }

    /**
     * 지금 자동 삭제를 멈춰야 하는지. 지우는 작업이 지우기 전에 묻는다. 어느 작업이 먼저 물어도 같은 날부터 센다. 복원한 뒤 처음 물으면 그날을 다시 열린 날로 적고, 기간이 끝났으면 표시를 지운다.
     */
    public boolean pausesPurge() {
        LocalDate today = KstTime.today(clock);
        repository.markReopened(today);
        repository.deleteBefore(today.minusDays(DAYS));
        return until() != null;
    }

    /**
     * 보류를 다시 등록할 수 있는 마지막 날(한국 날짜). 이날이 지나면 다음 작업이 지운다. 멈추지 않았으면 {@code null}. 읽기만 한다.
     */
    public @Nullable LocalDate until() {
        LocalDate today = KstTime.today(clock);
        LocalDate reopenedOn = repository.reopenedOn(today);
        if (reopenedOn == null) {
            return null;
        }
        LocalDate until = reopenedOn.plusDays(DAYS);
        return until.isBefore(today) ? null : until;
    }

    /** 그 마지막 날이 끝나는 시각. 이때까지 보관 기간이 지나는 기록이 다시 확인할 대상이다. */
    public static Instant endOf(LocalDate until) {
        return until.plusDays(1)
                .atStartOfDay(KstTime.ZONE)
                .toInstant();
    }
}
