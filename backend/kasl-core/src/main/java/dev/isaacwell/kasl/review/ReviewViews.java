package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.access.BlockedAccess;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.mail.MailBatchResult;
import dev.isaacwell.kasl.status.HostJobProblem;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.privacy.DataSubjects;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 정기 점검의 응답 타입 모음.
 */
@ModuleApi
public final class ReviewViews {

    private ReviewViews() {
    }

    // ---- 점검 알림과 대시보드 ----

    /**
     * 점검 알림 하나.
     *
     * @param kind
     *            종류의 고정된 이름({@link ReviewAlertType#code()})
     * @param label
     *            종류의 표시 이름
     * @param reason
     *            사유의 고정된 이름
     * @param message
     *            알림의 글
     * @param count
     *            건수. 세는 것이 없으면 {@code null}
     * @param dueOn
     *            기한이나 기준 날짜(한국 시간). 없으면 {@code null}
     * @param link
     *            바로 갈 화면을 가리키는 키. 갈 화면이 없으면 {@code null}
     * @param menu
     *            알림을 볼 메뉴 담당자의 메뉴 키({@link ReviewAlert#effectiveMenu()}). {@code link}가 {@code menu-list}이면 화면은 이 메뉴의
     *            화면으로 잇는다. 없으면 {@code null}
     */
    public record ReviewAlertView(String kind, String label, String reason, String message, @Nullable Integer count,
            @Nullable LocalDate dueOn, @Nullable String link, @Nullable String menu) {
    }

    /**
     * 예약 시각이 됐지만 공개하지 못한 글 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param typeLabel
     *            콘텐츠 종류의 표시 이름
     * @param menu
     *            그 글을 다루는 관리자 메뉴의 키
     * @param id
     *            글의 id. 화면은 {@code menu}와 이 값으로 그 글의 편집 화면 주소를 만든다(주소 자체는 화면의 라우트라 서버가 모른다)
     * @param title
     *            글의 제목. 그사이 글이 없어졌으면 {@code null}
     * @param failedAt
     *            처음 공개하지 못한 시각
     * @param imageCount
     *            설명이 필요한 이미지 수
     */
    public record BlockedScheduleView(String type, String typeLabel, String menu, long id, @Nullable String title,
            Instant failedAt, int imageCount) {
    }

    /**
     * 정의가 바뀌어 사본을 다시 만들어야 하는 이미지 슬롯 하나.
     *
     * @param slot
     *            슬롯 이름
     * @param changedAt
     *            바뀐 것을 처음 알아챈 시각
     */
    public record ImageSlotChange(String slot, Instant changedAt) {
    }

    /**
     * 운영자 정기 작업 하나의 지금 상태. 최고관리자 대시보드의 "운영자 정기 작업"이 그린다.
     *
     * @param job
     *            작업 이름({@code server-access-review}, {@code restore-drill})
     * @param label
     *            작업의 표시 이름
     * @param lastDoneAt
     *            마지막으로 적은 시각. 기록이 없거나 읽을 수 없으면 {@code null}
     * @param result
     *            마지막 결과({@code OK} 이상 없음, {@code FAILED} 문제 있음). 기록이 없거나 읽을 수 없으면 {@code null}
     * @param message
     *            운영자가 적은 설명. 없으면 {@code null}
     * @param dueBy
     *            다음 기한. 알 수 없으면 {@code null}
     * @param problem
     *            알릴 문제. 없으면 {@code null}
     * @param problemLabel
     *            문제의 표시 글. 없으면 {@code null}
     */
    public record OperatorTaskView(String job, String label, @Nullable Instant lastDoneAt,
            @Nullable HostJobState result, @Nullable String message, @Nullable Instant dueBy,
            @Nullable HostJobProblem problem, @Nullable String problemLabel) {
    }

    // ---- 접속기록 점검 ----

    /**
     * 이상 징후 종류 하나의 건수.
     *
     * @param kind
     *            종류
     * @param count
     *            건수(세는 단위는 {@link AccessAnomalyKind}에 있다)
     */
    public record AnomalyCount(AccessAnomalyKind kind, long count) {
    }

    /**
     * 파기 기록의 한 줄: 한국 날짜 하루에 한 자동 삭제 작업이 같은 근거로 지운 건수.
     *
     * @param day
     *            파기한 날(한국 날짜)
     * @param action
     *            감사 로그의 작업 종류
     * @param count
     *            지운 건수(감사 기록이 건수를 적었으면 그 값, 아니면 기록 하나에 1건)
     * @param basis
     *            감사 기록의 사유나 보관 기간. 없으면 {@code null}
     */
    public record DestructionEntry(LocalDate day, String action, long count, @Nullable String basis) {
    }

