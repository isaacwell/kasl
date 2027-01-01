package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 질문의 검증. 거부할 값의 표는 kasl-repo-tools의 {@code checktemplate.BadValues}(명령으로 실행해 보는 표)와 함께 고친다. */
class SiteQuestionsTest {

    /** 거부할 값의 표: 이름=값과 오류에 있어야 하는 글자. */
    static Stream<Arguments> badValues() {
        List<Arguments> values = new ArrayList<>(List.of(Arguments.of("site_code=Bad-Code", "소문자로 시작하는"),
                Arguments.of("site_code=a", "소문자로 시작하는"), Arguments.of("site_code=abc\n", "소문자로 시작하는"),
                Arguments.of("site_code=no", "특별한 뜻으로 사용하는 단어"), Arguments.of("site_code=on", "특별한 뜻으로 사용하는 단어"),
                Arguments.of("site_code=off", "특별한 뜻으로 사용하는 단어"), Arguments.of("site_code=yes", "특별한 뜻으로 사용하는 단어"),
                Arguments.of("site_code=null", "특별한 뜻으로 사용하는 단어"), Arguments.of("site_code=true", "특별한 뜻으로 사용하는 단어"),
                Arguments.of("site_code=false", "특별한 뜻으로 사용하는 단어"), Arguments.of("site_code=class", "특별한 뜻으로 사용하는 단어"),
                Arguments.of("site_code=int", "특별한 뜻으로 사용하는 단어"), Arguments.of("site_name=첫 줄\n둘째 줄", "제어 문자"),
                Arguments.of("site_name=탭\t이름", "제어 문자"), Arguments.of("site_name=역\\슬래시", "제어 문자"),
                Arguments.of("site_name=백`틱", "제어 문자"), Arguments.of("site_name=틀{{ 7 * 7 }}", "제어 문자"),
                Arguments.of("site_name=값$HOME", "제어 문자"), Arguments.of("site_name=<script>", "제어 문자"),
                Arguments.of("site_name= 앞 빈칸", "앞뒤의 공백"), Arguments.of("site_name=", "1~60자"),
                Arguments.of("site_name=aaaaaaaaaabbbbbbbbbbccccccccccddddddddddeeeeeeeeeeffffffffffg", "1~60자"),
                Arguments.of("site_name=다음\u0085줄", "표시되지 않는 문자"), Arguments.of("site_name=C1\u009b제어", "표시되지 않는 문자"),
                Arguments.of("site_name=줄\u2028구분", "표시되지 않는 문자"), Arguments.of("site_name=문단\u2029구분", "표시되지 않는 문자"),
                Arguments.of("site_name=폭\u200b없음", "표시되지 않는 문자"), Arguments.of("site_name=방향\u200f표시", "표시되지 않는 문자"),
                Arguments.of("site_name=뒤집\u202e기", "표시되지 않는 문자"), Arguments.of("site_name=격리\u2066문자", "표시되지 않는 문자"),
                Arguments.of("site_name=이음\u2060문자", "표시되지 않는 문자"), Arguments.of("site_name=아랍\u061c표시", "표시되지 않는 문자"),
                Arguments.of("site_name=머리\ufeff표시", "표시되지 않는 문자"), Arguments.of("site_domain=example.org\n", "도메인 형식"),
                Arguments.of("site_domain=EXAMPLE.org", "도메인 형식"), Arguments.of("site_domain=a b.org", "도메인 형식"),
                Arguments.of("media_domain=media.example.org\n", "도메인 형식"),
                Arguments.of("package_name=single", "패키지 이름 형식"),
                Arguments.of("package_name=org.example.site\n", "패키지 이름 형식"),
                Arguments.of("package_name=org._.site", "Java에서 특별한 뜻"),
                Arguments.of("package_name=org.con.site", "Windows의 장치 이름"),
                Arguments.of("package_name=dev.isaacwell.kasl.site", "사용할 수 없습니다"),
                Arguments.of("package_name=java.site", "사용할 수 없습니다"),
                Arguments.of("package_name=org.example.new_.true", "Java에서 특별한 뜻"),
                Arguments.of("package_name=org.example.class", "Java에서 특별한 뜻"),
                Arguments.of("package_name=org.new.site", "Java에서 특별한 뜻"),
                Arguments.of("admin_path=/ab", "/로 시작하는"), Arguments.of("admin_path=/mgr abc", "/로 시작하는"),
                Arguments.of("admin_path=/mgr-abc\n", "/로 시작하는"),
                Arguments.of("admin_path=/aaaaaaaaaabbbbbbbbbbccccccccccddddddddddeeeeeeeeeeffffffffffggggg",
                        "/로 시작하는"),
                Arguments.of("admin_path=/api", "이미 사용하는 주소"), Arguments.of("admin_path=/API", "이미 사용하는 주소"),
                Arguments.of("admin_path=/assets", "이미 사용하는 주소"), Arguments.of("admin_path=/health", "이미 사용하는 주소"),
                Arguments.of("admin_path=/uploads", "이미 사용하는 주소"), Arguments.of("admin_path=/error", "이미 사용하는 주소"),
                Arguments.of("admin_path=/about", "이미 사용하는 주소"), Arguments.of("admin_path=/privacy", "이미 사용하는 주소"),
                Arguments.of("admin_username=ab", "3~32자"), Arguments.of("admin_username=Owner", "3~32자"),
                Arguments.of("admin_username=-owner", "3~32자"), Arguments.of("admin_username=own er", "3~32자"),
                Arguments.of("admin_username=owner\n", "3~32자"),
                Arguments.of("admin_username=aaaaaaaaaabbbbbbbbbbccccccccccddd", "3~32자"),
                Arguments.of("admin_username=admin", "흔한 관리자 아이디"),
                Arguments.of("admin_username=webmaster", "흔한 관리자 아이디"),
                Arguments.of("kasl_npm_dir=relative/path", "절대 경로"), Arguments.of("kasl_npm_dir=/a b", "절대 경로"),
                Arguments.of("kasl_npm_dir=/a\"b", "절대 경로"), Arguments.of("kasl_npm_dir=/a'b", "절대 경로"),
                Arguments.of("kasl_npm_dir=/a\n", "절대 경로"),
                Arguments.of("infra=bogus", "recommended(권장 인프라 사용) 또는 none"),
                Arguments.of("infra=Recommended", "recommended(권장 인프라 사용) 또는 none"),
                Arguments.of("infra=", "recommended(권장 인프라 사용) 또는 none"),
                Arguments.of("ci=gitlab", "github(GitHub Actions), forgejo(Forgejo Actions), none"),
                Arguments.of("ci=GitHub", "github(GitHub Actions), forgejo(Forgejo Actions), none"),
                Arguments.of("site_locales=en", "ko(한국어만) 또는 ko,en"),
                Arguments.of("site_locales=ko, en", "ko(한국어만) 또는 ko,en"),
                Arguments.of("site_locales=ko,ja", "ko(한국어만) 또는 ko,en"),
                Arguments.of("theme_dark=on", "system-with-toggle(지원함) 또는 off"),
                Arguments.of("theme_dark=system", "kasl.theme.dark를 수정합니다"),
                Arguments.of("theme_dark=dark", "system-with-toggle(지원함) 또는 off"),
                Arguments.of("theme_dark=System", "system-with-toggle(지원함) 또는 off"),
                Arguments.of("theme_dark=", "system-with-toggle(지원함) 또는 off"),
                Arguments.of("legal_processor_name=", "자의 한 줄"),
                Arguments.of("legal_processor_name=[하늘]", "자의 한 줄"),
                Arguments.of("legal_processor_name=하늘\"재단", "자의 한 줄"),
                Arguments.of("legal_processor_name=하늘\\재단", "자의 한 줄"),
                Arguments.of("legal_processor_name=하늘\n재단", "자의 한 줄"),
                Arguments.of("legal_processor_name= 데모재단", "자의 한 줄"),
                Arguments.of("legal_backup_retention_days=-1", "0~3650"),
                Arguments.of("legal_backup_retention_days=3651", "0~3650")));
        String long60 = "a".repeat(60);
        String longDomain = long60 + "." + long60 + "." + long60 + "." + long60 + ".example.org";
        values.add(Arguments.of("site_domain=" + longDomain, "253자까지"));
        values.add(Arguments.of("media_domain=" + longDomain, "253자까지"));
        values.add(Arguments.of("package_name=org.example." + long60 + long60, "100자까지"));
        values.add(Arguments.of("kasl_npm_dir=/" + long60 + long60 + long60 + long60, "200자까지"));
        values.add(Arguments.of("legal_processor_name=" + "가".repeat(101), "자의 한 줄"));
        return values.stream();
    }

