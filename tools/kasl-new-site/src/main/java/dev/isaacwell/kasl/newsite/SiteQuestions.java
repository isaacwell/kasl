package dev.isaacwell.kasl.newsite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.SiteQuestion.Choice;
import dev.isaacwell.kasl.newsite.SiteQuestion.Input;
import dev.isaacwell.kasl.newsite.SiteQuestion.SkipRule;

/**
 * 새 사이트의 질문과 검증.
 *
 * <p>
 * 값은 파일 여러 종류(YAML, JSON, properties, 이름=값 설정, 자바·타입스크립트, 마크다운)에 그대로 들어간다. 그래서 어느 파일에서도 특별한 뜻이 없는 글자만 받는다. 사이트 이름만 따옴표도
 * 받고, 따옴표는 JSON·타입스크립트 문자열에 넣는 자리에서 이스케이프한다. 모든 값에 길이 상한이 있다. 사이트 코드는 자바 예약어와 YAML이 참·거짓·없음으로 읽는 낱말이면 안 된다. Java 패키지는
 * 묻지 않고 도메인에서 만든다({@link SitePackages}).
 *
 * <p>
 * 묻지 않는 것: KASL 버전은 이 생성기의 버전이다. 배포·백업 방식은 권장 인프라의 설정이라 생성기가 {@code deploy/site.conf}에 기본값으로 적는다. 서버 규모는 서버마다
 * {@code ./kasl ops add server}에서 정한다.
 *
 * <p>
 * 관리자 주소와 첫 관리자 아이디는 비워 두면 무작위로 만든다({@link SiteInit}). 명령줄은 실행한 PC에서, 웹 생성기는 서버에서 만든다. 서버가 지킬 조건은 {@link SiteInit}에 있다.
 *
 * <p>
 * 명령줄은 {@link #resolve}로 빠진 답을 묻거나 한꺼번에 알리고, 웹 생성기는 {@link #asked}(지금 물을 질문), {@link #validate(String, String, Map)}(답
 * 하나), {@link #check}(전체)를 쓴다. 질문, 건너뛰는 규칙, 값의 검증은 둘이 같다.
 */
public final class SiteQuestions {

    public static final String SITE_CODE = "site_code";
    public static final String SITE_NAME = "site_name";
    public static final String SITE_DOMAIN = "site_domain";
    public static final String MEDIA_DOMAIN = "media_domain";
    /**
     * 백엔드의 Java 패키지. 묻지 않고 본 사이트 도메인에서 만든다({@link SitePackages#fromDomain}). 질문이 아니지만 {@code --set}·답변 파일로 주면 그 값을 검증만
     * 하고 쓴다.
     */
    public static final String PACKAGE_NAME = "package_name";
    public static final String ADMIN_PATH = "admin_path";
    public static final String ADMIN_USERNAME = "admin_username";
    /** 권장 인프라를 쓰는가: {@link #INFRA_VALUES}. 사이트의 {@code gradle.properties}에 {@code kaslInfra}로 적는다. */
    public static final String INFRA = "infra";
    /** {@link #INFRA}의 값: 권장 인프라를 쓴다. 기본값이다. */
    public static final String INFRA_RECOMMENDED = "recommended";
    /** {@link #INFRA}의 값: 쓰지 않는다(운영 환경은 기관이 갖춘다). */
    public static final String INFRA_NONE = "none";
    /** {@link #INFRA}가 받는 값. 사이트 Gradle 플러그인의 {@code kaslInfra} 값과 같게 둔다. */
    public static final List<String> INFRA_VALUES = List.of(INFRA_RECOMMENDED, INFRA_NONE);

    /**
     * 사이트 저장소의 CI를 어디서 돌리나: {@link SiteCi}의 값. 사이트의 {@code gradle.properties}에 {@code kaslCi}로 적는다. 저장소를 어디에 두는지는 만드는
     * 사람만 알아서 기본값이 없다(틀린 기본값은 아무 일도 하지 않는 워크플로 파일을 남긴다).
     */
    public static final String CI = "ci";

    private static final String CI_ABOUT = """
            # 왜 묻나요?
            CI 워크플로 파일은 저장소를 두는 곳마다 자리와 형식이 다릅니다. 저장소를 두는 곳과 맞지 않는 파일은
            아무 일도 하지 않아, 검사가 도는 줄 알고 지나치게 됩니다. 그래서 고른 곳의 파일만 만듭니다.
            # 어느 값이든 같은 것
            검사 내용은 ./kasl check all 하나입니다(빌드와 테스트, 비밀 값 유출, 정적 분석, 이미지 취약점).
            CI는 배포하지 않고 비밀 값을 갖지 않습니다.
            # 나중에 바꿀 수 있습니다
            gradle.properties의 kaslCi를 고치고 ./kasl upgrade를 실행합니다(고른 곳의 파일을 만들고
            앞의 것을 지웁니다).
            # 이 답으로 바뀌는 것
            gradle.properties의 kaslCi, CI 워크플로 파일(.github/workflows/ci.yml 또는
            .forgejo/workflows/ci.yml과 .forgejo/actionlint.yaml), README와 CLAUDE.md의 CI 안내.
            """;

    private static final Input CI_INPUT = choose(
            new Choice("github", "GitHub Actions, GitHub이 주는 러너",
                    "GitHub이 주는 러너(ubuntu-24.04) 전용입니다. 직접 둔 러너(self-hosted)를 쓰려면 none을 고르고 워크플로를 직접 만듭니다."
                            + " main에 push하면 테스트가 두 번 돕니다(빌드 작업과 이미지 작업). 비공개 저장소는 사용 시간에 요금이 듭니다."),
            new Choice("forgejo", "Forgejo Actions, 직접 둔 러너",
                    "직접 둔 Forgejo 러너(라벨 docker)에서 돕니다. 러너에 JDK 25, Node.js, uv와 컨테이너 소켓이 있어야 합니다."),
            new Choice("none", "KASL이 CI 파일을 만들지 않음: CI가 없거나 직접 만듦",
                    "KASL이 CI 파일을 만들지 않습니다. 직접 둔 CI가 없다면 push 전에 ./kasl check all을 직접 실행합니다."
                            + " GitLab처럼 다른 곳의 CI를 직접 만들 때도 none입니다(작업마다 ./kasl check all --only <단계>를 부릅니다)."));

    /**
     * 사이트를 운영하는 언어: {@link #LOCALES_VALUES}. 앱의 {@code kasl.i18n.locales}, 프론트의 사이트 설정과 사전({@code src/i18n.ts}), 영어면
     * 백엔드 사전 {@code messages/site_en.properties}에 들어간다.
     */
    public static final String LOCALES = "site_locales";
    /** {@link #LOCALES}의 값: 한국어만. 기본값이다. */
    public static final String LOCALES_KO = "ko";
    /** {@link #LOCALES}의 값: 한국어와 영어. */
    public static final String LOCALES_KO_EN = "ko,en";
    /** {@link #LOCALES}가 받는 값. */
    public static final List<String> LOCALES_VALUES = List.of(LOCALES_KO, LOCALES_KO_EN);

    private static final String LOCALES_ABOUT = """
            # 왜 묻나요?
            운영하는 언어마다 글을 따로 씁니다. 한 언어로 쓴 글은 그 언어의 화면에만 보입니다. 영어를 함께
            운영하면 화면의 고정 문구(메뉴, 푸터, 고정 페이지)도 언어마다 사전에 적습니다.
            # 나중에 바꿀 수 있습니다
            언어는 나중에 켤 수 있습니다(application.yaml의 kasl.i18n.locales와 프론트 사전
            src/i18n.ts). 켠 뒤에는 언어마다 글이 따로 쌓입니다. 언어를 끄면 그 언어의 글은 공개 화면에서 사라지지만 지우지
            않고 남깁니다(관리자 화면에 점검 알림이 표시됩니다).
            # 이 답으로 바뀌는 것
            application.yaml의 kasl.i18n.locales, 프론트의 사이트 설정과 사전(src/i18n.ts의 영어 사전),
            백엔드 사전 messages/site_en.properties. 관리자 화면의 목록에는 언어가 둘 이상일 때만 언어 열과 언어 필터가 보입니다.
            # 개발에 미치는 것
            한국어와 영어면 화면 문구를 더할 때마다 영어 사전에도 같은 키를 둡니다(빠지면 타입 오류).
            """;

    /**
     * 공개 화면의 다크 모드: {@link #THEME_DARK_VALUES}. 앱의 {@code kasl.theme.dark}와 프론트의 빌드 설정
     * {@code src/generated/build-settings.ts}에 들어간다.
     */
    public static final String THEME_DARK = "theme_dark";
    /** {@link #THEME_DARK}의 값: 두지 않는다(밝은 테마만). 기본값이다. */
    public static final String THEME_DARK_OFF = "off";
    /** {@link #THEME_DARK}의 값: 방문자 기기의 설정을 따른다. */
    public static final String THEME_DARK_SYSTEM = "system";
    /** {@link #THEME_DARK}의 값: 기기의 설정을 따르고 머리글의 "화면 모드" 메뉴에서도 고른다. */
    public static final String THEME_DARK_SYSTEM_WITH_TOGGLE = "system-with-toggle";
    /** {@link #THEME_DARK}가 받는 값. 앱의 {@code kasl.theme.dark}가 받는 값과 같게 둔다. */
    public static final List<String> THEME_DARK_VALUES = List.of(THEME_DARK_OFF, THEME_DARK_SYSTEM,
            THEME_DARK_SYSTEM_WITH_TOGGLE);