    /**
     * 이상 징후를 가른 기준값.
     *
     * @param workHours
     *            근무 시간 외 판정의 지금 기준과 점검 기간 안의 바뀜, 판정에서 뺀 계정 수
     * @param repeatedFailureCount
     *            같은 IP의 하루 인증 실패가 이 횟수 이상이면 반복 실패
     * @param bulkViewSubjects
     *            한 관리자가 하루에 열람한 정보주체가 이 수 이상이면 대량 조회
     */
    public record AnomalyThresholds(WorkHoursViews.WorkHoursStatus workHours, int repeatedFailureCount,
            int bulkViewSubjects) {
    }

    /**
     * 근무 시간 외 로그인 한 건.
     *
     * @param occurredAt
     *            로그인 시각
     * @param adminId
     *            계정 id
     * @param adminName
     *            기록 시점의 아이디
     * @param ip
     *            접속지
     */
    public record OffHoursLogin(Instant occurredAt, @Nullable Long adminId, @Nullable String adminName,
            @Nullable String ip) {
    }

    /**
     * 근무 시간 외의 개인정보 열람·내려받기 한 건.
     *
     * @param auditLogId
     *            감사 기록의 번호(감사 로그에서 확인 결과를 적는다)
     * @param occurredAt
     *            기록 시각
     * @param adminId
     *            계정 id
     * @param adminName
     *            기록 시점의 표시 이름
     * @param action
     *            작업 종류 코드(목록 열람, 상세 열람, 내려받기)
     * @param menu
     *            메뉴 키
     * @param subjects
     *            열람·내려받은 정보주체 수
     * @param ip
     *            접속지
     */
    public record OffHoursPersonalData(long auditLogId, Instant occurredAt, @Nullable Long adminId,
            @Nullable String adminName, String action, @Nullable String menu, int subjects, @Nullable String ip) {
    }

    /**
     * 반복 실패 한 묶음.
     *
     * @param date
     *            날짜(한국 시간)
     * @param ip
     *            접속지
     * @param failures
     *            그날 그 IP의 인증 실패 수
     */
    public record RepeatedFailure(LocalDate date, String ip, long failures) {
    }

    /**
     * 대량 조회 한 묶음.
     *
     * @param date
     *            날짜(한국 시간)
     * @param adminId
     *            계정 id
     * @param adminName
     *            기록 시점의 표시 이름
     * @param subjects
     *            그날 열람·내려받은 정보주체 수(같은 사람을 여러 번 보면 여러 번 센다)
     * @param requests
     *            열람 기록 수
     */
    public record BulkView(LocalDate date, long adminId, @Nullable String adminName, long subjects, long requests) {
    }

    /**
     * 처음 보는 IP에서의 로그인 한 건.
     *
     * @param firstSeenAt
     *            그 IP로 처음 로그인한 시각
     * @param adminId
     *            계정 id
     * @param adminName
     *            표시 이름
     * @param ip
     *            접속지(IPv6는 /64 대역)
     */
    public record NewIpLogin(Instant firstSeenAt, long adminId, String adminName, String ip) {
    }

    /**
     * IP 하나의 로그인 현황.
     *
     * @param ip
     *            접속지
     * @param domestic
     *            국내 IP인지. 국내 IP 목록이 없거나 공인 주소가 아니면 {@code null}
     * @param logins
     *            로그인 성공 수
     * @param failures
     *            인증 실패 수
     * @param accounts
     *            그 IP를 쓴 계정 수
     * @param lastSeenAt
     *            마지막 기록 시각
     */
    public record IpLoginStat(String ip, @Nullable Boolean domestic, long logins, long failures, long accounts,
            Instant lastSeenAt) {
    }

    /**
     * 패스키 이상 한 건(서명 횟수 되감김).
     *
     * @param occurredAt
     *            기록 시각
     * @param adminId
     *            계정 id
     * @param adminName
     *            기록 시점의 아이디
     */
    public record PasskeyAnomaly(Instant occurredAt, @Nullable Long adminId, @Nullable String adminName) {
    }

    /**
     * 개인정보 내려받기 한 건.
     *
     * @param occurredAt
     *            내려받은 시각
     * @param adminId
     *            계정 id
     * @param adminName
     *            기록 시점의 표시 이름
     * @param menu
     *            메뉴 키
     * @param reason
     *            내려받은 사유
     * @param subjects
     *            파일에 담긴 정보주체 수
     */
    public record PersonalDataExportRecord(Instant occurredAt, @Nullable Long adminId, @Nullable String adminName,
            @Nullable String menu, @Nullable String reason, int subjects) {
    }

    /**
     * 조치 건수.
     *
     * @param ipBlocks
     *            IP 차단 규칙 추가
     * @param roleChanges
     *            계정의 역할 변경
     * @param suspensions
     *            계정 중지
     */
    public record ReviewActionCounts(long ipBlocks, long roleChanges, long suspensions) {
    }

