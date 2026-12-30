package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 사이트가 고른 기록의 보관 기간. 법이 기간을 정하지 않은 기록은 KASL이 정하지 않고 사이트가 새 사이트를 만들 때(초기 질문) 고른다. 값은 설정 파일({@code kasl.legal.*})에만 있고
 * 관리자 화면에서 바꿀 수 없다: 최고관리자 계정을 빼앗은 사람이 기간을 줄여 기록을 지우지 못하게 한다.
 *
 * <ul>
 * <li>처리 기록({@code records-retention-years}, 처리를 마친 뒤 햇수)과 선택한 이유: 정보주체 요구·유출 통지·제공 기록, 침해사고 기록, 신고 기록(신고 모듈), 기관 요청의
 * 처리 경과 (신고 모듈). 운영 주체의 법적 성격 질문 7(사전조치의무사업자)이 "예"면 불법촬영물등 신고의 기록만 불법촬영물등 유통방지 고시 제5조 ④에 따라
 * {@link ComplianceDefaults#PREVENTIVE_REPORT_RECORDS_YEARS}(3년) 이상으로 둔다: 고른 값이 짧으면 시작을 막지 않고 3년을 적용한다
 * ({@link #illegalFilmingReportRecords()})
 * <li>기관 요청의 요청자 연락처와 받은 서류({@code request-documents-retention-months}, 요청이 끝난 뒤 달 수)와 고른 이유. 기본값이 없다: 신고 모듈이
 * {@link #requireRequestDocuments()}로 모든 환경에서 요구한다. 처리 기록보다 길 수 없다
 * <li>점검 기록({@code review-records-retention-years}, 남긴 날부터 해 수)과 고른 이유. 정기 권한 점검은 안전성 확보조치 기준 제5조 ③에 따라
 * {@link ComplianceDefaults#ACCESS_RIGHTS_RECORD_RETENTION}(3년) 이상으로 둔다({@link #accountReviewRecords()})
 * <li>방문자 접속 로그의 보관 날수({@code access-log-keep-days}). 질문 4(부가통신사업자)가 "예"면 통신비밀보호법 시행령 제41조 ② 2호의 3개월 이상 보관 의무가 있어
 * {@link ComplianceDefaults#VISITOR_ACCESS_LOG_KEEP_DAYS}(93일)로 고정한다. "아니요"면 사이트가 고른다
 * <li>삭제한 정보가 백업에 남는 최대 날수({@code backup-retention-days}). 백업은 사이트의 인프라가 정한다: 권장 인프라는
 * {@link ComplianceDefaults#BACKUP_RETENTION_MAX}(60일)이고 새 사이트 생성기가 그 값을 쓴다. 다른 인프라는 생성기가 묻는다. 0은 백업이 없다는 뜻이다
 * </ul>
 *
 * <p>
 * 운영 환경({@code kasl.environment=production})에서 값이 없으면 앱이 시작하지 않는다. 개발·테스트에서는 권장값(새 사이트 생성기의 기본 제안)을 쓰고 이유는 비워
 * 둔다(처리방침·내부 관리계획 초안에 작성할 자리로 남는다). 기관 요청 서류는 권장값이 없다.
 *
 * @param processingRecords
 *            처리 기록을 처리를 마친 뒤 두는 기간(고른 값)
 * @param processingRecordsReason
 *            그 기간을 고른 이유. 개발·테스트에서 적지 않았으면 {@code null}
 * @param requestDocumentsMonths
 *            기관 요청의 연락처·서류를 요청이 끝난 뒤 두는 달 수. 적지 않았으면 {@code null}("지금 정하지 않음", 신고 모듈이 막는다)
 * @param requestDocumentsReason
 *            그 기간을 고른 이유. 적지 않았으면 {@code null}
 * @param reviewRecords
 *            점검 기록을 남긴 날부터 두는 기간(고른 값)
 * @param reviewRecordsReason
 *            그 기간을 고른 이유. 개발·테스트에서 적지 않았으면 {@code null}
 * @param accessLogKeepDays
 *            방문자 접속 로그를 두는 날수
 * @param accessLogFixedByLaw
 *            질문 4가 "예"라 법정 하한(93일)으로 고정했는지
 * @param production
 *            운영 환경에서 만든 값인지(신고 모듈이 {@link #requireRequestDocuments()}에서 본다)
 * @param preventiveMeasureOperator
 *            질문 7이 "예"라 신고 기록의 기간에 3년 하한이 있는지
 * @param backupRetentionDays
 *            삭제한 정보가 백업에 남는 최대 날수(0이면 백업 없음). 개발·테스트에서 적지 않았으면 {@code null}(초안에 작성할 자리가 남는다)
 */
@ModuleApi
public record RetentionChoices(Period processingRecords, @Nullable String processingRecordsReason,
        @Nullable Integer requestDocumentsMonths, @Nullable String requestDocumentsReason, Period reviewRecords,
        @Nullable String reviewRecordsReason, int accessLogKeepDays, boolean accessLogFixedByLaw, boolean production,
        boolean preventiveMeasureOperator, @Nullable Integer backupRetentionDays) {

    /** 처리방침 사실: 정보주체 요구·유출 통지·제공 기록의 보관 기간(ISO 8601). */
    public static final String FACT_PRIVACY_RECORDS = "retention.privacy-records";

    /** 처리방침 사실: 그 기간을 고른 이유. 적지 않았으면 없다. */
    public static final String FACT_PRIVACY_RECORDS_REASON = "retention.privacy-records-reason";

    /** 처리방침 사실: 방문자 접속 로그를 두는 날수. */
    public static final String FACT_ACCESS_LOG_DAYS = "retention.visitor-access-log-days";

    /** 처리방침 사실: 삭제한 정보가 백업에 남는 최대 날수. 0이면 백업이 없다. 적지 않았으면 없다. */
    public static final String FACT_BACKUP_DAYS = "retention.backup-days";

    /** 백업 보관 날수로 받는 범위의 상한(오타를 막는다). 하한은 0(백업 없음)이다. */
    public static final int MAX_BACKUP_DAYS = 3650;

    /** 내부 관리계획 사실: 점검 기록의 보관 기간(ISO 8601, 고른 값). */
    public static final String FACT_REVIEW_RECORDS = "retention.review-records";

    /** 내부 관리계획 사실: 그 기간을 고른 이유. 적지 않았으면 없다. */
    public static final String FACT_REVIEW_RECORDS_REASON = "retention.review-records-reason";

    /** 처리방침 사실: 기관 요청 서류의 보관 기간을 고른 이유(신고 모듈이 낸다). 적지 않았으면 없다. */
    public static final String FACT_REQUEST_DOCUMENTS_REASON = "legal-request.documents-reason";

    /** 처리 기록의 설정 이름(감사 로그 {@code legal.retention.*}). */
    public static final String SETTING_RECORDS_YEARS = "kasl.legal.records-retention-years";

    /** 처리 기록의 이유의 설정 이름. */
    public static final String SETTING_RECORDS_REASON = "kasl.legal.records-retention-reason";

    /**
     * 불법촬영물등 신고의 기록에 실제로 적용하는 해 수의 이름(사전조치의무사업자면 3년 하한, 신고 모듈이 남긴다). 그 밖의 신고는 고른 값 그대로라 적용 값을 따로 남기지 않는다.
     */
    public static final String SETTING_RECORDS_APPLIED_ILLEGAL_FILMING_REPORT = SETTING_RECORDS_YEARS
            + ".applied.illegal-filming-report";

    /** 기관 요청 서류의 설정 이름. */
    public static final String SETTING_REQUEST_DOCUMENTS_MONTHS = "kasl.legal.request-documents-retention-months";

    /** 기관 요청 서류의 이유의 설정 이름. */
    public static final String SETTING_REQUEST_DOCUMENTS_REASON = "kasl.legal.request-documents-retention-reason";

    /** 점검 기록의 설정 이름. */
    public static final String SETTING_REVIEW_YEARS = "kasl.legal.review-records-retention-years";

    /** 점검 기록의 이유의 설정 이름. */
    public static final String SETTING_REVIEW_REASON = "kasl.legal.review-records-retention-reason";

    /** 정기 권한 점검 기록에 실제로 적용하는 해 수의 이름(3년 하한). */
    public static final String SETTING_REVIEW_APPLIED_ACCOUNT_REVIEW = SETTING_REVIEW_YEARS + ".applied.account-review";

    /**
     * 처리 기록·점검 기록 보관 기간의 권장값(새 사이트 생성기의 기본 제안): 3년. 감사 로그와 같은 책임 추적 기간이고, 1년 주기 점검이 한 번 늦어져도 직전 기록이 남는다.
     */
    public static final int RECOMMENDED_RECORD_YEARS = 3;

    /** 방문자 접속 로그 보관 날수의 권장값: 93일(3개월은 길어야 92일). */
    public static final int RECOMMENDED_ACCESS_LOG_DAYS = ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS;

    /** 기록 보관 기간으로 받는 해 수의 범위(오타를 막는다). */
    public static final int MIN_YEARS = 1;

    /** 기록 보관 기간으로 받는 해 수의 상한. */
    public static final int MAX_YEARS = 10;

    /** 기관 요청 서류의 보관 달 수로 받는 범위의 하한. */
    public static final int MIN_MONTHS = 1;

    /** 기관 요청 서류의 보관 달 수로 받는 범위의 상한(10년). */
    public static final int MAX_MONTHS = 120;

    /** 접속 로그 보관 날수로 받는 범위의 하한. */
    public static final int MIN_DAYS = 1;

    /** 접속 로그 보관 날수로 받는 범위의 상한. */
    public static final int MAX_DAYS = 3650;

    /** 고른 이유의 최대 길이. */
    public static final int MAX_REASON = 300;

    /**
     * 설정 파일의 값을 확인해 고른 기간을 만든다.
     *
     * @param properties
     *            설정 파일의 값
     * @param production
     *            운영 환경인지. 운영 환경이면 처리 기록·점검 기록의 기간·이유와(질문 4가 "예"가 아니면) 접속 로그 날수가 꼭 있어야 한다
     * @throws IllegalStateException
     *             값이 없거나 범위 밖이거나, 기관 요청 서류가 처리 기록보다 길거나, 질문 4가 "예"인데 접속 로그 날수를 93일이 아닌 값으로 적었거나, 서버가 지우는 날수가 다를 때
     */
    public static RetentionChoices resolve(LegalProperties properties, boolean production) {
        List<String> problems = new ArrayList<>();
        Integer recordYears = properties.recordsRetentionYears();
        String recordReason = reason(properties.recordsRetentionReason(), "records-retention-reason", problems);
        if (production && recordYears == null) {
            problems.add(
                    "kasl.legal.records-retention-years가 없습니다: 처리 기록(정보주체 요구·유출 통지·제공 기록, 침해사고 기록, 신고 기록, 기관 요청 처리 경과)을 "
                            + "처리를 마친 뒤 몇 년 보관할지 지정하세요(권장 " + RECOMMENDED_RECORD_YEARS + ")");
        }
        if (production && recordReason == null) {
            problems.add("kasl.legal.records-retention-reason이 없습니다: 보관 기간을 이렇게 정한 이유를 작성하세요(처리방침에 기재됩니다)");
        }
        years(recordYears, "records-retention-years", problems);
        Integer documentMonths = properties.requestDocumentsRetentionMonths();
        String documentReason = reason(properties.requestDocumentsRetentionReason(),
                "request-documents-retention-reason",
                problems);
        if (documentMonths != null && (documentMonths < MIN_MONTHS || documentMonths > MAX_MONTHS)) {
            problems.add(
                    "kasl.legal.request-documents-retention-months는 " + MIN_MONTHS + "~" + MAX_MONTHS + "개월이어야 합니다: "
                            + documentMonths);
        }
        int chosenRecordYears = recordYears == null ? RECOMMENDED_RECORD_YEARS : recordYears;
        if (documentMonths != null && documentMonths > chosenRecordYears * 12) {
            // 처리 경과를 지우면 요청 행과 함께 연락처·서류도 지워진다. 서류가 더 길면 처리방침에 적힌 서류 기간이 실제보다 길어진다
            problems.add("kasl.legal.request-documents-retention-months(" + documentMonths
                    + "개월)가 처리 기록 kasl.legal.records-retention-years(" + chosenRecordYears + "년 = "
                    + chosenRecordYears * 12
                    + "개월)보다 깁니다: 처리 경과를 삭제할 때 연락처·서류도 함께 삭제되므로 처리방침에 기재된 기간과 어긋납니다. 처리 기록 이하로 수정하세요");
        }
        if (production && documentMonths != null && documentReason == null) {
            problems.add("kasl.legal.request-documents-retention-reason이 없습니다: 보관 기간을 이렇게 정한 이유를 작성하세요(처리방침에 기재됩니다)");
        }
        Integer reviewYears = properties.reviewRecordsRetentionYears();
        String reviewReason = reason(properties.reviewRecordsRetentionReason(), "review-records-retention-reason",
                problems);
        if (production && reviewYears == null) {
            problems.add("kasl.legal.review-records-retention-years가 없습니다: 점검 기록(정기 권한 점검, 접속기록 점검, 이행 점검과 조치, 교육, "
                    + "이용·제공 내역 통지, 악성프로그램 검사 요약)을 남긴 날부터 몇 년 보관할지 지정하세요(권장 " + RECOMMENDED_RECORD_YEARS + ")");
        }
        if (production && reviewReason == null) {
            problems.add("kasl.legal.review-records-retention-reason이 없습니다: 보관 기간을 이렇게 정한 이유를 작성하세요(내부 관리계획에 기재됩니다)");
        }
        years(reviewYears, "review-records-retention-years", problems);
        boolean fixed = properties.telecomBusiness() == TelecomBusiness.YES;
        Integer days = properties.accessLogKeepDays();
        int keepDays;
        if (fixed) {
            if (days != null && days != ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS) {
                problems.add(
                        "kasl.legal.access-log-keep-days가 " + days + "입니다. 질문 4(telecom-business)가 yes면 통신비밀보호법 시행령 "
                                + "제41조 ② 2호의 3개월 이상 보관 의무가 있어 " + ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS
                                + "일로 고정합니다. 값을 삭제하거나 " + ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS + "로 지정하세요");
            }
            keepDays = ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS;
        } else {
            if (production && days == null) {
                problems.add(
                        "kasl.legal.access-log-keep-days가 없습니다: 질문 4(telecom-business)가 yes가 아니면 방문자 접속 로그를 며칠 보관할지 "
                                + "지정하세요(권장 " + RECOMMENDED_ACCESS_LOG_DAYS + ")");
            }
            if (days != null && (days < MIN_DAYS || days > MAX_DAYS)) {
                problems.add("kasl.legal.access-log-keep-days는 " + MIN_DAYS + "~" + MAX_DAYS + "이어야 합니다: " + days);
            }
            keepDays = days == null ? RECOMMENDED_ACCESS_LOG_DAYS : days;
        }
        Integer backupDays = properties.backupRetentionDays();
        if (production && backupDays == null) {
            problems.add("kasl.legal.backup-retention-days가 없습니다: 삭제한 정보가 백업에 며칠까지 남는지 지정하세요(처리방침의 파기 항목에 기재됩니다. "
                    + "권장 인프라는 " + ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS + ", 백업이 없으면 0)");
        }
        if (backupDays != null && (backupDays < 0 || backupDays > MAX_BACKUP_DAYS)) {
            problems.add("kasl.legal.backup-retention-days는 0~" + MAX_BACKUP_DAYS + "이어야 합니다: " + backupDays);
        }
        Integer deployed = properties.deployedAccessLogKeepDays();
        if (deployed != null && deployed != keepDays) {
            problems.add("서버가 방문자 접속 로그를 삭제하는 날수(deploy/site.conf의 ACCESS_LOG_KEEP_DAYS = " + deployed
                    + ")가 앱의 값(" + keepDays + "일)과 다릅니다. 처리방침에 기재된 기간과 실제 삭제가 어긋납니다: site.conf를 "
                    + keepDays + "로 수정해 서버에 반영하고 kasl-render를 다시 실행하세요(./kasl ops check site-conf가 먼저 알립니다)");
        }
        Integer deployedBackup = properties.deployedBackupKeepDays();
        if (deployedBackup != null && !deployedBackup.equals(backupDays)) {
            problems.add("서버가 알린 백업 보관 날수(deploy/site.conf의 DB_BACKUP_KEEP_DAYS와 파일 백업 "
                    + ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS + "일 가운데 큰 값 = " + deployedBackup
                    + ")가 앱의 값(kasl.legal.backup-retention-days = " + (backupDays == null ? "없음" : backupDays)
                    + ")과 다릅니다. 처리방침에 기재된 기간과 실제 백업이 어긋납니다: application.yaml을 " + deployedBackup
                    + "로 수정하고 처리방침과 이용약관의 새 버전을 시행하세요(./kasl ops check site-conf가 먼저 알립니다)");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("기록의 보관 기간: " + String.join("; ", problems));
        }
        return new RetentionChoices(Period.ofYears(chosenRecordYears), recordReason, documentMonths, documentReason,
                Period.ofYears(reviewYears == null ? RECOMMENDED_RECORD_YEARS : reviewYears), reviewReason, keepDays,
                fixed, production, properties.preventiveMeasureOperator()
                        .enforced(),
                backupDays);
    }

    /**
     * 불법촬영물등 신고(접수 사유가 불법촬영물등인 신고)의 기록에 실제로 적용하는 기간: 처리 기록의 고른 값. 사전조치의무사업자(질문 7이 "예")면 불법촬영물등 유통방지 고시 제5조 ④의 3년보다 짧게
     * 골라도 3년이다 (시작 실패가 아니라 큰 값을 쓰고, 불법촬영물등 신고에만 건다). 그 밖의 신고는 고른 값 그대로다.
     */
    public Period illegalFilmingReportRecords() {
        int floor = ComplianceDefaults.PREVENTIVE_REPORT_RECORDS_YEARS;
        if (preventiveMeasureOperator && processingRecords.getYears() < floor) {
            return Period.ofYears(floor);
        }
        return processingRecords;
    }

    /**
     * 정기 권한 점검 기록에 실제로 적용하는 기간: 점검 기록의 고른 값. 안전성 확보조치 기준 제5조 ③의 권한 내역 3년보다 짧게 골라도 3년이다.
     */
    public Period accountReviewRecords() {
        int floor = ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION.getYears();
        return reviewRecords.getYears() < floor ? ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION : reviewRecords;
    }

    /**
     * 기관 요청의 연락처·서류를 두는 기간을 본다(신고 모듈을 켠 사이트만 부른다). 기본값이 없어 모든 환경에서 값이 꼭 있어야 하고, 운영 환경에서는 이유도 꼭 있어야 한다. 새 사이트 생성기에서 "지금
     * 정하지 않음"으로 만든 사이트에 신고 모듈을 넣으면 여기서 시작하지 않아, 정하지 않은 것을 놓치지 않는다.
     *
     * @return 요청이 끝난 뒤 두는 기간
     * @throws IllegalStateException
     *             값이 없거나, 운영 환경인데 이유가 없을 때
     */
    public Period requireRequestDocuments() {
        List<String> problems = new ArrayList<>();
        if (requestDocumentsMonths == null) {
            problems.add("kasl.legal.request-documents-retention-months가 없습니다: 신고 모듈(회원·댓글 모듈이 데려옵니다)을 사용하면 기관 요청의 "
                    + "요청자 연락처와 받은 서류를 요청이 끝난 뒤 몇 달 보관할지 꼭 지정하세요(" + MIN_MONTHS + "~" + MAX_MONTHS
                    + ", 처리 기록 이하. 기본값이 없습니다)");
        }
        if (production && requestDocumentsReason == null) {
            problems.add("kasl.legal.request-documents-retention-reason이 없습니다: 보관 기간을 이렇게 정한 이유를 작성하세요(처리방침에 기재됩니다)");
        }
        if (!problems.isEmpty() || requestDocumentsMonths == null) {
            throw new IllegalStateException("기록의 보관 기간: " + String.join("; ", problems));
        }
        return Period.ofMonths(requestDocumentsMonths);
    }

    private static void years(@Nullable Integer years, String key, List<String> problems) {
        if (years != null && (years < MIN_YEARS || years > MAX_YEARS)) {
            problems.add("kasl.legal." + key + "는 " + MIN_YEARS + "~" + MAX_YEARS + "년이어야 합니다: " + years);
        }
    }

    private static @Nullable String reason(@Nullable String value, String key, List<String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String reason = value.strip();
        if (reason.length() > MAX_REASON) {
            problems.add("kasl.legal." + key + "는 " + MAX_REASON + "자까지입니다");
        }
        return reason;
    }
}
