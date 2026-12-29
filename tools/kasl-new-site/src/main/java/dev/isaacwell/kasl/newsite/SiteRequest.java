package dev.isaacwell.kasl.newsite;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * 만들 사이트의 값. 생성 핵심({@link SiteGenerator})의 입력이다. 값은 {@link SiteQuestions}로 검증한 것이어야 한다({@link #of}가 검증한다).
 *
 * @param siteCode
 *            사이트 코드
 * @param siteName
 *            사이트 이름
 * @param siteDomain
 *            본 사이트 도메인
 * @param mediaDomain
 *            media 도메인
 * @param packageName
 *            백엔드의 Java 패키지({@link SiteQuestions#resolve}가 도메인에서 만들었거나 받은 값)
 * @param adminPath
 *            관리자 주소. null이면 자리 표시({@link SiteInit#placeholder})를 넣고 {@link SiteInit#apply}가 채운다. 웹 생성기는 서버에서 받거나 무작위로
 *            만들어 늘 준다. 서버가 지킬 조건은 {@link SiteInit}에 있다
 * @param adminUsername
 *            첫 관리자 아이디. null이면 {@code adminPath}가 null일 때처럼 자리 표시를 넣는다
 * @param infra
 *            권장 인프라를 쓰는가({@link SiteQuestions#INFRA_VALUES}). 사이트의 {@code kaslInfra}
 * @param ci
 *            CI를 어디서 돌리나({@link SiteQuestions#CI}). 사이트의 {@code kaslCi}
 * @param kaslVersion
 *            KASL 버전
 * @param npmDir
 *            npm 패키지 파일 폴더({@code /} 구분 절대 경로). null이면 레지스트리에서 버전으로 받는다
 * @param kaslRepo
 *            공개 저장소에 아직 없는 KASL을 받을 Maven 폴더 저장소의 URI({@code file:///…}). null이면 넣지 않는다
 * @param organizationType
 *            기관의 법적 성격 질문 1: 기관의 종류({@link SiteQuestions#ORGANIZATION_TYPES})
 * @param childProtection
 *            질문 2: 아청법 제34조 ②의 기관·시설. 해당 없으면 빈 목록(설정 파일에는 {@code [none]})
 * @param sensitiveMembership
 *            질문 3: 회원이라는 사실만으로 민감정보가 드러나는가({@code yes}, {@code no})
 * @param telecomBusiness
 *            질문 4: 부가통신사업자인가({@code yes}, {@code no})
 * @param damageGuarantee
 *            질문 5: 손해배상책임 보장의 대상인가({@link SiteQuestions#DAMAGE_GUARANTEE_VALUES})
 * @param ciso
 *            질문 6: 정보보호 최고책임자의 지정·신고({@link SiteQuestions#CISO_VALUES})
 * @param preventiveMeasureOperator
 *            질문 7: 사전조치의무사업자인가. 질문 4가 no면 no
 * @param recordsRetentionYears
 *            처리 기록(정보주체 요구·유출 통지·제공 기록, 신고 기록, 기관 요청 처리 경과)의 보관 해 수
 * @param recordsRetentionReason
 *            그 이유
 * @param requestDocumentsRetentionMonths
 *            기관 요청의 연락처·서류의 보관 달 수. {@link SiteQuestions#LATER}면 지금 정하지 않았다(설정 파일에 주석으로 남긴다)
 * @param requestDocumentsRetentionReason
 *            그 이유. 서류 기간을 정하지 않았으면 null
 * @param reviewRecordsRetentionYears
 *            점검 기록의 보관 해 수
 * @param reviewRecordsRetentionReason
 *            그 이유
 * @param accessLogKeepDays
 *            방문자 접속 로그의 보관 날수. 질문 4가 yes면 93
 * @param processorName
 *            개인정보처리자의 이름
 * @param backupRetentionDays
 *            지운 개인정보가 백업에 남는 최대 날수. 권장 인프라면 60
 * @param locales
 *            운영하는 언어 태그({@link SiteQuestions#LOCALES}, 첫 번째가 기본 언어 ko)
 * @param themeDark
 *            공개 화면의 다크 모드({@link SiteQuestions#THEME_DARK_VALUES}). 앱의 {@code kasl.theme.dark}
 * @param salesKinds
 *            파는 것의 종류({@link SiteQuestions#SALES_KIND_VALUES}). 팔지 않으면 빈 목록
 * @param salesBuyers
 *            주문할 수 있는 사람. 팔지 않으면 null
 * @param salesRecurring
 *            정기 결제. 팔지 않으면 null
 * @param hostingProvider
 *            호스팅서비스 제공자 상호의 처음 값. 팔지 않으면 null
 */
public record SiteRequest(String siteCode, String siteName, String siteDomain, String mediaDomain, String packageName,
        @Nullable String adminPath, @Nullable String adminUsername, String infra, SiteCi ci, String kaslVersion,
        @Nullable String npmDir, @Nullable String kaslRepo, String organizationType, List<String> childProtection,
        String sensitiveMembership, String telecomBusiness, String damageGuarantee, String ciso,
        String preventiveMeasureOperator, String recordsRetentionYears, String recordsRetentionReason,
        String requestDocumentsRetentionMonths, @Nullable String requestDocumentsRetentionReason,
        String reviewRecordsRetentionYears, String reviewRecordsRetentionReason, String accessLogKeepDays,
        String processorName,
        String backupRetentionDays, List<String> locales, String themeDark, List<String> salesKinds,
        @Nullable String salesBuyers, @Nullable String salesRecurring, @Nullable String hostingProvider) {

    /**
     * 검사와 견본 사이트가 묻지 않는 실행에 늘 주는 답. 묻지 않는 실행에서 꼭 줘야 하는 기관의 법적 성격(질문 2~6. 기관의 종류는 부르는 쪽이 준다), 보관 기간과 그 이유, CI다. 견본 사이트에는
     * 신고 모듈이 없어 기관 요청 서류는 지금 정하지 않는다. CI는 단계가 가장 많은 github로 둔다. 질문 7은 질문 4가 no라서 정해진다.
     */
    public static final Map<String, String> SAMPLE_CHOICES = Map.ofEntries(
            Map.entry(SiteQuestions.LEGAL_CHILD_PROTECTION, SiteQuestions.NONE),
            Map.entry(SiteQuestions.LEGAL_SENSITIVE_MEMBERSHIP, "no"),
            Map.entry(SiteQuestions.LEGAL_TELECOM_BUSINESS, "no"),
            Map.entry(SiteQuestions.LEGAL_DAMAGE_GUARANTEE, "below"),
            Map.entry(SiteQuestions.LEGAL_CISO, "designate"),
            Map.entry(SiteQuestions.LEGAL_RECORDS_RETENTION_YEARS, "3"),
            Map.entry(SiteQuestions.LEGAL_RECORDS_RETENTION_REASON, "처리한 내용에 대한 문의와 분쟁, 행정 조사에 답하기 위해"),
            Map.entry(SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS, SiteQuestions.LATER),
            Map.entry(SiteQuestions.LEGAL_REVIEW_RECORDS_RETENTION_YEARS, "3"),
            Map.entry(SiteQuestions.LEGAL_REVIEW_RECORDS_RETENTION_REASON, "1년 주기 점검이 늦어져도 지난 기록을 이어 보기 위해"),
            Map.entry(SiteQuestions.CI, SiteCi.GITHUB.value()));

    /** 사이트 값이 견본인 요청. 만든 파일에서 그 버전의 값(KASL이 관리하는 npm 버전 등)을 읽으려고 쓴다. */
    public static SiteRequest sample(String kaslVersion) {
        Map<String, String> given = new LinkedHashMap<>(SAMPLE_CHOICES);
        given.put(SiteQuestions.SITE_CODE, "kaslsample");
        given.put(SiteQuestions.SITE_DOMAIN, "kaslsample.example.org");
        given.put(SiteQuestions.LEGAL_ORGANIZATION_TYPE, "nonprofit");
        given.put(SiteQuestions.LEGAL_PROCESSOR_NAME, "kaslsample");
        return of(SiteQuestions.resolve(given, null), kaslVersion, null);
    }

    /** 목록을 고칠 수 없게 복사한다. */
    public SiteRequest {
        childProtection = List.copyOf(childProtection);
        locales = List.copyOf(locales);
        salesKinds = List.copyOf(salesKinds);
    }

    /**
     * 답({@link SiteQuestions#resolve}의 결과)으로 만든다. 값을 다시 검증한다.
     *
     * <p>
     * 권장 인프라({@link SiteQuestions#INFRA})가 없으면 recommended다. 보관 기간이 없으면 대화형의 기본 답을 쓴다: 처리 기록·점검 기록은 권장값과 제안 이유, 기관 요청
     * 서류는 지금 정하지 않음이다. 묻지 않는 실행에서 보관 기간을 꼭 받는 것은 {@link SiteQuestions#resolve}가 한다.
     *
     * @throws NewSiteException
     *             값이 빠졌거나({@link NewSiteException#USAGE}) 틀렸을 때({@link NewSiteException#INVALID})
     */
    public static SiteRequest of(Map<String, String> answers, String kaslVersion, @Nullable String kaslRepo) {
        Map<String, String> checked = new LinkedHashMap<>(answers);
        SiteQuestions.checkNames(checked);
        checked.forEach((name, value) -> {
            String error = SiteQuestions.validate(name, value);
            if (error != null) {
                throw NewSiteException.invalid(name + ": " + error);
            }
        });
        if (SiteQuestions.PUBLIC.equals(checked.get(SiteQuestions.LEGAL_ORGANIZATION_TYPE))) {
            throw NewSiteException.invalid(LegalQuestionTexts.PUBLIC_NOT_SUPPORTED);
        }
        String npmDir = checked.get(SiteQuestions.KASL_NPM_DIR);
        String telecom = required(checked, SiteQuestions.LEGAL_TELECOM_BUSINESS);
        String accessLogDays = checked.getOrDefault(SiteQuestions.LEGAL_ACCESS_LOG_KEEP_DAYS,
                SiteQuestions.ACCESS_LOG_LEGAL_DAYS);
        String accessLogError = SiteQuestions.accessLogError(telecom, accessLogDays);
        if (accessLogError != null) {
            throw NewSiteException.invalid(accessLogError);
        }
        String preventive = "no".equals(telecom)
                ? checked.getOrDefault(SiteQuestions.LEGAL_PREVENTIVE_MEASURE, "no")
                : required(checked, SiteQuestions.LEGAL_PREVENTIVE_MEASURE);
        String preventiveError = SiteQuestions.preventiveError(telecom, preventive);
        if (preventiveError != null) {
            throw NewSiteException.invalid(preventiveError);
        }
        List<String> salesKinds = SiteQuestions.values(
                checked.getOrDefault(SiteQuestions.LEGAL_SALES_KINDS, SiteQuestions.NONE));
        String salesError = SiteQuestions.salesError(checked);
        if (salesError != null) {
            throw NewSiteException.invalid(salesError);
        }
        boolean sells = !salesKinds.isEmpty();
        String recordsYears = checked.getOrDefault(SiteQuestions.LEGAL_RECORDS_RETENTION_YEARS,
                SiteQuestions.RECOMMENDED_RECORD_YEARS);
        String documentsMonths = checked.getOrDefault(SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS,
                SiteQuestions.LATER);
        String documentsReason = checked.get(SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON);
        String documentsError = SiteQuestions.documentsError(recordsYears, documentsMonths, documentsReason);
        if (documentsError != null) {
            throw NewSiteException.invalid(documentsError);
        }
        if (!SiteQuestions.LATER.equals(documentsMonths) && documentsReason == null) {
            throw NewSiteException.usage(SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON + "의 값이 없습니다");
        }
        String infra = checked.getOrDefault(SiteQuestions.INFRA, SiteQuestions.INFRA_RECOMMENDED);
        String backupDays = SiteQuestions.INFRA_RECOMMENDED.equals(infra)
                ? checked.getOrDefault(SiteQuestions.LEGAL_BACKUP_RETENTION_DAYS, SiteQuestions.RECOMMENDED_BACKUP_DAYS)
                : required(checked, SiteQuestions.LEGAL_BACKUP_RETENTION_DAYS);
        String backupError = SiteQuestions.backupError(infra, backupDays);
        if (backupError != null) {
            throw NewSiteException.invalid(backupError);
        }
        return new SiteRequest(required(checked, SiteQuestions.SITE_CODE), required(checked, SiteQuestions.SITE_NAME),
                required(checked, SiteQuestions.SITE_DOMAIN), required(checked, SiteQuestions.MEDIA_DOMAIN),
                required(checked, SiteQuestions.PACKAGE_NAME), checked.get(SiteQuestions.ADMIN_PATH),
                checked.get(SiteQuestions.ADMIN_USERNAME),
                infra, ci(required(checked, SiteQuestions.CI)), kaslVersion,
                npmDir == null ? null : SiteQuestions.normalizeNpmDir(npmDir), kaslRepo,
                required(checked, SiteQuestions.LEGAL_ORGANIZATION_TYPE),
                SiteQuestions.values(required(checked, SiteQuestions.LEGAL_CHILD_PROTECTION)),
                required(checked, SiteQuestions.LEGAL_SENSITIVE_MEMBERSHIP),
                telecom, required(checked, SiteQuestions.LEGAL_DAMAGE_GUARANTEE),
                required(checked, SiteQuestions.LEGAL_CISO), preventive,
                recordsYears,
                checked.getOrDefault(SiteQuestions.LEGAL_RECORDS_RETENTION_REASON,
                        SiteQuestions.SUGGESTED_RECORDS_REASON),
                documentsMonths, documentsReason,
                checked.getOrDefault(SiteQuestions.LEGAL_REVIEW_RECORDS_RETENTION_YEARS,
                        SiteQuestions.RECOMMENDED_RECORD_YEARS),
                checked.getOrDefault(SiteQuestions.LEGAL_REVIEW_RECORDS_RETENTION_REASON,
                        SiteQuestions.SUGGESTED_REVIEW_RECORDS_REASON),
                accessLogDays, required(checked, SiteQuestions.LEGAL_PROCESSOR_NAME), backupDays,
                SiteLocales.tags(checked.getOrDefault(SiteQuestions.LOCALES, SiteQuestions.LOCALES_KO)),
                checked.getOrDefault(SiteQuestions.THEME_DARK, SiteQuestions.THEME_DARK_OFF), salesKinds,
                sells ? required(checked, SiteQuestions.LEGAL_SALES_BUYERS) : null,
                sells ? required(checked, SiteQuestions.LEGAL_SALES_RECURRING) : null,
                sells ? required(checked, SiteQuestions.LEGAL_SALES_HOSTING_PROVIDER) : null);
    }

    /** 사이트를 가리키는 값만 적는다. 관리자 주소와 첫 관리자 아이디가 로그에 남지 않게 한다. */
    @Override
    public String toString() {
        return "SiteRequest[siteCode=" + siteCode + ", siteDomain=" + siteDomain + ", kaslVersion=" + kaslVersion + "]";
    }

    private static SiteCi ci(String value) {
        SiteCi ci = SiteCi.of(value);
        if (ci == null) {
            throw NewSiteException.invalid(SiteQuestions.CI + ": " + value);
        }
        return ci;
    }

    private static String required(Map<String, String> answers, String name) {
        String value = answers.get(name);
        if (value == null) {
            throw NewSiteException.usage(name + "의 값이 없습니다");
        }
        return value;
    }

    /** 템플릿 파일의 {@code {{이름}}}에 넣는 값. 질문의 값과, 그 값에서 계산한 값(이스케이프, npm 버전, 안내 문단)이다. */
    public Map<String, String> templateValues() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("site_code", siteCode);
        values.put("site_name", siteName);
        values.put("site_domain", siteDomain);
        values.put("media_domain", mediaDomain);
        values.put("package_name", packageName);
        values.put("admin_path", adminPath == null ? SiteInit.placeholder(SiteQuestions.ADMIN_PATH) : adminPath);
        values.put("admin_username",
                adminUsername == null ? SiteInit.placeholder(SiteQuestions.ADMIN_USERNAME) : adminUsername);
        values.put("kasl_version", kaslVersion);
        values.put("kasl_infra", infra);
        values.put("legal_organization_type", organizationType);
        values.put("legal_child_protection", childProtection.isEmpty()
                ? "[" + SiteQuestions.NONE + "]"
                : "[" + String.join(", ", childProtection) + "]");
        values.put("legal_sensitive_membership", sensitiveMembership);
        values.put("legal_telecom_business", telecomBusiness);
        values.put("legal_damage_guarantee", damageGuarantee);
        values.put("legal_ciso", ciso);
        values.put("legal_preventive_measure_operator", preventiveMeasureOperator);
        values.put("legal_sales", salesYaml());
        values.put("legal_records_retention_years", recordsRetentionYears);
        values.put("legal_records_retention_reason", recordsRetentionReason);
        values.put("legal_request_documents_retention", requestDocumentsYaml());
        values.put("legal_review_records_retention_years", reviewRecordsRetentionYears);
        values.put("legal_review_records_retention_reason", reviewRecordsRetentionReason);
        values.put("legal_records_retention_applied", recordsAppliedComment());
        values.put("legal_review_records_retention_applied", reviewAppliedComment());
        values.put("legal_access_log_keep_days", accessLogKeepDays);
        values.put("legal_processor_name", processorName);
        values.put("legal_backup_retention_days", backupRetentionDays);
        values.put("kasl_infra_first_steps", recommendedInfra()
                ? "\n3. 권장 인프라(`gradle.properties`의 `kaslInfra=recommended`): 서버에 올릴 사이트 설정 `deploy/site.conf`는 생성기가 "
                        + "답한 값으로 만들었습니다. 기관 장비·외부 DB를 쓰면 그 파일의 역할 스위치를 고치고 `./kasl ops check site-conf`로 "
                        + "봅니다. 이것도 첫 커밋에 넣습니다. "
                        + "서버를 준비하면 `./kasl ops add server <별칭>`으로 서버 파일을 만듭니다(서버 규모는 서버마다 거기서 정합니다)."
                : "\n3. 이 사이트는 권장 인프라를 쓰지 않습니다(`gradle.properties`의 `kaslInfra=none`): 개발 도구는 앱의 실행 jar와 이미지까지 만들고, "
                        + "운영 서버와 배포는 기관의 방식으로 갖춥니다. 갖출 조건과 법적 의무는 KASL 문서 `docs/environment/README.md`(운영 환경 조건)입니다.");
        values.put("kasl_ci", ci.value());
        values.put("kasl_ci_first_steps", ciFirstSteps());
        values.put("kasl_ci_check_all", ciCheckAll());
        values.put("kasl_ci_note", ciNote());
        // JSON 문자열(package.json의 description)과 타입스크립트의 작은따옴표 문자열(i18n.ts)
        values.put("site_name_json", siteName.replace("\\", "\\\\")
                .replace("\"", "\\\""));
        String siteNameTs = siteName.replace("\\", "\\\\")
                .replace("'", "\\'");
        values.put("site_name_ts", siteNameTs);
        // 운영하는 언어
        values.put("kasl_locales", SiteLocales.yaml(locales));
        values.put("site_i18n_import", SiteLocales.i18nImport(locales));
        values.put("site_i18n_export", SiteLocales.i18nExport(locales, siteNameTs));
        // 공개 화면의 다크 모드
        values.put("theme_dark", themeDark);
        values.put("kasl_npm_spec", npmSpec("isaacwell-kasl"));
        values.put("kasl_config_npm_spec", npmSpec("isaacwell-kasl-config"));
        values.put("kasl_npm_note", npmDir == null
                ? ""
                : "\n\nKASL의 프론트 패키지(`@isaacwell/kasl`, `@isaacwell/kasl-config`)를 공개 레지스트리가 아니라 패키지 파일로 받게 만들었습니다: "
                        + "`frontend/package.json`이 `" + npmDir + "`의 파일을 가리킵니다. KASL이 레지스트리에 올라오면 두 줄을 버전(`"
                        + kaslVersion
                        + "`)으로 바꾸고 `./kasl update dependency-locks frontend`(`npm install`)로 잠금 파일을 다시 만듭니다.");
        values.put("kasl_repo_property", kaslRepo == null
                ? ""
                : "\n# 공개 저장소에 아직 없는 KASL을 받을 폴더 저장소(사이트를 만든 PC의 경로). KASL이 공개 저장소에 올라오면 지운다\n"
                        + "kaslRepo=" + kaslRepo + "\n");
        return values;
    }

    /** README "처음 한 번"의 CI 항목. */
    private String ciFirstSteps() {
        return switch (ci) {
            case GITHUB ->
                "\n4. CI(`gradle.properties`의 `kaslCi=github`): `.github/workflows/ci.yml`이 GitHub Actions에서 `main`에 push할 때와 "
                        + "pull request마다 `./kasl check all`의 단계를 돌립니다. GitHub이 주는 러너(ubuntu-24.04) 전용이고, 비공개 저장소는 사용 시간에 "
                        + "요금이 듭니다. 이 파일은 관리 사본이라 Dependabot을 쓰면 갱신 대상에서 뺍니다(고친 PR은 빌드가 실패합니다). "
                        + "이 워크플로는 실제 러너에서 아직 돌려 보지 않았습니다.";
            case FORGEJO ->
                "\n4. CI(`gradle.properties`의 `kaslCi=forgejo`): `.forgejo/workflows/ci.yml`이 Forgejo Actions에서 push와 "
                        + "pull request마다 `./kasl check all`의 단계를 돌립니다. 직접 둔 러너(라벨 `docker`)에 JDK 25, Node.js, uv, tar와 "
                        + "루트 없는 Podman 소켓이 있어야 합니다(워크플로 파일의 머리말). 이 워크플로는 실제 러너에서 아직 돌려 보지 않았습니다.";
            case NONE -> "\n4. CI(`gradle.properties`의 `kaslCi=none`): KASL이 만든 CI 파일이 없습니다. 직접 둔 CI가 없다면 push 전에 "
                    + "`./kasl check all`을 실행합니다. CI를 직접 만들면 작업마다 `./kasl check all --only <단계>`를 부르고, 워크플로 파일 이름은 "
                    + "`ci.yml`이 아닌 것으로 합니다(`renovate.json`이 KASL의 CI 파일 이름을 갱신 대상에서 뺍니다). 나중에 KASL의 CI 파일을 "
                    + "두려면 `kaslCi`를 고치고 `./kasl upgrade`를 실행합니다.";
        };
    }

    /** README 명령 표의 {@code ./kasl check all} 칸에 붙이는 말. */
    private String ciCheckAll() {
        return switch (ci) {
            case GITHUB -> " (CI가 GitHub Actions에서 같은 단계를 돌립니다)";
            case FORGEJO -> " (CI가 Forgejo Actions에서 같은 단계를 돌립니다)";
            case NONE -> " (KASL이 만든 CI가 없습니다. 직접 둔 CI가 없다면 push 전의 유일한 검사입니다)";
        };
    }

    /** CLAUDE.md "이 사이트"의 CI 줄. */
    private String ciNote() {
        String fixed = " `kaslCi`는 사람이 정한 값이라 에이전트가 바꾸지 않습니다.";
        return switch (ci) {
            case GITHUB ->
                "- CI: GitHub Actions(`gradle.properties`의 `kaslCi=github`). `.github/workflows/ci.yml`은 관리 사본입니다. "
                        + "워크플로를 더하면 `ci.yml`이 아닌 이름으로 둡니다." + fixed;
            case FORGEJO ->
                "- CI: Forgejo Actions(`gradle.properties`의 `kaslCi=forgejo`). `.forgejo/workflows/ci.yml`과 "
                        + "`.forgejo/actionlint.yaml`은 관리 사본입니다." + fixed;
            case NONE -> "- CI: KASL이 만든 CI 파일이 없습니다(`gradle.properties`의 `kaslCi=none`). 직접 둔 CI가 없다면 push 전에 "
                    + "`./kasl check all`을 직접 돌립니다." + fixed;
        };
    }

    /** 물건이나 유료 서비스를 파는가. */
    public boolean sells() {
        return !salesKinds.isEmpty();
    }

    /** 설정 파일의 {@code sales:} 아래 줄. 팔지 않으면 종류 한 줄뿐이다. */
    private String salesYaml() {
        if (!sells()) {
            return "      kinds: [" + SiteQuestions.NONE + "]";
        }
        return "      kinds: [" + String.join(", ", salesKinds) + "]\n      buyers: " + salesBuyers
                + "\n      recurring: " + salesRecurring + "\n      hosting-provider: \"" + hostingProvider + "\"";
    }

    /** 권장 인프라를 쓰는가({@code kaslInfra=recommended}). */
    public boolean recommendedInfra() {
        return SiteQuestions.INFRA_RECOMMENDED.equals(infra);
    }

    /**
     * 설정 파일의 기관 요청 서류 두 줄. 지금 정하지 않았으면 두 키를 주석으로 남긴다: 신고 모듈을 넣으면 값이 없어 앱이 시작하지 않으므로 그때 채운다.
     */
    private String requestDocumentsYaml() {
        if (SiteQuestions.LATER.equals(requestDocumentsRetentionMonths) || requestDocumentsRetentionReason == null) {
            // 내용 줄을 닫는 따옴표보다 네 칸 더 들여 써서 YAML의 legal 아래 들여쓰기(4칸)를 남긴다
            return """
                        # 새 사이트를 만들 때 지금 정하지 않았다(later). 신고 모듈을 넣기 전에 주석을 풀고 달과 이유를 채운다
                        # request-documents-retention-months: <1~120>
                        # request-documents-retention-reason: "<이유>"
                    """.stripTrailing();
        }
        return "    request-documents-retention-months: " + requestDocumentsRetentionMonths + "\n"
                + "    request-documents-retention-reason: \"" + requestDocumentsRetentionReason + "\"";
    }

    /** 처리 기록을 법정 하한보다 짧게 고른 사전조치의무사업자에게 설정 파일 주석으로 보이는 적용 값. 해당하지 않으면 빈 문자열. */
    private String recordsAppliedComment() {
        int years = Integer.parseInt(recordsRetentionYears);
        if (!"yes".equals(preventiveMeasureOperator) || years >= SiteQuestions.PREVENTIVE_REPORT_RECORDS_YEARS) {
            return "";
        }
        return "\n    # 지금 값 " + years + "년: 불법촬영물등 신고는 법에 따라 " + SiteQuestions.PREVENTIVE_REPORT_RECORDS_YEARS
                + "년(유통방지 고시 제5조 ④), 그 밖의 처리 기록은 " + years + "년";
    }

    /** 점검 기록을 법정 하한보다 짧게 골랐을 때 설정 파일 주석으로 보이는 적용 값. 해당하지 않으면 빈 문자열. */
    private String reviewAppliedComment() {
        int years = Integer.parseInt(reviewRecordsRetentionYears);
        if (years >= SiteQuestions.ACCESS_RIGHTS_RECORD_YEARS) {
            return "";
        }
        return "\n    # 지금 값 " + years + "년: 정기 권한 점검 기록은 법에 따라 " + SiteQuestions.ACCESS_RIGHTS_RECORD_YEARS
                + "년(안전성 확보조치 기준 고시 제5조 ③), 그 밖의 점검 기록은 " + years + "년";
    }

    private String npmSpec(String file) {
        return npmDir == null ? kaslVersion : "file:" + npmDir + "/" + file + "-" + kaslVersion + ".tgz";
    }
}