    /**
     * 접속기록 점검 화면의 자료. 목록은 최신 순이고 {@code listLimit}건까지만 담는다(건수는 전체를 센다).
     *
     * @param from
     *            점검 기간의 시작(포함)
     * @param to
     *            점검 기간의 끝(제외)
     * @param previousReviewedAt
     *            지난 점검 일시. 처음이면 {@code null}
     * @param anomalies
     *            이상 징후 종류별 건수(모든 종류, 정해진 순서)
     * @param thresholds
     *            이상 징후를 가른 기준값
     * @param unreviewedMonths
     *            끝난 달 가운데 아직 점검하지 않은 기록이 있는 달({@code 2026-10} 형식, 이른 것부터). 고른 기간과 관계없다
     * @param foreignIpChecked
     *            해외 IP를 판정했는지. 국내 IP 목록이 없으면 거짓이고 해외 IP 건수는 0이다
     * @param offHoursLogins
     *            근무 시간 외 로그인
     * @param offHoursPersonalData
     *            근무 시간 외 개인정보 열람·내려받기
     * @param repeatedFailures
     *            반복 실패
     * @param bulkViews
     *            대량 조회
     * @param newIps
     *            새 IP
     * @param foreignIps
     *            해외 IP
     * @param passkeyAnomalies
     *            패스키 이상
     * @param loginsByIp
     *            IP별 로그인 현황
     * @param blockedAccessCount
     *            IP 접근 제어로 막힌 접속의 기록 수(같은 IP는 한 시간에 한 건)
     * @param blockedAccesses
     *            IP 접근 제어로 막힌 접속
     * @param exports
     *            개인정보 내려받기 현황
     * @param actions
     *            점검 기간 시작부터 지금까지의 조치 건수
     * @param listLimit
     *            목록 하나에 담는 최대 건수
     */
    public record AccessReviewSummary(Instant from, Instant to, @Nullable Instant previousReviewedAt,
            List<AnomalyCount> anomalies, AnomalyThresholds thresholds, List<String> unreviewedMonths,
            boolean foreignIpChecked, List<OffHoursLogin> offHoursLogins,
            List<OffHoursPersonalData> offHoursPersonalData,
            List<RepeatedFailure> repeatedFailures, List<BulkView> bulkViews,
            List<NewIpLogin> newIps, List<IpLoginStat> foreignIps, List<PasskeyAnomaly> passkeyAnomalies,
            List<IpLoginStat> loginsByIp, long blockedAccessCount, List<BlockedAccess> blockedAccesses,
            List<PersonalDataExportRecord> exports, ReviewActionCounts actions, int listLimit) {
    }

    /**
     * 접속기록 점검 기록 한 건.
     *
     * @param id
     *            기록의 id
     * @param reviewedAt
     *            점검 일시
     * @param reviewerId
     *            점검자의 계정 id
     * @param reviewerName
     *            점검 시점의 점검자 표시 이름
     * @param reviewerRole
     *            점검 시점의 점검자 역할
     * @param periodFrom
     *            점검 기간의 시작
     * @param periodTo
     *            점검 기간의 끝
     * @param opinion
     *            의견
     * @param serverAccessChecked
     *            서버 접속기록(SSH·sudo)을 운영 보고로 확인했다고 표시했는지
     * @param anomalies
     *            확인한 이상 징후의 종류별 건수
     * @param actions
     *            조치 건수
     */
    public record AccessReviewRecord(long id, Instant reviewedAt, long reviewerId, String reviewerName,
            String reviewerRole, Instant periodFrom, Instant periodTo, String opinion, boolean serverAccessChecked,
            List<AnomalyCount> anomalies, ReviewActionCounts actions) {
    }

    // ---- 정기 권한 점검 ----

    /**
     * 권한 점검 화면의 계정 하나.
     *
     * @param id
     *            계정 id
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     * @param roleId
     *            역할 id
     * @param roleName
     *            역할 이름
     * @param superAdmin
     *            최고관리자인지
     * @param status
     *            상태
     * @param lastLoginAt
     *            마지막 로그인 시각
     * @param createdAt
     *            생성 시각
     * @param expiresOn
     *            사용 기간의 마지막 날. 없으면 {@code null}
     * @param passkeyCount
     *            등록한 패스키 수
     */
    public record ReviewAccount(long id, String username, String displayName, long roleId, String roleName,
            boolean superAdmin, AdminAccountStatus status, @Nullable Instant lastLoginAt, Instant createdAt,
            @Nullable LocalDate expiresOn, int passkeyCount) {
    }

    /**
     * 권한 점검 화면의 자료.
     *
     * @param lastReviewedAt
     *            마지막 권한 점검 일시. 한 적이 없으면 {@code null}
     * @param due
     *            지금 점검이 필요한지
     * @param dueReason
     *            필요한 이유. 필요하지 않으면 {@code null}
     * @param dueOn
     *            점검이 필요해진 날짜(한국 시간). 필요하지 않으면 {@code null}
     * @param accounts
     *            점검할 계정(중지된 계정 제외, 아이디 순). 모든 계정에 결정을 내려야 저장된다
     */
    public record AccountReviewCurrent(@Nullable Instant lastReviewedAt, boolean due,
            @Nullable AccountReviewDueReason dueReason,
            @Nullable LocalDate dueOn, List<ReviewAccount> accounts) {
    }

