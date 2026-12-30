package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 생성 핵심을 jar에 든 템플릿 원본으로 돌린다. 파일 시스템을 쓰지 않는다. */
class SiteGeneratorTest {

    /** 운영 주체의 법적 성격 질문 2~6의 답(질문 4가 no라서 질문 7은 no). */
    private static final Map<String, String> LEGAL_ANSWERS = Map.of("legal_child_protection", "none",
            "legal_sensitive_membership", "no", "legal_telecom_business", "no", "legal_damage_guarantee", "below",
            "legal_ciso", "not-provider");

    private static SiteRequest createRequest(@Nullable String npmDir, @Nullable String kaslRepo) {
        return createRequest(npmDir, kaslRepo, null);
    }

    private static SiteRequest createRequest(@Nullable String npmDir, @Nullable String kaslRepo,
            @Nullable String infra) {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("site_code", "church");
        answers.put("site_name", "우리 \"교회\"'s");
        answers.put("site_domain", "church.example.org");
        answers.put("media_domain", "media.church.example.org");
        answers.put("package_name", "kr.or.church");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "재단법인 데모교회");
        answers.putAll(LEGAL_ANSWERS);
        answers.put("ci", "github");
        if (npmDir != null) {
            answers.put("kasl_npm_dir", npmDir);
        }
        if (infra != null) {
            answers.put("infra", infra);
        }
        if ("none".equals(infra)) {
            // 권장 인프라가 아니면 백업 날수에 기본값이 없다. 두 구성이 같은 값이어야 차이가 gradle.properties와 README뿐이다
            answers.put("legal_backup_retention_days", "60");
        }
        return SiteRequest.of(answers, "1.2.3", kaslRepo);
    }

    /** CI를 고른 요청. */
    private static SiteRequest createRequestWithCi(String ci) {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("site_code", "church");
        answers.put("site_name", "데모교회");
        answers.put("site_domain", "church.example.org");
        answers.put("media_domain", "media.church.example.org");
        answers.put("package_name", "kr.or.church");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "재단법인 데모교회");
        answers.putAll(LEGAL_ANSWERS);
        answers.put("ci", ci);
        return SiteRequest.of(answers, "1.2.3", null);
    }

    /** CI 폴더(.github, .forgejo) 아래 파일의 경로(이름 순). */
    private static List<String> ciPaths(List<SiteFile> files) {
        return files.stream()
                .map(SiteFile::path)
                .filter(path -> path.startsWith(".github/") || path.startsWith(".forgejo/"))
                .sorted()
                .toList();
    }

    private static SiteRequest createRequestWithLocales(String locales) {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("site_code", "church");
        answers.put("site_name", "우리 \"교회\"'s");
        answers.put("site_domain", "church.example.org");
        answers.put("media_domain", "media.church.example.org");
        answers.put("package_name", "kr.or.church");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "재단법인 데모교회");
        answers.putAll(LEGAL_ANSWERS);
        answers.put("ci", "github");
        answers.put("site_locales", locales);
        return SiteRequest.of(answers, "1.2.3", null);
    }

    /** 공개 화면의 다크 모드를 준 요청. null이면 주지 않는다(기본값). */
    private static SiteRequest createRequestWithThemeDark(@Nullable String themeDark) {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("site_code", "church");
        answers.put("site_name", "우리 \"교회\"'s");
        answers.put("site_domain", "church.example.org");
        answers.put("media_domain", "media.church.example.org");
        answers.put("package_name", "kr.or.church");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "재단법인 데모교회");
        answers.putAll(LEGAL_ANSWERS);
        answers.put("ci", "github");
        if (themeDark != null) {
            answers.put("theme_dark", themeDark);
        }
        return SiteRequest.of(answers, "1.2.3", null);
    }

    /** 보관 기간의 답을 준 요청. */
    private static SiteRequest createRequestWithRetention(String preventive, String recordsYears,
            String documentsMonths,
            @Nullable String documentsReason, String reviewYears) {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("site_code", "church");
        answers.put("site_name", "데모교회");
        answers.put("site_domain", "church.example.org");
        answers.put("media_domain", "media.church.example.org");
        answers.put("package_name", "kr.or.church");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "재단법인 데모교회");
        answers.putAll(LEGAL_ANSWERS);
        answers.put("ci", "github");
        answers.put("legal_telecom_business", "yes");
        answers.put("legal_ciso", "designate");
        answers.put("legal_preventive_measure_operator", preventive);
        answers.put("legal_records_retention_years", recordsYears);
        answers.put("legal_records_retention_reason", "분쟁에 답하기 위해");
        answers.put("legal_request_documents_retention_months", documentsMonths);
        if (documentsReason != null) {
            answers.put("legal_request_documents_retention_reason", documentsReason);
        }
        answers.put("legal_review_records_retention_years", reviewYears);
        answers.put("legal_review_records_retention_reason", "이행을 보이기 위해");
        return SiteRequest.of(answers, "1.2.3", null);
    }

    /** 사전 글에서 {@code  'site.…':}로 시작하는 줄의 키(나온 순서). */
    private static List<String> dictionaryKeys(String text) {
        return text.lines()
                .filter(line -> line.startsWith("  'site."))
                .map(line -> line.substring(3, line.indexOf('\'', 3)))
                .toList();
    }

    private static Map<String, SiteFile> byPath(List<SiteFile> files) {
        return files.stream()
                .collect(Collectors.toMap(SiteFile::path, file -> file));
    }

    private static SiteFile get(Map<String, SiteFile> files, String path) {
        SiteFile file = files.get(path);
        if (file == null) {
            throw new AssertionError("파일이 없습니다: " + path);
        }
        return file;
    }

    @Nested
    @DisplayName("generate 테스트")
    class GenerateTest {

        @Test
        @DisplayName("템플릿 파일을 채우고 패키지 폴더를 만들며 템플릿의 흔적(.tmpl, __package__, {{)이 남지 않는다")
        void generate_bundledTemplate_rendersEverything() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(files).containsKeys("backend/src/main/java/kr/or/church/SiteApplication.java",
                    "gradle.properties", "frontend/package.json", "README.md", "CLAUDE.md");
            // 배포 템플릿은 서버 도구 번들에 있다. 사이트의 deploy/에는 생성기가 만든 site.conf와 그 안내뿐이다
            assertThat(files.keySet()
                    .stream()
                    .filter(path -> path.startsWith("deploy/"))).containsExactlyInAnyOrder("deploy/site.conf",
                            "deploy/README.md");
            assertThat(files.keySet()).noneMatch(path -> path.endsWith(".tmpl") || path.contains("__package__"));
            assertThat(get(files, "backend/src/main/java/kr/or/church/SiteApplication.java")
                    .text()).startsWith("package kr.or.church;");
            assertThat(get(files, "gradle.properties")
                    .text())
                    .contains("kaslVersion=1.2.3\n", "\nkaslUpgradedVersion=1.2.3\n", "\nkaslInfra=recommended\n")
                    .doesNotContain("kaslRepo");
        }

        @Test
        @DisplayName("권장 인프라를 쓰면(기본) kaslInfra=recommended를 적고 답한 값으로 deploy/site.conf를 만들며 서버 규모는 넣지 않는다")
        void generate_recommendedInfra_writesSiteConf() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null, "recommended")));

            // Then
            assertThat(get(files, "gradle.properties")
                    .text()).contains("\nkaslInfra=recommended\n");
            assertThat(get(files, "README.md")
                    .text())
                    .contains("`deploy/site.conf`", "`./kasl ops check site-conf`", "`./kasl ops add server <별칭>`")
                    .doesNotContain("kaslInfra=none", "init site-conf");
            String yaml = get(files, "backend/src/main/resources/application.yaml").text();
            String days = yaml.lines()
                    .filter(line -> line.strip()
                            .startsWith("access-log-keep-days:"))
                    .findFirst()
                    .orElseThrow()
                    .replaceAll(".*:\\s*", "");
            assertThat(get(files, "deploy/site.conf")
                    .text()).contains("\nSITE=church\n", "\nSITE_DOMAIN=church.example.org\n",
                            "\nMEDIA_DOMAIN=media.church.example.org\n", "\nMODULES=\n",
                            "\nACCESS_LOG_KEEP_DAYS=" + days + "\n")
                    .doesNotContain("SERVER_SIZE", "{{");
        }

        @Test
        @DisplayName("권장 인프라를 쓰지 않으면 kaslInfra=none을 적고 README가 운영 환경 조건 문서를 가리키며 infra 명령을 말하지 않는다")
        void generate_noInfra_readmePointsToEnvironment() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null, "none")));

            // Then
            assertThat(get(files, "gradle.properties")
                    .text()).contains("\nkaslInfra=none\n")
                    .doesNotContain("kaslInfra=recommended");
            assertThat(get(files, "README.md")
                    .text()).contains("`kaslInfra=none`", "`docs/environment/README.md`")
                    .doesNotContain("site-conf");
            assertThat(files.keySet()).noneMatch(path -> path.startsWith("deploy/"));
        }

        @Test
        @DisplayName("두 구성의 차이는 gradle.properties와 README.md, 권장 인프라의 deploy/뿐이다(KASL이 관리하는 파일과 코드는 같다)")
        void generate_infraBranches_differOnlyInPropertiesAndReadme() {
            // When
            Map<String, SiteFile> recommended = byPath(
                    SiteGenerator.generate(createRequest(null, null, "recommended")));
            Map<String, SiteFile> none = byPath(SiteGenerator.generate(createRequest(null, null, "none")));

            // Then
            assertThat(recommended.keySet()).filteredOn(path -> !none.containsKey(path))
                    .containsExactlyInAnyOrder("deploy/site.conf", "deploy/README.md");
            assertThat(recommended.keySet()).containsAll(none.keySet());
            assertThat(none.keySet()).filteredOn(path -> !get(recommended, path).equals(none.get(path)))
                    .containsExactlyInAnyOrder("gradle.properties", "README.md");
        }

        @Test
        @DisplayName("언어 질문의 기본값(한국어만)이면 언어 목록이 ko 하나이고 영어 사전과 site_en.properties가 없다")
        void generate_defaultLocales_koreanOnly() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("    default-locale: ko\n    locales: [ko]\n");
            assertThat(get(files, "frontend/src/generated/build-settings.ts")
                    .text()).contains("i18n: { defaultLocale: 'ko', locales: ['ko'] },");
            assertThat(get(files, "frontend/src/i18n.ts")
                    .text())
                    .startsWith(
                            "import { createI18n, defineMessages, mergeMessages } from '@isaacwell/kasl/headless';\n")
                    .endsWith("\nexport const i18n = createI18n('ko', mergeMessages(ko));\n")
                    .doesNotContain("\nconst en");
            assertThat(files).doesNotContainKey("backend/src/main/resources/messages/site_en.properties");
        }

        @Test
        @DisplayName("한국어와 영어를 고르면 언어 목록, 사이트 설정, 영어 사전, 영어 백엔드 사전이 함께 바뀐다")
        void generate_koreanAndEnglish_addsEnglishEverywhere() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequestWithLocales("ko,en")));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("    default-locale: ko\n    locales: [ko, en]\n");
            assertThat(get(files, "frontend/src/generated/build-settings.ts")
                    .text()).contains("i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },");
            assertThat(get(files, "frontend/src/i18n.ts")
                    .text()).contains("  type Dictionary,\n", "const en: Dictionary<typeof ko> = {\n",
                            "  'site.name': '우리 \"교회\"\\'s',\n",
                            "export const i18n = createI18n('ko', mergeMessages(ko), { en: mergeMessages(en) });\n");
            assertThat(get(files, "backend/src/main/resources/messages/site_en.properties")
                    .text()).startsWith("# ");
        }

        @Test
        @DisplayName("영어 사전의 키는 템플릿의 한국어 사전의 키와 같다(다르면 사이트의 타입 검사가 실패한다)")
        void generate_koreanAndEnglish_sameDictionaryKeys() {
            // Given
            String text = get(byPath(SiteGenerator.generate(createRequestWithLocales("ko,en"))), "frontend/src/i18n.ts")
                    .text();
            int en = text.indexOf("\nconst en:");

            // When
            List<String> koKeys = dictionaryKeys(text.substring(text.indexOf("const ko ="), en));
            List<String> enKeys = dictionaryKeys(text.substring(en));

            // Then
            assertThat(enKeys).isNotEmpty()
                    .isEqualTo(koKeys);
        }

        @Test
        @DisplayName("두 언어 구성의 차이는 언어 목록, 사이트 설정, 프론트 사전, 영어 백엔드 사전뿐이다")
        void generate_localeBranches_differOnlyInLocaleFiles() {
            // When
            Map<String, SiteFile> korean = byPath(SiteGenerator.generate(createRequestWithLocales("ko")));
            Map<String, SiteFile> english = byPath(SiteGenerator.generate(createRequestWithLocales("ko,en")));

            // Then
            assertThat(english.keySet()).filteredOn(path -> !get(english, path).equals(korean.get(path)))
                    .containsExactlyInAnyOrder("backend/src/main/resources/application.yaml",
                            "backend/src/main/resources/messages/site_en.properties",
                            "frontend/src/generated/build-settings.ts", "frontend/src/i18n.ts");
            assertThat(korean.keySet()).isSubsetOf(english.keySet());
        }

        @Test
        @DisplayName("보관 기간 세 값과 이유를 application.yaml의 kasl.legal에 적는다")
        void generate_retentionChoices_writesLegalKeys() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequestWithRetention("no", "3", "6",
                    "공소시효를 고려해", "5")));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text())
                    .contains("\n    records-retention-years: 3\n    records-retention-reason: \"분쟁에 답하기 위해\"\n",
                            "\n    request-documents-retention-months: 6\n",
                            "\n    request-documents-retention-reason: \"공소시효를 고려해\"\n",
                            "\n    review-records-retention-years: 5\n    review-records-retention-reason: \"이행을 보이기 위해\"\n")
                    .doesNotContain("report-records", "지금 값");
        }

        @Test
        @DisplayName("기관 요청 서류를 지금 정하지 않으면(later) 두 키를 주석으로 남긴다")
        void generate_documentsLater_commentsKeys() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequestWithRetention("no", "3", "later",
                    null, "3")));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("\n    # request-documents-retention-months: <1~120>\n",
                            "\n    # request-documents-retention-reason: \"<이유>\"\n")
                    .doesNotContain("\n    request-documents-retention-months:");
        }

        @Test
        @DisplayName("고른 값이 법정 하한보다 짧으면 설정 파일 주석에 고른 값과 적용 값을 함께 적는다")
        void generate_shorterThanFloors_writesAppliedComments() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequestWithRetention("yes", "1", "later",
                    null, "2")));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("\n    # 지금 값 1년: 불법촬영물등 신고는 법에 따라 3년(유통방지 고시 제5조 ④), 그 밖의 처리 기록은 1년\n",
                            "\n    # 지금 값 2년: 정기 권한 점검 기록은 법에 따라 3년(안전성 확보조치 기준 고시 제5조 ③), 그 밖의 점검 기록은 2년\n");
        }

        @Test
        @DisplayName("공개 다크 모드를 주지 않으면 off로 application.yaml과 빌드 설정에 적는다")
        void generate_themeDarkOmitted_writesOff() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequestWithThemeDark(null)));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("\n    dark: \"off\"\n");
            assertThat(get(files, "frontend/src/generated/build-settings.ts")
                    .text()).contains("  theme: { dark: 'off' },\n");
        }

        @ParameterizedTest
        @ValueSource(strings = {"off", "system-with-toggle"})
        @DisplayName("공개 다크 모드의 답을 application.yaml의 kasl.theme.dark와 빌드 설정에 그대로 적는다")
        void generate_themeDark_writesValue(String themeDark) {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequestWithThemeDark(themeDark)));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("  theme:\n", "\n    dark: \"" + themeDark + "\"\n");
            assertThat(get(files, "frontend/src/generated/build-settings.ts")
                    .text()).contains("  theme: { dark: '" + themeDark + "' },\n");
        }

        @Test
        @DisplayName("다크 모드를 켠 구성과 끈 구성의 차이는 application.yaml과 빌드 설정뿐이다")
        void generate_themeDarkBranches_differOnlyInSettings() {
            // When
            Map<String, SiteFile> off = byPath(SiteGenerator.generate(createRequestWithThemeDark("off")));
            Map<String, SiteFile> toggle = byPath(
                    SiteGenerator.generate(createRequestWithThemeDark("system-with-toggle")));

            // Then
            assertThat(toggle.keySet()).isEqualTo(off.keySet())
                    .filteredOn(path -> !get(toggle, path).equals(off.get(path)))
                    .containsExactlyInAnyOrder("backend/src/main/resources/application.yaml",
                            "frontend/src/generated/build-settings.ts");
        }

        @Test
        @DisplayName("공개 다크 모드의 틀린 값은 값 검증 오류로 받지 않는다")
        void generate_themeDarkInvalid_throwsInvalid() {
            // When, Then
            assertThatThrownBy(() -> createRequestWithThemeDark("dark")).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("theme_dark", "system-with-toggle")
                    .extracting(error -> ((NewSiteException) error).exitCode())
                    .isEqualTo(NewSiteException.INVALID);
        }

        @Test
        @DisplayName("사이트 이름은 JSON과 타입스크립트 문자열에 이스케이프해서 넣는다")
        void generate_siteNameWithQuotes_escaped() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(get(files, "frontend/package.json")
                    .text()).contains("\"description\": \"우리 \\\"교회\\\"'s의 프론트엔드");
            assertThat(get(files, "frontend/src/i18n.ts")
                    .text()).contains("'site.name': '우리 \"교회\"\\'s',");
        }

        @Test
        @DisplayName("관리자 주소와 이름이 없으면 자리 표시를 넣는다(파일을 쓴 뒤 SiteInit이 채운다)")
        void generate_noSecrets_placeholders() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text())
                    .contains("path: KASL-INIT-admin_path\n", "bootstrap-username: \"KASL-INIT-admin_username\"");
        }

        @Test
        @DisplayName("운영 주체의 법적 성격의 답을 설정 파일에 쓴다: 해당 없음은 [none], yes·no는 따옴표로 감싼다")
        void generate_legalAnswers_writesAnswers() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text())
                    .contains("organization-type: nonprofit\n", "child-protection-facilities: [none]\n",
                            "sensitive-membership: \"no\"\n", "telecom-business: \"no\"\n",
                            "damage-guarantee: below\n", "ciso: not-provider\n",
                            "preventive-measure-operator: \"no\"\n", "    sales:\n      kinds: [none]\n    #")
                    .doesNotContain("unknown");
            assertThat(get(files, "frontend/src/generated/build-settings.ts")
                    .text()).doesNotContain("sells");
        }

        @ParameterizedTest
        @ValueSource(strings = {"none", "prorated-refund", "period-end-or-refund"})
        @DisplayName("판매하는 사이트는 판매의 선언을 설정 파일에 쓰고, 프론트 빌드 설정과 다음에 할 일에 알린다")
        void generate_selling_writesSales(String recurring) {
            // Given
            Map<String, String> answers = new LinkedHashMap<>(LEGAL_ANSWERS);
            answers.putAll(Map.of("site_code", "shop", "site_name", "shop", "site_domain", "shop.example.org",
                    "media_domain", "media.shop.example.org", "package_name", "org.example.shop",
                    "legal_organization_type", "commercial", "legal_processor_name", "주식회사 데모", "ci", "github"));
            answers.putAll(Map.of("legal_sales_kinds", "goods, digital", "legal_sales_buyers", "members",
                    "legal_sales_recurring", recurring, "legal_sales_hosting_provider", "주식회사 호스팅"));

            // When
            SiteRequest request = SiteRequest.of(answers, "1.2.3", null);
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(request));

            // Then
            assertThat(get(files, "backend/src/main/resources/application.yaml")
                    .text()).contains("""
                                sales:
                                  kinds: [goods, digital]
                                  buyers: members
                                  recurring: %s
                                  hosting-provider: "주식회사 호스팅"
                            """.formatted(recurring));
            assertThat(get(files, "frontend/src/generated/build-settings.ts")
                    .text()).contains("kasl.legal.sales.kinds에서", "\n  sells: true,\n");
            assertThat(LegalQuestionTexts.nextSteps(request)).anyMatch(line -> line.contains("TradeRecordSource"))
                    .anyMatch(line -> line.contains("회원 모듈"));
        }

        @Test
        @DisplayName("고른 답을 모아 보이고 공개 전에 고객과 확인하라고 한 번 알린다. 민감정보가 예면 별도 동의도 알린다")
        void nextSteps_answers_listsAnswersToConfirm() {
            // Given
            Map<String, String> answers = new LinkedHashMap<>(LEGAL_ANSWERS);
            answers.putAll(Map.of("site_code", "church", "site_name", "church", "site_domain", "church.example.org",
                    "media_domain", "media.church.example.org", "package_name", "kr.or.church",
                    "legal_organization_type", "nonprofit", "legal_processor_name", "재단법인 데모교회", "ci", "github"));
            answers.put("legal_sensitive_membership", "yes");
            answers.put("legal_child_protection", "school,academy");

            // When
            List<String> plain = LegalQuestionTexts.nextSteps(createRequest(null, null));
            List<String> sensitive = LegalQuestionTexts.nextSteps(SiteRequest.of(answers, "1.2.3", null));

            // Then
            assertThat(String.join("\n", plain)).isEqualTo("""
                    운영 주체의 법적 성격으로 선택한 답
                      1 운영 주체의 종류       nonprofit
                      2 아청법 기관·시설       none
                      3 회원 사실의 민감정보   no
                      4 부가통신사업자         no
                      5 손해배상책임 보장      below
                      6 정보보호 최고책임자    not-provider
                      7 사전조치의무사업자     no

                      공개 전에 고객과 확인하고, 다르면 아래 파일의 kasl.legal을 수정합니다.
                        backend/src/main/resources/application.yaml""");
            assertThat(sensitive).hasSize(plain.size() + 1)
                    .contains("  2 아청법 기관·시설       school·academy", "  3 회원 사실의 민감정보   yes");
            assertThat(sensitive.getLast()).contains("별도 동의");
        }

        @Test
        @DisplayName("질문 4가 yes인데 질문 7의 답이 없으면 만들지 않는다")
        void of_telecomYesWithoutPreventive_fails() {
            // Given
            Map<String, String> answers = new LinkedHashMap<>(LEGAL_ANSWERS);
            answers.putAll(Map.of("site_code", "church", "site_name", "church", "site_domain", "church.example.org",
                    "media_domain", "media.church.example.org", "package_name", "kr.or.church",
                    "legal_organization_type", "nonprofit", "legal_processor_name", "재단법인 데모교회", "ci", "github"));
            answers.put("legal_telecom_business", "yes");
            answers.put("legal_ciso", "designate");

            // When / Then
            assertThatThrownBy(() -> SiteRequest.of(answers, "1.2.3", null)).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("legal_preventive_measure_operator의 값이 없습니다");
        }

        @Test
        @DisplayName("npm 폴더를 주면 패키지 파일을 가리키고 README에 안내를 넣는다. 없으면 버전을 쓴다")
        void generate_npmDir_fileSpecs() {
            // When
            Map<String, SiteFile> withDir = byPath(SiteGenerator.generate(createRequest("C:\\kasl\\npm", null)));
            Map<String, SiteFile> without = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(get(withDir, "frontend/package.json")
                    .text()).contains("\"@isaacwell/kasl\": \"file:C:/kasl/npm/isaacwell-kasl-1.2.3.tgz\"",
                            "\"@isaacwell/kasl-config\": \"file:C:/kasl/npm/isaacwell-kasl-config-1.2.3.tgz\"");
            assertThat(get(withDir, "README.md")
                    .text()).contains("`C:/kasl/npm`의 파일을 가리킵니다", "`./kasl update dependency-locks frontend`")
                    .doesNotContain("kasl-repo");
            assertThat(get(without, "frontend/package.json")
                    .text()).contains("\"@isaacwell/kasl\": \"1.2.3\"");
            assertThat(get(without, "README.md")
                    .text()).doesNotContain("패키지 파일로 받게");
        }

        @Test
        @DisplayName("KASL 폴더 저장소를 주면 gradle.properties에 kaslRepo로 적는다")
        void generate_kaslRepo_property() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, "file:///srv/kasl/repo/")));

            // Then
            assertThat(get(files, "gradle.properties")
                    .text()).endsWith("auto-download=false\n\n# 공개 저장소에 아직 없는 KASL을 받을 폴더 저장소(사이트를 만든 PC의 경로). "
                            + "KASL이 공개 저장소에 게시되면 삭제한다\nkaslRepo=file:///srv/kasl/repo/\n");
        }

        @Test
        @DisplayName("KASL(dev.isaacwell)은 폴더 저장소와 Maven Central에서만 받는다: 플러그인 포털에서는 빼고 폴더 저장소는 KASL만 준다")
        void generate_settings_kaslRepositoryFilter() {
            // When
            String settings = get(byPath(SiteGenerator.generate(createRequest(null, null))), "settings.gradle.kts")
                    .text();

            // Then
            assertThat(settings)
                    .contains("gradlePluginPortal { content { excludeGroupAndSubgroups(\"dev.isaacwell\") } }")
                    .doesNotContainPattern("gradlePluginPortal\\(\\)");
            assertThat(settings.split("content \\{ includeGroupAndSubgroups\\(\"dev\\.isaacwell\"\\) \\}", -1))
                    .as("pluginManagement와 dependencyResolutionManagement의 폴더 저장소")
                    .hasSize(3);
        }

        @Test
        @DisplayName("배치 파일만 CRLF, 첫 줄이 #!인 파일은 실행 비트, 바이너리는 그대로다")
        void generate_lineEndingsAndModes() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));

            // Then
            assertThat(get(files, "kasl.cmd")
                    .text()).contains("\r\n")
                    .doesNotContain("\r\r");
            assertThat(get(files, "gradlew.bat")
                    .text()).contains("\r\n");
            assertThat(files.values()).filteredOn(file -> !TextFiles.isCrlf(file.path())
                    && !TextFiles.isBinary(file.content()))
                    .allSatisfy(file -> assertThat(file.text()).doesNotContain("\r"));
            assertThat(files.values()).filteredOn(SiteFile::executable)
                    .extracting(SiteFile::path)
                    .containsExactlyInAnyOrder("gradlew", "kasl");
            assertThat(TextFiles.isBinary(get(files, "gradle/wrapper/gradle-wrapper.jar")
                    .content())).isTrue();
        }

        @Test
        @DisplayName("KASL이 관리하는 파일(실행 스크립트 kasl·kasl.cmd 포함)은 형식이 허락하면 첫 줄에 kasl-managed <버전> 표시를 갖고, upgrade의 기대값과 같다")
        void generate_managedFiles_markedAndEqualToSync() {
            // When
            Map<String, SiteFile> files = byPath(SiteGenerator.generate(createRequest(null, null)));
            List<SiteFile> expected = ManagedFiles.expected(SiteTemplate.bundled(), "1.2.3", SiteCi.GITHUB);

            // Then
            assertThat(get(files, ".github/workflows/ci.yml")
                    .text()).startsWith("# kasl-managed 1.2.3\n");
            assertThat(get(files, ".claude/kasl/KASL.md")
                    .text()).startsWith("<!-- kasl-managed 1.2.3 -->\n");
            assertThat(get(files, "frontend/src/kasl-env.d.ts")
                    .text()).startsWith("// kasl-managed 1.2.3\n");
            assertThat(get(files, ".claude/skills/new-feature/SKILL.md")
                    .text()).startsWith("---\n");
            assertThat(get(files, "renovate.json")
                    .text()).startsWith("{");
            assertThat(expected).extracting(SiteFile::path)
                    .contains(".claude/kasl/KASL.md", ".claude/skills/a11y-review/SKILL.md",
                            ".claude/skills/new-feature/SKILL.md", ".github/workflows/ci.yml",
                            "frontend/src/kasl-env.d.ts", "gradle/wrapper/gradle-wrapper.jar",
                            "gradle/wrapper/gradle-wrapper.properties", "gradlew", "gradlew.bat", "kasl", "kasl.cmd",
                            "renovate.json");
            assertThat(get(files, "kasl")
                    .text()).startsWith("#!/bin/sh\n");
            assertThat(get(files, "kasl.cmd")
                    .text()).startsWith("@echo off\r\n");
            assertThat(expected).allSatisfy(file -> assertThat(get(files, file.path())).isEqualTo(file));
        }

        @Test
        @DisplayName("같은 요청이면 같은 파일이 나온다(무작위 값이 생성 핵심에 없다)")
        void generate_sameRequest_sameFiles() {
            // When
            List<SiteFile> first = SiteGenerator.generate(createRequest(null, null));
            List<SiteFile> second = SiteGenerator.generate(createRequest(null, null));

            // Then
            assertThat(first).isEqualTo(second);
            assertThat(new String(first.getFirst()
                    .content(), StandardCharsets.UTF_8)).isNotEmpty();
        }
    }

    @Nested
    @DisplayName("ManagedFiles.markerLine 테스트")
    class MarkerLineTest {

        @Test
        @DisplayName("주석을 쓸 수 있는 형식에만 표시를 넣는다")
        void markerLine_byFormat() {
            // Given
            byte[] plain = "본문".getBytes(StandardCharsets.UTF_8);
            byte[] frontMatter = "---\nname: x\n---\n".getBytes(StandardCharsets.UTF_8);

            // When, Then
            assertThat(ManagedFiles.markerLine("a.yaml", plain, "1.0.0")).isEqualTo("# kasl-managed 1.0.0");
            assertThat(ManagedFiles.markerLine("a.properties", plain, "1.0.0")).isEqualTo("# kasl-managed 1.0.0");
            assertThat(ManagedFiles.markerLine("a.d.ts", plain, "1.0.0")).isEqualTo("// kasl-managed 1.0.0");
            assertThat(ManagedFiles.markerLine("a.md", plain, "1.0.0")).isEqualTo("<!-- kasl-managed 1.0.0 -->");
            assertThat(ManagedFiles.markerLine("a.md", frontMatter, "1.0.0")).isNull();
            assertThat(ManagedFiles.markerLine("renovate.json", plain, "1.0.0")).isNull();
            assertThat(ManagedFiles.markerLine("gradlew", plain, "1.0.0")).isNull();
        }
    }

    @Nested
    @DisplayName("CI 구성 테스트")
    class CiTest {

        @ParameterizedTest
        @ValueSource(strings = {"github", "forgejo", "none"})
        @DisplayName("고른 CI의 KASL이 관리하는 파일만 만들고 표시 줄을 넣으며, gradle.properties에 kaslCi를 적는다")
        void generate_ci_onlyChosenFilesAndProperty(String ci) {
            // Given
            SiteCi chosen = SiteCi.valueOf(ci.toUpperCase(Locale.ROOT));

            // When
            List<SiteFile> files = SiteGenerator.generate(createRequestWithCi(ci));
            Map<String, SiteFile> byPath = byPath(files);

            // Then
            assertThat(ciPaths(files)).containsExactlyElementsOf(chosen.managedPaths()
                    .stream()
                    .sorted()
                    .toList());
            assertThat(chosen.managedPaths()).allSatisfy(path -> assertThat(get(byPath, path).text()).startsWith(
                    "# kasl-managed 1.2.3\n"));
            assertThat(get(byPath, "gradle.properties").text()
                    .lines()).contains("kaslCi=" + ci);
        }

        @Test
        @DisplayName("README와 CLAUDE.md는 고른 CI를 안내하고, none은 push 전의 ./kasl check all을 안내한다")
        void generate_ci_readmeAndClaudeGuide() {
            // When
            Map<String, SiteFile> github = byPath(SiteGenerator.generate(createRequestWithCi("github")));
            Map<String, SiteFile> forgejo = byPath(SiteGenerator.generate(createRequestWithCi("forgejo")));
            Map<String, SiteFile> none = byPath(SiteGenerator.generate(createRequestWithCi("none")));

            // Then
            assertThat(get(github, "README.md").text()).contains("`kaslCi=github`", ".github/workflows/ci.yml",
                    "Dependabot", "| `./kasl check all` (CI가 GitHub Actions에서 같은 단계를 실행합니다) |")
                    .doesNotContain(".forgejo/");
            assertThat(get(forgejo, "README.md").text()).contains("`kaslCi=forgejo`", ".forgejo/workflows/ci.yml",
                    "라벨 `docker`")
                    .doesNotContain(".github/");
            assertThat(get(none, "README.md").text()).contains("`kaslCi=none`", "push 전에 `./kasl check all`",
                    "`ci.yml`이 아닌 것으로", "직접 둔 CI가 없다면 push 전의 유일한 검사입니다");
            assertThat(get(github, "CLAUDE.md").text())
                    .contains("- CI: GitHub Actions(`gradle.properties`의 `kaslCi=github`)");
            assertThat(get(forgejo, "CLAUDE.md").text())
                    .contains("- CI: Forgejo Actions(`gradle.properties`의 `kaslCi=forgejo`)");
            assertThat(get(none, "CLAUDE.md").text()).contains("`kaslCi=none`", "push 전에 `./kasl check all`을 직접 실행합니다");
        }

        @Test
        @DisplayName("CI가 다른 두 사이트는 CI 파일과 gradle.properties·README·CLAUDE.md만 다르다")
        void generate_ciVariants_differOnlyInCiFiles() {
            // When
            Map<String, SiteFile> github = byPath(SiteGenerator.generate(createRequestWithCi("github")));
            Map<String, SiteFile> none = byPath(SiteGenerator.generate(createRequestWithCi("none")));

            // Then
            List<String> differ = new TreeSet<>(github.keySet()).stream()
                    .filter(path -> !none.containsKey(path) || !none.get(path)
                            .equals(github.get(path)))
                    .toList();
            assertThat(differ).containsExactly(".github/workflows/ci.yml", "CLAUDE.md", "README.md",
                    "gradle.properties");
            assertThat(none.keySet()).isSubsetOf(github.keySet());
        }

        @Test
        @DisplayName("CI는 기본값이 없다: 빠지면 사용법 오류, 모르는 값이면 검증 오류")
        void of_ciMissingOrUnknown_fails() {
            // Given
            Map<String, String> answers = new LinkedHashMap<>(Map.of("site_code", "church", "site_name", "church",
                    "site_domain",
                    "church.example.org", "media_domain", "media.church.example.org", "package_name",
                    "kr.or.church", "legal_organization_type", "nonprofit", "legal_processor_name", "재단법인 데모교회"));
            answers.putAll(LEGAL_ANSWERS);

            // When, Then
            assertThatThrownBy(() -> SiteRequest.of(answers, "1.2.3", null)).isInstanceOfSatisfying(
                    NewSiteException.class, e -> assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE))
                    .hasMessageContaining("ci의 값이 없습니다");
            answers.put("ci", "gitlab");
            assertThatThrownBy(() -> SiteRequest.of(answers, "1.2.3", null)).isInstanceOfSatisfying(
                    NewSiteException.class, e -> assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID))
                    .hasMessageContaining("github(GitHub Actions), forgejo(Forgejo Actions), none");
        }

        @Test
        @DisplayName("견본 요청은 CI를 github로 고른다")
        void sample_github() {
            // When
            SiteRequest sample = SiteRequest.sample("1.2.3");

            // Then
            assertThat(sample.ci()).isEqualTo(SiteCi.GITHUB);
            assertThat(sample.kaslVersion()).isEqualTo("1.2.3");
        }
    }

    @Nested
    @DisplayName("SiteCi 테스트")
    class SiteCiTest {

        @Test
        @DisplayName("값마다 KASL이 관리하는 파일은 정확한 파일이고, 다른 값의 파일만 다른 CI의 파일로 본다")
        void managedPaths_exactFiles() {
            // When, Then
            assertThat(SiteCi.names()).containsExactly("github", "forgejo", "none");
            assertThat(SiteCi.GITHUB.managedPaths()).containsExactly(".github/workflows/ci.yml");
            assertThat(SiteCi.FORGEJO.managedPaths()).containsExactly(".forgejo/workflows/ci.yml",
                    ".forgejo/actionlint.yaml");
            assertThat(SiteCi.NONE.managedPaths()).isEmpty();
            assertThat(SiteCi.GITHUB.otherCiPath(".forgejo/workflows/ci.yml")).isTrue();
            assertThat(SiteCi.GITHUB.otherCiPath(".github/workflows/ci.yml")).isFalse();
            assertThat(SiteCi.NONE.otherCiPath(".github/workflows/ci.yml")).isTrue();
            assertThat(SiteCi.NONE.otherCiPath(".github/workflows/other.yml")).isFalse();
            assertThat(SiteCi.of("GitHub")).isNull();
            assertThat(SiteCi.of(null)).isNull();
        }

        @Test
        @DisplayName("KASL이 관리하는 파일은 고른 CI의 파일만이고 .github 폴더째 잡지 않는다")
        void isManaged_ciFiles_exactOnly() {
            // When, Then
            assertThat(ManagedFiles.isManaged(".github/workflows/ci.yml", SiteCi.GITHUB)).isTrue();
            assertThat(ManagedFiles.isManaged(".github/workflows/other.yml", SiteCi.GITHUB)).isFalse();
            assertThat(ManagedFiles.isManaged(".github/ISSUE_TEMPLATE/bug.yml", SiteCi.GITHUB)).isFalse();
            assertThat(ManagedFiles.isManaged(".forgejo/workflows/ci.yml", SiteCi.GITHUB)).isFalse();
            assertThat(ManagedFiles.isManaged(".forgejo/actionlint.yaml", SiteCi.FORGEJO)).isTrue();
            assertThat(ManagedFiles.isManaged(".forgejo/workflows/ci.yml", SiteCi.NONE)).isFalse();
        }
    }

    @Nested
    @DisplayName("ManagedFiles.hasMarker 테스트")
    class HasMarkerTest {

        @Test
        @DisplayName("첫 줄이 버전이 있는 표시면 참(CRLF도), 표시가 없거나 표시를 넣지 않는 형식이면 거짓")
        void hasMarker_firstLine() {
            // When, Then
            assertThat(ManagedFiles.hasMarker("ci.yml", "# kasl-managed 1.2.3\nname: ci\n".getBytes(
                    StandardCharsets.UTF_8))).isTrue();
            assertThat(ManagedFiles.hasMarker("ci.yml", "# kasl-managed 1.2.3\r\nname: ci\r\n".getBytes(
                    StandardCharsets.UTF_8))).isTrue();
            assertThat(ManagedFiles.hasMarker("ci.yml", "# kasl-managed \nname: ci\n".getBytes(
                    StandardCharsets.UTF_8))).isFalse();
            assertThat(ManagedFiles.hasMarker("ci.yml", "name: ci\n# kasl-managed 1.2.3\n".getBytes(
                    StandardCharsets.UTF_8))).isFalse();
            assertThat(ManagedFiles.hasMarker("a.md", "<!-- kasl-managed 1.2.3 -->\n".getBytes(
                    StandardCharsets.UTF_8))).isTrue();
            assertThat(ManagedFiles.hasMarker("renovate.json", "# kasl-managed 1.2.3\n".getBytes(
                    StandardCharsets.UTF_8))).isFalse();
        }
    }
}
