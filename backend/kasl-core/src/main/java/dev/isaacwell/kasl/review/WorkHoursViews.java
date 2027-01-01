package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 근무 시간 외 판정에 쓰는 근무 시간과 계정별 제외의 응답 모양.
 */
@ModuleApi
public final class WorkHoursViews {

    private WorkHoursViews() {
    }

    /**
     * 근무하는 요일 하나의 근무 시간(한국 시간).
     *
     * @param day
     *            요일
     * @param start
     *            시작({@code HH:mm})
     * @param end
     *            끝({@code HH:mm}, 자정이면 {@code 24:00})
     */
    public record WorkDayView(DayOfWeek day, String start, String end) {
    }

    /**
     * 근무 시간 기준 하나.
     *
     * @param id
     *            id
     * @param effectiveFrom
     *            적용 시작. 처음 값(설정 파일)은 1970-01-01이다
     * @param enabled
     *            근무 시간 외 판정을 하는지(거짓이면 모든 계정의 판정을 끈 기준)
     * @param reason
     *            끈 사유. 켠 기준이면 {@code null}
     * @param holidaysOff
     *            휴일 표의 날을 종일 근무 시간 외로 보는지
     * @param days
     *            근무하는 요일(월요일부터). 없는 요일은 쉬는 요일이다
     * @param source
     *            넣은 곳
     * @param createdAt
     *            넣은 시각
     * @param createdByName
     *            넣은 최고관리자의 그때 표시 이름. 처음 값이면 {@code null}
     * @param current
     *            지금 적용 중인 기준인지
     * @param removable
     *            지울 수 있는지(아직 적용되지 않은 기준만)
     */
    public record WorkHoursVersion(long id, Instant effectiveFrom, boolean enabled, @Nullable String reason,
            boolean holidaysOff, List<WorkDayView> days, WorkHoursSource source, Instant createdAt,
            @Nullable String createdByName, boolean current, boolean removable) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public WorkHoursVersion {
            days = List.copyOf(days);
        }
    }

    /**
     * 근무 시간 외 판정에서 뺀 계정 하나의 기간.
     *
     * @param id
     *            id
     * @param adminId
     *            관리자 계정 id
     * @param adminName
     *            뺄 때의 표시 이름
     * @param reason
     *            사유
     * @param startedAt
     *            뺀 때
     * @param startedByName
     *            뺀 최고관리자의 그때 표시 이름
     * @param endedAt
     *            다시 판정하기 시작한 때. 아직 빼고 있으면 {@code null}
     * @param endedByName
     *            다시 판정하게 한 최고관리자의 그때 표시 이름
     */
    public record ExemptionView(long id, long adminId, String adminName, String reason, Instant startedAt,
            String startedByName, @Nullable Instant endedAt, @Nullable String endedByName) {
    }

    /**
     * 판정에서 뺄 수 있는 계정(이미 뺀 계정은 없다).
     *
     * @param id
     *            관리자 계정 id
     * @param displayName
     *            표시 이름
     * @param roleName
     *            역할 이름
     */
    public record ExemptionCandidate(long id, String displayName, String roleName) {
    }

    /**
     * 근무 시간 화면의 자료.
     *
     * @param today
     *            오늘(한국 시간). 적용 시작일은 이날부터 고를 수 있다
     * @param lastEffectiveOn
     *            적용 시작일로 고를 수 있는 마지막 날
     * @param current
     *            지금 적용 중인 기준
     * @param versions
     *            모든 기준(적용 시작이 늦은 것부터): 앞으로 적용될 기준, 지금 기준, 지난 기준
     * @param exemptions
     *            판정에서 뺀 계정(지금 빼고 있는 것 먼저, 그다음 뺀 때가 늦은 것부터)
     * @param candidates
     *            판정에서 뺄 수 있는 계정
     */
    public record WorkHoursPage(LocalDate today, LocalDate lastEffectiveOn, WorkHoursVersion current,
            List<WorkHoursVersion> versions, List<ExemptionView> exemptions, List<ExemptionCandidate> candidates) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public WorkHoursPage {
            versions = List.copyOf(versions);
            exemptions = List.copyOf(exemptions);
            candidates = List.copyOf(candidates);
        }
    }

    /**
     * 접속기록 점검 화면에 보이는 근무 시간 외 기준의 요약.
     *
     * @param enabled
     *            지금 모든 계정의 근무 시간 외 판정을 하는지
     * @param reason
     *            지금 끈 사유. 켜 있으면 {@code null}
     * @param holidaysOff
     *            지금 기준이 휴일 표의 날을 근무 시간 외로 보는지
     * @param days
     *            지금 기준의 근무하는 요일
     * @param disabledInPeriod
     *            점검 기간에 모든 계정의 판정을 끈 때가 있었는지
     * @param changedInPeriod
     *            점검 기간 안에 기준이 바뀌었는지(바뀌기 전의 기록은 그때의 기준으로 판정한다)
     * @param exemptedAccounts
     *            점검 기간에 판정에서 뺀 때가 있는 계정의 수
     */
    public record WorkHoursStatus(boolean enabled, @Nullable String reason, boolean holidaysOff,
            List<WorkDayView> days, boolean disabledInPeriod, boolean changedInPeriod, int exemptedAccounts) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public WorkHoursStatus {
            days = List.copyOf(days);
        }
    }
}