    /**
     * 권한 점검의 계정별 결정.
     *
     * @param accountId
     *            계정 id
     * @param username
     *            점검 시점의 아이디
     * @param displayName
     *            점검 시점의 표시 이름
     * @param roleName
     *            점검 시점의 역할(바꾸기 전)
     * @param decision
     *            결정
     * @param newRoleName
     *            바꾼 역할. 역할을 바꾸지 않았으면 {@code null}
     * @param reason
     *            사유
     */
    public record AccountReviewItem(long accountId, String username, String displayName, String roleName,
            AccountDecision decision, @Nullable String newRoleName, String reason) {
    }

    /**
     * 정기 권한 점검 기록 한 건.
     *
     * @param id
     *            기록의 id
     * @param reviewedAt
     *            점검 일시
     * @param reviewerId
     *            점검자의 계정 id
     * @param reviewerName
     *            점검 시점의 점검자 표시 이름
     * @param reviewerRole
     *            점검 시점의 점검자 역할
     * @param opinion
     *            의견
     * @param keptCount
     *            유지한 계정 수
     * @param changedCount
     *            역할을 바꾼 계정 수
     * @param suspendedCount
     *            중지한 계정 수
     * @param items
     *            계정별 결정
     */
    public record AccountReviewRecord(long id, Instant reviewedAt, long reviewerId, String reviewerName,
            String reviewerRole, @Nullable String opinion, int keptCount, int changedCount, int suspendedCount,
            List<AccountReviewItem> items) {
    }

    /**
     * 정기 권한 점검의 날짜 설정.
     *
     * @param dates
     *            지금 쓰는 날짜({@code MM-dd}, 한국 시간)
     * @param customized
     *            최고관리자가 저장한 값인지. 거짓이면 yaml의 기본값을 쓰는 중이다
     * @param defaultDates
     *            yaml의 기본값
     * @param maxInterval
     *            마지막 점검 뒤 이 기간이 지나면 점검이 필요하다(ISO-8601 기간, 예: {@code P6M})
     * @param version
     *            저장된 값의 버전. 수정 요청에 그대로 돌려보낸다(저장된 값이 없으면 0)
     */
    public record AccountReviewSchedule(List<String> dates, boolean customized, List<String> defaultDates,
            String maxInterval, long version) {
    }

    // ---- 장기 미사용 계정 ----

    /**
     * 장기 미사용 안내에 나온 계정 하나.
     *
     * @param id
     *            계정 id
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     * @param roleName
     *            역할 이름
     * @param superAdmin
     *            최고관리자인지
     * @param status
     *            상태
     * @param kind
     *            나온 이유
     * @param lastLoginAt
     *            마지막 로그인 시각. 로그인한 적이 없으면 {@code null}
     * @param since
     *            쓰지 않은 기간을 세기 시작한 시각: 마지막 로그인, 로그인한 적이 없으면 설정을 마친 때(첫 패스키 등록), 설정을 마치지 않았으면 링크가 만료된 때
     * @param version
     *            계정의 낙관적 잠금 버전. 계정 API로 중지할 때 그대로 보낸다
     */
    public record DormantAccount(long id, String username, String displayName, String roleName, boolean superAdmin,
            AdminAccountStatus status, DormantKind kind, @Nullable Instant lastLoginAt, Instant since, long version) {
    }

    /**
     * 장기 미사용 안내의 자료.
     *
     * @param dormantDays
     *            안내 기간(일)
     * @param autoSuspend
     *            자동 중지가 켜져 있는지
     * @param items
     *            계정들(오래 쓰지 않은 것부터). 유지 사유로 숨긴 계정은 없다
     */
    public record DormantAccountList(int dormantDays, boolean autoSuspend, List<DormantAccount> items) {
    }

    /**
     * 장기 미사용 계정의 유지 결정 한 건.
     *
     * @param id
     *            기록의 id
     * @param accountId
     *            계정 id
     * @param displayName
     *            결정 시점의 표시 이름
     * @param roleName
     *            결정 시점의 역할
     * @param reason
     *            유지하는 사유
     * @param decidedAt
     *            결정 시각
     * @param nextNoticeAt
     *            이 시각까지 안내하지 않는다
     * @param decidedByName
     *            결정한 사람의 표시 이름
     * @param decidedByRole
     *            결정한 사람의 역할
     */
    public record DormantKeepRecord(long id, long accountId, String displayName, String roleName, String reason,
            Instant decidedAt, Instant nextNoticeAt, String decidedByName, String decidedByRole) {
    }

    // ---- 내부 관리계획 이행 점검 ----