    private static final String THEME_DARK_ABOUT = """
            # 왜 묻나요?
            공개 화면은 기관의 디자인이라 어두운 테마를 둘지는 사이트가 고릅니다. 켜면 웹 접근성 인증 심사에서
            어두운 테마도 보므로 두 테마 모두 글자 대비와 초점 표시 기준을 지켜야 하고, 디자인(색, 로고, 이미지)도 두 테마로
            확인해야 합니다. 빌드의 대비 검사도 두 테마를 모두 봅니다.
            # 어느 값이든 같은 것
            관리자 화면에는 늘 다크 모드가 있습니다. 글자와 테두리를 진하게 하는 "선명하게"는 모든
            사이트의 공개 화면 머리글에 있습니다.
            # 나중에 바꿀 수 있습니다
            application.yaml의 kasl.theme.dark를 고치고 다시 빌드합니다(./kasl build가 프론트의
            빌드 설정을 다시 만듭니다. 바뀐 파일을 함께 커밋합니다).
            # 이 답으로 바뀌는 것
            application.yaml의 kasl.theme.dark, 프론트의 빌드 설정(src/generated/build-settings.ts).
            """;

    /** 기관의 법적 성격 질문 1: 기관의 종류. */
    public static final String LEGAL_ORGANIZATION_TYPE = "legal_organization_type";

    /** 기관의 법적 성격 질문 2: 아청법 제34조 ②의 기관·시설(쉼표로 여럿, 없으면 none). */
    public static final String LEGAL_CHILD_PROTECTION = "legal_child_protection";

    /** 기관의 법적 성격 질문 3: 회원이라는 사실만으로 민감정보가 드러나는가. */
    public static final String LEGAL_SENSITIVE_MEMBERSHIP = "legal_sensitive_membership";

    /** 기관의 법적 성격 질문 4: 부가통신사업자인가(신고했거나 신고한 것으로 보는 경우). */
    public static final String LEGAL_TELECOM_BUSINESS = "legal_telecom_business";

    /** 기관의 법적 성격 질문 5: 손해배상책임 보장(개인정보 보호법 제39조의7)의 대상인가. */
    public static final String LEGAL_DAMAGE_GUARANTEE = "legal_damage_guarantee";

    /**
     * 개인정보처리자의 이름: 처리방침에 개인정보처리자로 적히는 이름(법인이면 등기된 이름). 사이트 이름과 다를 수 있어 기본값을 두지 않는다. 앱의
     * {@code kasl.legal.processor-name}에 처음 값으로 적히고, 그 뒤에는 최고관리자가 사이트 설정에서 바꾼다.
     */
    public static final String LEGAL_PROCESSOR_NAME = "legal_processor_name";

    /** 처리자 이름의 최대 길이. 앱의 {@code PolicyContacts.MAX_NAME}과 같게 둔다. */
    public static final int PROCESSOR_NAME_MAX = 100;

    /**
     * 지운 개인정보가 백업에 남는 최대 날수. 처리방침의 파기 항목에 적힌다. 권장 인프라를 쓰면 묻지 않고 {@link #RECOMMENDED_BACKUP_DAYS}다. 쓰지 않으면 기관의 백업 방식에 따라
     * 답한다(0은 백업 없음).
     */
    public static final String LEGAL_BACKUP_RETENTION_DAYS = "legal_backup_retention_days";

    /** 권장 인프라의 백업이 남는 최대 날수. 앱의 {@code ComplianceDefaults.BACKUP_RETENTION_MAX_DAYS}와 같게 둔다. */
    public static final String RECOMMENDED_BACKUP_DAYS = "60";

    /** 기관의 법적 성격 질문 6: 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3). */
    public static final String LEGAL_CISO = "legal_ciso";

    /**
     * 기관의 법적 성격 질문 7: 사전조치의무사업자(전기통신사업법 시행령 제30조의6 ①)인가. 질문 4가 no면 묻지 않고 no다.
     */
    public static final String LEGAL_PREVENTIVE_MEASURE = "legal_preventive_measure_operator";

    /** 물건이나 유료 서비스의 판매: 파는 것의 종류. 팔지 않으면 {@link #NONE}이고 나머지 세 질문을 묻지 않는다. 앱의 {@code kasl.legal.sales.kinds}. */
    public static final String LEGAL_SALES_KINDS = "legal_sales_kinds";

    /** 주문할 수 있는 사람. 파는 사이트에만 묻는다. */
    public static final String LEGAL_SALES_BUYERS = "legal_sales_buyers";

    /** 정기 결제와 해지한 뒤의 동작. 파는 사이트에만 묻는다. */
    public static final String LEGAL_SALES_RECURRING = "legal_sales_recurring";

    /** 호스팅서비스 제공자 상호의 처음 값. 파는 사이트에만 묻는다. */
    public static final String LEGAL_SALES_HOSTING_PROVIDER = "legal_sales_hosting_provider";

    /** 파는 사이트에만 묻는 질문. */
    static final List<String> SALES_DETAILS = List.of(LEGAL_SALES_BUYERS, LEGAL_SALES_RECURRING,
            LEGAL_SALES_HOSTING_PROVIDER);

    /** 파는 것의 종류의 값(앱의 {@code SalesKind}와 같게 둔다). */
    public static final List<String> SALES_KIND_VALUES = List.of("goods", "digital", "service");

    /** 주문할 수 있는 사람의 값(앱의 {@code SalesBuyers}와 같게 둔다). */
    public static final List<String> SALES_BUYERS_VALUES = List.of("members", "anyone");

    /** 정기 결제의 값(앱의 {@code RecurringPayment}와 같게 둔다). */
    public static final List<String> SALES_RECURRING_VALUES = List.of("none", "prorated-refund",
            "period-end-or-refund");

    /**
     * 사전조치의무사업자의 불법촬영물등 신고 기록 보관 하한(해, 유통방지 고시 제5조 ④). 처리 기록을 이보다 짧게 골라도 불법촬영물등 신고는 이 해만큼 둔다. 앱의
     * {@code ComplianceDefaults.PREVENTIVE_REPORT_RECORDS_YEARS}와 같게 둔다(KASL의 test new-site가 비교한다).
     */
    public static final int PREVENTIVE_REPORT_RECORDS_YEARS = 3;

    /**
     * 정기 권한 점검 기록의 보관 하한(해, 안전성 확보조치 기준 고시 제5조 ③). 점검 기록을 이보다 짧게 골라도 정기 권한 점검은 이 해만큼 둔다. 앱의
     * {@code ComplianceDefaults.ACCESS_RIGHTS_RECORD_RETENTION}과 같게 둔다(KASL의 test new-site가 비교한다).
     */
    public static final int ACCESS_RIGHTS_RECORD_YEARS = 3;

    /**
     * 기록의 보관 기간 1: 처리 기록(정보주체 요구·유출 통지·제공 기록, 신고 기록, 기관 요청 처리 경과)을 처리를 마친 뒤 두는 해.
     */
    public static final String LEGAL_RECORDS_RETENTION_YEARS = "legal_records_retention_years";

    /** 기록의 보관 기간 1의 이유(처리방침의 정보주체 기록 행과 신고 행에 적힌다). */
    public static final String LEGAL_RECORDS_RETENTION_REASON = "legal_records_retention_reason";

    /**
     * 기록의 보관 기간 2: 기관 요청의 요청자 연락처와 받은 서류를 요청이 끝난 뒤 두는 달. 기본값이 없다. 신고 모듈을 쓰지 않으면 {@link #LATER}(지금 정하지 않음)로 둘 수 있다.
     */
    public static final String LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS = "legal_request_documents_retention_months";

    /** 기록의 보관 기간 2의 이유(처리방침의 기관 요청 행에 적힌다). 서류 기간을 정할 때만 받는다. */
    public static final String LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON = "legal_request_documents_retention_reason";

    /** 기관 요청 서류의 "지금 정하지 않음". 설정 파일에 서류 키를 주석으로 남긴다. 그대로 신고 모듈을 넣으면 앱이 시작하지 않는다. */
    public static final String LATER = "later";

    /** 기관 요청 서류 기간의 상한(달). 앱의 {@code RetentionChoices.MAX_MONTHS}와 같게 둔다. 하한은 1달이다. */
    public static final int DOCUMENTS_MAX_MONTHS = 120;

    /** 기록의 보관 기간 3: 점검 기록을 남긴 날부터 두는 해. */
    public static final String LEGAL_REVIEW_RECORDS_RETENTION_YEARS = "legal_review_records_retention_years";

    /** 기록의 보관 기간 3의 이유(내부 관리계획 초안에 적힌다). */
    public static final String LEGAL_REVIEW_RECORDS_RETENTION_REASON = "legal_review_records_retention_reason";

    /** 기록의 보관 기간 4: 방문자 접속 로그를 두는 날. 질문 4가 yes면 묻지 않고 93이다. */
    public static final String LEGAL_ACCESS_LOG_KEEP_DAYS = "legal_access_log_keep_days";

    /** 기록 보관 기간의 권장값(해). 앱의 {@code RetentionChoices.RECOMMENDED_RECORD_YEARS}와 같게 둔다. */
    public static final String RECOMMENDED_RECORD_YEARS = "3";

    /** 접속 로그 보관 날수의 권장값이자 질문 4가 yes일 때의 고정값. 앱의 {@code ComplianceDefaults.VISITOR_ACCESS_LOG_KEEP_DAYS}와 같게 둔다. */
    public static final String ACCESS_LOG_LEGAL_DAYS = "93";

