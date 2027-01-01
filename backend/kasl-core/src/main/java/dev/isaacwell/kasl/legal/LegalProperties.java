package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

/**
 * 운영 주체의 법적 성격({@code kasl.legal.*}). 답은 이 설정 파일에만 있다: 관리자 화면 "운영 주체의 법적 성격"은 보기만 한다. 답을 바꾸려면 개발자가 설정 파일을 고쳐 배포한다 (운영
 * 중에 바꾸면 이미 쌓인 데이터와 보류가 옛 답에 맞춰져 있어 검토가 필요하다). 일곱 질문과 판매({@code sales.kinds})에는 기본값이 없다: 새 사이트 생성기가 모두 묻고, 하나라도 없으면 환경과
 * 관계없이 앱이 시작하지 않는다. 고객에게 아직 확인하지 못했으면 우선 하나를 고르고 공개 전에 확인해 고친다.
 *
 * <pre>
 * kasl:
 *   legal:
 *     organization-type: nonprofit           # nonprofit | commercial (꼭 적는다. 공공기관·학교의 public은 지원 대상이 아니라 앱이 시작하지 않는다)
 *     child-protection-facilities: [none]    # 해당 없으면 [none], 해당하면 [school, academy] 처럼
 *     sensitive-membership: "no"             # "yes" | "no" (따옴표: YAML이 yes·no를 참·거짓으로 읽는다)
 *     telecom-business: "no"                 # "yes" | "no"
 *     damage-guarantee: below                # required | exempt | below
 *     ciso: designate                        # report | designate | not-provider
 *     preventive-measure-operator: "no"      # "yes" | "no" (telecom-business가 "no"면 적지 않아도 "no")
 *     # 물건이나 유료 서비스의 판매. kinds는 꼭 적는다: 팔지 않으면 [none]. 팔면 buyers, recurring도 꼭, hosting-provider는 운영 환경에서 꼭 적는다
 *     sales:
 *       kinds: [none]                        # [none] | goods(배송하는 물건), digital(디지털 콘텐츠), service(용역·이용권)
 *       buyers: members                      # members(회원만) | anyone(가입하지 않은 사람도)
 *       recurring: none                      # none | prorated-refund | period-end-or-refund (정기 결제를 해지한 뒤의 동작)
 *       hosting-provider: "…"                # 호스팅서비스 제공자 상호의 처음 값. 그 뒤에는 최고관리자가 바꾼다
 *     # 기록의 보관 기간 ({@link RetentionChoices}). 운영 환경에서는 꼭 적는다. 관리자 화면에서는 바꿀 수 없다
 *     records-retention-years: 3             # 처리 기록: 정보주체 요구·유출 통지·제공, 침해사고, 신고, 기관 요청 처리 경과(처리를 마친 뒤, 해)
 *     records-retention-reason: "…"          # 고른 이유(처리방침에 적힌다)
 *     request-documents-retention-months: 6  # 기관 요청의 요청자 연락처와 받은 서류(요청이 끝난 뒤, 달. 신고 모듈은 모든 환경에서 꼭)
 *     request-documents-retention-reason: "…"
 *     review-records-retention-years: 3      # 점검 기록(남긴 날부터, 해. 내부 관리계획에 적힌다)
 *     review-records-retention-reason: "…"
 *     access-log-keep-days: 93               # 방문자 접속 로그(날). telecom-business가 yes면 93 고정
 *     backup-retention-days: 60              # 백업 보관 날수. 백업이 없으면 0. 권장 인프라는 60
 *     # 처리방침에 개인정보처리자로 적히는 이름의 처음 값. 운영 환경에서는 꼭 적는다. 그 뒤에는 최고관리자가 사이트 설정에서 바꾼다
 *     processor-name: "데모재단"
 * </pre>
 *
 * <p>
 * {@code deployed-access-log-keep-days}는 사이트가 적지 않는다: 권장 인프라의 서버({@code kasl-render})가 {@code deploy/site.conf}의
 * {@code ACCESS_LOG_KEEP_DAYS}(앞단 프록시가 실제로 지우는 날수)를 환경 변수로 넣는다. 앱의 값과 다르면 앱이 시작하지 않는다.
 * {@code deployed-backup-keep-days}도 같다: 외부 PostgreSQL을 쓰는 서버만 {@code DB_BACKUP_KEEP_DAYS}(DBA의 백업이 남는 날수)와 파일 백업의 날수
 * 가운데 큰 값을 넣는다.
 *
 * <p>
 * 모르는 키(오타 등)가 있으면 앱이 시작하지 않는다: 적은 값이 조용히 쓰이지 않는 것을 막는다.
 *
 * @param organizationType
 *            운영 주체의 종류. {@code nonprofit}(민간 비영리, 종교 단체 포함)이나 {@code commercial}(영리). 기본값이 없다: 없거나
 *            {@code public}(공공기관·학교)이면 앱이 시작하지 않는다
 * @param childProtectionFacilities
 *            「아동·청소년의 성보호에 관한 법률」 제34조 ②의 신고의무 기관·시설 가운데 해당하는 것({@code school}, {@code academy} 등). 해당이 없으면
 *            {@code [none]}. 꼭 적는다. 빈 목록({@code []})은 적지 않은 것으로 본다
 * @param sensitiveMembership
 *            회원이라는 사실만으로 민감정보(개인정보 보호법 제23조 ①)가 드러나는지(종교 단체, 노동조합, 정당 등). 받는 값: {@code yes}, {@code no}. YAML이 참·거짓으로
 *            읽지 않게 따옴표로 감싼다. 꼭 적는다
 * @param telecomBusiness
 *            부가통신사업을 신고하거나 등록했거나, 신고 면제 대상인지(전기통신사업법 제22조). 받는 값: {@code yes}, {@code no}. YAML이 참·거짓으로 읽지 않게 따옴표로 감싼다.
 *            꼭 적는다
 * @param damageGuarantee
 *            손해배상책임 보장(개인정보 보호법 제39조의7)의 대상인지. {@code required}(대상), {@code exempt}(면제), {@code below}(기준에 들지 않음). 꼭
 *            적는다
 * @param ciso
 *            정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3). {@code report}(지정하고 신고), {@code designate}(지정만),
 *            {@code not-provider}(정보통신서비스 제공자가 아님). 꼭 적는다
 * @param preventiveMeasureOperator
 *            사전조치의무사업자인지(전기통신사업법 시행령 제30조의6 ①). 받는 값: {@code yes}, {@code no}. YAML이 참·거짓으로 읽지 않게 따옴표로 감싼다.
 *            {@code kasl.legal.telecom-business}가 {@code no}면 적지 않아도 "아니요"다. 아니면 꼭 적는다
 * @param sales
 *            물건이나 유료 서비스의 판매. {@code kinds}를 꼭 적는다(팔지 않으면 {@code [none]}). 관리자에게는 묻지 않는다
 * @param recordsRetentionYears
 *            처리 기록(정보주체 요구·유출 통지·제공 기록, 침해사고 기록, 신고 기록, 기관 요청 처리 경과)을 처리를 마친 뒤 두는 기간(년). 1~10, 권장 3. 없으면 운영 환경에서 시작하지
 *            않는다
 * @param recordsRetentionReason
 *            처리 기록의 보관 기간({@code kasl.legal.records-retention-years})을 고른 이유. 처리방침에 적힌다. 최대 300자. 없으면 운영 환경에서 시작하지 않는다
 * @param requestDocumentsRetentionMonths
 *            기관 요청의 요청자 연락처와 받은 서류를 요청이 끝난 뒤 두는 기간(개월). 1~120이고 처리 기록의 보관 기간보다 길 수 없다. 기본값이 없다: 신고 모듈을 켠 사이트는 모든 환경에서 꼭
 *            적는다
 * @param requestDocumentsRetentionReason
 *            기관 요청 서류의 보관 기간({@code kasl.legal.request-documents-retention-months})을 고른 이유. 처리방침에 적힌다. 최대 300자. 그 기간을
 *            적었으면 운영 환경에서 꼭 적는다
 * @param reviewRecordsRetentionYears
 *            점검 기록을 남긴 날부터 두는 기간(년). 1~10, 권장 3. 정기 권한 점검의 기록은 더 짧게 적어도 3년을 둔다(안전성 확보조치 기준 제5조 ③). 없으면 운영 환경에서 시작하지 않는다
 * @param reviewRecordsRetentionReason
 *            점검 기록의 보관 기간({@code kasl.legal.review-records-retention-years})을 고른 이유. 내부 관리계획에 적힌다. 최대 300자. 없으면 운영 환경에서
 *            시작하지 않는다
 * @param accessLogKeepDays
 *            방문자 접속 로그를 두는 기간(일). 1~3650, 권장 93. {@code kasl.legal.telecom-business}가 {@code yes}면 93일로 고정하고(통신비밀보호법
 *            시행령 제41조 ② 2호), {@code yes}가 아니면 운영 환경에서 꼭 적는다
 * @param deployedAccessLogKeepDays
 *            서버가 넣는 값: 앞단 프록시가 방문자 접속 로그를 실제로 지우는 기간(일). 사이트가 적지 않는다. {@code kasl.legal.access-log-keep-days}와 다르면 앱이
 *            시작하지 않는다
 * @param backupRetentionDays
 *            삭제한 정보가 백업에 남는 최대 기간(일). 처리방침의 파기 항목에 적힌다(개인정보 보호법 제30조 ① 3의2호). 0~3650, 백업이 없으면 0. 운영 환경에서는 꼭 적는다. 권장
 *            인프라는 60일이다
 * @param deployedBackupKeepDays
 *            서버가 넣는 값: 외부 PostgreSQL에서 지운 정보가 백업에 실제로 남는 기간(일). 사이트가 적지 않는다. {@code kasl.legal.backup-retention-days}와
 *            다르면 앱이 시작하지 않는다
 * @param processorName
 *            처리방침에 개인정보처리자로 적히는 이름의 처음 값. 그 뒤에는 최고관리자가 사이트 설정에서 바꾼다. 운영 환경에서는 꼭 적는다
 */