    /**
     * 이행 점검 화면이 물을 것.
     *
     * @param state
     *            이행 점검을 할 수 있는지
     * @param omission
     *            내부 관리계획을 생략한다고 기록한 날과 관리자. {@link PlanFormState#OMITTED}일 때만 있다
     * @param checklist
     *            물을 것. {@link PlanFormState#READY}일 때만 있다
     * @param lastReview
     *            가장 최근 이행 점검(점검일 순). 없으면 {@code null}
     * @param followUps
     *            가장 최근 점검에서 사실이 아니었던 것과 그 조치
     * @param actionDueLimitYears
     *            고칠 기한의 상한: 점검일부터 이 햇수 안(법정 값이 아니다)
     */
    public record PlanReviewForm(PlanFormState state, @Nullable PlanOmissionView omission,
            @Nullable PlanChecklistForm checklist, @Nullable PlanReviewRef lastReview,
            List<PlanCheckLast> followUps, int actionDueLimitYears) {
    }

    /**
     * 내부 관리계획의 생략 기록.
     *
     * @param recordedOn
     *            기록한 날(한국 시간)
     * @param recordedByName
     *            기록한 관리자의 그때 표시 이름
     */
    public record PlanOmissionView(LocalDate recordedOn, String recordedByName) {
    }

    /**
     * 이행 점검이 물을 것.
     *
     * @param revision
     *            항목 목록의 버전(고시 번호). 저장할 때 그대로 돌려보낸다
     * @param planVersion
     *            시행 중인 내부 관리계획의 버전
     * @param checkedText
     *            확인할 것의 문장들의 표시. 저장할 때 그대로 돌려보낸다(그 사이에 문장이 달라졌으면 409)
     * @param groups
     *            묶음
     * @param accounts
     *            정지하지 않은 관리자 계정("사람과 권한" 묶음의 표)
     */
    public record PlanChecklistForm(String revision, int planVersion, String checkedText, List<PlanGroupView> groups,
            List<PlanAccountView> accounts) {
    }

    /**
     * 이행 점검의 묶음 하나. 글은 서버가 푼다.
     *
     * @param key
     *            묶음의 키
     * @param title
     *            이름
     * @param values
     *            이 사이트의 지금 값
     * @param notices
     *            답을 고르기 전에 볼 사실(기록이 없거나 어긋나 보이는 것). 저장을 막지 않는다
     * @param checks
     *            확인할 것
     */
    public record PlanGroupView(String key, String title, List<PlanValueView> values, List<String> notices,
            List<PlanCheckView> checks) {
    }

    /**
     * 이행 점검에 보이는 이 사이트의 지금 값 하나.
     *
     * @param key
     *            고정된 이름
     * @param label
     *            이름
     * @param text
     *            값
     * @param link
     *            값을 보거나 바꾸는 화면의 이름. 없으면 {@code null}
     */
    public record PlanValueView(String key, String label, String text, @Nullable String link) {
    }

    /**
     * 이행 점검의 관리자 계정 표의 한 줄.
     *
     * @param name
     *            표시 이름
     * @param roleName
     *            역할
     * @param personalData
     *            역할이 개인정보를 다루는 메뉴를 쓸 수 있는지
     * @param lastLoginAt
     *            마지막 로그인. 없으면 {@code null}
     * @param createdAt
     *            만든 시각
     */
    public record PlanAccountView(String name, String roleName, boolean personalData, @Nullable Instant lastLoginAt,
            Instant createdAt) {
    }

    /**
     * 이행 점검의 확인할 것 하나.
     *
     * @param key
     *            확인할 것의 키
     * @param title
     *            짧은 이름
     * @param numbers
     *            맡은 호의 번호(내부 관리계획의 절 번호와 같다)
     * @param text
     *            문장
     * @param sections
     *            계획의 그 호의 글. 계획에서 그 번호의 절을 찾지 못했으면 빠진다
     * @param sectionsShown
     *            문장이 "계획 N번에 적은 대로"라고 해서 그 글을 접지 않고 보이는지
     * @param last
     *            지난 점검에서 사실이 아니었던 것. 아니면 {@code null}
     */
    public record PlanCheckView(String key, String title, List<Integer> numbers, String text,
            List<PlanSectionView> sections, boolean sectionsShown, @Nullable PlanCheckLast last) {
    }

    /**
     * 내부 관리계획의 절 하나.
     *
     * @param number
     *            번호
     * @param title
     *            제목
     * @param renderedHtml
     *            본문의 출력본
     */
    public record PlanSectionView(int number, String title, RenderedHtml renderedHtml) {
    }

    /**
     * 가장 최근 점검에서 사실이 아니었던 확인할 것과 그 조치.
     *
     * @param itemId
     *            조치를 기록할 항목 행의 id. 호가 둘이면 앞의 것이고, 조치 기록은 둘 모두에 남는다
     * @param key
     *            확인할 것의 키
     * @param title
     *            짧은 이름
     * @param numbers
     *            맡은 호의 번호
     * @param reviewedOn
     *            그 점검의 점검일
     * @param memo
     *            무엇이 달랐는지
     * @param action
     *            어떻게 고치기로 했는지
     * @param actionDueOn
     *            점검 때 적은 기한
     * @param followUp
     *            조치 상태와 조치 기록
     */
    public record PlanCheckLast(long itemId, String key, String title, List<Integer> numbers, LocalDate reviewedOn,
            @Nullable String memo, @Nullable String action, @Nullable LocalDate actionDueOn, PlanFollowUp followUp) {
    }