    /**
     * 처리 기록 이유로 제안하는 글. 고객 기관이 사정에 맞게 고친다. 처리방침의 정보주체 기록 행과 신고 행에 같은 글로 들어가므로 신고 모듈을 켜지 않은 사이트에도 맞는 글로 둔다.
     */
    public static final String SUGGESTED_RECORDS_REASON = "처리한 내용에 대한 문의와 분쟁, 행정 조사에 답하기 위해";

    /** 점검 기록 이유로 제안하는 글(권장 3년일 때의 이유). */
    public static final String SUGGESTED_REVIEW_RECORDS_REASON = "1년 주기 점검이 늦어져도 지난 기록을 이어 보고, 감사 로그(3년)와 같은 기간 동안 이행을 보이기 위해";

    /** 질문 1의 값 가운데 공공기관·학교. KASL의 지원 대상이 아니다: 고르거나 받으면 근거를 안내하고 값 검증 오류로 멈춘다(아무것도 쓰지 않는다). */
    public static final String PUBLIC = "public";

    /** 질문 1의 값. 기본값이 없다(반드시 고른다). {@link #PUBLIC}은 고르는 사람에게 이유를 보이려고 둔 선택지이고 고르면 멈춘다. */
    public static final List<String> ORGANIZATION_TYPES = List.of("nonprofit", "commercial", PUBLIC);

    /** 질문 2의 값(아청법 제34조 ② 각 호, 성매매·가정폭력·성폭력 지원 시설은 호마다 나눈다). */
    public static final List<String> CHILD_PROTECTION_FACILITIES = List.of("kindergarten", "childcare", "school",
            "education-office-facility", "academy", "sports-organization", "medical", "child-welfare",
            "disability-welfare", "single-parent-welfare", "youth-activity", "youth-counseling", "out-of-school-youth",
            "youth-rehabilitation", "prostitution-victim-support", "domestic-violence-support",
            "sexual-violence-support", "entertainment-agency");

    /** 질문 2에서 해당 없음. */
    public static final String NONE = "none";

    /** 질문 3·4·7의 값. */
    public static final List<String> YES_NO = List.of("yes", "no");

    /** 질문 5의 값(앱의 {@code DamageGuarantee}와 같게 둔다). */
    public static final List<String> DAMAGE_GUARANTEE_VALUES = List.of("required", "exempt", "below");

    /** 질문 6의 값(앱의 {@code CisoDesignation}과 같게 둔다). */
    public static final List<String> CISO_VALUES = List.of("report", "designate", "not-provider");

    /** 질문이 아니지만 {@code --set}으로 줄 수 있는 값: npm 패키지 파일 폴더({@code --npm-dir}와 같다). */
    public static final String KASL_NPM_DIR = "kasl_npm_dir";

    /** 사이트 코드로 쓸 수 없는 낱말: 자바 예약어와 YAML이 참·거짓·없음으로 읽는 낱말. 패키지의 낱말은 {@link SitePackages#JAVA_RESERVED_WORDS}로 본다. */
    public static final Set<String> RESERVED_WORDS = Set.of("abstract", "assert", "boolean", "break", "byte", "case",
            "catch", "char", "class", "const", "continue", "default", "do", "double", "else", "enum", "extends",
            "false",
            "final", "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int", "interface",
            "long", "native", "new", "no", "null", "off", "on", "package", "permits", "private", "protected", "public",
            "record", "return", "sealed", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
            "throw", "throws", "transient", "true", "try", "var", "void", "volatile", "while", "yes", "yield");

    /**
     * 관리자 주소로 쓸 수 없는 이름: 코어가 쓰는 주소(앱의 {@code AdminPathConflicts.RESERVED}와 같게 둔다)와 템플릿·코어의 공개 화면 주소.
     */
    public static final List<String> RESERVED_ADMIN_PATHS = List.of("api", "assets", "health", "uploads", "error",
            "about", "privacy", "privacy-request", "form-reply", "site-map", "styleguide");

    /** 흔한 관리자 아이디. 앱의 {@code AdminBootstrap.COMMON_USERNAMES}와 같게 둔다. */
    public static final List<String> COMMON_ADMIN_USERNAMES = List.of("admin", "administrator", "root", "manager",
            "master", "webmaster", "sysadmin", "superuser", "superadmin", "system", "operator", "support", "test",
            "user",
            "guest", "kasl", "admin1", "admin123");

    /** 도메인의 최대 길이. */
    private static final int DOMAIN_MAX = 253;

    /** 처리 기록과 점검 기록의 보관 기간 상한(해). */
    private static final int RECORDS_MAX_YEARS = 10;

    /** 날수로 답하는 보관 기간의 상한. */
    private static final int DAYS_MAX = 3650;

    /** 보관 기간을 고른 이유의 최대 길이. */
    private static final int REASON_MAX = 300;

    private static final Pattern SITE_CODE_PATTERN = Pattern.compile("[a-z][a-z0-9]{1,15}");
    private static final Pattern SITE_NAME_PATTERN = Pattern.compile(
            "[^\\x00-\\x1f\\x7f-\\x9f\\u061c\\u200b-\\u200f\\u2028-\\u202e\\u2060\\u2066-\\u2069\\ufeff\\\\`{}$<>]{1,60}");
    private static final Pattern DOMAIN_PATTERN = Pattern
            .compile("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+");
    private static final Pattern ADMIN_PATH_PATTERN = Pattern.compile("/[A-Za-z0-9][A-Za-z0-9_-]{2,63}");
    /** 첫 관리자 아이디의 형식. 앱의 {@code AdminBootstrap.USERNAME}과 같게 둔다(KASL의 test new-site가 비교한다). */
    public static final String ADMIN_USERNAME_REGEX = "[a-z0-9][a-z0-9._-]{2,31}";
    private static final Pattern ADMIN_USERNAME_PATTERN = Pattern.compile(ADMIN_USERNAME_REGEX);
    /** 보관 기간을 고른 이유: 한 줄, 300자까지. YAML의 큰따옴표 문자열에 넣으므로 큰따옴표와 \도 받지 않는다. */
    private static final Pattern REASON_PATTERN = Pattern.compile(
            "[^\\x00-\\x1f\\x7f-\\x9f\\u061c\\u200b-\\u200f\\u2028-\\u202e\\u2060\\u2066-\\u2069\\ufeff\\\\`{}$<>\"]{1,300}");
    /**
     * 처리자 이름: 한 줄, 100자까지. YAML의 큰따옴표 문자열에 넣으므로 큰따옴표와 \를 받지 않는다. 처리방침 본문에도 들어가므로 작성할 자리 표시와 헷갈리는 대괄호를 받지 않는다.
     */
    private static final Pattern PROCESSOR_NAME_PATTERN = Pattern.compile(
            "[^\\x00-\\x1f\\x7f-\\x9f\\u061c\\u200b-\\u200f\\u2028-\\u202e\\u2060\\u2066-\\u2069\\ufeff\\\\`{}$<>\"\\[\\]]{1,"
                    + PROCESSOR_NAME_MAX + "}");
    private static final Pattern NPM_DIR_PATTERN = Pattern.compile("([A-Za-z]:)?/[A-Za-z0-9._/@+-]*");

    /** 판매의 나머지 질문은 팔지 않으면 묻지 않는다. 질문이 있다는 것도 알리지 않는다. */
    private static final SkipRule NO_SALES = new SkipRule(LEGAL_SALES_KINDS, NONE, null,
            "질문 [판매]가 none이면 묻지 않습니다", null);

    private static final Input YES_NO_INPUT = choose(new Choice("yes", "예"), new Choice("no", "아니요"));

    private static final Input NAME_INPUT = new Input.Text(
            "1~" + PROCESSOR_NAME_MAX + "자의 한 줄(큰따옴표, \\, 대괄호, <, > 등은 쓸 수 없습니다)", PROCESSOR_NAME_MAX);

