package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.audit.AuditCheckFollowUp;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 감사 기록의 확인 결과·사유 확인(소명)과 근무 시간 외 판정의 휴무일을 화면에 내는 모양.
 */
@ModuleApi
public final class AuditCheckViews {

    private AuditCheckViews() {
    }

    /**
     * 확인 이력 한 줄.
     *
     * @param id
     *            줄의 id
     * @param recordedAt
     *            적은 시각
     * @param auditLogId
     *            감사 기록의 id
     * @param kind
     *            종류(확인 결과, 소명 요청, 소명)
     * @param verdict
     *            판단. 확인 결과만 있다
     * @param note
     *            확인한 내용, 요청 내용, 소명
     * @param followUps
     *            후속 조치. 확인 결과만 있다
     * @param followUpOther
     *            "기타" 후속 조치의 내용
     * @param requestId
     *            소명이 답한 요청의 id
     * @param subjectAdminId
     *            소명을 요청받은 관리자의 id(요청만)
     * @param subjectAdminName
     *            소명을 요청받은 관리자의 그때 표시 이름(요청만)
     * @param recordedById
     *            적은 관리자의 id
     * @param recordedByName
     *            적은 관리자의 그때 표시 이름
     * @param recordedByRole
     *            적은 관리자의 그때 역할
     * @param answeredAt
     *            요청에 소명이 적힌 시각. 요청이 아니거나 아직 답이 없으면 {@code null}
     */
    public record AuditCheckEntry(long id, Instant recordedAt, long auditLogId, AuditCheckKind kind,
            @Nullable AuditCheckVerdict verdict, String note, List<AuditCheckFollowUp> followUps,
            @Nullable String followUpOther, @Nullable Long requestId, @Nullable Long subjectAdminId,
            @Nullable String subjectAdminName, long recordedById, String recordedByName, String recordedByRole,
            @Nullable Instant answeredAt) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public AuditCheckEntry {
            followUps = List.copyOf(followUps);
        }
    }

    /**
     * 감사 기록 하나의 확인 이력과 소명을 요청할 수 있는지.
     *
     * @param auditLogId
     *            감사 기록의 id
     * @param entries
     *            이력(적은 순서)
     * @param explanationTarget
     *            소명을 요청할 관리자(그 기록의 행위자). 요청할 수 없으면 {@code null}
     * @param explanationUnavailable
     *            요청할 수 없는 까닭: {@code not-admin}(관리자가 한 일이 아님), {@code self}(내가 한 일), {@code self-alone}(내가 한 일이고 확인할 다른
     *            최고관리자도 없음), {@code account-missing}(계정이 없음), {@code account-inactive}(중지 등으로 로그인할 수 없는 계정). 요청할 수 있으면
     *            {@code null}
     */
    public record AuditCheckHistory(long auditLogId, List<AuditCheckEntry> entries,
            @Nullable ExplanationTarget explanationTarget, @Nullable String explanationUnavailable) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public AuditCheckHistory {
            entries = List.copyOf(entries);
        }
    }

    /**
     * 소명을 요청할 관리자.
     *
     * @param adminId
     *            계정 id
     * @param displayName
     *            지금 표시 이름
     */
    public record ExplanationTarget(long adminId, String displayName) {
    }

    /**
     * 저장소가 읽은 요청 한 건(화면의 이름을 붙이기 전).
     *
     * @param requestId
     *            요청의 id
     * @param requestedAt
     *            요청한 시각
     * @param requestedByName
     *            요청한 관리자의 그때 표시 이름
     * @param request
     *            요청 내용
     * @param auditLogId
     *            감사 기록의 id
     * @param occurredAt
     *            감사 기록의 시각. 파기됐으면 {@code null}
     * @param action
     *            작업 종류 코드
     * @param targetType
     *            대상 종류
     * @param targetId
     *            대상 id
     * @param targetLabel
     *            기록 시점의 대상 이름
     * @param answeredAt
     *            소명을 적은 시각. 아직이면 {@code null}
     * @param explanation
     *            적은 소명
     */
    public record ExplanationRequestRow(long requestId, Instant requestedAt, String requestedByName, String request,
            long auditLogId, @Nullable Instant occurredAt, @Nullable String action, @Nullable String targetType,
            @Nullable String targetId, @Nullable String targetLabel, @Nullable Instant answeredAt,
            @Nullable String explanation) {
    }

    /**
     * 요청받은 관리자가 보는 소명 요청 한 건. 감사 기록의 접속지와 정보주체는 싣지 않는다(본인이 한 일의 시각·작업·대상만).
     *
     * @param requestId
     *            요청의 id
     * @param requestedAt
     *            요청한 시각
     * @param requestedByName
     *            요청한 관리자의 그때 표시 이름
     * @param request
     *            요청 내용
     * @param auditLogId
     *            감사 기록의 id
     * @param occurredAt
     *            감사 기록의 시각. 파기됐으면 {@code null}
     * @param actionLabel
     *            작업의 이름
     * @param targetName
     *            대상("공지 3번" 등). 없으면 {@code null}
     * @param answeredAt
     *            소명을 적은 시각. 아직이면 {@code null}
     * @param explanation
     *            적은 소명
     */
    public record ExplanationRequestView(long requestId, Instant requestedAt, String requestedByName, String request,
            long auditLogId, @Nullable Instant occurredAt, @Nullable String actionLabel, @Nullable String targetName,
            @Nullable Instant answeredAt, @Nullable String explanation) {
    }

    /**
     * 점검 기록 내보내기의 한 줄.
     *
     * @param recordedAt
     *            적은 시각
     * @param auditLogId
     *            감사 기록의 번호
     * @param kind
     *            종류
     * @param verdict
     *            판단
     * @param note
     *            내용
     * @param followUps
     *            후속 조치
     * @param followUpOther
     *            "기타"의 내용
     * @param subjectAdminName
     *            소명을 요청받은 관리자
     * @param recordedByName
     *            적은 관리자
     * @param recordedByRole
     *            적은 관리자의 역할
     * @param occurredAt
     *            감사 기록의 시각
     * @param action
     *            작업 종류 코드
     * @param actorType
     *            행위자 종류
     * @param actorId
     *            행위자 id
     * @param actorDisplayName
     *            행위자가 관리자면 지금 표시 이름
     */
    public record AuditCheckExportRow(Instant recordedAt, long auditLogId, AuditCheckKind kind,
            @Nullable AuditCheckVerdict verdict, String note, List<AuditCheckFollowUp> followUps,
            @Nullable String followUpOther, @Nullable String subjectAdminName, String recordedByName,
            String recordedByRole, @Nullable Instant occurredAt, @Nullable String action, @Nullable String actorType,
            @Nullable Long actorId, @Nullable String actorDisplayName) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public AuditCheckExportRow {
            followUps = List.copyOf(followUps);
        }
    }

    /**
     * 근무 시간 외 판정에 쓰는 휴일 목록.
     *
     * @param holidayOffHours
     *            공휴일을 근무 시간 외로 보는지(설정 {@code kasl.review.anomaly.holiday-off-hours})
     * @param today
     *            오늘(한국 시간). 이 날 전의 휴일은 더한 그날에만 지울 수 있다
     * @param rulesLastYear
     *            KASL이 공휴일을 계산할 수 있는 마지막 해(음력 날짜 표의 끝). 그 뒤는 KASL 업데이트로 더한다
     * @param holidays
     *            휴일(날짜순): KASL이 규칙으로 넣은 공휴일과 최고관리자가 더한 날
     * @param yearCheck
     *            해마다의 공휴일 확인(12월 1일~다음 해 1월 31일). 그 밖의 때는 {@code null}
     */
    public record HolidayList(boolean holidayOffHours, LocalDate today, int rulesLastYear, List<HolidayView> holidays,
            @Nullable HolidayYearCheck yearCheck) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public HolidayList {
            holidays = List.copyOf(holidays);
        }
    }

    /**
     * 휴일 하나.
     *
     * @param id
     *            id
     * @param date
     *            날짜
     * @param name
     *            이름(KASL이 넣은 날은 "대체공휴일(설날)"처럼 규정의 이름)
     * @param kind
     *            종류
     * @param source
     *            넣은 곳
     * @param createdAt
     *            넣은 시각
     * @param createdByName
     *            더한 관리자의 그때 표시 이름. KASL이 넣은 날이면 {@code null}
     * @param removable
     *            지울 수 있는지: 최고관리자가 더한 날만 지울 수 있다. 오늘 전의 날은 더한 그날에만 지울 수 있다
     */
    public record HolidayView(long id, LocalDate date, String name, HolidayKind kind, HolidaySource source,
            Instant createdAt, @Nullable String createdByName, boolean removable) {
    }

    /**
     * 해마다의 공휴일 확인. 선거일과 임시공휴일은 규칙으로 만들 수 없으므로 해마다 한 번 확인해 더한다.
     *
     * @param year
     *            확인할 해
     * @param checkedAt
     *            확인한 시각. 아직이면 {@code null}
     * @param checkedByName
     *            확인한 관리자의 그때 표시 이름. 아직이면 {@code null}
     */
    public record HolidayYearCheck(int year, @Nullable Instant checkedAt, @Nullable String checkedByName) {
    }
}