    private static Map<String, String> pair(String pair) {
        int separator = pair.indexOf('=');
        return Map.of(pair.substring(0, separator), pair.substring(separator + 1));
    }

    /** 답을 차례로 내주고 오류를 모으는 Prompter. */
    private static SiteQuestions.Prompter prompter(Deque<@Nullable String> replies, List<String> errors) {
        return new SiteQuestions.Prompter() {
            @Override
            public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                return replies.poll();
            }

            @Override
            public void error(SiteQuestion question, String message) {
                errors.add(question.name() + ": " + message);
            }
        };
    }

    private static Map<String, String> validAnswers() {
        Map<String, String> given = new LinkedHashMap<>();
        given.put("site_code", "church");
        given.put("site_domain", "example.org");
        given.put("legal_organization_type", "nonprofit");
        given.put("legal_processor_name", "재단법인 데모교회");
        given.put("legal_child_protection", "none");
        given.put("legal_sensitive_membership", "no");
        given.put("legal_telecom_business", "no");
        given.put("legal_damage_guarantee", "below");
        given.put("legal_ciso", "designate");
        given.put("ci", "github");
        given.put("legal_records_retention_years", "3");
        given.put("legal_records_retention_reason", "처리에 관한 문의에 답하기 위해");
        given.put("legal_request_documents_retention_months", "later");
        given.put("legal_review_records_retention_years", "3");
        given.put("legal_review_records_retention_reason", "이행을 보이기 위해");
        return given;
    }

    /** 물을 때의 답을 차례로 내주고, 오류와 답 직후의 안내를 모으는 Prompter. */
    private static SiteQuestions.Prompter createNoticePrompter(Deque<@Nullable String> replies, List<String> errors,
            List<String> notices) {
        return new SiteQuestions.Prompter() {
            @Override
            public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                return replies.poll();
            }

            @Override
            public void error(SiteQuestion question, String message) {
                errors.add(question.name() + ": " + message);
            }

            @Override
            public void notice(String notice) {
                notices.add(notice);
            }
        };
    }

    /** 보관 기간 질문 앞의 질문을 모두 답한 값(물을 때 관리자 주소·이름 다음에 보관 기간 질문을 묻는다). */
    private static Map<String, String> createAnsweredUntilRetention() {
        Map<String, String> given = new LinkedHashMap<>();
        given.put("site_code", "church");
        given.put("site_domain", "example.org");
        given.put("legal_organization_type", "nonprofit");
        given.put("legal_processor_name", "재단법인 데모교회");
        given.put("site_name", "church");
        given.put("media_domain", "media.example.org");
        given.put("package_name", "org.example.church");
        given.put("infra", "recommended");
        given.put("ci", "github");
        given.put("site_locales", "ko");
        given.put("theme_dark", "off");
        given.put("legal_child_protection", "none");
        given.put("legal_sensitive_membership", "no");
        given.put("legal_telecom_business", "yes");
        given.put("legal_damage_guarantee", "below");
        given.put("legal_ciso", "designate");
        given.put("legal_preventive_measure_operator", "yes");
        given.put("legal_sales_kinds", "none");
        return given;
    }

    @Nested
    @DisplayName("validate 테스트")
    class ValidateTest {

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionsTest#badValues")
        @DisplayName("거부할 값의 표에 있는 값은 모두 거부되고 오류에 정해진 글자가 있다")
        void validate_badValue_rejectedWithMessage(String pair, String message) {
            // Given
            Map.Entry<String, String> entry = pair(pair).entrySet()
                    .iterator()
                    .next();

            // When
            String error = SiteQuestions.validate(entry.getKey(), entry.getValue());

            // Then
            assertThat(error).contains(message);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.isaacwell.kasl.newsite.SiteQuestionsTest#badValues")
        @DisplayName("나쁜 값을 받으면 resolve가 값 검증 오류(4)로 멈춘다")
        void resolve_badValue_throwsInvalid(String pair, String message) {
            // Given
            Map<String, String> given = validAnswers();
            given.putAll(pair(pair));

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID);
                        assertThat(e.getMessage()).contains(message);
                    });
        }

        @ParameterizedTest
        @ValueSource(strings = {"C:\\kasl\\build\\npm", "C:/kasl/build/npm", "/srv/kasl/build/npm", "d:\\a@b+c"})
        @DisplayName("npm 패키지 파일 폴더는 Windows 절대 경로도 받는다")
        void validate_windowsNpmDir_accepted(String path) {
            // When
            String error = SiteQuestions.validate(SiteQuestions.KASL_NPM_DIR, path);

            // Then
            assertThat(error).isNull();
            assertThat(SiteQuestions.normalizeNpmDir(path)).doesNotContain("\\");
        }

        @ParameterizedTest
        @ValueSource(strings = {"kasl_version=0.1.0", "deploy_strategy=single", "bogus=1"})
        @DisplayName("질문에 없는 이름(KASL 버전, 배포 방식 등)은 모르는 이름이라 사용법 오류(2)다")
        void resolve_unknownName_throwsUsage(String pair) {
            // Given
            Map<String, String> given = validAnswers();
            given.putAll(pair(pair));

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("모르는 이름입니다: " + pair.substring(0, pair.indexOf('=')));
                    });
        }

        @Test
        @DisplayName("좋은 값은 받는다: 따옴표가 든 사이트 이름, 흔하지 않은 관리자 아이디")
        void validate_goodValues_accepted() {
            // When, Then
            assertThat(SiteQuestions.validate("site_name", "\"우리\" 교회's 사이트")).isNull();
            assertThat(SiteQuestions.validate("site_code", "church2")).isNull();
            assertThat(SiteQuestions.validate("package_name", "kr.or.church_2")).isNull();
            assertThat(SiteQuestions.validate("admin_path", "/mgr-0123456789abcdef01234567")).isNull();
            assertThat(SiteQuestions.validate("admin_username", "owner-1a2b3c4d")).isNull();
            assertThat(SiteQuestions.validate("media_domain", "media.example.or.kr")).isNull();
            assertThat(SiteQuestions.validate("infra", "recommended")).isNull();
            assertThat(SiteQuestions.validate("infra", "none")).isNull();
            assertThat(SiteQuestions.validate("ci", "github")).isNull();
            assertThat(SiteQuestions.validate("ci", "forgejo")).isNull();
            assertThat(SiteQuestions.validate("ci", "none")).isNull();
            assertThat(SiteQuestions.validate("site_locales", "ko")).isNull();
            assertThat(SiteQuestions.validate("site_locales", "ko,en")).isNull();
            assertThat(SiteQuestions.validate("theme_dark", "off")).isNull();
            assertThat(SiteQuestions.validate("theme_dark", "system-with-toggle")).isNull();
            assertThat(SiteQuestions.validate("legal_organization_type", "nonprofit")).isNull();
            assertThat(SiteQuestions.validate("legal_organization_type", "commercial")).isNull();
            assertThat(SiteQuestions.validate("legal_child_protection", "school, youth-activity")).isNull();
            assertThat(SiteQuestions.validate("legal_child_protection", "none")).isNull();
            assertThat(SiteQuestions.validate("legal_sensitive_membership", "no")).isNull();
            assertThat(SiteQuestions.validate("legal_telecom_business", "yes")).isNull();
            assertThat(SiteQuestions.validate("legal_preventive_measure_operator", "yes")).isNull();
            assertThat(SiteQuestions.validate("legal_damage_guarantee", "required")).isNull();
            assertThat(SiteQuestions.validate("legal_damage_guarantee", "exempt")).isNull();
            assertThat(SiteQuestions.validate("legal_damage_guarantee", "below")).isNull();
            assertThat(SiteQuestions.validate("legal_ciso", "report")).isNull();
            assertThat(SiteQuestions.validate("legal_ciso", "designate")).isNull();
            assertThat(SiteQuestions.validate("legal_ciso", "not-provider")).isNull();
        }

        @Test
        @DisplayName("처리 기록·점검 기록은 1~10년, 기관 요청 서류는 1~120개월이나 later, 접속 로그는 1~3650일, 이유는 큰따옴표 없는 한 줄만 받는다")
        void validate_retentionChoices_checksRanges() {
            // When / Then
            assertThat(SiteQuestions.validate("legal_records_retention_years", "3")).isNull();
            assertThat(SiteQuestions.validate("legal_records_retention_years", "0")).isNotNull();
            assertThat(SiteQuestions.validate("legal_review_records_retention_years", "1")).isNull();
            assertThat(SiteQuestions.validate("legal_review_records_retention_years", "11")).isNotNull();
            assertThat(SiteQuestions.validate("legal_request_documents_retention_months", "1")).isNull();
            assertThat(SiteQuestions.validate("legal_request_documents_retention_months", "120")).isNull();
            assertThat(SiteQuestions.validate("legal_request_documents_retention_months", "later")).isNull();
            assertThat(SiteQuestions.validate("legal_request_documents_retention_months", "0")).isNotNull();
            assertThat(SiteQuestions.validate("legal_request_documents_retention_months", "121")).isNotNull();
            assertThat(SiteQuestions.validate("legal_access_log_keep_days", "93")).isNull();
            assertThat(SiteQuestions.validate("legal_access_log_keep_days", "3651")).isNotNull();
            assertThat(SiteQuestions.validate("legal_access_log_keep_days", "아흔")).isNotNull();
            assertThat(SiteQuestions.validate("legal_records_retention_reason", "분쟁에 답하기 위해")).isNull();
            assertThat(SiteQuestions.validate("legal_records_retention_reason", "따옴표\"")).isNotNull();
            assertThat(SiteQuestions.validate("legal_review_records_retention_reason", "두\n줄")).isNotNull();
            assertThat(SiteQuestions.validate("legal_request_documents_retention_reason", "")).isNotNull();
        }

        @Test
        @DisplayName("운영 주체의 법적 성격의 틀린 값은 받지 않는다: 모르는 종류, none과 다른 값을 섞은 목록, yes·no 밖의 답, 일곱 질문의 unknown")
        void validate_badLegalValues_rejected() {
            // When
            List<@Nullable String> errors = new ArrayList<>();
            errors.add(SiteQuestions.validate("legal_organization_type", "church"));
            errors.add(SiteQuestions.validate("legal_organization_type", "unknown"));
            errors.add(SiteQuestions.validate("legal_organization_type", "school-private"));
            errors.add(SiteQuestions.validate("legal_child_protection", "none,school"));
            errors.add(SiteQuestions.validate("legal_sensitive_membership", "maybe"));
            errors.add(SiteQuestions.validate("legal_telecom_business", "true"));
            errors.add(SiteQuestions.validate("legal_damage_guarantee", "yes"));
            errors.add(SiteQuestions.validate("legal_ciso", "no"));
            errors.add(SiteQuestions.validate("legal_ciso", "not_provider"));
            for (String name : List.of("legal_child_protection", "legal_sensitive_membership",
                    "legal_telecom_business", "legal_damage_guarantee", "legal_ciso",
                    "legal_preventive_measure_operator")) {
                errors.add(SiteQuestions.validate(name, "unknown"));
            }

            // Then
            assertThat(errors).doesNotContainNull();
        }
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("묻지 않으면(--yes) 기본값을 쓰고, 관리자 주소와 이름은 비워 둔다(init이 만든다)")
        void resolve_noPrompter_usesDefaults() {
            // When
            Map<String, String> answers = SiteQuestions.resolve(validAnswers(), null);

            // Then
            assertThat(answers).containsExactly(Map.entry("site_code", "church"), Map.entry("site_name", "church"),
                    Map.entry("site_domain", "example.org"), Map.entry("package_name", "org.example.church"),
                    Map.entry("media_domain", "media.example.org"), Map.entry("infra", "recommended"),
                    Map.entry("ci", "github"), Map.entry("site_locales", "ko"), Map.entry("theme_dark", "off"),
                    Map.entry("legal_organization_type", "nonprofit"),
                    Map.entry("legal_processor_name", "재단법인 데모교회"), Map.entry("legal_child_protection", "none"),
                    Map.entry("legal_sensitive_membership", "no"), Map.entry("legal_telecom_business", "no"),
                    Map.entry("legal_damage_guarantee", "below"), Map.entry("legal_ciso", "designate"),
                    Map.entry("legal_preventive_measure_operator", "no"), Map.entry("legal_sales_kinds", "none"),
                    Map.entry("legal_records_retention_years", "3"),
                    Map.entry("legal_records_retention_reason", "처리에 관한 문의에 답하기 위해"),
                    Map.entry("legal_request_documents_retention_months", "later"),
                    Map.entry("legal_review_records_retention_years", "3"),
                    Map.entry("legal_review_records_retention_reason", "이행을 보이기 위해"),
                    Map.entry("legal_access_log_keep_days", "93"), Map.entry("legal_backup_retention_days", "60"));
        }

        @Test
        @DisplayName("판매하지 않으면 판매의 나머지 질문이 있다는 것도 알리지 않고 묻지 않는다. 판매하면 세 가지를 이어서 묻는다")
        void resolve_salesKinds_asksDetailsOnlyWhenSelling() {
            // Given
            Map<String, String> selling = validAnswers();
            selling.put("legal_sales_kinds", "goods,service");
            List<String> asked = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public String ask(SiteQuestion question, @Nullable String defaultValue) {
                    asked.add(question.name());
                    return switch (question.name()) {
                        case "legal_sales_buyers" -> "anyone";
                        case "legal_sales_recurring" -> "none";
                        case "legal_sales_hosting_provider" -> "주식회사 호스팅";
                        default -> "";
                    };
                }

                @Override
                public void error(SiteQuestion question, String message) {
                    throw new AssertionError(question.name() + ": " + message);
                }

                @Override
                public void skipped(String notice) {
                    skipped.add(notice);
                }
            };

            // When
            Map<String, String> none = SiteQuestions.resolve(validAnswers(), prompter);
            List<String> askedNone = List.copyOf(asked);
            List<String> skippedNone = List.copyOf(skipped);
            Map<String, String> answers = SiteQuestions.resolve(selling, prompter);

            // Then
            assertThat(none).containsEntry("legal_sales_kinds", "none")
                    .doesNotContainKeys("legal_sales_buyers", "legal_sales_recurring", "legal_sales_hosting_provider");
            assertThat(askedNone).contains("legal_sales_kinds")
                    .doesNotContain("legal_sales_buyers", "legal_sales_recurring", "legal_sales_hosting_provider");
            assertThat(skippedNone).noneMatch(notice -> notice.contains("판매"));
            assertThat(asked).contains("legal_sales_buyers", "legal_sales_recurring", "legal_sales_hosting_provider");
            assertThat(answers).containsEntry("legal_sales_buyers", "anyone")
                    .containsEntry("legal_sales_hosting_provider", "주식회사 호스팅");
        }

        @Test
        @DisplayName("판매하지 않는다면서 판매의 나머지 값을 주거나, 판매하는데 빠뜨리면 만들지 않는다")
        void resolve_salesMismatch_fails() {
            // Given
            Map<String, String> extra = validAnswers();
            extra.put("legal_sales_buyers", "anyone");
            Map<String, String> missing = validAnswers();
            missing.put("legal_sales_kinds", "goods");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(extra, null)).hasMessageContaining(
                    "legal_sales_buyers: legal_sales_kinds에서 none이라고 답하면 이 값은 받지 않습니다");
            assertThatThrownBy(() -> SiteQuestions.resolve(missing, null)).hasMessageContainingAll("값 3개가 없습니다",
                    "--set legal_sales_buyers=<값> --set legal_sales_recurring=<값> --set legal_sales_hosting_provider=<값>");
        }

        @Test
        @DisplayName("부가통신사업자(질문 4가 yes)면 접속 로그 날수를 묻지 않고 93일로 둔다")
        void resolve_telecomYes_doesNotAskAccessLogDays() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "yes");
            given.put("legal_preventive_measure_operator", "no");
            given.remove("legal_records_retention_years");
            List<String> asked = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    asked.add(question.name());
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }
            };

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, prompter);

            // Then
            assertThat(asked).contains("legal_records_retention_years")
                    .doesNotContain("legal_access_log_keep_days");
            assertThat(answers).containsEntry("legal_access_log_keep_days", "93");
        }

        @Test
        @DisplayName("부가통신사업자가 93이 아닌 접속 로그 날수를 주면 받지 않는다(줄일 수 없다)")
        void resolve_telecomYesWithOtherDays_isInvalid() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "yes");
            given.put("legal_preventive_measure_operator", "no");
            given.put("legal_access_log_keep_days", "60");

            // When / Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("93일로 고정");
        }

        @Test
        @DisplayName("부가통신사업자가 아니면 사이트가 고른 접속 로그 날수를 받는다")
        void resolve_telecomNoWithChosenDays_keepsValue() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "no");
            given.put("legal_access_log_keep_days", "60");

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, null);

            // Then
            assertThat(answers).containsEntry("legal_access_log_keep_days", "60");
        }

        @Test
        @DisplayName("부가통신사업자가 아니면(질문 4가 no) 사전조치의무사업자 질문을 묻지 않고 no로 둔다")
        void resolve_telecomNo_doesNotAskPreventive() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "no");
            given.remove("legal_records_retention_years");
            List<String> asked = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    asked.add(question.name());
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }
            };

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, prompter);

            // Then
            assertThat(asked).contains("legal_records_retention_years")
                    .doesNotContain("legal_preventive_measure_operator");
            assertThat(answers).containsEntry("legal_preventive_measure_operator", "no");
        }

        @Test
        @DisplayName("질문 4가 yes면 사전조치의무사업자 질문을 처음 값 없이 묻고, 빈 답이면 다시 묻는다")
        void resolve_telecomYes_asksPreventiveWithoutDefault() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "yes");
            Deque<String> replies = new ArrayDeque<>(List.of("", "yes"));
            List<String> defaults = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    if (question.name()
                            .equals("legal_preventive_measure_operator")) {
                        defaults.add(String.valueOf(defaultValue));
                        return replies.remove();
                    }
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                    errors.add(question.name() + ": " + message);
                }
            };

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, prompter);

            // Then
            assertThat(defaults).containsExactly("null", "null");
            assertThat(errors).containsExactly("legal_preventive_measure_operator: 값이 필요합니다");
            assertThat(answers).containsEntry("legal_preventive_measure_operator", "yes");
        }

        @Test
        @DisplayName("--yes에서 운영 주체의 법적 성격의 답이 빠지면 빠진 질문을 한 번에 모두 알리고 사용법 오류(2)로 멈춘다")
        void resolve_missingLegalAnswers_listsAll() {
            // Given
            Map<String, String> given = validAnswers();
            given.keySet()
                    .removeAll(List.of("legal_child_protection", "legal_sensitive_membership",
                            "legal_telecom_business", "legal_damage_guarantee", "legal_ciso"));

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("꼭 줄 값 6개가 없습니다", "[운영 주체의 법적 성격 2/7]",
                                "[운영 주체의 법적 성격 3/7]", "[운영 주체의 법적 성격 4/7]", "[운영 주체의 법적 성격 5/7]", "[운영 주체의 법적 성격 6/7]",
                                "[운영 주체의 법적 성격 7/7]")
                                .doesNotContain("unknown", "모름");
                    });
        }

        @Test
        @DisplayName("--yes에서 질문 4가 yes인데 질문 7의 답이 없으면 그 질문만 알리고 멈춘다")
        void resolve_telecomYesWithoutPreventive_listsQuestion7() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "yes");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("꼭 줄 값 1개가 없습니다")
                    .hasMessageContaining("--set legal_preventive_measure_operator=<값>");
        }

        @Test
        @DisplayName("질문 4가 no인데 사전조치의무사업자를 yes로 주면 받지 않는다")
        void resolve_telecomNoWithPreventiveYes_isInvalid() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "no");
            given.put("legal_preventive_measure_operator", "yes");

            // When / Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOf(NewSiteException.class)
                    .hasMessageContaining("legal_telecom_business에서 no라고 답하면 묻지 않고 no입니다");
        }

        @Test
        @DisplayName("사전조치의무사업자도 처리 기록을 3년보다 짧게 고를 수 있다: 불법촬영물등 신고만 3년 둔다")
        void resolve_preventiveYesWithOneYear_keepsValue() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "yes");
            given.put("legal_preventive_measure_operator", "yes");
            given.put("legal_records_retention_years", "1");

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, null);

            // Then
            assertThat(answers).containsEntry("legal_records_retention_years", "1");
        }

        @Test
        @DisplayName("물을 때 사전조치의무사업자가 처리 기록을 3년보다 짧게 답하면 받고, 불법촬영물등 신고는 3년 둔다고 바로 알린다")
        void resolve_prompterPreventiveYesOneYear_noticesIllegalFilming() {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("", "", "1", "", "", ""));
            List<String> errors = new ArrayList<>();
            List<String> notices = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(createAnsweredUntilRetention(),
                    createNoticePrompter(replies, errors, notices));

            // Then
            assertThat(answers).containsEntry("legal_records_retention_years", "1");
            assertThat(notices).singleElement()
                    .asString()
                    .startsWith("[기록의 보관 기간 1/4] 보관 기간을 1년으로 선택했습니다. ")
                    .contains("불법촬영물등 신고", "3년", "제5조 ④");
        }

        @Test
        @DisplayName("물을 때 점검 기록을 3년보다 짧게 답하면 받고, 정기 권한 점검 기록은 3년 둔다고 바로 알린다")
        void resolve_prompterReviewOneYear_noticesAccountReview() {
            // Given
            Map<String, String> given = createAnsweredUntilRetention();
            given.put("legal_preventive_measure_operator", "no");
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("", "", "", "", "", "1", "해마다 점검한 것을 보이기 위해"));
            List<String> notices = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(given,
                    createNoticePrompter(replies, new ArrayList<>(), notices));

            // Then
            assertThat(answers).containsEntry("legal_review_records_retention_years", "1");
            assertThat(notices).singleElement()
                    .asString()
                    .startsWith("[기록의 보관 기간 3/4] 보관 기간을 1년으로 선택했습니다. ")
                    .contains("정기 권한 점검", "3년", "제5조 ③");
        }

        @Test
        @DisplayName("물을 때 처리 기록·점검 기록의 빈 답은 권장 3년과 제안 이유이고, 서류의 빈 답은 지금 정하지 않음(later)이라 이유를 묻지 않는다")
        void resolve_prompterEmptyRetention_usesSuggestionsAndLater() {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("", "", "", "", "", "", ""));
            List<String> errors = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(createAnsweredUntilRetention(),
                    createNoticePrompter(replies, errors, new ArrayList<>()));

            // Then
            assertThat(answers).containsEntry("legal_records_retention_years", "3")
                    .containsEntry("legal_records_retention_reason", SiteQuestions.SUGGESTED_RECORDS_REASON)
                    .containsEntry("legal_request_documents_retention_months", "later")
                    .doesNotContainKey("legal_request_documents_retention_reason")
                    .containsEntry("legal_review_records_retention_years", "3")
                    .containsEntry("legal_review_records_retention_reason",
                            SiteQuestions.SUGGESTED_REVIEW_RECORDS_REASON);
            assertThat(errors).isEmpty();
        }

        @Test
        @DisplayName("물을 때 서류 기간이 처리 기록보다 길면 알리고 다시 묻고, 정한 기간에는 이유를 기본 답 없이 받는다")
        void resolve_prompterDocumentsLongerThanRecords_reasks() {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("", "", "1", "", "13", "12", "",
                    "선관위 요청의 공소시효를 고려해", "", ""));
            List<String> errors = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(createAnsweredUntilRetention(),
                    createNoticePrompter(replies, errors, new ArrayList<>()));

            // Then
            assertThat(answers).containsEntry("legal_request_documents_retention_months", "12")
                    .containsEntry("legal_request_documents_retention_reason", "선관위 요청의 공소시효를 고려해");
            assertThat(errors).hasSize(2);
            assertThat(errors.get(0)).startsWith("legal_request_documents_retention_months")
                    .contains("1년 = 12개월)보다 길 수 없습니다", "처음부터 다시 실행합니다");
            assertThat(errors.get(1)).isEqualTo("legal_request_documents_retention_reason: 값이 필요합니다");
        }

        @Test
        @DisplayName("부가통신사업자가 정보통신서비스 제공자가 아니라고 답하면 묻지 않는 실행은 값 검증 오류(4)로 멈추고 두 이름을 알린다")
        void resolve_telecomYesWithNotProvider_isInvalid() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "yes");
            given.put("legal_preventive_measure_operator", "no");
            given.put("legal_ciso", "not-provider");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID);
                        assertThat(e.getMessage()).startsWith("legal_ciso: legal_telecom_business에서 yes라고 답하면")
                                .contains("not-provider라고 답할 수 없습니다", "두 질문의 답변을 다시 확인하세요");
                    });
        }

        @Test
        @DisplayName("물을 때 부가통신사업자가 제공자가 아니라고 답하면 그 자리에서 알리고 다시 묻는다")
        void resolve_prompterTelecomYesWithNotProvider_reasks() {
            // Given
            Map<String, String> given = createAnsweredUntilRetention();
            given.remove("legal_ciso");
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("", "", "not-provider", "designate"));
            List<String> errors = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, prompter(replies, errors));

            // Then
            assertThat(answers).containsEntry("legal_ciso", "designate");
            assertThat(errors).singleElement()
                    .asString()
                    .startsWith("legal_ciso: 질문 4에서 yes라고 답하면");
        }

        @Test
        @DisplayName("물을 때 영리 사업자가 제공자가 아니라고 답하면 막지 않고 바로 알린다")
        void resolve_prompterCommercialNotProvider_notices() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_organization_type", "commercial");
            given.remove("legal_ciso");
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("", "", "", "", "", "", "", "not-provider"));
            List<String> errors = new ArrayList<>();
            List<String> notices = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(given,
                    createNoticePrompter(replies, errors, notices));

            // Then
            assertThat(errors).isEmpty();
            assertThat(answers).containsEntry("legal_ciso", "not-provider");
            assertThat(notices).anySatisfy(notice -> assertThat(notice).startsWith(
                    "[운영 주체의 법적 성격 6/7] 질문 1에서 commercial, 질문 6에서 not-provider라고 답했습니다."));
        }

        @Test
        @DisplayName("물을 때 점검 기록이 3년이 아니면 이유를 제안하지 않고 직접 적게 한다: 제안하는 글은 3년일 때만 사실이다")
        void resolve_prompterReviewFiveYears_asksReasonWithoutSuggestion() {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(
                    List.of("", "", "", "", "", "5", "", "다섯 해의 이행을 보이기 위해"));
            List<String> errors = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(createAnsweredUntilRetention(),
                    createNoticePrompter(replies, errors, new ArrayList<>()));

            // Then
            assertThat(errors).containsExactly("legal_review_records_retention_reason: 값이 필요합니다");
            assertThat(answers).containsEntry("legal_review_records_retention_reason", "다섯 해의 이행을 보이기 위해");
        }

        @Test
        @DisplayName("물을 때 서류의 이유 예시는 고른 기간에 맞는 것만 보인다")
        void resolve_prompterDocumentsReason_showsFittingExamples() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_request_documents_retention_months", "12");
            List<String> helps = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    if (question.name()
                            .equals("legal_request_documents_retention_reason")) {
                        helps.add(QuestionText.help(question));
                        return "분쟁에 답하기 위해";
                    }
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }
            };

            // When
            SiteQuestions.resolve(given, prompter);

            // Then
            assertThat(helps).singleElement()
                    .asString()
                    .contains("예시(12개월 이상일 때)", "예시(4개월 이상일 때)", "예시(2개월 이상일 때)")
                    .doesNotContain("예시(36개월", "예시(60개월");
        }

        @Test
        @DisplayName("--yes에서 서류 기간을 later로 두고 이유를 주면 받지 않는다")
        void resolve_documentsLaterWithReason_isInvalid() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_request_documents_retention_reason", "분쟁에 답하기 위해");

            // When / Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID);
                        assertThat(e.getMessage()).contains("이유는 받지 않습니다");
                    });
        }

        @Test
        @DisplayName("--yes에서 서류 기간을 정하면 이유도 꼭 준다")
        void resolve_documentsMonthsWithoutReason_throwsUsage() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_request_documents_retention_months", "6");

            // When / Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("꼭 줄 값 1개가 없습니다",
                                "legal_request_documents_retention_reason");
                    });
        }

        @Test
        @DisplayName("--yes에서 보관 기간과 이유가 빠지면 권장값·제안 이유를 쓰지 않고 빠진 값으로 한 번에 알린다")
        void resolve_noPrompterMissingRetention_throwsUsage() {
            // Given
            Map<String, String> given = validAnswers();
            given.keySet()
                    .removeIf(name -> name.contains("retention"));

            // When / Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("꼭 줄 값 6개가 없습니다",
                                "--set legal_records_retention_years=<값> --set legal_records_retention_reason=<값>"
                                        + " --set legal_request_documents_retention_months=<값>"
                                        + " --set legal_request_documents_retention_reason=<값>"
                                        + " --set legal_review_records_retention_years=<값>"
                                        + " --set legal_review_records_retention_reason=<값>");
                    });
        }

        @Test
        @DisplayName("기본값이 없는 값이 빠지면 사용법 오류(2)다")
        void resolve_missingRequired_throwsUsage() {
            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(Map.of("site_code", "church"), null))
                    .isInstanceOfSatisfying(NewSiteException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("site_domain");
                    });
        }

        @Test
        @DisplayName("운영 주체의 종류에는 기본값이 없다: --yes로 빠뜨리면 사용법 오류(2)다")
        void resolve_missingOrganizationType_throwsUsage() {
            // Given
            Map<String, String> given = validAnswers();
            given.remove("legal_organization_type");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("legal_organization_type");
                    });
        }

        @Test
        @DisplayName("public을 받으면 묻든 묻지 않든 계속할지 묻지 않고 근거를 담은 값 검증 오류(4)로 멈춘다")
        void resolve_publicGiven_throwsInvalid() {
            for (boolean asking : List.of(true, false)) {
                // Given
                Map<String, String> given = validAnswers();
                given.put("legal_organization_type", "public");
                Deque<@Nullable String> replies = new ArrayDeque<>();

                // When, Then
                assertThatThrownBy(() -> SiteQuestions.resolve(given, asking
                        ? prompter(replies, new ArrayList<>())
                        : null)).isInstanceOfSatisfying(NewSiteException.class, e -> {
                            assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID);
                            assertThat(e.getMessage()).contains("KASL의 지원 대상이 아니어서 사이트를 만들지 않고",
                                    "전자정부 표준프레임워크(https://www.egovframe.go.kr/)", "KRDS(https://www.krds.go.kr/",
                                    "제27조 ①", "제50조 2호", "nonprofit", "commercial");
                        });
            }
        }

        @Test
        @DisplayName("물을 때 public을 고르면 다음 질문을 묻지 않고 그 자리에서 값 검증 오류(4)로 멈춘다")
        void resolve_publicAnswered_stopsAtOnce() {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("church", "", "example.org", "", "", "", "",
                    "github", "", "", "", "public", "데모교회"));

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(Map.of(), prompter(replies, new ArrayList<>())))
                    .isInstanceOfSatisfying(NewSiteException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            NewSiteException.INVALID));
            assertThat(replies).containsExactly("데모교회");
        }

        @Test
        @DisplayName("모르는 이름은 사용법 오류(2)다")
        void resolve_unknownName_throwsUsage() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("site_title", "x");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE));
        }

        @Test
        @DisplayName("물을 때 틀린 답은 알리고 다시 묻는다. 빈 답은 기본값이다")
        void resolve_prompter_reasksOnInvalid() {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("Bad", "church", "", "example.org", "",
                    "/api", "", "", "", "github", "", "", "", "commercial", "데모상회",
                    "none", "no", "no", "below", "designate"));
            List<String> errors = new ArrayList<>();

            // When
            Map<String, String> answers = SiteQuestions.resolve(Map.of(), prompter(replies, errors));

            // Then
            assertThat(answers).containsEntry("site_code", "church")
                    .containsEntry("site_name", "church")
                    .containsEntry("legal_organization_type", "commercial")
                    .doesNotContainKey("admin_path")
                    .doesNotContainKey("admin_username");
            assertThat(errors).hasSize(3);
            assertThat(errors.get(0)).startsWith("site_code");
            assertThat(errors.get(1)).startsWith("admin_path");
            assertThat(errors.get(2)).isEqualTo("legal_organization_type: 값이 필요합니다");
        }

        @Test
        @DisplayName("처리자 이름에는 기본값이 없다: 사이트 이름을 대신 쓰지 않고 --yes로 빠뜨리면 사용법 오류(2)다")
        void resolve_missingProcessorName_throwsUsage() {
            // Given
            Map<String, String> given = validAnswers();
            given.remove("legal_processor_name");
            given.put("site_name", "데모교회");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("legal_processor_name");
                    });
        }

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"commercial, 상호", "nonprofit, 법인·단체 이름"})
        @DisplayName("처리자 이름을 물을 때는 운영 주체의 종류에 맞는 칸 이름과 이유를 보인다")
        void resolve_processorNamePrompt_usesOrganizationLabel(String type, String label) {
            // Given
            Map<String, String> given = validAnswers();
            given.remove("legal_processor_name");
            given.put("legal_organization_type", type);
            List<String> helps = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    if (question.name()
                            .equals("legal_processor_name")) {
                        helps.add(QuestionText.help(question));
                        return "하늘";
                    }
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }
            };

            // When
            SiteQuestions.resolve(given, prompter);

            // Then
            assertThat(helps).singleElement()
                    .asString()
                    .startsWith("[개인정보처리자] " + label + " ")
                    .contains("왜 묻나요?", "등기된 이름")
                    .doesNotContain("기관 이름");
        }

        @Test
        @DisplayName("운영 주체의 종류를 아직 모를 때의 처리자 이름 질문은 상호와 법인·단체 이름 둘만 보인다")
        void asked_unknownOrganizationType_listsCompanyAndOrganizationLabels() {
            // When
            String help = SiteQuestions.prompts()
                    .stream()
                    .filter(question -> question.name()
                            .equals("legal_processor_name"))
                    .map(QuestionText::help)
                    .findFirst()
                    .orElseThrow();

            // Then
            assertThat(help).startsWith("[개인정보처리자] 회사의 상호 또는 법인·단체의 이름 ")
                    .contains("왜 묻나요?")
                    .doesNotContain("기관 이름", "public");
        }

        @Test
        @DisplayName("권장 인프라를 쓰면 백업 날수를 묻지 않고 60으로 둔다")
        void resolve_recommendedInfra_doesNotAskBackupDays() {
            // Given
            List<String> asked = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    asked.add(question.name());
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }
            };

            // When
            Map<String, String> answers = SiteQuestions.resolve(validAnswers(), prompter);

            // Then
            assertThat(asked).doesNotContain("legal_backup_retention_days");
            assertThat(answers).containsEntry("legal_backup_retention_days", "60");
        }

        @Test
        @DisplayName("권장 인프라인데 60이 아닌 백업 날수를 주면 받지 않는다: 처리방침이 실제 백업과 어긋난다")
        void resolve_recommendedInfraWithOtherBackupDays_isInvalid() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_backup_retention_days", "30");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> assertThat(e.getMessage()).contains("권장 인프라"));
        }

        @Test
        @DisplayName("권장 인프라를 쓰지 않으면 백업 날수에 기본값이 없어 --yes로 빠뜨리면 사용법 오류(2)다")
        void resolve_noneInfraWithoutBackupDays_throwsUsage() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("infra", "none");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("legal_backup_retention_days");
                    });
        }

        @Test
        @DisplayName("권장 인프라를 쓰지 않으면 0(백업 없음)을 포함해 운영 주체가 고른 날수를 받는다")
        void resolve_noneInfraWithZeroBackupDays_keepsValue() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("infra", "none");
            given.put("legal_backup_retention_days", "0");

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, null);

            // Then
            assertThat(answers).containsEntry("legal_backup_retention_days", "0");
        }

        @Test
        @DisplayName("--yes에서 기본값 없는 값이 여럿 빠지면 한 번에 모두 알리고, 질문마다 제목과 받는 값, 붙여 쓸 --set 예, 답변 파일 견본 받는 법을 보인다")
        void resolve_noPrompterManyMissing_listsAllWithValues() {
            // Given
            Map<String, String> given = new LinkedHashMap<>();

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("꼭 줄 값 17개가 없습니다", "\n\nsite_code: 사이트 코드",
                                "\n\nsite_domain: 본 사이트 도메인", "\n\nlegal_organization_type: [운영 주체의 법적 성격 1/7]",
                                "값: commercial(영리 사업자) | nonprofit(", "\n\nlegal_processor_name: [개인정보처리자]",
                                "예: --set site_code=<값> --set site_domain=<값> --set ci=<값> --set legal_organization_type=<값>"
                                        + " --set legal_processor_name=<값> --set legal_child_protection=<값>"
                                        + " --set legal_sensitive_membership=<값> --set legal_telecom_business=<값>"
                                        + " --set legal_damage_guarantee=<값> --set legal_ciso=<값>"
                                        + " --set legal_preventive_measure_operator=<값>"
                                        + " --set legal_records_retention_years=<값>",
                                "--answers-template <파일>")
                                .doesNotContain("site_name:", "media_domain:", "package_name:", "admin_path:",
                                        "왜 묻나요?");
                    });
        }

        @Test
        @DisplayName("질문 4가 no라서 질문 7(사전조치의무사업자)을 묻지 않을 때 그 까닭을 한 줄로 알리고 no로 둔다")
        void resolve_telecomNo_tellsWhyQuestion7IsSkipped() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("legal_telecom_business", "no");
            List<String> asked = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    asked.add(question.name());
                    return "";
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }

                @Override
                public void skipped(String notice) {
                    skipped.add(notice);
                }

                @Override
                public void notice(String notice) {
                    // 답 직후의 안내(도메인에서 만든 패키지)는 이 테스트가 보지 않는다
                }
            };

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, prompter);

            // Then
            assertThat(answers).containsEntry("legal_preventive_measure_operator", "no");
            assertThat(asked).doesNotContain("legal_preventive_measure_operator", "legal_backup_retention_days");
            assertThat(skipped).hasSize(3);
            assertThat(skipped.getFirst()).startsWith("[운영 주체의 법적 성격 7/7] 사전조치의무사업자는 불법촬영물이 퍼지지 않게")
                    .endsWith("질문 4에서 no라고 답해 묻지 않고 no로 정했습니다");
            assertThat(skipped.get(1)).isEqualTo(
                    "[기록의 보관 기간 2/4의 이유] " + LegalQuestionTexts.REQUEST_DOCUMENTS_RETENTION_REASON_SKIPPED);
            assertThat(skipped.get(2)).isEqualTo("[백업] " + LegalQuestionTexts.BACKUP_RETENTION_DAYS_SKIPPED);
        }

        @Test
        @DisplayName("등록 대상인 웹하드·P2P 서비스가 질문 7을 건너뛰지 않게, 질문 4는 yes라고 안내하고 질문 7은 규모와 관계없이 예라고 안내한다")
        void texts_specialTypeOperator_guidesToYesOnBothQuestions() {
            // 사전조치의무사업자에는 규모를 보지 않는 특수유형부가통신사업자(시행령 제30조의6 ① 1호)도 있다. 신고가 아니라 등록을 하므로 질문 4가 신고만 말하면 no로 답하기 쉽다
            assertThat(LegalQuestionTexts.TELECOM_BUSINESS).contains("「저작권법」 제104조", "등록하고 {choice:yes}라고 답합니다");
            assertThat(LegalQuestionTexts.PREVENTIVE_MEASURE).contains("「저작권법」 제104조", "관계없이 {choice:yes}입니다");
            assertThat(LegalQuestionTexts.PREVENTIVE_MEASURE_SKIPPED).contains("규모에 관계없이 웹하드·P2P");
        }
    }

    @Nested
    @DisplayName("Java 패키지 테스트")
    class PackageNameTest {

        @Test
        @DisplayName("Java 패키지는 질문 목록에 없지만 줄 수 있는 이름이다")
        void all_packageName_notAQuestionButKnown() {
            // When, Then
            assertThat(SiteQuestions.all()).extracting(SiteQuestion::name)
                    .doesNotContain("package_name");
            assertThat(SiteQuestions.find("package_name")).isNull();
            assertThat(SiteQuestions.known("package_name")).isTrue();
        }

        @Test
        @DisplayName("묻지 않는 실행에서 도메인이 빠지면 빠진 값 목록에 package_name은 나오지 않는다")
        void resolve_missingDomain_doesNotListPackageName() {
            // Given
            Map<String, String> given = validAnswers();
            given.remove("site_domain");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.USAGE);
                        assertThat(e.getMessage()).contains("site_domain")
                                .doesNotContain("package_name");
                    });
        }

        @Test
        @DisplayName("--set package_name으로 준 값이 이기고 도메인에서 만들지 않는다")
        void resolve_givenPackageName_wins() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("site_domain", "myorg.or.kr");
            given.put("package_name", "kr.or.church");

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, null);

            // Then
            assertThat(answers).containsEntry("package_name", "kr.or.church");
        }

        @Test
        @DisplayName("묻지 않는 실행에서는 도메인에서 패키지를 만든다")
        void resolve_noPackageName_derivesFromDomain() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("site_domain", "www.my-org.or.kr");

            // When
            Map<String, String> answers = SiteQuestions.resolve(given, null);

            // Then
            assertThat(answers).containsEntry("package_name", "kr.or.my_org");
        }

        @Test
        @DisplayName("--set으로 준 패키지의 예약어 낱말은 _를 붙여 고치지 않고 거부한다")
        void resolve_givenReservedPackage_rejectedNotFixed() {
            // Given
            Map<String, String> given = validAnswers();
            given.put("package_name", "kr.example.new");

            // When, Then
            assertThatThrownBy(() -> SiteQuestions.resolve(given, null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> {
                        assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID);
                        assertThat(e.getMessage()).contains("Java에서 특별한 뜻");
                    });
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"example.org, 개발용 도메인", "xn--3e0b707e.kr, 국제화 도메인"})
        @DisplayName("물을 때는 도메인 답 바로 뒤에 만든 패키지를 알리고 개발용·국제화 도메인이면 안내를 덧붙인다")
        void resolve_prompter_noticesPackageAfterDomain(String domain, String extra) {
            // Given
            Deque<@Nullable String> replies = new ArrayDeque<>(List.of("church", "", domain));
            List<String> asked = new ArrayList<>();
            List<String> events = new ArrayList<>();
            SiteQuestions.Prompter prompter = new SiteQuestions.Prompter() {
                @Override
                public @Nullable String ask(SiteQuestion question, @Nullable String defaultValue) {
                    asked.add(question.name());
                    events.add("ask " + question.name());
                    if (question.name()
                            .equals("legal_organization_type")) {
                        throw new IllegalStateException("stop");
                    }
                    if (question.name()
                            .equals("ci")) {
                        // CI에는 기본값이 없다: 빈 답이면 다시 묻는다
                        return "github";
                    }
                    String reply = replies.poll();
                    return reply == null ? "" : reply;
                }

                @Override
                public void error(SiteQuestion question, String message) {
                }

                @Override
                public void notice(String notice) {
                    events.add(notice);
                }
            };

            // When
            assertThatThrownBy(() -> SiteQuestions.resolve(Map.of(), prompter)).hasMessage("stop");

            // Then
            int domainAt = events.indexOf("ask site_domain");
            assertThat(events.get(domainAt + 1)).startsWith("Java 패키지: ")
                    .endsWith("(도메인에서 만들었습니다)");
            assertThat(events.get(domainAt + 2)).contains(extra);
            assertThat(events.get(domainAt + 3)).isEqualTo("ask media_domain");
            assertThat(asked).doesNotContain("package_name");
        }
    }

    @Nested
    @DisplayName("answersTemplate 테스트")
    class AnswersTemplateTest {

        @Test
        @DisplayName("견본은 모든 질문의 설명 전문과 막아 둔 값 줄을 담고, 필수 값에 (필수)를 붙인다")
        void answersTemplate_allQuestions_commentedWithRequiredMarks() {
            // When
            String template = SiteQuestions.answersTemplate();

            // Then
            for (SiteQuestion question : SiteQuestions.all()) {
                assertThat(template).contains("\n#" + question.name() + "=");
            }
            assertThat(template).contains("# ---- site_code (필수) ----", "# ---- legal_organization_type (필수) ----",
                    "# ---- legal_processor_name (필수) ----", "# ---- site_name ----\n# 기본값: <site_code>",
                    "# ---- legal_backup_retention_days (infra=none이면 필수) ----", "#infra=recommended\n",
                    "#   왜 묻나요?", "값: commercial(",
                    "# ---- legal_telecom_business (필수) ----",
                    "# ---- legal_preventive_measure_operator (legal_telecom_business가 yes면 필수) ----\n# 조건: legal_telecom_business가 no면 no만 됩니다",
                    "# 조건: legal_telecom_business가 yes면 93만 됩니다",
                    "# 조건: infra=recommended면 60만 됩니다",
                    "# ---- legal_records_retention_years (필수) ----\n#", "#legal_records_retention_years=\n",
                    "# ---- legal_review_records_retention_reason (필수) ----\n#",
                    "#legal_review_records_retention_reason=\n",
                    "# ---- legal_request_documents_retention_months (필수) ----\n# 조건: legal_records_retention_years(년) × 12 이하",
                    "# ---- legal_request_documents_retention_reason (legal_request_documents_retention_months가 later가 아니면 필수) ----")
                    .doesNotContain("#site_name=<", "# 기본값: 3\n", "#legal_records_retention_years=3",
                            "report_records", "---- package_name", "#package_name=");
            assertThat(template.lines()
                    .limit(5)
                    .toList()).contains("# package_name: 묻지 않습니다. 본 사이트 도메인의 역순으로 만듭니다(예: myorg.or.kr → kr.or.myorg)."
                            + " 변경하려면 package_name=… 줄을 추가합니다.");
        }

        @Test
        @DisplayName("견본을 그대로 읽으면 값이 하나도 없고, 필수 값만 채우면 --yes로 만들 수 있다")
        void answersTemplate_requiredFilled_resolves(@TempDir Path dir) throws IOException {
            // Given
            String template = SiteQuestions.answersTemplate()
                    .replace("#site_code=\n", "site_code=church\n")
                    .replace("#site_domain=\n", "site_domain=example.org\n")
                    .replace("#legal_organization_type=\n", "legal_organization_type=nonprofit\n")
                    .replace("#legal_processor_name=\n", "legal_processor_name=재단법인 데모교회\n")
                    .replace("#legal_child_protection=\n", "legal_child_protection=none\n")
                    .replace("#legal_sensitive_membership=\n", "legal_sensitive_membership=no\n")
                    .replace("#legal_telecom_business=\n", "legal_telecom_business=no\n")
                    .replace("#legal_damage_guarantee=\n", "legal_damage_guarantee=below\n")
                    .replace("#legal_ciso=\n", "legal_ciso=designate\n")
                    .replace("#ci=\n", "ci=github\n")
                    .replace("#legal_records_retention_years=\n", "legal_records_retention_years=3\n")
                    .replace("#legal_records_retention_reason=\n", "legal_records_retention_reason=분쟁에 답하기 위해\n")
                    .replace("#legal_request_documents_retention_months=\n",
                            "legal_request_documents_retention_months=later\n")
                    .replace("#legal_review_records_retention_years=\n", "legal_review_records_retention_years=1\n")
                    .replace("#legal_review_records_retention_reason=\n",
                            "legal_review_records_retention_reason=이행을 보이기 위해\n");
            Path untouched = Files.writeString(dir.resolve("untouched.txt"), SiteQuestions.answersTemplate());
            Path filled = Files.writeString(dir.resolve("filled.txt"), template);

            // When
            Map<String, String> none = NewSiteCli.readAnswers(untouched);
            Map<String, String> answers = SiteQuestions.resolve(NewSiteCli.readAnswers(filled), null);

            // Then
            assertThat(none).isEmpty();
            assertThat(answers).containsEntry("site_code", "church")
                    .containsEntry("legal_backup_retention_days", "60");
        }
    }
}