    private static final List<SiteQuestion> QUESTIONS = List.of(
            SiteQuestion.of(SITE_CODE, "사이트 코드", new Input.Text("소문자로 시작하는 소문자·숫자 2~16자", 16))
                    .about("DB 이름, 서버의 유닛·폴더 이름에 씁니다.")
                    .build(),
            SiteQuestion.of(SITE_NAME, "사이트 이름", new Input.Text("1~60자의 한 줄", 60))
                    .about("README와 설정 파일의 설명에 씁니다. 화면의 사이트 이름은 관리자 화면에서 정합니다.")
                    .defaultAnswer("{" + SITE_CODE + "}")
                    .build(),
            SiteQuestion.of(SITE_DOMAIN, "본 사이트 도메인", new Input.Text("www 없이, 예: example.or.kr", DOMAIN_MAX))
                    .about("방문자가 여는 주소입니다. 백엔드의 Java 패키지도 이 도메인에서 만듭니다.")
                    .build(),
            SiteQuestion.of(MEDIA_DOMAIN, "media 도메인", new Input.Text("도메인, 예: media.example.or.kr", DOMAIN_MAX))
                    .about("업로드 파일을 내주는 주소입니다.")
                    .defaultAnswer("media.{" + SITE_DOMAIN + "}")
                    .build(),
            SiteQuestion.of(ADMIN_PATH, "관리자 화면의 주소",
                    new Input.Text("/로 시작, 영문·숫자·-·_ 3~64자. 이미 쓰는 주소 /api, /assets, /health 등은 안 됩니다", 65))
                    .about("짐작하기 어려운 값이어야 합니다. 비워 두면 무작위 96비트로 만듭니다.")
                    .secret()
                    .build(),
            SiteQuestion.of(ADMIN_USERNAME, "첫 최고관리자의 아이디",
                    new Input.Text("소문자·숫자로 시작하는 소문자·숫자·.·_·- 3~32자", 32))
                    .about("admin 같은 흔한 이름은 쓸 수 없습니다. 비워 두면 무작위로 만듭니다.")
                    .secret()
                    .build(),
            SiteQuestion.of(INFRA, "권장 인프라를 쓰는가",
                    choose(new Choice(INFRA_RECOMMENDED, "권장 인프라 사용",
                            "권장 인프라(Podman Quadlet, Caddy, Cloudflare, 서버 도구 번들)의 배포 명령과 서버 도구를 함께 받습니다."),
                            new Choice(INFRA_NONE, "사용하지 않음",
                                    "앱 jar·이미지까지만 만들고 배포는 기관의 방식으로 합니다(운영 환경 조건: KASL 문서 docs/environment/README.md).")))
                    .defaultAnswer(INFRA_RECOMMENDED)
                    .build(),
            SiteQuestion.of(CI, "사이트 저장소의 CI(push할 때마다 자동으로 도는 검사)를 어디서 돌리나요?", CI_INPUT)
                    .about(CI_ABOUT)
                    .build(),
            SiteQuestion.of(LOCALES, "이 사이트를 어떤 언어로 운영하나요?",
                    choose(new Choice(LOCALES_KO, "한국어만"), new Choice(LOCALES_KO_EN, "한국어와 영어")))
                    .about(LOCALES_ABOUT)
                    .defaultAnswer(LOCALES_KO)
                    .build(),
            SiteQuestion.of(THEME_DARK, "공개 화면에 다크 모드(어두운 테마)를 둘까요?",
                    choose(new Choice(THEME_DARK_OFF, "두지 않음, 밝은 테마만"),
                            new Choice(THEME_DARK_SYSTEM, "방문자 기기의 설정을 따름"),
                            new Choice(THEME_DARK_SYSTEM_WITH_TOGGLE,
                                    "기기의 설정을 따르고, 머리글의 \"화면 모드\" 메뉴에서 밝게·어둡게도 고름")))
                    .about(THEME_DARK_ABOUT)
                    .defaultAnswer(THEME_DARK_OFF)
                    .build(),
            SiteQuestion.of(LEGAL_ORGANIZATION_TYPE, "기관의 종류",
                    choose(new Choice("nonprofit", "민간 비영리 법인·단체, 종교 단체 포함"), new Choice("commercial", "영리 사업자"),
                            new Choice(PUBLIC, "공공기관·학교: KASL의 지원 대상이 아니어서 안내하고 멈춥니다")))
                    .label("기관의 법적 성격 1/7")
                    .hint("기본값이 없습니다. 반드시 고릅니다")
                    .about(LegalQuestionTexts.ORGANIZATION_TYPE)
                    .build(),
            SiteQuestion.of(LEGAL_PROCESSOR_NAME, "상호(commercial), 법인·단체 이름(nonprofit)", NAME_INPUT)
                    // 제목은 관리자 화면의 사이트 설정에 있는 칸의 이름과 같다
                    .titleWhen(LEGAL_ORGANIZATION_TYPE, "commercial", "상호")
                    .titleWhen(LEGAL_ORGANIZATION_TYPE, "nonprofit", "법인·단체 이름")
                    .label("개인정보처리자")
                    .hint("기본값이 없습니다. 반드시 적습니다")
                    .about(LegalQuestionTexts.PROCESSOR_NAME)
                    .build(),
            SiteQuestion.of(LEGAL_CHILD_PROTECTION, "아청법 제34조 ②의 기관·시설에 해당하나요?", new Input.Choose(List.of(
                    new Choice(NONE, "해당 없음", null, true),
                    new Choice("kindergarten", "유치원"),
                    new Choice("childcare", "어린이집·육아종합지원센터"),
                    new Choice("school", "초·중등·고등교육법의 학교, 위탁 교육기관, 국제학교"),
                    new Choice("education-office-facility", "교육청·교육지원청의 학생상담지원시설·위탁 교육시설"),
                    new Choice("academy", "학원·교습소"),
                    new Choice("sports-organization", "체육단체"),
                    new Choice("medical", "의료기관"),
                    new Choice("child-welfare", "아동복지시설"),
                    new Choice("disability-welfare", "장애인복지시설"),
                    new Choice("single-parent-welfare", "한부모가족복지시설"),
                    new Choice("youth-activity", "청소년활동시설"),
                    new Choice("youth-counseling", "청소년상담복지센터·쉼터"),
                    new Choice("out-of-school-youth", "학교 밖 청소년 지원센터"),
                    new Choice("youth-rehabilitation", "청소년 보호·재활센터"),
                    new Choice("prostitution-victim-support", "성매매피해자 지원시설"),
                    new Choice("domestic-violence-support", "가정폭력 상담소·보호시설"),
                    new Choice("sexual-violence-support", "성폭력 상담소·보호시설·통합지원센터"),
                    new Choice("entertainment-agency", "대중문화예술기획업소")), true))
                    .label("기관의 법적 성격 2/7")
                    .about(LegalQuestionTexts.CHILD_PROTECTION)
                    .build(),
            SiteQuestion.of(LEGAL_SENSITIVE_MEMBERSHIP, "회원이라는 사실만으로 민감정보가 드러나나요?", YES_NO_INPUT)
                    .label("기관의 법적 성격 3/7")
                    .about(LegalQuestionTexts.SENSITIVE_MEMBERSHIP)
                    .build(),
            SiteQuestion.of(LEGAL_TELECOM_BUSINESS, "부가통신사업자인가요?", YES_NO_INPUT)
                    .label("기관의 법적 성격 4/7")
                    .hint("신고했거나, 신고한 것으로 보는 경우를 포함합니다")
                    .about(LegalQuestionTexts.TELECOM_BUSINESS)
                    .build(),
            SiteQuestion.of(LEGAL_DAMAGE_GUARANTEE, "손해배상책임 보장(개인정보 보호법 제39조의7)의 대상인가요?",
                    choose(new Choice("required", "대상"), new Choice("exempt", "면제"), new Choice("below", "기준 미만")))
                    .label("기관의 법적 성격 5/7")
                    .about(LegalQuestionTexts.DAMAGE_GUARANTEE)
                    .build(),
            SiteQuestion.of(LEGAL_CISO, "정보보호 최고책임자를 지정·신고해야 하나요?",
                    choose(new Choice("report", "지정·신고"), new Choice("designate", "지정만, 신고 면제"),
                            new Choice("not-provider", "정보통신서비스 제공자 아님")))
                    .label("기관의 법적 성격 6/7")
                    .hint("정보통신망법 제45조의3")
                    .about(LegalQuestionTexts.CISO)
                    .build(),
            SiteQuestion.of(LEGAL_PREVENTIVE_MEASURE, "사전조치의무사업자인가요?", YES_NO_INPUT)
                    .label("기관의 법적 성격 7/7")
                    .about(LegalQuestionTexts.PREVENTIVE_MEASURE)
                    // 부가통신사업 신고자가 아니면 사전조치의무사업자(시행령 제30조의6 ① 2호)일 수 없다
                    .skip(new SkipRule(LEGAL_TELECOM_BUSINESS, "no", "no", "질문 4가 no면 묻지 않고 no입니다",
                            LegalQuestionTexts.PREVENTIVE_MEASURE_SKIPPED))
                    .build(),
            SiteQuestion.of(LEGAL_SALES_KINDS, "이 사이트에서 물건이나 유료 서비스를 파나요?", new Input.Choose(List.of(
                    new Choice(NONE, "팔지 않음", null, true),
                    new Choice("goods", "배송하는 물건"),
                    new Choice("digital", "내려받거나 온라인으로 쓰는 디지털 콘텐츠"),
                    new Choice("service", "용역·이용권: 강좌, 예약, 멤버십")), true))
                    .label("판매")
                    .hint("기본 답: none, 팔지 않음")
                    .about(LegalQuestionTexts.SALES_KINDS)
                    .defaultAnswer(NONE)
                    .build(),
            SiteQuestion.of(LEGAL_SALES_BUYERS, "가입하지 않은 사람도 주문할 수 있나요?",
                    choose(new Choice("members", "회원만 주문"), new Choice("anyone", "가입하지 않은 사람도 주문")))
                    .label("판매: 주문할 수 있는 사람")
                    .about(LegalQuestionTexts.SALES_BUYERS)
                    .skip(NO_SALES)
                    .build(),
            SiteQuestion.of(LEGAL_SALES_RECURRING, "정기 결제가 있나요? 있으면 해지한 뒤 어떻게 되나요?",
                    choose(new Choice("none", "정기 결제 없음"),
                            new Choice("prorated-refund", "해지하면 바로 끝내고 이용하지 않은 만큼 환급"),
                            new Choice("period-end-or-refund",
                                    "해지하면 결제한 기간까지 이용하고 환급하지 않되, 구매자가 원하면 바로 끝내고 이용하지 않은 만큼 환급")))
                    .label("판매: 정기 결제")
                    .about(LegalQuestionTexts.SALES_RECURRING)
                    .skip(NO_SALES)
                    .build(),
            SiteQuestion.of(LEGAL_SALES_HOSTING_PROVIDER, "호스팅서비스 제공자의 상호는 무엇인가요?", NAME_INPUT)
                    .label("판매: 호스팅서비스 제공자")
                    .about(LegalQuestionTexts.SALES_HOSTING_PROVIDER)
                    .skip(NO_SALES)
                    .build(),
            SiteQuestion.of(LEGAL_RECORDS_RETENTION_YEARS, "처리 기록을 처리를 마친 뒤 몇 년 둘까요?",
                    new Input.Amount(1, RECORDS_MAX_YEARS, "해", List.of()))
                    .label("기록의 보관 기간 1/4")
                    .hint("1~10, 권장 3")
                    .about(LegalQuestionTexts.RECORDS_RETENTION)
                    .proposal(RECOMMENDED_RECORD_YEARS)
                    .build(),
            SiteQuestion.of(LEGAL_RECORDS_RETENTION_REASON, "그 기간을 고른 이유",
                    new Input.Text("이유를 적는 글. 고객 기관의 사정에 맞게 고칩니다", REASON_MAX))
                    .label("기록의 보관 기간 1/4의 이유")
                    .hint("처리방침에 \"이 기간을 정한 이유\"로 적힙니다. 한 줄, 300자까지")
                    .about(LegalQuestionTexts.RECORDS_RETENTION_REASON)
                    .proposal(SUGGESTED_RECORDS_REASON)
                    .build(),
            SiteQuestion.of(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS, "기관 요청의 요청자 연락처와 받은 서류를 요청이 끝난 뒤 몇 달 둘까요?",
                    new Input.Amount(1, DOCUMENTS_MAX_MONTHS, "달", List.of(new Choice(LATER, "지금 정하지 않음"))))
                    .label("기록의 보관 기간 2/4")
                    .hint("1~120, 기본 답 없음")
                    .about(LegalQuestionTexts.REQUEST_DOCUMENTS_RETENTION)
                    .build(),
            SiteQuestion.of(LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON, "그 기간을 고른 이유",
                    new Input.Text("이유를 적는 글. 기본 답이 없습니다", REASON_MAX))
                    .label("기록의 보관 기간 2/4의 이유")
                    .hint("처리방침의 기관 요청 행에 적힙니다. 한 줄, 300자까지")
                    // 서류 기간을 정하지 않았으면 이유도 받지 않는다: 설정 파일에는 두 키를 주석으로 남긴다
                    .skip(new SkipRule(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS, LATER, null, null,
                            LegalQuestionTexts.REQUEST_DOCUMENTS_RETENTION_REASON_SKIPPED))
                    .build(),
            SiteQuestion.of(LEGAL_REVIEW_RECORDS_RETENTION_YEARS, "점검 기록을 남긴 날부터 몇 년 둘까요?",
                    new Input.Amount(1, RECORDS_MAX_YEARS, "해", List.of()))
                    .label("기록의 보관 기간 3/4")
                    .hint("1~10, 권장 3")
                    .about(LegalQuestionTexts.REVIEW_RECORDS_RETENTION)
                    .proposal(RECOMMENDED_RECORD_YEARS)
                    .build(),
            SiteQuestion.of(LEGAL_REVIEW_RECORDS_RETENTION_REASON, "그 기간을 고른 이유",
                    new Input.Text("이유를 적는 글. 고객 기관의 사정에 맞게 고칩니다", REASON_MAX))
                    .label("기록의 보관 기간 3/4의 이유")
                    .hint("내부 관리계획 초안에 \"이 기간을 정한 이유\"로 적힙니다. 한 줄, 300자까지")
                    .proposal(SUGGESTED_REVIEW_RECORDS_REASON)
                    .build(),
            SiteQuestion.of(LEGAL_ACCESS_LOG_KEEP_DAYS, "방문자 접속 로그를 며칠 둘까요?",
                    new Input.Amount(1, DAYS_MAX, "날", List.of()))
                    .label("기록의 보관 기간 4/4")
                    .hint("1~3650, 권장 93")
                    .about(LegalQuestionTexts.ACCESS_LOG_KEEP_DAYS)
                    .defaultAnswer(ACCESS_LOG_LEGAL_DAYS)
                    // 부가통신사업자는 통신비밀보호법에 따라 93일 고정이다
                    .skip(new SkipRule(LEGAL_TELECOM_BUSINESS, "yes", ACCESS_LOG_LEGAL_DAYS,
                            "질문 4가 yes면 묻지 않고 93일입니다", LegalQuestionTexts.ACCESS_LOG_KEEP_DAYS_SKIPPED))
                    .build(),
            SiteQuestion.of(LEGAL_BACKUP_RETENTION_DAYS, "지운 개인정보가 백업에 최대 며칠 남나요?",
                    new Input.Amount(0, DAYS_MAX, "날", List.of()))
                    .label("백업")
                    .hint("0~3650, 0은 백업 없음")
                    .about(LegalQuestionTexts.BACKUP_RETENTION_DAYS)
                    .skip(new SkipRule(INFRA, INFRA_RECOMMENDED, RECOMMENDED_BACKUP_DAYS,
                            "권장 인프라를 쓰면 묻지 않고 60일입니다", LegalQuestionTexts.BACKUP_RETENTION_DAYS_SKIPPED))
                    .build());