    /**
     * 미흡 항목의 조치 상태. 저장하지 않고 조치 기록, 오늘 날짜, 더 최근 점검이 있는지로 계산한다.
     *
     * @param state
     *            상태
     * @param dueOn
     *            지금 기한: 마지막 기한 변경의 새 기한, 없으면 점검 때 적은 기한
     * @param originalDueOn
     *            점검 때 적은 기한
     * @param doneOn
     *            완료일(조치 완료일 때만)
     * @param overdueDays
     *            기한이 지난 날 수(기한 지남일 때만)
     * @param canRecord
     *            조치 기록을 덧붙일 수 있는지(가장 최근 점검의 항목일 때만 참)
     * @param records
     *            조치 기록(적은 순서)
     */
    public record PlanFollowUp(PlanFollowUpState state, LocalDate dueOn, LocalDate originalDueOn,
            @Nullable LocalDate doneOn, @Nullable Long overdueDays, boolean canRecord, List<PlanActionView> records) {
    }

    /**
     * 미흡 항목에 덧붙인 조치 기록 하나. 고치거나 지우지 않는다.
     *
     * @param id
     *            기록의 id
     * @param kind
     *            종류
     * @param recordedAt
     *            적은 시각(DB가 정한다)
     * @param recordedByName
     *            적은 관리자의 그때 표시 이름
     * @param recordedByRole
     *            적은 관리자의 그때 역할
     * @param doneOn
     *            완료일(조치 완료만)
     * @param doneBy
     *            조치한 사람이나 부서(조치 완료만, 선택)
     * @param note
     *            한 일(조치 완료) 또는 사유
     * @param evidence
     *            증빙이 있는 곳(조치 완료만, 선택)
     * @param newDueOn
     *            새 기한(기한 변경만)
     */
    public record PlanActionView(long id, PlanActionKind kind, Instant recordedAt, String recordedByName,
            String recordedByRole, @Nullable LocalDate doneOn, @Nullable String doneBy, String note,
            @Nullable String evidence, @Nullable LocalDate newDueOn) {
    }

    /**
     * 이행 점검 한 건의 미흡 항목을 조치 상태별로 센 것.
     *
     * @param done
     *            조치 완료
     * @param inProgress
     *            조치 중
     * @param overdue
     *            기한 지남
     * @param carried
     *            다음 점검에서 다시 판단함
     */
    public record PlanFollowUpCounts(int done, int inProgress, int overdue, int carried) {

        /** 미흡 항목이 없을 때. */
        public static final PlanFollowUpCounts NONE = new PlanFollowUpCounts(0, 0, 0, 0);
    }

    /**
     * 가장 최근 이행 점검.
     *
     * @param id
     *            점검 기록의 id
     * @param reviewedOn
     *            점검일
     * @param checklistRevision
     *            그 점검의 항목 목록 버전. 지금 버전과 다르면 화면이 "항목이 변경되었습니다"를 한 번 보인다
     */
    public record PlanReviewRef(long id, LocalDate reviewedOn, String checklistRevision) {
    }

    /**
     * 이행 점검 한 건의 상태별 항목 수.
     *
     * @param compliant
     *            지키고 있음
     * @param insufficient
     *            미흡
     * @param notApplicable
     *            해당 없음
     */
    public record PlanItemCounts(int compliant, int insufficient, int notApplicable) {
    }

    /**
     * 이행 점검의 항목 하나.
     *
     * @param id
     *            항목 행의 id
     * @param key
     *            항목 키
     * @param number
     *            호 번호
     * @param title
     *            기록 시점의 항목 이름
     * @param basis
     *            기록 시점의 근거 글
     * @param status
     *            답
     * @param memo
     *            메모(지키고 있음이면 선택, 미흡이면 모자란 점, 해당 없음이면 사유)
     * @param action
     *            다음 조치(미흡만)
     * @param actionDueOn
     *            점검 때 적은 기한(미흡만)
     * @param previousStatus
     *            바로 앞 점검에서 같은 키의 답. 앞 점검이 없거나 그 항목이 없었으면 {@code null}
     * @param followUp
     *            미흡 항목의 조치 상태와 조치 기록. 미흡이 아니면 {@code null}
     * @param checkKey
     *            이 호를 맡은 확인할 것의 키. 같은 키의 호는 같은 답과 조치를 가진다
     * @param checkText
     *            점검한 사람이 본 확인할 것의 문장
     */
    public record PlanReviewItemView(long id, String key, int number, String title, String basis,
            PlanItemStatus status, @Nullable String memo, @Nullable String action, @Nullable LocalDate actionDueOn,
            @Nullable PlanItemStatus previousStatus, @Nullable PlanFollowUp followUp, String checkKey,
            String checkText) {
    }