@ConfigurationProperties(prefix = "kasl.legal", ignoreUnknownFields = false)
@Validated
public record LegalProperties(OrganizationType organizationType,
        List<ChildProtectionFacility> childProtectionFacilities,
        SensitiveMembership sensitiveMembership, TelecomBusiness telecomBusiness, DamageGuarantee damageGuarantee,
        CisoDesignation ciso, PreventiveMeasureOperator preventiveMeasureOperator, Sales sales,
        @Nullable Integer recordsRetentionYears, @Nullable String recordsRetentionReason,
        @Nullable Integer requestDocumentsRetentionMonths, @Nullable String requestDocumentsRetentionReason,
        @Nullable Integer reviewRecordsRetentionYears, @Nullable String reviewRecordsRetentionReason,
        @Nullable Integer accessLogKeepDays, @Nullable Integer deployedAccessLogKeepDays,
        @Nullable Integer backupRetentionDays, @Nullable Integer deployedBackupKeepDays,
        @Nullable String processorName) {

    /** 운영 주체의 종류가 공공기관·학교일 때의 오류 문구(개발자가 보는 시작 오류). 새 사이트 생성기와 배포 점검의 안내와 뜻을 맞춘다. */
    static final String PUBLIC_ORGANIZATION_TYPE = "kasl.legal.organization-type이 public(공공기관·학교)입니다. 공공기관과 학교는 "
            + "KASL의 지원 대상이 아니어서 앱이 시작하지 않습니다. 공공 발주는 보통 전자정부 표준프레임워크(https://www.egovframe.go.kr/)와 "
            + "KRDS(https://www.krds.go.kr/)의 적용을 요구하므로 발주 조건을 확인하고 그쪽을 검토하세요. 또 「공공기록물 관리에 관한 법률」은 "
            + "기록물을 정해진 절차를 거쳐서만 폐기하게 하는데(제27조 ①, 어기면 제50조 2호의 형벌) KASL은 보관 기간이 지난 개인정보를 자동으로 "
            + "파기합니다. 공공기관의 범위는 같은 법 제3조 1호와 시행령 제3조(국가기관·지방자치단체, 「공공기관의 운영에 관한 법률」 제4조의 기관, "
            + "지방공사·지방공단, 지방자치단체 출자·출연기관, 특별법으로 설립한 법인, 법률에 따라 설립된 각급 학교)입니다. 민간 회사·단체면 "
            + "nonprofit(민간 비영리, 종교 단체 포함)이나 commercial(영리)로 수정하세요";

    /** 운영 주체의 종류가 받는 값이 아닐 때의 오류 문구 앞부분(개발자가 보는 시작 오류). */
    static final String UNKNOWN_ORGANIZATION_TYPE = "kasl.legal.organization-type의 값을 받지 않습니다(nonprofit, commercial 가운데 "
            + "하나): ";

    /** 질문 2에 해당 없음과 기관·시설을 함께 적었을 때의 오류 문구. */
    static final String NONE_WITH_FACILITIES = "kasl.legal.child-protection-facilities에 none(해당 없음)과 다른 값을 함께 지정했습니다. "
            + "해당하는 기관·시설이 없으면 [none]만, 있으면 그 값만 지정하세요";

    /** 운영 주체의 법적 성격에 답이 빠졌을 때의 오류 문구 앞부분. 뒤에 빠진 질문을 모두 적는다. */
    static final String MISSING_ANSWERS = "운영 주체의 법적 성격(kasl.legal)에 답하지 않은 질문이 있어 앱을 시작할 수 없습니다. 답변을 설정 파일에 지정하세요: ";

    /** 팔지 않음과 파는 것을 함께 적었을 때의 오류 문구. */
    static final String SALES_NONE_WITH_KINDS = "kasl.legal.sales.kinds에 none(팔지 않음)과 다른 값을 함께 지정했습니다. 물건이나 유료 "
            + "서비스를 팔지 않으면 [none]만, 팔면 파는 것(goods, digital, service)만 지정하세요";

    /** 팔지 않는다면서 판매의 다른 설정을 적었을 때의 오류 문구 앞부분. 뒤에 그 키를 적는다. */
    static final String SALES_NONE_WITH_SETTINGS = "kasl.legal.sales.kinds가 [none](팔지 않음)인데 판매하는 사이트의 설정이 있습니다. "
            + "팔면 kinds에 goods, digital, service 가운데 해당하는 것을 지정하고, 팔지 않으면 다음을 삭제하세요: ";

    /** 파는데 판매의 나머지 설정이 없을 때의 오류 문구 앞부분. 뒤에 빠진 키와 값을 적는다. */
    static final String SALES_MISSING = "물건이나 유료 서비스를 판매하는 사이트의 설정(kasl.legal.sales)이 없어 앱을 시작할 수 없습니다. 설정 파일에 지정하세요: ";

    /**
     * 물건이나 유료 서비스의 판매({@code kasl.legal.sales}). 국내 사업자가 자기 상품이나 서비스를 직접 파는 경우만 지원한다. 장터(통신판매중개), 방문판매·전화권유판매·다단계판매,
     * 위약금이 있거나 약정 기간을 채워야 하는 계약, 해지해도 환급하지 않는 방법만 있는 정기 결제, 판매자가 대금을 직접 나누어 받는 할부와 선불식 할부, 상품권과 돈을 받고 충전하는 포인트,
     * 식품·의약품·주류처럼 따로 허가나 신고가 필요한 품목, 해외 사업자의 판매는 지원하지 않는다({@code docs/site-guide/selling.md} "지원하지 않는 판매"). 구매자가 결제
     * 화면에서 고르는 신용카드 할부는 지원하고, 무료로 주고 이 사이트에서만 쓰는 적립금은 지원하지 않는 판매가 아니다.
     *
     * @param kinds
     *            파는 것의 종류. {@code goods}(배송하는 물건), {@code digital}(내려받거나 온라인으로 쓰는 디지털 콘텐츠), {@code service}(용역·이용권) 가운데
     *            해당하는 것. 팔지 않으면 {@code [none]}. 꼭 적는다. 빈 목록({@code []})은 적지 않은 것으로 본다
     * @param buyers
     *            주문할 수 있는 사람. {@code members}(회원만, 회원 모듈이 있어야 한다), {@code anyone}(가입하지 않은 사람도). 팔면 꼭 적는다
     * @param recurring
     *            정기 결제와 해지한 뒤의 동작. {@code none}(정기 결제 없음), {@code prorated-refund}(바로 끝내고 이용하지 않은 만큼 환급),
     *            {@code period-end-or-refund}(결제한 기간까지 이용하고 끝내거나, 구매자가 원하면 바로 끝내고 이용하지 않은 만큼 환급). 팔면 꼭 적는다
     * @param hostingProvider
     *            호스팅서비스 제공자 상호의 처음 값(전자상거래법 시행령 제11조의4). 그 뒤에는 최고관리자가 사업자 정보 화면에서 바꾼다. 파는 사이트는 운영 환경에서 꼭 적는다
     */
    public record Sales(@Nullable List<SalesKind> kinds, @Nullable SalesBuyers buyers,
            @Nullable RecurringPayment recurring, @Nullable String hostingProvider) {

        /** 팔지 않는다. */
        public static final Sales NONE = new Sales(List.of(SalesKind.NONE), null, null, null);

        /**
         * 목록을 고칠 수 없게 복사하고 빈 상호는 없는 것으로 본다.
         */
        public Sales {
            kinds = kinds == null ? null : List.copyOf(kinds);
            hostingProvider = hostingProvider == null || hostingProvider.isBlank() ? null : hostingProvider.strip();
        }

        /** 종류를 적었는지. */
        boolean answered() {
            return kinds != null && !kinds.isEmpty();
        }

        /**
         * 선언을 읽는다.
         *
         * @throws IllegalStateException
         *             서로 어긋나거나 빠진 것이 있을 때
         */
        SiteSales declared() {
            List<SalesKind> declared = kinds == null ? List.of() : kinds;
            if (declared.contains(SalesKind.NONE)) {
                if (declared.stream()
                        .anyMatch(kind -> kind != SalesKind.NONE)) {
                    throw new IllegalStateException(SALES_NONE_WITH_KINDS);
                }
                List<String> extra = new ArrayList<>();
                missing(extra, buyers == null, "kasl.legal.sales.buyers");
                missing(extra, recurring == null, "kasl.legal.sales.recurring");
                missing(extra, hostingProvider == null, "kasl.legal.sales.hosting-provider");
                if (!extra.isEmpty()) {
                    throw new IllegalStateException(SALES_NONE_WITH_SETTINGS + String.join(", ", extra));
                }
                return SiteSales.NONE;
            }
            if (buyers == null || recurring == null) {
                List<String> absent = new ArrayList<>();
                missing(absent, buyers != null, "kasl.legal.sales.buyers(주문할 수 있는 사람): members(회원만) | anyone(가입하지 않은 "
                        + "사람도)");
                missing(absent, recurring != null, "kasl.legal.sales.recurring(정기 결제): none(없음) | "
                        + "prorated-refund(해지하면 바로 끝내고 이용하지 않은 만큼 환급) | period-end-or-refund(해지하면 결제한 "
                        + "기간까지 이용하고, 구매자가 원하면 바로 끝내고 이용하지 않은 만큼 환급)");
                throw new IllegalStateException(SALES_MISSING + String.join("; ", absent));
            }
            return new SiteSales(declared, buyers, recurring);
        }
    }

    /**
     * 설정 파일을 읽는다. 운영 주체의 종류는 글자로 받아 직접 가린다: 공공기관·학교({@code public})거나 받지 않는 값이면 무엇을 적어야 하는지 알리는 오류로 앱이 시작하지 않는다. 일곱 질문
     * 가운데 답이 없는 것은 모아서 한 번에 알린다. 질문 7은 질문 4가 "아니요"면 적지 않아도 "아니요"다(시행령 제30조의6 ①은 부가통신사업을 신고하거나 등록한 자다).
     *
     * @throws IllegalStateException
     *             답이 없거나 받지 않는 값일 때
     */
    @ConstructorBinding
    public LegalProperties(@Nullable String organizationType,
            @Nullable List<ChildProtectionFacility> childProtectionFacilities,
            @Nullable SensitiveMembership sensitiveMembership, @Nullable TelecomBusiness telecomBusiness,
            @Nullable DamageGuarantee damageGuarantee, @Nullable CisoDesignation ciso,
            @Nullable PreventiveMeasureOperator preventiveMeasureOperator, @Nullable Sales sales,
            @Nullable Integer recordsRetentionYears,
            @Nullable String recordsRetentionReason,
            @Nullable Integer requestDocumentsRetentionMonths, @Nullable String requestDocumentsRetentionReason,
            @Nullable Integer reviewRecordsRetentionYears, @Nullable String reviewRecordsRetentionReason,
            @Nullable Integer accessLogKeepDays, @Nullable Integer deployedAccessLogKeepDays,
            @Nullable Integer backupRetentionDays, @Nullable Integer deployedBackupKeepDays,
            @Nullable String processorName) {
        this(answers(organizationType, childProtectionFacilities, sensitiveMembership, telecomBusiness,
                damageGuarantee, ciso, preventiveMeasureOperator, sales), sales == null ? Sales.NONE : sales,
                recordsRetentionYears, recordsRetentionReason,
                requestDocumentsRetentionMonths, requestDocumentsRetentionReason, reviewRecordsRetentionYears,
                reviewRecordsRetentionReason, accessLogKeepDays, deployedAccessLogKeepDays, backupRetentionDays,
                deployedBackupKeepDays, processorName);
    }

    private LegalProperties(SiteLegalProfile profile, Sales sales, @Nullable Integer recordsRetentionYears,
            @Nullable String recordsRetentionReason,
            @Nullable Integer requestDocumentsRetentionMonths, @Nullable String requestDocumentsRetentionReason,
            @Nullable Integer reviewRecordsRetentionYears, @Nullable String reviewRecordsRetentionReason,
            @Nullable Integer accessLogKeepDays, @Nullable Integer deployedAccessLogKeepDays,
            @Nullable Integer backupRetentionDays, @Nullable Integer deployedBackupKeepDays,
            @Nullable String processorName) {
        this(profile.organizationType(), profile.childProtectionFacilities(), profile.sensitiveMembership(),
                profile.telecomBusiness(), profile.damageGuarantee(), profile.ciso(),
                profile.preventiveMeasureOperator(), sales, recordsRetentionYears, recordsRetentionReason,
                requestDocumentsRetentionMonths, requestDocumentsRetentionReason, reviewRecordsRetentionYears,
                reviewRecordsRetentionReason, accessLogKeepDays, deployedAccessLogKeepDays, backupRetentionDays,
                deployedBackupKeepDays, processorName);
    }

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public LegalProperties {
        childProtectionFacilities = List.copyOf(childProtectionFacilities);
    }

    /** 일곱 답과 판매의 선언을 읽는다. 빠진 답은 모두 모아 알린다. */
    private static SiteLegalProfile answers(@Nullable String organizationType,
            @Nullable List<ChildProtectionFacility> facilities, @Nullable SensitiveMembership sensitive,
            @Nullable TelecomBusiness telecom, @Nullable DamageGuarantee damage, @Nullable CisoDesignation ciso,
            @Nullable PreventiveMeasureOperator preventive, @Nullable Sales sales) {
        OrganizationType type = organizationType == null || organizationType.isBlank()
                ? null
                : organizationType(organizationType);
        PreventiveMeasureOperator operator = preventive == null && telecom == TelecomBusiness.NO
                ? PreventiveMeasureOperator.NO
                : preventive;
        if (type == null || facilities == null || facilities.isEmpty() || sensitive == null || telecom == null
                || damage == null || ciso == null || operator == null || sales == null || !sales.answered()) {
            List<String> missing = new ArrayList<>();
            missing(missing, type != null, "organization-type(질문 1, 운영 주체의 종류): nonprofit(민간 비영리, 종교 단체 포함) | "
                    + "commercial(영리)");
            missing(missing, facilities != null && !facilities.isEmpty(),
                    "child-protection-facilities(질문 2, 아청법 제34조 ②의 "
                            + "기관·시설): 해당하는 것을 [school, academy]처럼, 없으면 [none]");
            missing(missing, sensitive != null,
                    "sensitive-membership(질문 3, 회원이라는 사실만으로 민감정보가 드러나는지): \"yes\" | \"no\"");
            missing(missing, telecom != null, "telecom-business(질문 4, 부가통신사업의 신고·등록이나 신고 면제): \"yes\" | \"no\"");
            missing(missing, damage != null, "damage-guarantee(질문 5, 손해배상책임 보장의 대상): required | exempt | below");
            missing(missing, ciso != null, "ciso(질문 6, 정보보호 최고책임자): report | designate | not-provider");
            missing(missing, operator != null, "preventive-measure-operator(질문 7, 사전조치의무사업자): \"yes\" | \"no\""
                    + "(telecom-business가 \"no\"면 지정하지 않아도 됩니다)");
            missing(missing, sales != null && sales.answered(),
                    "sales.kinds(물건이나 유료 서비스의 판매): 팔지 않으면 [none], 팔면 goods(배송하는 물건), digital(디지털 콘텐츠), "
                            + "service(용역·이용권) 가운데 해당하는 것을 [goods, digital]처럼");
            throw new IllegalStateException(MISSING_ANSWERS + String.join("; ", missing));
        }
        if (facilities.size() > 1 && facilities.contains(ChildProtectionFacility.NONE)) {
            throw new IllegalStateException(NONE_WITH_FACILITIES);
        }
        return new SiteLegalProfile(type, facilities, sensitive, telecom, damage, ciso, operator, sales.declared());
    }

    private static void missing(List<String> missing, boolean answered, String question) {
        if (!answered) {
            missing.add(question);
        }
    }

    /**
     * 설정 파일의 글자를 운영 주체의 종류로 읽는다. 대소문자는 가리지 않는다.
     *
     * @throws IllegalStateException
     *             공공기관·학교({@code public})거나 받지 않는 값일 때
     */
    static OrganizationType organizationType(String value) {
        String code = value.strip()
                .toLowerCase(Locale.ROOT);
        if (code.equals("public")) {
            throw new IllegalStateException(PUBLIC_ORGANIZATION_TYPE);
        }
        for (OrganizationType type : OrganizationType.values()) {
            if (type.code()
                    .equals(code)) {
                return type;
            }
        }
        throw new IllegalStateException(UNKNOWN_ORGANIZATION_TYPE + value);
    }

    /** 설정 파일의 답. */
    @ModuleApi
    public SiteLegalProfile profile() {
        return new SiteLegalProfile(organizationType, childProtectionFacilities, sensitiveMembership,
                telecomBusiness, damageGuarantee, ciso, preventiveMeasureOperator, sales.declared());
    }
}