    private SiteQuestions() {
    }

    private static Input choose(Choice... choices) {
        return new Input.Choose(List.of(choices), false);
    }

    /** 묻는 순서대로의 질문. */
    public static List<SiteQuestion> all() {
        return QUESTIONS;
    }

    /** 이름으로 질문을 찾는다. 없으면 null. */
    public static @Nullable SiteQuestion find(String name) {
        for (SiteQuestion question : QUESTIONS) {
            if (question.name()
                    .equals(name)) {
                return question;
            }
        }
        return null;
    }

    /** 줄 수 있는 이름인가(질문과 {@link #PACKAGE_NAME}·{@link #KASL_NPM_DIR}). */
    public static boolean known(String name) {
        return find(name) != null || PACKAGE_NAME.equals(name) || KASL_NPM_DIR.equals(name);
    }

    /**
     * 값을 검증한다.
     *
     * @return 오류 문구. 맞으면 null
     */
    public static @Nullable String validate(String name, String value) {
        return switch (name) {
            case SITE_CODE -> {
                if (!SITE_CODE_PATTERN.matcher(value)
                        .matches()) {
                    yield "소문자로 시작하는 소문자·숫자 2~16자여야 합니다";
                }
                yield RESERVED_WORDS.contains(value) ? "자바 예약어나 YAML이 참·거짓·없음으로 읽는 낱말은 쓸 수 없습니다" : null;
            }
            case SITE_NAME -> SITE_NAME_PATTERN.matcher(value)
                    .matches() && !hasOuterSpace(value)
                            ? null
                            : "1~60자여야 하고 줄바꿈·탭 같은 제어 문자, 보이지 않는 문자(폭 없는 문자, 글의 방향을 바꾸는 문자), \\, 백틱, {, }, $, <, >와"
                                    + " 앞뒤의 빈칸은 쓸 수 없습니다";
            case SITE_DOMAIN, MEDIA_DOMAIN -> value.length() <= DOMAIN_MAX && DOMAIN_PATTERN.matcher(value)
                    .matches() ? null : "도메인 형식이 아닙니다 (253자까지)";
            case PACKAGE_NAME -> SitePackages.packageError(value, false);
            case ADMIN_PATH -> {
                if (!ADMIN_PATH_PATTERN.matcher(value)
                        .matches()) {
                    yield "/로 시작하는 영문·숫자·-·_ 3~64자여야 합니다";
                }
                yield RESERVED_ADMIN_PATHS.contains(value.substring(1)
                        .toLowerCase(Locale.ROOT))
                                ? "이미 쓰는 주소와 겹칩니다 (/api, /assets, /health, /uploads, /error와 공개 화면의 주소는 쓸 수 없습니다)"
                                : null;
            }
            case ADMIN_USERNAME -> {
                if (!ADMIN_USERNAME_PATTERN.matcher(value)
                        .matches()) {
                    yield "소문자·숫자로 시작하는 소문자·숫자·.·_·- 3~32자여야 합니다";
                }
                yield COMMON_ADMIN_USERNAMES.contains(value) ? "흔한 관리자 아이디는 쓸 수 없습니다. 짐작하기 어려운 아이디로 정합니다" : null;
            }
            case INFRA -> INFRA_VALUES.contains(value)
                    ? null
                    : "recommended(권장 인프라 사용) 또는 none(사용하지 않음)이어야 합니다";
            case CI -> SiteCi.of(value) != null
                    ? null
                    : "github(GitHub Actions), forgejo(Forgejo Actions), none(KASL이 CI 파일을 만들지 않음) 가운데 하나여야 합니다";
            case LOCALES -> LOCALES_VALUES.contains(value) ? null : "ko(한국어만) 또는 ko,en(한국어와 영어)이어야 합니다";
            case THEME_DARK -> THEME_DARK_VALUES.contains(value)
                    ? null
                    : "off(두지 않음), system(기기 설정을 따름), system-with-toggle(기기 설정과 화면 모드 메뉴) 가운데 하나여야 합니다";
            case LEGAL_ORGANIZATION_TYPE -> ORGANIZATION_TYPES.contains(value)
                    ? null
                    : "다음 가운데 하나여야 합니다: " + String.join(" | ", ORGANIZATION_TYPES);
            case LEGAL_PROCESSOR_NAME, LEGAL_SALES_HOSTING_PROVIDER -> PROCESSOR_NAME_PATTERN.matcher(value)
                    .matches() && !hasOuterSpace(value)
                            ? null
                            : "1~" + PROCESSOR_NAME_MAX
                                    + "자의 한 줄이어야 하고 제어 문자, 보이지 않는 문자, 큰따옴표, \\, 백틱, {, }, $, <, >, [, ]와"
                                    + " 앞뒤의 빈칸은 쓸 수 없습니다";
            case LEGAL_CHILD_PROTECTION -> listError(value, CHILD_PROTECTION_FACILITIES, "none(해당 없음)");
            case LEGAL_SENSITIVE_MEMBERSHIP, LEGAL_TELECOM_BUSINESS, LEGAL_PREVENTIVE_MEASURE -> YES_NO
                    .contains(value)
                            ? null
                            : "yes 또는 no여야 합니다";
            case LEGAL_DAMAGE_GUARANTEE -> DAMAGE_GUARANTEE_VALUES.contains(value)
                    ? null
                    : "required(대상), exempt(면제), below(기준 미만) 가운데 하나여야 합니다";
            case LEGAL_CISO -> CISO_VALUES.contains(value)
                    ? null
                    : "report(지정·신고), designate(지정만), not-provider(제공자 아님) 가운데 하나여야 합니다";
            case LEGAL_SALES_KINDS -> listError(value, SALES_KIND_VALUES, "none(팔지 않음)");
            case LEGAL_SALES_BUYERS -> SALES_BUYERS_VALUES.contains(value)
                    ? null
                    : "members(회원만 주문) 또는 anyone(가입하지 않은 사람도 주문)이어야 합니다";
            case LEGAL_SALES_RECURRING -> SALES_RECURRING_VALUES.contains(value)
                    ? null
                    : "none(정기 결제 없음), prorated-refund(바로 끝내고 이용하지 않은 만큼 환급), "
                            + "period-end-or-refund(결제한 기간까지 이용하거나 바로 끝내고 환급) 가운데 하나여야 합니다";
            case LEGAL_RECORDS_RETENTION_YEARS,
                    LEGAL_REVIEW_RECORDS_RETENTION_YEARS ->
                inRange(value, 1, RECORDS_MAX_YEARS)
                        ? null
                        : "1~10의 정수(해)여야 합니다";
            case LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS -> LATER.equals(value)
                    || inRange(value, 1, DOCUMENTS_MAX_MONTHS)
                            ? null
                            : "1~" + DOCUMENTS_MAX_MONTHS + "의 정수(달)이거나 " + LATER + "(지금 정하지 않음)여야 합니다";
            case LEGAL_RECORDS_RETENTION_REASON, LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON,
                    LEGAL_REVIEW_RECORDS_RETENTION_REASON ->
                REASON_PATTERN.matcher(value)
                        .matches() && !hasOuterSpace(value)
                                ? null
                                : "1~300자의 한 줄이어야 하고 제어 문자, 보이지 않는 문자, 큰따옴표, \\, 백틱, {, }, $, <, >와 앞뒤의 빈칸은 쓸 수 없습니다";
            case LEGAL_ACCESS_LOG_KEEP_DAYS -> inRange(value, 1, DAYS_MAX) ? null : "1~3650의 정수(날)여야 합니다";
            case LEGAL_BACKUP_RETENTION_DAYS -> inRange(value, 0, DAYS_MAX) ? null : "0~3650의 정수(날, 0은 백업 없음)여야 합니다";
            case KASL_NPM_DIR -> {
                String normalized = normalizeNpmDir(value);
                yield normalized.length() > 200 || !NPM_DIR_PATTERN.matcher(normalized)
                        .matches() ? "절대 경로여야 하고 영문·숫자와 . _ / @ + - 만 쓸 수 있습니다 (200자까지)" : null;
            }
            default -> "모르는 이름입니다: " + name;
        };
    }