    /**
     * 이행 점검 기록의 상세.
     *
     * @param review
     *            점검 기록
     * @param items
     *            호 순서의 항목
     * @param previousReviewedOn
     *            바로 앞 점검의 점검일. 없으면 {@code null}
     */
    public record PlanReviewDetail(PlanReviewRecord review, List<PlanReviewItemView> items,
            @Nullable LocalDate previousReviewedOn) {
    }

    /**
     * 이 운영 주체가 대상인 규모에 따른 의무 하나와 마지막 답.
     *
     * @param duty
     *            의무
     * @param last
     *            마지막 답. 답한 적이 없으면 {@code null}
     */
    public record ScaleDutyView(ScaleDuty duty, @Nullable ScaleDutyRecord last) {
    }

    /**
     * 규모에 따른 의무의 이행 기록 하나. 고치거나 지우지 않는다.
     *
     * @param id
     *            기록의 id
     * @param recordedAt
     *            적은 시각
     * @param duty
     *            의무
     * @param status
     *            답
     * @param checkedOn
     *            답한 날(한국 시간)
     * @param recordedByName
     *            적은 시점의 표시 이름
     * @param recordedByRole
     *            적은 시점의 역할
     */
    public record ScaleDutyRecord(long id, Instant recordedAt, ScaleDuty duty, ScaleDutyStatus status,
            LocalDate checkedOn, String recordedByName, String recordedByRole) {
    }

    /**
     * 개인정보 이용·제공 내역 통지 화면의 자료.
     *
     * @param year
     *            올해(한국 시간). 답을 저장할 때 그대로 돌려보낸다
     * @param currentTarget
     *            올해의 답. 아직 없으면 {@code null}
     * @param lastTarget
     *            가장 최근 답(지난해의 답일 수 있다). 답한 적이 없으면 {@code null}
     * @param answers
     *            앞선 답(최근 것부터)
     * @param counts
     *            정보주체 종류마다 이 사이트가 지금 보관하는 수
     * @param countedTotal
     *            종류의 수를 더한 값. 같은 사람을 여러 번 셀 수 있어 실제보다 많을 수 있다
     * @param channels
     *            이 사이트가 직접 보내는 경로(회원 메일 등)
     * @param internalPlanOmitted
     *            내부 관리계획의 생략(정보주체 1만 명 미만)을 기록했는지
     */
    public record UsageNoticeForm(int year, @Nullable UsageNoticeTarget currentTarget,
            @Nullable UsageNoticeTarget lastTarget, List<UsageNoticeTargetAnswer> answers,
            List<DataSubjects.KindCount> counts, long countedTotal, List<UsageNoticeChannelView> channels,
            boolean internalPlanOmitted) {
    }

    /**
     * 그 해에 이용·제공 내역을 알릴 의무가 있는지의 답 하나.
     *
     * @param id
     *            기록의 id
     * @param recordedAt
     *            적은 시각
     * @param forYear
     *            알릴 의무가 있는지를 답한 해
     * @param target
     *            답
     * @param countedTotal
     *            답할 때 이 사이트가 개인정보를 보관하던 수의 합계
     * @param recordedByName
     *            적은 시점의 표시 이름
     * @param recordedByRole
     *            적은 시점의 역할
     */
    public record UsageNoticeTargetAnswer(long id, Instant recordedAt, int forYear, UsageNoticeTarget target,
            long countedTotal, String recordedByName, String recordedByRole) {
    }

    /**
     * 이용·제공 내역 통지의 경로 하나.
     *
     * @param key
     *            경로 이름
     * @param label
     *            표시 이름
     * @param path
     *            보내기 화면의 주소 끝({@code /privacy/usage-notices/<path>})
     */
    public record UsageNoticeChannelView(String key, String label, String path) {
    }

    /**
     * 개인정보 이용·제공 내역 통지 기록 한 건 (개인정보 보호법 제20조의2).
     *
     * @param id
     *            기록의 id
     * @param recordedAt
     *            적은 시각
     * @param noticedOn
     *            통지한 날(한국 시간)
     * @param method
     *            통지 방법
     * @param channel
     *            KASL이 보낸 통지의 경로 이름(예: {@code member-mail}). 관리자가 직접 적은 기록이면 {@code null}
     * @param recipientCount
     *            통지한 정보주체의 수
     * @param summary
     *            내용 요약
     * @param recordedById
     *            적은(보낸) 관리자의 계정 id
     * @param recordedByName
     *            적은 시점의 표시 이름
     * @param recordedByRole
     *            적은 시점의 역할
     * @param mail
     *            사이트가 이메일로 보낸 통지의 전송 결과. 관리자가 직접 적은 기록이면 {@code null}. {@code recipientCount}는 보내기 시작한 수이고, 전송된 수는 여기에
     *            있다
     */
    public record UsageNoticeRecord(long id, Instant recordedAt, LocalDate noticedOn, UsageNoticeMethod method,
            @Nullable String channel, int recipientCount, String summary, long recordedById, String recordedByName,
            String recordedByRole, @Nullable MailBatchResult mail) {
    }

