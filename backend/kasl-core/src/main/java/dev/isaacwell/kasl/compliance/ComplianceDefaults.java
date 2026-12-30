package dev.isaacwell.kasl.compliance;

import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Period;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * 법령과 고시에서 온 값을 한곳에 모은다.
 *
 * <p>
 * 값마다 근거와 조문을 적는다. 자주 나오는 근거는 식별자로 적는다: R-PIPA(개인정보 보호법·시행령), R-SAFE(개인정보의 안전성 확보조치 기준), R-NET(정보통신망법),
 * R-COMM(통신비밀보호법·시행령), R-HOLIDAY(관공서의 공휴일에 관한 규정), T-NIST-63B(NIST SP 800-63B), T-OWASP-PW(OWASP Password Storage Cheat
 * Sheet). 법이 바뀌면 식별자로 검색해 고칠 곳을 찾는다.
 *
 * <p>
 * <b>법령이 숫자를 정한 값</b>(법정 상한·하한, 신고 기한)과, 법령이 정한 조치를 KASL이 지키는 데 쓰는 운영 값(점검 주기, 백업 보관 일수 등, 주석에 "KASL"로 적음)을 둔다. 설정으로 바꿀
 * 수 있는 법정 값은 느슨하게 바꾸면 {@link ComplianceValidator}가 시작을 막는다({@link ComplianceCheck.Level#LEGAL}). 법령은 방향만 정하고 숫자는 KASL이
 * 정한 보안 기준은 {@link SecurityBaseline}에, 법령에 숫자가 없는 권장 값은 그 값을 쓰는 영역에 둔다(권장 값은 시작을 막지 않고 경고만 한다).
 *
 * <p>
 * "법정 상한"은 줄이는 것은 자유이고 늘리면 위반이다. "법정 하한"은 늘리는 것은 자유이고 줄이면 위반이다.
 */
public final class ComplianceDefaults {

    // ---- 기록 보관 ----

    /**
     * R-SAFE 제8조 ①(접속기록 1년, 5만 명 이상·고유식별정보·민감정보 처리·기간통신사업자는 2년), 제5조 ③(권한 부여·변경·말소 내역 3년): 감사 로그 보관 기간. 3년으로 통일하고 지나면
     * 봉인 단위로 파기한다. <b>법정 하한</b>: 줄이면 권한 내역의 보관 의무 위반이다. DB 함수도 3년 하한을 강제한다.
     *
     * <p>
     * 안전성 안내서(2026.11.) 94쪽은 최소 보관기간 뒤에도 책임 추적성에 충분한 기간을 내부 관리계획에 정해 보관하라고 한다. 3년은 KASL의 내부 관리계획 값이다. 이유 없이 더 늘리면 최소
     * 처리·지체 없는 파기 원칙(R-PIPA 제3조 ①·제21조 ①)에 어긋날 수 있다.
     *
     * <p>
     * 감사 로그에 사본이 있는 점검 기록(감사 기록의 확인 결과, 장기 미사용 계정 유지 사유)도 이 기간을 따른다. 그 밖의 점검 기록은 사이트가 고른다({@code RetentionChoices}).
     */
    public static final Period AUDIT_LOG_RETENTION = Period.ofYears(3);

    /**
     * R-SAFE 제5조 ③: 권한 부여·변경·말소의 내역을 "최소 3년간 보관". <b>법정 하한</b>: 정기 권한 점검 기록(계정별 유지·역할 변경·정지와 사유)은 사이트가 고른 점검 기록의 보관
     * 기간({@code kasl.legal.review-records-retention-years})이 이보다 짧아도 이 기간을 적용한다({@code
     * RetentionChoices#accountReviewRecords()}). DB 함수 {@code kasl_audit.purge_review_records}도 이 하한을 강제한다.
     */
    public static final Period ACCESS_RIGHTS_RECORD_RETENTION = Period.ofYears(3);

    /**
     * R-COMM 법 제15조의2 ②, 시행령 제41조 ② 2호(인터넷 로그기록자료·접속지 추적자료 "3개월 이상", 전기통신사업자): 방문자 웹 접속 로그(통신사실확인자료) 보관 기간의 법정 하한.
     * 부가통신사업자(질문 4가 "예")는 이 기간으로 고정하고, 그 밖의 사이트는 보관 날수를 고른다({@code RetentionChoices}).
     * ({@code docs/environment/roles/proxy.md})
     */
    public static final Period VISITOR_ACCESS_LOG_RETENTION = Period.ofMonths(3);

    /**
     * {@link #VISITOR_ACCESS_LOG_RETENTION}을 날수로 센 값: 93일(가장 긴 3개월 92일 + 하루). 부가통신사업자의 고정값이자 다른 사이트의 권장값이다. 사이트가 고른 날수는
     * {@code kasl.legal.access-log-keep-days}(처리방침)와 서버의 {@code site.conf} {@code ACCESS_LOG_KEEP_DAYS}(실제 삭제)에 함께 있고,
     * 서버 도구의 {@code KASL_ACCESS_LOG_LEGAL_DAYS}(infra/server/lib/common.sh)가 이 값과 같다.
     */
    public static final int VISITOR_ACCESS_LOG_KEEP_DAYS = 93;

    /**
     * R-PIPA 제21조(보유 기간이 지나면 지체 없이 파기): 일반 백업의 최대 보관 일수. 삭제한 개인정보가 백업에 남는 기간을 제한한다. 법령에 일수는 없고 60일은 KASL이 정했다(설정이 없는
     * 상수). ({@code docs/environment/roles/backup.md})
     */
    public static final int BACKUP_RETENTION_MAX_DAYS = 60;

    /** {@link #BACKUP_RETENTION_MAX_DAYS}의 기간. 권장 인프라의 백업 정책이고 새 사이트 생성기가 권장 인프라의 사이트에 이 값을 쓴다. */
    public static final Period BACKUP_RETENTION_MAX = Period.ofDays(BACKUP_RETENTION_MAX_DAYS);

    // ---- 정기 점검 ----

    /**
     * R-SAFE 제8조 ②: 접속기록 점검 주기. 주기는 내부 관리계획에서 정하게 돼 있고(안전성 안내서 94쪽 예시: 실시간, 매일, 매주, 매월, 격월, 분기별) KASL 기본값은 월 1회다(설정이 없는
     * 상수). 끝난 달의 기록을 다음 달에 점검한다.
     */
    public static final Period ACCESS_REVIEW_INTERVAL = Period.ofMonths(1);

    /**
     * R-SAFE 제4조 ④: 내부 관리계획 이행 점검 주기(연 1회). 법정 값이다(설정이 없는 상수).
     */
    public static final Period INTERNAL_PLAN_REVIEW_INTERVAL = Period.ofYears(1);

    /**
     * R-SAFE 제4조 ①: 이행 점검 체크리스트({@link InternalPlanItem})가 따르는 고시의 번호(개인정보보호위원회고시 제2026-9호). 고시 제4조 ①의 호가 바뀌면 새 고시 번호로
     * 바꾼다. 점검 기록마다 이 값이 남아 옛 기록이 어느 항목 목록으로 점검했는지 보인다.
     */
    public static final String INTERNAL_PLAN_ITEMS_REVISION = "2026-9";

    /**
     * R-PIPA 제28조 ②(개인정보취급자에게 정기적으로 필요한 교육), R-SAFE 제4조 ②: 정기 교육 주기의 기본값이자 가장 긴 값. 법령은 "정기적으로"라고만 하고 숫자가 없으며, 「개인정보의
     * 안전성 확보조치 기준」 안내서(2026-11)가 "연 1회 이상 정기적으로"라고 풀이한다. 최고관리자는 교육 일정에서 이보다 짧은 주기만 고를 수 있다.
     */
    public static final Period PRIVACY_TRAINING_INTERVAL = Period.ofYears(1);

    /**
     * R-PIPA 제20조의2 ①, 시행령 제15조의3 ④("연 1회 이상"): 개인정보 이용·제공 내역 통지의 주기. 법정 값이다(설정이 없는 상수). 통지 화면에서 "그렇습니다"로 답한 사이트는 마지막
     * 통지일부터 이만큼 지나거나 통지 기록이 없으면 알린다.
     */
    public static final Period USAGE_NOTICE_INTERVAL = Period.ofYears(1);

    /**
     * R-PIPA 제20조의2 ①, 시행령 제15조의3 ① 1호: 개인정보 이용·제공 내역을 알릴 의무가 생기는 두 기준 가운데 낮은 쪽(5만 명 이상의 민감정보·고유식별정보). 법정 값이다. 다른 기준은
     * 100만 명 이상의 개인정보(2호)다. 이 사이트가 개인정보를 보관하는 사람이 이보다 적으면 대상인지 답하라고 알리지 않는다.
     */
    public static final long USAGE_NOTICE_MIN_SUBJECTS = 50_000;

    /**
     * R-PIPA 제39조의7 ①, 시행령 제48조의7 ①(손해배상책임의 보장: 보험·공제 가입이나 준비금 적립): 다시 확인하는 주기. 법령에 확인 주기의 숫자가 없어 연 1회는 KASL 기본값이다(설정이
     * 없는 상수). 대상 기준인 전년도 매출액등과 정보주체 수가 해마다 바뀔 수 있고, 보험도 대개 해마다 갱신한다. 운영 주체의 법적 성격 질문 5가 대상이면, 그 화면에서 "했음"으로 답한 마지막 날부터
     * 이만큼 지날 때 알린다.
     */
    public static final Period DAMAGE_GUARANTEE_CHECK_INTERVAL = Period.ofYears(1);

    /**
     * R-SAFE 제11조(재해·재난 대비 안전조치): 운영자의 복원 연습(재해 훈련) 주기. 의무 대상이 아닌 사이트에도 같은 기준을 쓴다. 법령에 숫자가 없어 연 1회는 KASL 기본값이다(설정이 없는
     * 상수). 서버 도구의 {@code kasl_status_record}(infra/server/lib/common.sh)가 다음 기한을 1년 뒤로 적고, 앱은 결과가 처음 없던 때부터 이만큼 지나면 "기록
     * 없음"으로 알린다. 두 값은 같아야 한다. ({@code docs/manual/operator/06-backup-restore.md} "복원 연습 (verify)")
     */
    public static final Period RESTORE_DRILL_INTERVAL = Period.ofYears(1);

    /**
     * R-SAFE 제9조(보안 프로그램을 자동 또는 일 1회 이상 업데이트): 악성프로그램 검사와 서명 업데이트가 이 시간 넘게 성공하지 않으면 알린다. 하루에 여유 2시간을 더했다.
     * ({@code docs/environment/roles/malware-scan.md})
     */
    public static final Duration MALWARE_SCAN_MAX_AGE = Duration.ofHours(26);

    // ---- 근무 시간 외 판정 ----

    /**
     * R-HOLIDAY 「관공서의 공휴일에 관한 규정」 제2조(공휴일)·제3조(대체공휴일): 공휴일의 규칙과 대체공휴일 대상. 계산은 {@link PublicHolidays}가 한다. 일요일(제1호)은 주말
     * 설정이 다루고, 선거일(제10호의2)은 {@link #ELECTION_DAYS}, 임시공휴일(제11호)은 사이트가 화면에서 더한다.
     *
     * <p>
     * 원문: 「관공서의 공휴일에 관한 규정」(대통령령 제36290호, 2026. 4. 30. 일부개정, 노동절 2026. 5. 1., 국경일 전체 2026. 5. 11. 시행). 제3조 ① 1호(토·일요일과
     * 겹치면 대체): 제2호 국경일(삼일절·제헌절·광복절·개천절·한글날), 제5호 부처님오신날, 제6호 노동절, 제7호 어린이날, 제10호 기독탄신일. 2호(일요일과 겹치면 대체): 제4호 설 연휴, 제9호
     * 추석 연휴. 3호(평일에 다른 공휴일과 겹치면 대체): 1호·2호의 공휴일 모두. 제3호 1월 1일과 제8호 현충일은 대체공휴일이 없다.
     */
    public static final List<PublicHolidays.Rule> PUBLIC_HOLIDAY_RULES = List.of(
            PublicHolidays.Rule.solar("new-year", 1, 1, PublicHolidays.Substitute.NONE),
            PublicHolidays.Rule.lunar("seollal", PublicHolidays.LunarDay.SEOLLAL, true,
                    PublicHolidays.Substitute.SUNDAY),
            PublicHolidays.Rule.solar("independence", 3, 1, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.solar("labor", 5, 1, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.solar("children", 5, 5, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.lunar("buddha", PublicHolidays.LunarDay.BUDDHAS_BIRTHDAY, false,
                    PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.solar("memorial", 6, 6, PublicHolidays.Substitute.NONE),
            PublicHolidays.Rule.solar("constitution", 7, 17, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.solar("liberation", 8, 15, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.lunar("chuseok", PublicHolidays.LunarDay.CHUSEOK, true,
                    PublicHolidays.Substitute.SUNDAY),
            PublicHolidays.Rule.solar("foundation", 10, 3, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.solar("hangul", 10, 9, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY),
            PublicHolidays.Rule.solar("christmas", 12, 25, PublicHolidays.Substitute.SATURDAY_OR_SUNDAY));

    /**
     * R-HOLIDAY 제2조 제4·5·9호: 음력 공휴일의 양력 날짜(해 → 설날·부처님오신날·추석). 설날 전날(음력 12월 말일)과 추석 전날·다음 날은 앞뒤 날이다. 2026~2050년이고 그 뒤는
     * KASL 업데이트로 더한다.
     *
     * <p>
     * 출처: 한국천문연구원 천문우주지식정보 "음양력 변환"(astro.kasi.re.kr, 역서 기준, 입력 범위 2050년 12월 31일까지)에서 음력 1월 1일·4월 8일·8월 15일(평달)을 해마다
     * 양력으로 바꿔 확인했다(2026-12-09). 2026·2027년은 우주항공청 「2026년 월력요항」·「2027년 월력요항」의 공휴일과도 같다. 음력을 계산 라이브러리로 바꾸지 않는 것은 중국 기준
     * 계산이 시간대 차로 하루 어긋나는 해가 있기 때문이다.
     */
    public static final SortedMap<Integer, PublicHolidays.LunarDates> LUNAR_HOLIDAY_DATES = lunarHolidayDates();

    /**
     * R-HOLIDAY 제2조 제10호의2: 이미 정해진 「공직선거법」 제34조의 임기만료에 의한 선거의 선거일(날짜 → 이름의 키). 2026-06-03은 제9회 전국동시지방선거일이다. 앞으로의 선거일은
     * 정해지면 사이트가 화면에서 더한다(종류 "선거일").
     */
    public static final SortedMap<LocalDate, String> ELECTION_DAYS = Collections
            .unmodifiableSortedMap(new TreeMap<>(Map.of(LocalDate.of(2026, 6, 3), "local-election")));

    // ---- 회원 (선택 모듈 kasl-member) ----

    /**
     * 정보통신망법 제44조의2 ④ 후단: 임시조치(접근 차단)의 기간은 30일 이내다. 제44조의3 ②가 사이트가 스스로 하는 임의의 임시조치에 준용한다. 신고의 임시조치와, 개인정보 노출로 관리자가 숨긴
     * 글·댓글의 처리를 정할 기한({@code ExposureService})이 함께 쓴다. <b>법정 상한</b>: 줄이는 것은 자유, 늘리면 위반.
     */
    public static final int TEMPORARY_MEASURE_MAX_DAYS = 30;

    /**
     * R-PIPA 제21조 ①(처리 목적을 달성한 개인정보는 지체 없이 파기), 표준 개인정보 보호지침(개인정보위 고시) 제10조 ①(불필요하게 된 때부터 정당한 사유가 없으면 5일 이내 파기): 처리가 끝난
     * 신고에 남은 신고인 IP 해시를 비우기까지의 기간. 이 해시는 처리 전의 거듭 신고를 줄이는 데만 쓰므로 신고를 처리하면 목적이 끝난다. 더 길게 잡을 수 없다. 정리 작업은 매시 돌고 실행 간격만큼
     * 앞당겨 비우므로 실제로 남는 기간도 이 값을 넘지 않는다. <b>법정 상한</b>: 줄이는 것은 자유, 늘리면 위반.
     */
    public static final Duration MEMBER_REPORT_IP_HASH_RETENTION_MAX = Duration.ofDays(5);

    /**
     * 표준 개인정보 보호지침(개인정보위 고시) 제10조 ①(불필요하게 된 때부터 정당한 사유가 없으면 5일 이내 파기): 권리침해 신고 비회원 이메일을 처리 완료 뒤 파기하기까지의 기간. 처리 결과를 알리면
     * 목적이 끝난다. <b>법정 상한</b>: 줄이는 것은 자유, 늘리면 위반.
     */
    public static final Duration MEMBER_REPORT_RIGHTS_EMAIL_RETENTION_MAX = Duration.ofDays(5);

    /**
     * 불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준(방송미디어통신위원회 고시) 제5조 ③: 정식 신고(연락처를 받은 신고)의 처리 결과를 신고일부터 이 날수 안에 신고인에게 알린다. 고시는 한 차례
     * 연장을 허용하고, 연장하면 사유와 처리 완료 예정일을 알린다. 고시의 의무 주체는 사전조치의무사업자이지만 KASL은 모든 사이트의 기한으로 쓴다(상수라 바꿀 수 없다). 연장 횟수는
     * {@link #PREVENTIVE_RESULT_NOTICE_EXTENSIONS}.
     */
    public static final int ILLEGAL_FILMING_RESULT_NOTICE_DAYS = 14;

    /**
     * 불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준(방송미디어통신위원회 고시) 제5조 ③: 처리하기 어려우면 정식 신고의 처리기간을 "한차례" 연장할 수 있다. <b>법정
     * 상한</b>(사전조치의무사업자만): 운영 주체의 법적 성격 질문 7이 "예"인 사이트는 이 횟수를 넘는 연장을 서버가 거부한다(409
     * {@code report-notice-extension-limit}). "아니요"인 사이트는 넘는 연장도 받고 화면의 경고와 감사 기록({@code repeated})만 남긴다.
     */
    public static final int PREVENTIVE_RESULT_NOTICE_EXTENSIONS = 1;

    /**
     * 불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준(방송미디어통신위원회 고시) 제5조 ④: 사전조치의무사업자(전기통신사업법 시행령 제30조의6 ①)는 신고기록목록을 작성해 신고서와 처리결과를 이 해 수
     * 동안 보관한다. <b>법정 하한</b>(사전조치의무사업자의 불법촬영물등 신고만): 운영 주체의 법적 성격 질문 7이 "예"이고 신고 모듈을 켰으면 처리 기록
     * {@code kasl.legal.records-retention-years}가 이보다 작아도 불법촬영물등 신고(접수 사유)의 기록에는 이 해 수를 적용한다(시작을 막지 않고 큰 값을 쓴다). 그 밖의
     * 신고와 사이트는 사이트가 고른 처리 기록의 기간이다. ({@code RetentionChoices#illegalFilmingReportRecords()})
     */
    public static final int PREVENTIVE_REPORT_RECORDS_YEARS = 3;

    /**
     * R-PIPA 제22조의2: 이 나이 미만의 아동은 법정대리인의 동의가 있어야 개인정보를 처리할 수 있다. <b>법정 값</b>: 낮추면 위반.
     */
    public static final int CHILD_CONSENT_AGE = 14;

    /**
     * 표준 개인정보 보호지침(개인정보위 고시) 제13조 ②(법정대리인의 동의 의사가 확인되지 않으면 수집일부터 5일 이내 파기): 가입한 뒤에 만 14세 미만으로 확인된 회원(나이를 속인 가입)이 보호자
     * 동의를 받아야 하는 기한의 상한. 지침의 5일은 동의를 받으려고 모은 법정대리인의 정보에 대한 규정이고, 동의 없이 모인 아동의 정보에 같은 5일을 쓰는 것은 유추다. 법정대리인 동의 없이 아동의 정보를
     * 처리하면 과징금 대상이 될 수 있으므로(통합 안내서 138쪽) 동의를 기다리는 정보와 같은 기한으로 맞춘다. 줄이는 것은 자유, 늘리면 앱이 시작하지 않는다.
     */
    public static final Duration CHILD_GUARDIAN_UNCONFIRMED_DEADLINE_MAX = Duration.ofDays(5);

    // ---- 물건이나 유료 서비스의 판매 (kasl.legal.sales를 선언한 사이트) ----

    /**
     * R-ECOMM 시행령 제6조 ① 1호: 표시·광고에 관한 기록의 보존 기간. <b>법정 값</b>: 짧으면 위반이고, 더 두면 근거 없는 보관이라 설정으로 바꿀 수 없다.
     */
    public static final Period TRADE_ADVERTISEMENT_RECORD_RETENTION = Period.ofMonths(6);

    /**
     * R-ECOMM 시행령 제6조 ① 2호: 계약 또는 청약철회 등에 관한 기록의 보존 기간. <b>법정 값</b>.
     */
    public static final Period TRADE_CONTRACT_RECORD_RETENTION = Period.ofYears(5);

    /**
     * R-ECOMM 시행령 제6조 ① 3호: 대금결제 및 재화등의 공급에 관한 기록의 보존 기간. <b>법정 값</b>.
     */
    public static final Period TRADE_PAYMENT_RECORD_RETENTION = Period.ofYears(5);

    /**
     * R-ECOMM 시행령 제6조 ① 4호: 소비자의 불만 또는 분쟁처리에 관한 기록의 보존 기간. <b>법정 값</b>.
     */
    public static final Period TRADE_COMPLAINT_RECORD_RETENTION = Period.ofYears(3);

    /**
     * R-ECOMM 제17조 ①: 청약철회를 할 수 있는 날수. <b>법정 하한</b>: 더 긴 기간을 약속하는 것은 자유, 줄이면 효력이 없다(제35조).
     */
    public static final int PURCHASE_WITHDRAWAL_DAYS = 7;

    /**
     * R-ECOMM 제17조 ③: 상품이 표시·광고나 계약과 다를 때 공급받은 날부터 청약철회를 할 수 있는 기간. <b>법정 값</b>.
     */
    public static final Period PURCHASE_WITHDRAWAL_MISMATCH_FROM_SUPPLY = Period.ofMonths(3);

    /**
     * R-ECOMM 제17조 ③: 상품이 표시·광고나 계약과 다르다는 것을 안 날이나 알 수 있었던 날부터 청약철회를 할 수 있는 날수. <b>법정 값</b>.
     */
    public static final int PURCHASE_WITHDRAWAL_MISMATCH_FROM_KNOWN_DAYS = 30;

    /**
     * R-ECOMM 제15조 ①: 청약을 받은 날부터 공급에 필요한 조치를 하기까지의 날수(공급 시기를 따로 약정하지 않았을 때). <b>법정 상한</b>.
     */
    public static final int SUPPLY_ACTION_DAYS = 7;

    /**
     * R-ECOMM 제15조 ①: 대금을 미리 받았을 때 받은 날부터 공급에 필요한 조치를 하기까지의 영업일. <b>법정 상한</b>.
     */
    public static final int PREPAID_SUPPLY_BUSINESS_DAYS = 3;

    /**
     * R-ECOMM 제15조 ②, 제18조 ②: 대금을 환급하기까지의 영업일. <b>법정 상한</b>.
     */
    public static final int REFUND_BUSINESS_DAYS = 3;

    /**
     * R-ECOMM 시행령 제21조의3: 환급이 늦어진 기간의 지연배상금 이율(연, 퍼센트). <b>법정 값</b>.
     */
    public static final int REFUND_DELAY_INTEREST_PERCENT = 15;

    /**
     * R-ECOMM 시행령 제20조의2: 정기 결제 금액을 올리거나 무료를 유료로 바꾸기 전에 동의를 받는 기간(일). <b>법정 값</b>.
     */
    public static final int RECURRING_CHANGE_CONSENT_DAYS = 30;

    /**
     * R-DOORSALE 제30조 ③ 단서: 거래기간이 이 달수 이내인 계속거래는 자동 갱신 계약의 종료일을 알리지 않아도 된다. <b>법정 값</b>.
     */
    public static final int CONTINUOUS_TRADE_EXPIRY_NOTICE_EXEMPT_MONTHS = 2;

    /**
     * R-DOORSALE 제30조 ③: 자동으로 갱신되는 용역 계속거래의 종료일을 알리는 기간의 시작(계약 종료일 전 일). <b>법정 값</b>.
     */
    public static final int CONTINUOUS_TRADE_EXPIRY_NOTICE_FROM_DAYS = 50;

    /**
     * R-DOORSALE 제30조 ③: 자동으로 갱신되는 용역 계속거래의 종료일을 알리는 기간의 끝(계약 종료일 전 일). <b>법정 값</b>.
     */
    public static final int CONTINUOUS_TRADE_EXPIRY_NOTICE_UNTIL_DAYS = 20;

    /**
     * R-INSTALLMENT 제2조 1호 나목: 할부계약이 되는 가장 짧은 기간(달). <b>법정 값</b>.
     */
    public static final int INSTALLMENT_MIN_MONTHS = 2;

    /**
     * R-INSTALLMENT 제2조 1호 나목: 할부계약이 되는 가장 적은 횟수. <b>법정 값</b>.
     */
    public static final int INSTALLMENT_MIN_PAYMENTS = 3;

    /**
     * R-INSTALLMENT 시행령 제6조 ② 1호 단서: 신용카드 할부의 청약을 철회할 수 있는 가장 적은 할부가격(원). <b>법정 값</b>.
     */
    public static final int CARD_INSTALLMENT_WITHDRAWAL_MIN_WON = 200_000;

    /**
     * R-INSTALLMENT 제8조 ①: 할부계약의 청약을 철회할 수 있는 날수. <b>법정 하한</b>: 더 긴 기간을 약정하는 것은 자유, 줄이면 효력이 없다(제43조).
     */
    public static final int INSTALLMENT_WITHDRAWAL_DAYS = 7;

    /**
     * R-ECOMM 시행령 제16조 ①: 통신판매업 신고 사항이 바뀐 날부터 변경 신고를 하기까지의 날수. <b>법정 상한</b>.
     */
    public static final int MAIL_ORDER_CHANGE_REPORT_DAYS = 15;

    // ---- 사고 신고 기한 (코드가 강제하지 않고 안내 문구와 초안에 쓴다) ----

    /**
     * R-PIPA 제34조 ④, 시행령 제40조 ①: 개인정보 유출을 안 때부터 신고까지의 기한. 법령의 표현(72시간)대로 적는다.
     */
    @SuppressWarnings("CanonicalDuration")
    public static final Duration PERSONAL_DATA_BREACH_REPORT_DEADLINE = Duration.ofHours(72);

    /**
     * R-PIPA 제34조 ①, 시행령 제39조 ①: 개인정보 유출을 안 때부터 정보주체에게 통지하기까지의 기한.
     */
    @SuppressWarnings("CanonicalDuration")
    public static final Duration PERSONAL_DATA_BREACH_NOTICE_DEADLINE = Duration.ofHours(72);

    /**
     * R-PIPA 제34조 ②, 시행령 제39조의2·제39조의3: 불법 접근 등으로 유출이 의심되는 것을 안 때부터 유출 가능성을 통지하기까지의 기한.
     */
    @SuppressWarnings("CanonicalDuration")
    public static final Duration PERSONAL_DATA_BREACH_POSSIBILITY_NOTICE_DEADLINE = Duration.ofHours(72);

    /**
     * R-PIPA 제34조 ④, 시행령 제40조 ① 1호: 유출된 정보주체가 이만큼 이상이면 보호위원회(또는 한국인터넷진흥원)에 신고한다. 민감정보·고유식별정보와 불법 접근에 의한 유출은 1명이라도
     * 신고한다(같은 항 2·3호). 유출 통지 화면이 "신고 대상 아님"을 받지 않는 기준이다.
     */
    public static final int PERSONAL_DATA_BREACH_REPORT_MIN_SUBJECTS = 1000;

    /**
     * R-PIPA 시행령 제39조 ③, 제39조의3 ④: 연락처를 모르는 등의 사유로 통지를 홈페이지 게시로 갈음할 때의 최소 게시 기간. 더 짧게 바꿀 수 없다.
     */
    public static final Period PERSONAL_DATA_BREACH_POSTING_MIN = Period.ofDays(30);

    /**
     * R-NET 제48조의3, 시행령 제58조의8: 침해사고를 안 때부터 신고까지의 기한.
     */
    public static final Duration INCIDENT_REPORT_DEADLINE = Duration.ofHours(24);

    /**
     * R-NET 제48조의3 ④, 시행령 제58조의9 ① 1호: 침해사고로 장애나 기능 중단이 이만큼 이상 이어지면 이용자에게 통지한다. 통지의 기한은 "지체 없이"라 수치가 없다.
     */
    public static final Duration INCIDENT_USER_NOTICE_MIN_OUTAGE = Duration.ofHours(2);

    /**
     * R-NET 제48조의10 ②, 시행령 제60조의16: 침해사고를 신고한 날부터 이용자 피해구제에 관한 사항을 과학기술정보통신부장관에게 제출하기까지의 기한.
     */
    public static final Period INCIDENT_RELIEF_SUBMISSION_DEADLINE = Period.ofDays(14);

    /**
     * R-NET 시행령 제60조의16 단서: 부득이한 사유로 신청하면 피해구제 사항의 제출 기간을 이 안에서 한 차례만 연장받는다.
     */
    public static final Period INCIDENT_RELIEF_MAX_EXTENSION = Period.ofDays(14);

    // ---- 목적 외 이용·제3자 제공 (제18조) ----

    /**
     * R-PIPA 제18조 ② 단서: 5호부터 9호까지는 공공기관만 쓸 수 있는 목적 외 이용·제공의 근거다. 공공기관은 KASL의 지원 대상이 아니므로 제공 대장 화면은 이 근거를 늘 고르지 못하게 하고 그
     * 이유를 보인다.
     */
    public static final Set<Integer> PURPOSE_OUT_PUBLIC_ONLY_ITEMS = Set.of(5, 6, 7, 8, 9);

    /** R-PIPA 제18조 ②의 호(4호는 2020. 2. 4. 삭제). */
    public static final Set<Integer> PURPOSE_OUT_ITEMS = Set.of(1, 2, 3, 5, 6, 7, 8, 9, 10);

    // ---- 제3자 제공 (제17조) ----

    /**
     * R-PIPA 제17조 ① 2호: 수집한 목적 범위에서 동의 없이 제공할 수 있는 수집 근거(제15조 ①의 호). 2·3·5·6·7호뿐이고 4호(계약의 이행·체결)는 들지 않는다. 통합
     * 안내서(2025.7.) 68쪽: "제15조 제1항 제4호(계약 이행 및 체결)에 근거하여서는 제공할 수 없다".
     */
    public static final Set<Integer> PROVISION_COLLECTION_ITEMS = Set.of(2, 3, 5, 6, 7);

    /** R-PIPA 제15조 ① 3호: 공공기관의 소관 업무. 공공기관만 쓰는 근거라 제공받는 자 목록에서 늘 고를 수 없다. */
    public static final Set<Integer> COLLECTION_PUBLIC_ONLY_ITEMS = Set.of(3);

    /** R-PIPA 제15조 ① 4호: 계약의 이행·체결. 이 근거로 모은 정보는 제17조 ① 2호로 제공할 수 없다(동의를 받아야 한다). */
    public static final int COLLECTION_CONTRACT_ITEM = 4;

    /**
     * R-PIPA 제15조 ① 6호: 처리자의 정당한 이익. "명백하게 정보주체의 권리보다 우선하는 경우"인지는 처리자의 판단이라 이 근거로 제공하면 판단 글이 꼭 있다.
     */
    public static final int COLLECTION_LEGITIMATE_INTEREST_ITEM = 6;

    /**
     * R-PIPA 시행령 제14조의2 ① 1~4호: 동의 없는 추가적인 제공(법 제17조 ④)에서 고려할 사항. 이름은 차례로 당초 수집 목적과의 관련성, 처리 관행에 비춘 예측 가능성, 정보주체의 이익을
     * 부당하게 침해하는지, 가명처리·암호화 등 안전성 확보 조치다. 네 칸의 판단이 모두 있어야 적을 수 있다. 지속적이면 판단 기준을 처리방침에 공개하고 보호책임자가 점검한다(② 후단).
     */
    public static final List<String> ADDITIONAL_PROVISION_FACTORS = List.of("relevance", "predictability", "harm",
            "safeguards");

    /**
     * R-PIPA 제35조 ③ 전단, 시행령 제41조 ④: 열람 요구를 받은 날부터 열람하게 하기까지의 기한(10일). 정정·삭제(시행령 제43조 ③), 처리정지·동의 철회(시행령 제44조 ②)의 결과 통지도
     * 같은 10일이다.
     *
     * <p>
     * 일부를 제한하면 같은 기한 안에 열람통지서에 그 사유와 이의제기방법을 적고(시행령 제41조 ⑤, 제42조 ①), 연기·거절은 같은 기한 안에 연기·거절 통지서로 알린다(시행령 제42조 ②).
     *
     * <p>
     * 정보주체 요구 기록이 기한을 세고 점검 알림을 띄운다. 자동 삭제 보류 화면은 보류 대상 본인의 열람 요구에 이 기한을 보인다.
     */
    public static final int DATA_SUBJECT_REQUEST_DEADLINE_DAYS = 10;

    /**
     * 형사소송법 제215조의2 ①: 정보통신서비스 제공자에 대한 보전요청의 기간(60일). 법원의 허가로 30일 한 차례 연장할 수
     * 있다({@link #PRESERVATION_REQUEST_EXTENSION_DAYS}). 자동 삭제 보류 화면의 안내에 쓴다.
     */
    public static final int PRESERVATION_REQUEST_DAYS = 60;

    /**
     * 형사소송법 제215조의2 ①·③: 보전요청의 한 차례 연장(30일, 법원의 허가).
     */
    public static final int PRESERVATION_REQUEST_EXTENSION_DAYS = 30;

    // ---- 기관 등의 게시물 삭제 요청과 저작권 게시중단 (선택 모듈 kasl-moderation) ----
    // 기한은 모두 역일이고 초일을 넣지 않고 센다(민법 제157조). 화면은 법정 기한(말일이 토요일·공휴일이면 다음 날, 민법 제161조)과
    // 권장 처리일(말일을 늘리지 않음)을 함께 보인다.

    /**
     * 공직선거법 제82조의4 ⑥: 선거관리위원회의 삭제 등 요청에 대한 이의신청 기간(3일). 홈페이지 관리·운영자는 요청을 받은 날부터, 게시한 사람은 삭제되거나 취급이 거부·정지·제한된 날부터 센다.
     * 기간을 지난 이의신청은 각하된다(공직선거관리규칙 제45조의3 ④).
     */
    public static final int ELECTION_OBJECTION_DAYS = 3;

    /**
     * 정보통신에 관한 심의규정 제17조 ①: 방송미디어통신심의위원회의 시정요구에 대한 이의신청 기간(시정요구를 받은 날부터 30일). 게시자(이용자)에게는 사이트가 받은 날부터 센 날을 안내한다.
     */
    public static final int CORRECTION_OBJECTION_DAYS = 30;

    /** 정보통신에 관한 심의규정 제17조 ③: 위원회가 이의신청의 결과를 알리는 기간(이의신청을 받은 날부터 14일). 안내에만 쓴다. */
    public static final int CORRECTION_OBJECTION_REPLY_DAYS = 14;

    /** 저작권법 제133조의2 ⑥: 제1항(경고, 삭제·전송 중단, 접속차단) 명령의 조치 결과 통보 기한(명령을 받은 날부터 5일). */
    public static final int COPYRIGHT_ORDER_REPORT_DAYS = 5;

    /** 저작권법 제133조의2 ⑥: 제2항(계정 정지) 명령의 조치 결과 통보 기한(명령을 받은 날부터 10일). */
    public static final int COPYRIGHT_ACCOUNT_ORDER_REPORT_DAYS = 10;

    /** 저작권법 제133조의2 ⑥: 제4항(게시판 서비스 정지) 명령의 조치 결과 통보 기한(명령을 받은 날부터 15일). */
    public static final int COPYRIGHT_BOARD_ORDER_REPORT_DAYS = 15;

    /** 저작권법 제133조의2 ③: 계정을 정지하기 전에 복제·전송자에게 통지하는 기간(7일 전). 정지 기간의 상한은 6개월(②). */
    public static final int COPYRIGHT_ACCOUNT_SUSPENSION_NOTICE_DAYS = 7;

    /** 저작권법 제133조의2 ②: 계정 정지 기간의 상한(6개월 이내). */
    public static final Period COPYRIGHT_ACCOUNT_SUSPENSION_MAX = Period.ofMonths(6);

    /** 저작권법 제133조의2 ⑤: 게시판 서비스를 정지하기 전부터 홈페이지와 그 게시판에 게시하는 기간(10일 전부터). */
    public static final int COPYRIGHT_BOARD_SUSPENSION_NOTICE_DAYS = 10;

    /** 저작권법 제133조의3 ②: 한국저작권보호원의 시정권고(경고, 삭제·전송 중단, 접속차단)의 조치 결과 통보 기한(권고를 받은 날부터 5일). */
    public static final int COPYRIGHT_RECOMMENDATION_REPORT_DAYS = 5;

    /** 저작권법 제133조의3 ②: 계정 정지 시정권고의 조치 결과 통보 기한(권고를 받은 날부터 10일). */
    public static final int COPYRIGHT_ACCOUNT_RECOMMENDATION_REPORT_DAYS = 10;

    /** 저작권법 제133조의4 ③: 긴급차단된 불법복제물등의 게시자·관련 책임자의 이의제기 기간(차단된 날부터 5일). 안내에만 쓴다. */
    public static final int COPYRIGHT_EMERGENCY_OBJECTION_DAYS = 5;

    /** 저작권법 제103조의3 ③, 시행령 제44조의4 ③: 정보 제공 명령서를 받은 날부터 정보 제공서를 내는 기한(7일). */
    public static final int COPYRIGHT_INFO_ORDER_DAYS = 7;

    /** 저작권법 시행령 제41조 ①: 복제·전송을 중단시킨 날부터 권리주장자와 복제·전송자에게 통보하는 기한(3일). */
    public static final int COPYRIGHT_TAKEDOWN_NOTICE_DAYS = 3;

    /** 저작권법 시행령 제42조 ①: 중단을 통보받은 날부터 재개를 요청할 수 있는 기간(30일). */
    public static final int COPYRIGHT_RESUME_REQUEST_DAYS = 30;

    /** 저작권법 시행령 제43조 ①: 재개를 요구받은 날부터 정당한 권리인지 결정하는 기한(3일). */
    public static final int COPYRIGHT_RESUME_DECISION_DAYS = 3;

    /** 저작권법 시행령 제43조 ②: 재개예정일은 재개를 요구받은 날의 7일 이후부터. */
    public static final int COPYRIGHT_RESUME_DATE_MIN_DAYS = 7;

    /** 저작권법 시행령 제43조 ②: 재개예정일은 재개를 요구받은 날의 14일까지. */
    public static final int COPYRIGHT_RESUME_DATE_MAX_DAYS = 14;

    // ---- 기관 요청 기록 보관 기간의 참고값 (기관 요청 기록 화면의 "근거 보기"와 새 사이트 생성기 질문) ----
    // 사이트에 보관 기간을 정한 조문은 없다(빈틈). 아래는 화면이 참고로만 보이는 값이고 계산에는 쓰지 않는다. 도움말 문구(ko·en)가
    // 이 값과 같은지는 kasl-moderation의 LegalRequestRetentionHelpTest가 본다.

    /** 공직선거법 제268조 ①: 이 법에 규정한 죄(선관위 요청 불이행의 제256조 ③ 1호 마목 등)의 공소시효(선거일 후 6개월). */
    public static final Period ELECTION_OFFENCE_PRESCRIPTION = Period.ofMonths(6);

    /**
     * 형사소송법 제249조 ① 5호: 장기 5년 미만의 징역에 해당하는 범죄의 공소시효(5년). 정보통신망법 제44조의7 ③·④ 명령 불이행(제73조 5호, 2년 이하의 징역 또는 2천만원 이하의 벌금)이
     * 여기에 든다.
     */
    public static final Period NETWORK_ORDER_OFFENCE_PRESCRIPTION = Period.ofYears(5);

    /**
     * 질서위반행위규제법 제19조 ①: 질서위반행위가 종료된 날부터 5년이 지나면 과태료를 부과할 수 없다(제척기간). 선관위 요청 불이행(공직선거법 제261조 ⑥ 4호, 같은 조 ⑪은 제19조를 바꾸지
     * 않는다)과 저작권 명령·긴급차단 명령·정보 제공 명령 불이행, 계정 정지 통지·게시판 정지 게시·결과 통보 불이행(저작권법 제142조 ② 1호·4호·5호)의 과태료에 걸린다.
     */
    public static final Period FINE_IMPOSITION_LIMITATION = Period.ofYears(5);

    /** 행정소송법 제20조 ①: 취소소송은 처분등이 있음을 안 날(행정심판을 거치면 재결서 정본을 송달받은 날)부터 90일 안에 낸다(불변기간, ③). */
    public static final int ADMINISTRATIVE_SUIT_DAYS = 90;

    /** 행정소송법 제20조 ②: 처분등이 있은 날(행정심판을 거치면 재결이 있은 날)부터 1년이 지나면 취소소송을 낼 수 없다(정당한 사유가 있으면 예외). */
    public static final Period ADMINISTRATIVE_SUIT_MAX = Period.ofYears(1);

    /** 민법 제766조 ①: 불법행위로 인한 손해배상청구권은 피해자나 법정대리인이 손해와 가해자를 안 날부터 3년 동안 행사하지 않으면 시효로 소멸한다. */
    public static final Period TORT_CLAIM_PRESCRIPTION = Period.ofYears(3);

    /** 민법 제766조 ②: 불법행위를 한 날부터 10년이 지나도 같다. */
    public static final Period TORT_CLAIM_PRESCRIPTION_MAX = Period.ofYears(10);

    private ComplianceDefaults() {
    }

    private static SortedMap<Integer, PublicHolidays.LunarDates> lunarHolidayDates() {
        // 해마다 설날(음 1/1), 부처님오신날(음 4/8), 추석(음 8/15)의 양력 날짜
        String[][] days = {
                {"2026-02-17", "2026-05-24", "2026-09-25"}, {"2027-02-07", "2027-05-13", "2027-09-15"},
                {"2028-01-27", "2028-05-02", "2028-10-03"}, {"2029-02-13", "2029-05-20", "2029-09-22"},
                {"2030-02-03", "2030-05-09", "2030-09-12"}, {"2031-01-23", "2031-05-28", "2031-10-01"},
                {"2032-02-11", "2032-05-16", "2032-09-19"}, {"2033-01-31", "2033-05-06", "2033-09-08"},
                {"2034-02-19", "2034-05-25", "2034-09-27"}, {"2035-02-08", "2035-05-15", "2035-09-16"},
                {"2036-01-28", "2036-05-03", "2036-10-04"}, {"2037-02-15", "2037-05-22", "2037-09-24"},
                {"2038-02-04", "2038-05-11", "2038-09-13"}, {"2039-01-24", "2039-04-30", "2039-10-02"},
                {"2040-02-12", "2040-05-18", "2040-09-21"}, {"2041-02-01", "2041-05-07", "2041-09-10"},
                {"2042-01-22", "2042-05-26", "2042-09-28"}, {"2043-02-10", "2043-05-16", "2043-09-17"},
                {"2044-01-30", "2044-05-05", "2044-10-05"}, {"2045-02-17", "2045-05-24", "2045-09-25"},
                {"2046-02-06", "2046-05-13", "2046-09-15"}, {"2047-01-26", "2047-05-02", "2047-10-04"},
                {"2048-02-14", "2048-05-20", "2048-09-22"}, {"2049-02-02", "2049-05-09", "2049-09-11"},
                {"2050-01-23", "2050-05-28", "2050-09-30"}};
        TreeMap<Integer, PublicHolidays.LunarDates> dates = new TreeMap<>();
        for (String[] day : days) {
            LocalDate seollal = LocalDate.parse(day[0]);
            dates.put(seollal.getYear(), new PublicHolidays.LunarDates(seollal, LocalDate.parse(day[1]), LocalDate
                    .parse(day[2])));
        }
        return Collections.unmodifiableSortedMap(dates);
    }
}