    /**
     * 여러 값을 받는 답(질문 2, 파는 것의 종류)을 목록으로 바꾼다: 쉼표로 나누고 빈칸을 뺀다. none이면 빈 목록이다.
     */
    public static List<String> values(String value) {
        List<String> values = new ArrayList<>();
        for (String part : value.split(",", -1)) {
            String code = part.strip();
            if (!code.isEmpty() && !code.equals(NONE) && !values.contains(code)) {
                values.add(code);
            }
        }
        return values;
    }

    private static @Nullable String listError(String value, List<String> allowed, String none) {
        List<String> parts = new ArrayList<>();
        for (String part : value.split(",", -1)) {
            parts.add(part.strip());
        }
        if (parts.size() == 1 && parts.get(0)
                .equals(NONE)) {
            return null;
        }
        for (String part : parts) {
            if (!allowed.contains(part)) {
                return none + "이거나 다음 값을 쉼표로 이어야 합니다: " + String.join(", ", allowed);
            }
        }
        return null;
    }

    /**
     * npm 패키지 파일 폴더를 {@code package.json}의 {@code file:}에 넣는 모양으로 바꾼다: Windows의 {@code \}를 {@code /}로({@code C:\a} →
     * {@code C:/a}). npm은 두 OS에서 {@code /}를 받는다.
     */
    public static String normalizeNpmDir(String value) {
        return value.replace('\\', '/');
    }

    /** 공공기관·학교는 지원 대상이 아니다: 근거를 안내하고 아무것도 쓰지 않고 멈춘다. */
    private static NewSiteException publicNotSupported() {
        return NewSiteException.invalid(LegalQuestionTexts.PUBLIC_NOT_SUPPORTED_COMMAND);
    }

    /**
     * 받은 값을 검증하고 빠진 값을 채운다. 명령줄용이다: 오류 글이 {@code --set}과 답변 파일로 고치는 방법을 알린다. 웹 생성기는 {@link #check}를 쓴다.
     *
     * @param given
     *            받은 값(답변 파일, {@code --set}). 이름이 틀리면 {@link NewSiteException#USAGE}, 값이 틀리면
     *            {@link NewSiteException#INVALID}
     * @param prompter
     *            빠진 값을 물을 곳. null이면 묻지 않고({@code --yes}) 기본값을 쓴다. 기본값이 없는 값이 빠지면 {@link NewSiteException#USAGE}다
     * @return 이름 → 값(묻는 순서). 관리자 주소와 첫 관리자 아이디는 받거나 답한 경우에만 들어 있다(없으면 {@link SiteInit}이 만든다)
     * @throws NewSiteException
     *             값이 빠지거나 틀렸을 때. 질문 1이 {@link #PUBLIC}이면 지원 대상이 아니라는 안내로 멈춘다({@link NewSiteException#INVALID})
     */
    public static Map<String, String> resolve(Map<String, String> given, @Nullable Prompter prompter) {
        checkNames(given);
        if (PUBLIC.equals(given.get(LEGAL_ORGANIZATION_TYPE))) {
            throw publicNotSupported();
        }
        List<String> errors = new ArrayList<>();
        given.forEach((name, value) -> {
            String error = validate(name, value);
            if (error != null) {
                errors.add(name + ": " + error);
            }
        });
        if (!errors.isEmpty()) {
            throw NewSiteException.invalid(String.join("\n", errors));
        }
        Map<String, String> answers = new LinkedHashMap<>();
        List<SiteQuestion> missing = new ArrayList<>();
        for (SiteQuestion question : QUESTIONS) {
            String value = given.get(question.name());
            if (value == null) {
                SkipRule skipped = skipRule(question, answers);
                if (skipped != null) {
                    if (prompter != null && skipped.notice() != null) {
                        prompter.skipped(skipped.notice());
                    }
                    if (skipped.value() == null) {
                        // 받지 않는 값이다(서류 기간을 정하지 않으면 그 이유)
                        continue;
                    }
                    value = skipped.value();
                }
            }
            if (value == null) {
                String fallback = question.defaultValue(answers);
                SiteQuestion shown = question.titled(answers);
                if (prompter == null) {
                    value = question.required() ? null : fallback;
                } else {
                    value = ask(prompter, shown, fallback, answers);
                    if (value != null && !question.name()
                            .equals(SITE_DOMAIN)) {
                        // 도메인의 안내는 패키지를 정할 때 보인다
                        notices(question.name(), value, answers).forEach(prompter::notice);
                    }
                }
                if (value == null && !question.secret()) {
                    // 묻지 않을 때(--yes)와 입력이 먼저 끝났을 때는 빠진 값을 모두 모아 한 번에 알린다. 뒤 질문의 기본값이 이 값에 기대므로 자리 표시를 둔다
                    missing.add(shown);
                    answers.put(question.name(), "<" + question.name() + ">");
                    continue;
                }
            }
            if (value != null) {
                answers.put(question.name(), value);
            }
            if (question.name()
                    .equals(SITE_DOMAIN)) {
                // 패키지는 묻지 않고 도메인이 정해진 직후 만든다. 만들 수 없으면 여기서 멈춘다
                packageName(given, answers, prompter);
            }
            if (question.name()
                    .equals(LEGAL_ORGANIZATION_TYPE) && PUBLIC.equals(value)) {
                throw publicNotSupported();
            }
        }
        if (!missing.isEmpty()) {
            throw NewSiteException.usage(QuestionText.missing(missing, prompter != null));
        }
        String accessLog = accessLogError(answers.get(LEGAL_TELECOM_BUSINESS), answers.get(LEGAL_ACCESS_LOG_KEEP_DAYS));
        if (accessLog != null) {
            throw NewSiteException.invalid(accessLog);
        }
        String preventive = preventiveError(answers.get(LEGAL_TELECOM_BUSINESS), answers.get(LEGAL_PREVENTIVE_MEASURE));
        if (preventive != null) {
            throw NewSiteException.invalid(preventive);
        }
        String sales = salesError(answers);
        if (sales != null) {
            throw NewSiteException.invalid(sales);
        }
        String documents = documentsError(answers.get(LEGAL_RECORDS_RETENTION_YEARS),
                answers.get(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS),
                answers.get(LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON));
        if (documents != null) {
            throw NewSiteException.invalid(documents);
        }
        String backup = backupError(answers.get(INFRA), answers.get(LEGAL_BACKUP_RETENTION_DAYS));
        if (backup != null) {
            throw NewSiteException.invalid(backup);
        }
        String npmDir = given.get(KASL_NPM_DIR);
        if (npmDir != null && !npmDir.isEmpty()) {
            answers.put(KASL_NPM_DIR, normalizeNpmDir(npmDir));
        }
        return answers;
    }