    /**
     * 내부 관리계획 이행 점검 기록 한 건.
     *
     * @param id
     *            기록의 id
     * @param reviewedAt
     *            저장한 시각
     * @param reviewedOn
     *            점검일(한국 시간)
     * @param reviewerId
     *            점검자의 계정 id
     * @param reviewerName
     *            점검 시점의 점검자 표시 이름
     * @param reviewerRole
     *            점검 시점의 점검자 역할
     * @param planVersion
     *            점검한 내부 관리계획의 버전 번호
     * @param checklistRevision
     *            점검한 항목 목록의 버전(고시 번호)
     * @param summary
     *            종합 의견. 없으면 {@code null}
     * @param counts
     *            상태별 항목 수
     * @param followUpCounts
     *            미흡 항목의 조치 상태별 수
     */
    public record PlanReviewRecord(long id, Instant reviewedAt, LocalDate reviewedOn, long reviewerId,
            String reviewerName, String reviewerRole, int planVersion, String checklistRevision,
            @Nullable String summary, PlanItemCounts counts, PlanFollowUpCounts followUpCounts) {

        /** 조치 상태별 수를 바꾼 기록. */
        public PlanReviewRecord withFollowUpCounts(PlanFollowUpCounts value) {
            return new PlanReviewRecord(id, reviewedAt, reviewedOn, reviewerId, reviewerName, reviewerRole,
                    planVersion, checklistRevision, summary, counts, value);
        }
    }

    // ---- 악성프로그램 검사 요약 ----

    /**
     * 악성프로그램 검사 요약 한 줄. 탐지된 파일의 경로와 이름은 없다.
     *
     * @param kind
     *            종류
     * @param startedAt
     *            시작 시각
     * @param finishedAt
     *            끝난 시각
     * @param result
     *            결과({@code OK}, {@code FAILED}, {@code REJECTED})
     * @param signatureVersion
     *            엔진·서명 버전
     * @param scannedFiles
     *            검사한 파일 수
     * @param detections
     *            탐지 건수
     */
    public record MalwareScanRecord(MalwareScanKind kind, @Nullable Instant startedAt, Instant finishedAt,
            String result, @Nullable String signatureVersion, @Nullable Long scannedFiles,
            @Nullable Integer detections) {
    }

    /**
     * 대시보드의 "이번 주" 숫자들.
     *
     * @param since
     *            이번 주의 시작(한국 시간 월요일 0시)
     * @param items
     *            이 관리자가 볼 수 있는 숫자(제공자의 순서)
     */
    public record WeeklyCountsView(Instant since, List<WeeklyCountView> items) {
    }

    /**
     * "이번 주" 숫자 하나.
     *
     * @param key
     *            고정된 이름
     * @param label
     *            표시 이름(서버가 푼 글)
     * @param count
     *            이번 주의 건수
     * @param link
     *            눌러 갈 화면의 키
     */
    public record WeeklyCountView(String key, String label, long count, String link) {
    }

    /**
     * 점검 기록의 보관 기간. 값은 설정 파일에만 있고 화면은 보기만 한다.
     *
     * @param chosenYears
     *            사이트가 고른 점검 기록의 보관 해 수({@code kasl.legal.review-records-retention-years})
     * @param accountReviewYears
     *            정기 권한 점검에 적용하는 해 수(고른 값이 3년보다 짧으면 3년)
     * @param accountReviewFloorYears
     *            정기 권한 점검의 법정 하한(안전성 확보조치 기준 제5조 ③)
     * @param reason
     *            고른 이유. 적지 않았으면(개발·테스트) {@code null}
     * @param auditLogYears
     *            감사 로그와, 감사 로그를 따르는 점검 기록(감사 기록의 확인 결과, 장기 미사용 계정 유지 사유)의 보관 해 수
     * @param lastChange
     *            설정 파일의 마지막 변경. 처음 값 뒤로 바뀐 적이 없으면 {@code null}
     */
    public record ReviewRetentionView(int chosenYears, int accountReviewYears, int accountReviewFloorYears,
            @Nullable String reason, int auditLogYears, @Nullable ReviewRetentionChange lastChange) {
    }

    /**
     * 보관 기간 설정의 마지막 변경 (감사 로그 {@code legal.retention.change}).
     *
     * @param changedAt
     *            새 값으로 시작한 시각
     * @param setting
     *            바뀐 설정 이름
     * @param before
     *            이전 값. 없었으면 {@code null}
     * @param after
     *            바뀐 값. 없어졌으면 {@code null}
     */
    public record ReviewRetentionChange(Instant changedAt, String setting, @Nullable String before,
            @Nullable String after) {
    }
}
