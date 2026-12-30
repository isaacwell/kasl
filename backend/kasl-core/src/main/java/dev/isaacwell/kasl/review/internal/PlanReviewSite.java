package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.ReviewViews.PlanAccountView;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 이행 점검의 확인할 것 옆에 보이는 이 사이트의 지금 값. 기준일(지난 이행 점검이나 계획을 시행한 날) 뒤의 것을 세는 값도 있다. 판단은 점검하는 사람이 한다.
 *
 * @param officerName
 *            처리방침 연락처의 개인정보 보호책임자 성명. 입력하지 않았으면 빈 글
 * @param officerTitle
 *            직책
 * @param officerPhone
 *            전화번호
 * @param officerEmail
 *            이메일
 * @param solo
 *            초안 작성 도우미에서 혼자 운영한다고 답했는지
 * @param ownServerRoom
 *            도우미에서 서버가 직접 쓰는 건물 안에 있다고 답했는지
 * @param trustees
 *            개인정보 처리를 맡긴 업체의 이름. 없다고 답했으면 빈 목록, 도우미에 답하지 않아 모르면 {@code null}
 * @param accounts
 *            정지하지 않은 관리자 계정
 * @param roleChanges
 *            기준일 뒤 역할을 바꾼 수
 * @param suspensions
 *            기준일 뒤 정지한 계정 수
 * @param dormant
 *            지금 장기 미사용 계정의 수
 * @param domesticOnly
 *            관리자 접속을 국내 IP로 제한했는지
 * @param allowedIps
 *            관리자 화면에 접속을 허용한 IP 규칙의 수
 * @param blockedIps
 *            차단한 IP 규칙의 수
 * @param idleMinutes
 *            자동 로그아웃까지의 분
 * @param serverRecords
 *            서버 작업의 결과 파일을 받는지
 * @param serverReviewedOn
 *            서버 접속기록 점검의 마지막 기록. 없으면 {@code null}
 * @param serverReviewOk
 *            그 결과가 이상 없음인지
 * @param downloads
 *            기준일 뒤 관리자가 개인정보를 파일로 내려받은 수
 * @param backedUpOn
 *            마지막 백업의 날. 없으면 {@code null}
 * @param backupOk
 *            마지막 백업이 성공했는지
 * @param purgeHolds
 *            자동 삭제를 보류한 수
 * @param scannedOn
 *            서버 전체 검사의 마지막 날. 없으면 {@code null}
 * @param detections
 *            기준일 뒤 탐지한 악성프로그램의 수
 * @param scanStale
 *            검사나 업데이트가 오래 성공하지 않았는지
 * @param incidents
 *            기준일 뒤 유출 사고 기록의 수
 * @param openIncidents
 *            아직 끝내지 않은 유출 사고 기록의 수
 * @param unreviewedMonths
 *            접속기록을 점검하지 않은 끝난 달의 수
 * @param untrained
 *            개인정보를 다루는 관리자 가운데 교육 기록이 없거나 정기 교육의 기한이 지난 사람의 수
 */
public record PlanReviewSite(String officerName, String officerTitle, String officerPhone, String officerEmail,
        boolean solo, boolean ownServerRoom, @Nullable List<String> trustees, List<PlanAccountView> accounts,
        long roleChanges, long suspensions, int dormant, boolean domesticOnly, long allowedIps, long blockedIps,
        long idleMinutes, boolean serverRecords, @Nullable LocalDate serverReviewedOn, boolean serverReviewOk,
        long downloads, @Nullable LocalDate backedUpOn, boolean backupOk, long purgeHolds,
        @Nullable LocalDate scannedOn, long detections, boolean scanStale, long incidents, long openIncidents,
        int unreviewedMonths, int untrained) {

    /** 아무 값도 없는 사이트. */
    public static final PlanReviewSite EMPTY = new PlanReviewSite("", "", "", "", false, false, null, List.of(), 0, 0,
            0, false, 0, 0, 0, false, null, false, 0, null, false, 0, null, 0, false, 0, 0, 0, 0);
}