    /**
     * 패키지를 정해 {@code answers}에 넣는다. 받은 값이 있으면 그대로 쓰고, 없으면 도메인에서 만들어 {@code prompter}에 알린다. 묻지 않는 실행에서 도메인이나 사이트 코드가
     * 빠졌으면({@code <이름>} 자리 표시) 만들지 않는다. 빠진 값은 끝에 한꺼번에 알린다.
     */
    private static void packageName(Map<String, String> given, Map<String, String> answers,
            @Nullable Prompter prompter) {
        String fixed = given.get(PACKAGE_NAME);
        if (fixed != null) {
            answers.put(PACKAGE_NAME, fixed);
            return;
        }
        String domain = answers.get(SITE_DOMAIN);
        String code = answers.get(SITE_CODE);
        if (domain == null || code == null || domain.startsWith("<") || code.startsWith("<")) {
            return;
        }
        SitePackages.Derived derived = SitePackages.fromDomain(domain, code);
        answers.put(PACKAGE_NAME, derived.packageName());
        if (prompter != null) {
            derived.commandNotices()
                    .forEach(prompter::notice);
        }
    }

    /**
     * 답변 파일 견본({@code --answers}로 읽는 형식). 질문마다 설명 전문을 주석으로 적고, 값 줄은 기본값(없으면 빈 값)을 넣어 주석으로 둔다. 쓰는 사람은 고칠 값만 {@code #}을
     * 지우고 채운다. 주석으로 남긴 값은 {@link #resolve}가 기본값이나 앞의 답으로 정한다.
     */
    public static String answersTemplate() {
        return QuestionText.answersTemplate();
    }

    /** 앞의 답 때문에 질문을 묻지 않으면 그 규칙, 물으면 null. 보는 질문의 답이 아직 없으면 그 질문의 기본 답으로 본다. */
    private static @Nullable SkipRule skipRule(SiteQuestion question, Map<String, String> answers) {
        SkipRule rule = question.skipRule();
        if (rule == null) {
            return null;
        }
        String answer = answers.get(rule.question());
        SiteQuestion source = find(rule.question());
        if (answer == null && source != null) {
            answer = source.defaultValue(answers);
        }
        return rule.answer()
                .equals(answer) ? rule : null;
    }

    /**
     * 지금까지의 답에서 물을 질문. 앞의 답 때문에 묻지 않는 질문({@link SiteQuestion.SkipRule})은 빠지고, 제목은 앞의 답에 맞춘다. 답이 바뀌면 다시 부르고, 여기에 없는 질문의
     * 답은 버린다: 묻지 않는 질문에 다른 값을 주면 {@link #check}가 거부한다.
     */
    public static List<SiteQuestion> asked(Map<String, String> answers) {
        return QUESTIONS.stream()
                .filter(question -> skipRule(question, answers) == null)
                .map(question -> question.titled(answers))
                .toList();
    }

    /**
     * 답 하나를 앞의 답과 함께 검증한다. 값의 형식({@link #validate(String, String)})에 더해 다른 답과 맞는지, 지원하는 기관인지, 도메인에서 Java 패키지를 만들 수 있는지
     * 본다.
     *
     * @param answers
     *            앞의 답(이름 → 값). 같은 이름의 값은 보지 않는다
     * @return 오류 문구. 맞으면 null
     */
    public static @Nullable String validate(String name, String value, Map<String, String> answers) {
        String error = validate(name, value);
        if (error != null) {
            return error;
        }
        error = switch (name) {
            case LEGAL_ORGANIZATION_TYPE -> PUBLIC.equals(value) ? LegalQuestionTexts.PUBLIC_NOT_SUPPORTED : null;
            case SITE_DOMAIN -> {
                String code = answers.get(SITE_CODE);
                yield code == null || answers.containsKey(PACKAGE_NAME) ? null : SitePackages.domainError(value, code);
            }
            case LEGAL_ACCESS_LOG_KEEP_DAYS -> accessLogError(answers.get(LEGAL_TELECOM_BUSINESS), value);
            case LEGAL_PREVENTIVE_MEASURE -> preventiveError(answers.get(LEGAL_TELECOM_BUSINESS), value);
            case LEGAL_SALES_BUYERS, LEGAL_SALES_RECURRING, LEGAL_SALES_HOSTING_PROVIDER ->
                salesError(Map.of(LEGAL_SALES_KINDS, answers.getOrDefault(LEGAL_SALES_KINDS, NONE), name, value));
            case LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS ->
                documentsError(answers.get(LEGAL_RECORDS_RETENTION_YEARS), value, null);
            case LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON ->
                documentsError(null, answers.get(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS), value);
            case LEGAL_BACKUP_RETENTION_DAYS -> backupError(answers.get(INFRA), value);
            default -> null;
        };
        String prefix = name + ": ";
        // 명령줄의 오류 글은 이름으로 시작한다. 여기서는 부르는 쪽이 어느 질문인지 안다
        return error != null && error.startsWith(prefix) ? error.substring(prefix.length()) : error;
    }

    /**
     * 전체 검증의 결과.
     *
     * @param answers
     *            빠진 답에 기본 답과 건너뛴 질문의 값을 채운 답(이름 → 값). 오류가 없으면 {@link SiteRequest#of}에 준다. 관리자 주소와 첫 관리자 아이디는 받은 경우에만 있다
     * @param errors
     *            질문 이름 → 오류 문구(묻는 순서). 비었으면 맞다
     */
    public record Checked(Map<String, String> answers, Map<String, String> errors) {

        /** 고칠 수 없게 복사한다. */
        public Checked {
            answers = Collections.unmodifiableMap(new LinkedHashMap<>(answers));
            errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
        }

        /** 이름만 적는다. 답에는 관리자 주소와 첫 관리자 아이디가 있어 로그에 남으면 안 된다. */
        @Override
        public String toString() {
            return "Checked[answers=" + answers.keySet() + ", errors=" + errors.keySet() + "]";
        }
    }

    /**
     * 받은 답 전체를 검증하고 빠진 답을 채운다. {@link #resolve}와 같은 규칙이지만 첫 오류에서 멈추지 않고 질문마다의 오류를 모은다. 웹 생성기용이다.
     *
     * @param given
     *            받은 답. 빈 값은 답하지 않은 것으로 본다. 질문의 이름과 {@link #PACKAGE_NAME}만 받는다
     */
    public static Checked check(Map<String, String> given) {
        Map<String, String> answers = new LinkedHashMap<>();
        Map<String, String> errors = new LinkedHashMap<>();
        given.forEach((name, value) -> {
            if (find(name) == null && !PACKAGE_NAME.equals(name)) {
                errors.put(name, "모르는 이름입니다: " + name);
            }
        });
        String packageName = given.getOrDefault(PACKAGE_NAME, "");
        if (!packageName.isEmpty()) {
            String error = validate(PACKAGE_NAME, packageName);
            if (error == null) {
                answers.put(PACKAGE_NAME, packageName);
            } else {
                errors.put(PACKAGE_NAME, error);
            }
        }
        for (SiteQuestion question : QUESTIONS) {
            String name = question.name();
            String value = given.getOrDefault(name, "");
            if (value.isEmpty()) {
                SkipRule skipped = skipRule(question, answers);
                value = skipped != null
                        ? skipped.value()
                        : question.required() ? null : question.defaultValue(answers);
                if (value == null) {
                    if (skipped == null && question.required()) {
                        errors.put(name, "값이 필요합니다");
                    }
                    continue;
                }
            }
            String error = validate(name, value, answers);
            if (error != null) {
                errors.put(name, error);
                continue;
            }
            answers.put(name, value);
            String code = answers.get(SITE_CODE);
            if (name.equals(SITE_DOMAIN) && code != null && !answers.containsKey(PACKAGE_NAME)) {
                answers.put(PACKAGE_NAME, SitePackages.fromDomain(value, code)
                        .packageName());
            }
        }
        return new Checked(answers, errors);
    }

    /**
     * 답을 받은 직후 보일 안내. 도메인에는 만든 Java 패키지를, 법정 하한보다 짧은 보관 기간에는 실제로 적용되는 기간을 알린다.
     *
     * @param value
     *            검증한 답
     * @param answers
     *            앞의 답(이름 → 값)
     */
    public static List<String> notices(String name, String value, Map<String, String> answers) {
        if (name.equals(SITE_DOMAIN)) {
            String code = answers.get(SITE_CODE);
            return code == null || answers.containsKey(PACKAGE_NAME)
                    ? List.of()
                    : SitePackages.fromDomain(value, code)
                            .notices();
        }
        String notice = appliedNotice(name, value, answers);
        return notice == null ? List.of() : List.of(notice);
    }

    /** 모르는 이름이 있으면 {@link NewSiteException#USAGE}. */
    static void checkNames(Map<String, String> given) {
        for (String name : given.keySet()) {
            if (!known(name)) {
                throw NewSiteException.usage("모르는 이름입니다: " + name + " (쓸 수 있는 이름: " + names() + ")");
            }
        }
    }

    private static String names() {
        List<String> names = new ArrayList<>();
        for (SiteQuestion question : QUESTIONS) {
            names.add(question.name());
        }
        names.add(PACKAGE_NAME);
        names.add(KASL_NPM_DIR);
        return String.join(", ", names);
    }

    private static @Nullable String ask(Prompter prompter, SiteQuestion question, @Nullable String fallback,
            Map<String, String> answers) {
        while (true) {
            String answer = prompter.ask(question, fallback);
            if (answer == null) {
                // 입력이 끝났다. 서류 기간은 빈 답과 같이 "지금 정하지 않음"이다
                return question.name()
                        .equals(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS) ? LATER : fallback;
            }
            if (answer.isEmpty()) {
                if (question.name()
                        .equals(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS)) {
                    // 서류 기간은 기본 답이 없고, 빈 답은 "지금 정하지 않음"이다
                    return LATER;
                }
                if (fallback != null || question.secret()) {
                    return fallback;
                }
                prompter.error(question, "값이 필요합니다");
                continue;
            }
            String error = validate(question.name(), answer);
            if (error == null && question.name()
                    .equals(LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS)) {
                // 서류 기간은 처리 기록보다 길 수 없다: 앞의 답을 잃지 않게 다시 묻는다
                error = documentsError(answers.get(LEGAL_RECORDS_RETENTION_YEARS), answer, null);
            }
            if (error == null) {
                return answer;
            }
            prompter.error(question, error);
        }
    }

    private static boolean inRange(String value, int min, int max) {
        if (!value.matches("[0-9]{1,5}")) {
            return false;
        }
        int number = Integer.parseInt(value);
        return number >= min && number <= max;
    }

    /**
     * 질문 4(부가통신사업)가 yes인데 접속 로그 날수가 93이 아니면 오류 문구(통신비밀보호법 시행령 제41조 ② 2호, 줄일 수 없다). 맞으면 null.
     */
    public static @Nullable String accessLogError(@Nullable String telecom, @Nullable String days) {
        if ("yes".equals(telecom) && days != null && !ACCESS_LOG_LEGAL_DAYS.equals(days)) {
            return LEGAL_ACCESS_LOG_KEEP_DAYS + ": " + LEGAL_TELECOM_BUSINESS + "가 yes면 통신비밀보호법에 따라 "
                    + ACCESS_LOG_LEGAL_DAYS + "일로 고정입니다(줄일 수 없습니다)";
        }
        return null;
    }

    /**
     * 질문 4(부가통신사업)와 질문 7(사전조치의무사업자)의 답이 서로 맞지 않으면 오류 문구, 맞으면 null. 사전조치의무사업자는 부가통신사업 신고자 가운데 정해지므로(시행령 제30조의6 ① 2호) 질문
     * 4가 no면 질문 7도 no여야 한다. 사전조치의무사업자가 처리 기록을 3년보다 짧게 고른 것은 오류가 아니다: 불법촬영물등 신고만 3년 둔다({@link #appliedNotice}).
     */
    public static @Nullable String preventiveError(@Nullable String telecom, @Nullable String preventive) {
        if ("no".equals(telecom) && preventive != null && !"no".equals(preventive)) {
            return LEGAL_PREVENTIVE_MEASURE + ": " + LEGAL_TELECOM_BUSINESS + "가 no면 묻지 않고 no입니다(사전조치의무사업자는 "
                    + "부가통신사업 신고자 가운데 정해집니다, 전기통신사업법 시행령 제30조의6 ①)";
        }
        return null;
    }

    /**
     * 판매의 답이 서로 맞지 않으면 오류 문구, 맞으면 null. 팔지 않는다면서 나머지 값을 주면 오류다: 앱도 시작하지 않는다. 파는데 빠진 값은 따로 알린다({@link #resolve}).
     */
    public static @Nullable String salesError(Map<String, String> answers) {
        if (!NONE.equals(answers.getOrDefault(LEGAL_SALES_KINDS, NONE))) {
            return null;
        }
        List<String> extra = SALES_DETAILS.stream()
                .filter(answers::containsKey)
                .toList();
        return extra.isEmpty()
                ? null
                : LEGAL_SALES_KINDS + "가 " + NONE + "(팔지 않음)이면 다음 값은 받지 않습니다: " + String.join(", ", extra);
    }

    /**
     * 기관 요청 서류의 답이 서로 맞지 않으면 오류 문구, 맞으면 null. 서류 기간은 처리 기록 기간(해 × 12)보다 길 수 없다: 처리 기록을 지울 때 서류도 지우므로 처리방침에 적힌 기간이 실제보다
     * 길어지고, 앱도 시작하지 않는다. 서류 기간을 {@link #LATER}로 두고 이유를 주는 것도 오류다.
     *
     * @param reason
     *            서류 이유. 보지 않으려면 null
     */
    public static @Nullable String documentsError(@Nullable String recordsYears, @Nullable String months,
            @Nullable String reason) {
        if (LATER.equals(months) && reason != null) {
            return LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON + ": " + LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS + "가 "
                    + LATER + "(지금 정하지 않음)면 이유는 받지 않습니다(서류 기간을 정할 때 함께 적습니다)";
        }
        if (recordsYears != null && months != null && recordsYears.matches("[0-9]{1,5}") && months.matches(
                "[0-9]{1,5}") && Integer.parseInt(months) > Integer.parseInt(recordsYears) * 12) {
            return LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS + ": 처리 기록 보관 기간(" + LEGAL_RECORDS_RETENTION_YEARS + "="
                    + recordsYears + "해 = " + Integer.parseInt(recordsYears) * 12
                    + "달)보다 길 수 없습니다(처리 경과를 지우면 연락처·서류도 함께 지워집니다)";
        }
        return null;
    }

    /**
     * 답을 받은 직후 보이는 적용 값 안내, 없으면 null. 고른 해가 법정 하한보다 짧을 때, 하한이 있는 기록만 하한만큼 둔다는 것을 알린다. 그런 기록은 사전조치의무사업자의 불법촬영물등 신고 기록(처리
     * 기록)과 정기 권한 점검 기록(점검 기록)이다.
     */
    static @Nullable String appliedNotice(String name, @Nullable String value, Map<String, String> answers) {
        if (value == null || !value.matches("[0-9]{1,5}")) {
            return null;
        }
        int years = Integer.parseInt(value);
        if (name.equals(LEGAL_RECORDS_RETENTION_YEARS) && "yes".equals(answers.get(LEGAL_PREVENTIVE_MEASURE))
                && years < PREVENTIVE_REPORT_RECORDS_YEARS) {
            return LegalQuestionTexts.illegalFilmingApplied(years);
        }
        if (name.equals(LEGAL_REVIEW_RECORDS_RETENTION_YEARS) && years < ACCESS_RIGHTS_RECORD_YEARS) {
            return LegalQuestionTexts.accountReviewApplied(years);
        }
        return null;
    }

    /**
     * 권장 인프라를 쓰는데 백업 날수가 {@link #RECOMMENDED_BACKUP_DAYS}가 아니면 오류 문구, 맞으면 null. 처리방침에 적히는 날수가 실제 백업과 같아야 한다.
     */
    public static @Nullable String backupError(@Nullable String infra, @Nullable String days) {
        if ((infra == null || INFRA_RECOMMENDED.equals(infra)) && days != null
                && !RECOMMENDED_BACKUP_DAYS.equals(days)) {
            return LEGAL_BACKUP_RETENTION_DAYS + ": 권장 인프라(" + INFRA + "=recommended)의 백업은 최대 "
                    + RECOMMENDED_BACKUP_DAYS
                    + "일 남습니다: " + RECOMMENDED_BACKUP_DAYS + "이어야 합니다(다른 백업을 쓰면 " + INFRA + "=none으로 만듭니다)";
        }
        return null;
    }

    /** 앞뒤에 빈칸이 있는가(전각 빈칸, 줄바꿈 없는 빈칸 같은 유니코드 빈칸도 센다). */
    private static boolean hasOuterSpace(String value) {
        return isSpace(value.codePointAt(0)) || isSpace(value.codePointBefore(value.length()));
    }

    private static boolean isSpace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    /** 빠진 값을 사람에게 묻는 곳. */
    public interface Prompter {

        /**
         * 묻는다.
         *
         * @return 답. 빈 문자열이면 기본값을 쓴다. 입력이 끝났으면 null
         */
        @Nullable
        String ask(SiteQuestion question, @Nullable String defaultValue);

        /** 답이 검증에 걸렸음을 알린다(다시 묻는다). */
        void error(SiteQuestion question, String message);

        /** 앞의 답 때문에 묻지 않고 값을 정한 질문을 한 줄로 알린다. */
        default void skipped(String notice) {
        }

        /** 답을 받은 직후의 안내를 보인다(고른 보관 기간이 법정 하한보다 짧을 때의 적용 값). */
        default void notice(String notice) {
            skipped(notice);
        }
    }
}
