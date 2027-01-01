package dev.isaacwell.kasl.infra.site;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.infra.servers.ServersConf;

/** 사이트의 권장 인프라 설정 검사(ops check site-conf): 생성기가 만든 값, 값과 역할 스위치의 조합, 사이트와의 일치. */
class InfraCommandTest {

    private static final String YAML = """
            kasl:
              site:
                code: "church"
                base-url: https://church.example.org
              media:
                base-url: https://media.church.example.org/
              legal:
                access-log-keep-days: 93
                backup-retention-days: 60
            """;

    private static Path createSite(Path root) throws IOException {
        return createSite(root, YAML, "");
    }

    /** 사이트: application.yaml과, 실행 스크립트(installKaslDev)가 쓰는 선택 모듈 목록. */
    private static Path createSite(Path root, String yaml, String modules) throws IOException {
        Path file = root.resolve("backend/src/main/resources/application.yaml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, yaml);
        Path list = root.resolve(InfraCommand.MODULES_FILE);
        Files.createDirectories(list.getParent());
        Files.writeString(list, "# 주석\n" + modules + "\n");
        return root;
    }

    private static String run(Path root) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int code = InfraCommand.check(root, new PrintStream(out, true, StandardCharsets.UTF_8));
        return code + "\n" + out.toString(StandardCharsets.UTF_8);
    }

    private static void setValue(Path root, String key, String value) throws IOException {
        Path conf = root.resolve(SiteConf.PATH);
        Files.writeString(conf, Files.readString(conf)
                .replaceFirst("(?m)^" + key + "=.*$", key + "=" + value));
    }

    /** 새 사이트 생성기가 만드는 것과 같은 {@code site.conf}(생성기의 템플릿 원본을 테스트 리소스로 받는다). */
    private static String renderTemplate() {
        try (InputStream in = InfraCommandTest.class.getResourceAsStream("site.conf.tmpl")) {
            assertThat(in).as("생성기의 site.conf 템플릿")
                    .isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("{{site_code}}", "church")
                    .replace("{{site_domain}}", "church.example.org")
                    .replace("{{media_domain}}", "media.church.example.org")
                    .replace("{{legal_access_log_keep_days}}", "93");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 생성기가 만든 직후의 {@code deploy/site.conf}를 사이트에 둔다. {@code MODULES}는 백엔드 의존성(선택 모듈 목록)과 같게 적는다. */
    private static void createSiteConf(Path root) throws IOException {
        Path conf = root.resolve(SiteConf.PATH);
        Files.createDirectories(conf.getParent());
        Files.writeString(conf, renderTemplate());
        setValue(root, "MODULES", String.join(" ", InfraCommand.backendModules(root)));
    }

    /** 생성기가 만드는 것과 같은 값. */
    private static Map<String, String> createValues() {
        List<String> problems = new ArrayList<>();
        Map<String, String> values = new LinkedHashMap<>(SiteConf.parse(renderTemplate(), problems));
        assertThat(problems).isEmpty();
        return values;
    }

    private static SiteConf.Result check(Map<String, String> values) {
        return SiteConf.check(values, "church");
    }

    @Nested
    @DisplayName("host 테스트")
    class HostTest {

        @Test
        @DisplayName("사이트 주소가 https가 아니면 멈추고, https면 호스트만 남긴다")
        void host_http_fails() {
            // When, Then
            assertThatThrownBy(() -> InfraCommand.host("http://example.org")).isInstanceOf(DevToolException.class);
            assertThat(InfraCommand.host("https://example.org/a")).isEqualTo("example.org");
        }
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("site.conf가 없으면 되살리는 법과 kaslInfra를 바꾼 사이트의 길을 안내하고 멈춘다")
        void check_noSiteConf_guides(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThatThrownBy(() -> run(root)).isInstanceOfSatisfying(DevToolException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessageContaining("git restore deploy/site.conf")
                    .hasMessageContaining("같은 버전의 새 사이트 생성기");
        }

        @Test
        @DisplayName("생성기가 만든 직후의 site.conf는 문제가 없다")
        void check_generated_ok(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);

            // When, Then
            assertThat(run(root)).startsWith("0\n")
                    .contains("deploy/site.conf: 문제 없음");
        }

        @Test
        @DisplayName("등록된 서버가 없으면 문제가 아니라 알림이고 서버 파일을 만드는 두 길을 안내한다")
        void check_noServers_notice(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);

            // When, Then
            assertThat(run(root)).startsWith("0\n")
                    .contains("[알림] 등록된 서버가 없습니다(deploy/servers/", "./kasl ops add server <별칭>",
                            "./kasl ops add server --from-server <자기 계정>@<주소>");
        }

        @Test
        @DisplayName("서버 파일을 site.conf와 함께 보고, 한 파일이라도 문제가 있으면 1로 끝난다")
        void check_serverFiles_checkedWithSiteConf(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);
            ServersConf.write(root, "prod",
                    Map.of("PRODUCTION", "yes", "SIZE", "standard", "PROVIDER", "lightsail", "WG_ADDRESS",
                            "10.88.3.1", "SSH_USER", "kim"));
            ServersConf.write(root, "dev", Map.of("PRODUCTION", "no", "SIZE", "huge", "PROVIDER", "lightsail",
                    "WG_ADDRESS", "10.88.4.1", "SSH_USER", "kim"));

            // When
            String result = run(root);

            // Then
            assertThat(result).startsWith("1\n")
                    .contains("deploy/site.conf: 문제 없음", "deploy/servers/prod.conf: 문제 없음",
                            "deploy/servers/dev.conf: 문제 1건", "[문제] dev: SIZE");
        }

        @Test
        @DisplayName("ACCESS_LOG_KEEP_DAYS가 앱의 접속 로그 날수와 다르거나 없거나 틀리면 실패한다")
        void check_accessLogDays_mustMatchApp(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);

            // When, Then
            assertThat(run(root)).startsWith("0\n");
            setValue(root, "ACCESS_LOG_KEEP_DAYS", "60");
            assertThat(run(root)).startsWith("1\n")
                    .contains("ACCESS_LOG_KEEP_DAYS(60)가 앱의 방문자 접속 로그 보관 날수(93일", "ACCESS_LOG_KEEP_DAYS=93로 수정하세요");
            setValue(root, "ACCESS_LOG_KEEP_DAYS", "");
            assertThat(run(root)).startsWith("1\n")
                    .contains("ACCESS_LOG_KEEP_DAYS가 없습니다");
            setValue(root, "ACCESS_LOG_KEEP_DAYS", "3651");
            assertThat(run(root)).startsWith("1\n")
                    .contains("ACCESS_LOG_KEEP_DAYS는 1~3650의 정수(날)여야 합니다");
            setValue(root, "ACCESS_LOG_KEEP_DAYS", "93");
            assertThat(run(root)).startsWith("0\n");
        }

        @Test
        @DisplayName("외부 PostgreSQL이면 DB_BACKUP_KEEP_DAYS가 꼭 있고, 파일 백업 60일과 비교해 큰 값이 앱의 백업 날수와 같아야 한다")
        void check_dbBackupDays_mustMatchApp(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);
            Path conf = root.resolve(SiteConf.PATH);

            // When, Then
            Files.writeString(conf, "DB_BACKUP_KEEP_DAYS=30\n", StandardOpenOption.APPEND);
            assertThat(run(root)).startsWith("1\n")
                    .contains("DB_BACKUP_KEEP_DAYS는 DB_MODE=external일 때만 기재합니다");
            setValue(root, "DB_MODE", "external");
            assertThat(run(root)).startsWith("0\n");
            setValue(root, "DB_BACKUP_KEEP_DAYS", "90");
            assertThat(run(root)).startsWith("1\n")
                    .contains("DB_BACKUP_KEEP_DAYS(90)와 파일 백업 60일 가운데 큰 값은 90인데", "backup-retention-days는 60입니다",
                            "application.yaml을 90로 수정하고");
            for (String bad : List.of("3651", "-1", "030", "30d")) {
                setValue(root, "DB_BACKUP_KEEP_DAYS", bad);
                assertThat(run(root)).as(bad)
                        .startsWith("1\n")
                        .contains("DB_BACKUP_KEEP_DAYS는 0~3650의 정수(날)여야 합니다");
            }
            setValue(root, "DB_BACKUP_KEEP_DAYS", "");
            assertThat(run(root)).startsWith("1\n")
                    .contains("DB_BACKUP_KEEP_DAYS가 없습니다");
        }

        @Test
        @DisplayName("백업 날수의 대조: 큰 값과 같으면 통과하고, 더 길거나 읽지 못하면 실패한다. 운영 주체의 파일 백업이면 짧은 것만 막고 확인하라고 알린다")
        void checkDbBackup_comparesWithLargerDays() {
            // Given
            Map<String, String> external = Map.of("DB_MODE", "external", "DB_BACKUP_KEEP_DAYS", "90");
            Map<String, String> ownBackup = Map.of("DB_MODE", "external", "DB_BACKUP_KEEP_DAYS", "90", "BACKUP",
                    "external");

            // When, Then
            assertThat(dbBackup(external, 90)).isEqualTo("문제 0, 알림 1");
            assertThat(dbBackup(external, 120)).isEqualTo("문제 1, 알림 1");
            assertThat(dbBackup(external, null)).isEqualTo("문제 1, 알림 1");
            assertThat(dbBackup(ownBackup, 120)).isEqualTo("문제 0, 알림 2");
            assertThat(dbBackup(ownBackup, 60)).isEqualTo("문제 1, 알림 2");
            assertThat(SiteConf.appBackupDays(Map.of(SiteConf.APP_BACKUP_KEY, "0"))).isZero();
            assertThat(SiteConf.appBackupDays(Map.of())).isNull();
        }

        @Test
        @DisplayName("DBA의 백업이 60일보다 오래 남으면 다시 적용 기록의 서버 밖 사본을 그 날수로 잠그라고 알린다")
        void checkDbBackup_longerThanReplayCopy_notices() {
            // Given
            Map<String, String> sixty = Map.of("DB_MODE", "external", "DB_BACKUP_KEEP_DAYS", "60");
            Map<String, String> longer = Map.of("DB_MODE", "external", "DB_BACKUP_KEEP_DAYS", "61");
            List<String> notices = new ArrayList<>();

            // When
            SiteConf.checkDbBackup(longer, 61, new ArrayList<>(), notices);

            // Then
            assertThat(dbBackup(sixty, 60)).isEqualTo("문제 0, 알림 0");
            assertThat(notices).singleElement()
                    .asString()
                    .contains("기본 60일 뒤 삭제됩니다", "replay/<사이트>/의 잠금 규칙을 61일로");
        }

        @Test
        @DisplayName("감사 저장소가 자체 구성이면 다시 적용 기록을 처리방침에 적힌 날수 뒤에 지우는지 확인하라고 알린다")
        void checkDbBackup_ownAuditStore_noticesReplayDays() {
            // Given
            List<String> container = new ArrayList<>();
            List<String> external = new ArrayList<>();

            // When
            SiteConf.checkDbBackup(Map.of("AUDIT_UPLOAD", "external"), 60, new ArrayList<>(), container);
            SiteConf.checkDbBackup(Map.of("AUDIT_UPLOAD", "external", "DB_MODE", "external", "DB_BACKUP_KEEP_DAYS",
                    "400"), 400, new ArrayList<>(), external);

            // Then
            assertThat(container).singleElement()
                    .asString()
                    .contains("다시 적용 기록(replay/)은 60일 동안");
            assertThat(external).singleElement()
                    .asString()
                    .contains("다시 적용 기록(replay/)은 400일 동안");
        }

        private static String dbBackup(Map<String, String> values, @Nullable Integer appDays) {
            List<String> problems = new ArrayList<>();
            List<String> notices = new ArrayList<>();
            SiteConf.checkDbBackup(values, appDays, problems, notices);
            return "문제 " + problems.size() + ", 알림 " + notices.size();
        }

        @Test
        @DisplayName("템플릿의 이름은 모두 아는 이름이고, 기본값은 문제와 알림이 없다")
        void check_defaults_ok() {
            // When
            Map<String, String> values = createValues();
            SiteConf.Result result = check(values);

            // Then
            assertThat(values).doesNotContainKey(SiteConf.DB_BACKUP_KEY);
            values.put(SiteConf.DB_BACKUP_KEY, "");
            assertThat(values.keySet()).containsExactlyInAnyOrderElementsOf(SiteConf.KEYS);
            // 외부 PostgreSQL에서만 적는 줄은 설명으로만 있다
            assertThat(renderTemplate()).contains("\n# DB_BACKUP_KEEP_DAYS=\n");
            assertThat(result.problems()).isEmpty();
            assertThat(result.notices()).isEmpty();
        }

        @Test
        @DisplayName("역할을 하나씩 external로 바꾸면 그 역할의 '보증하지 않는 것'과 역할 문서를 알린다")
        void check_eachExternal_notices() {
            for (Role role : Role.values()) {
                // Given
                Map<String, String> values = createValues();
                values.put(role.key(), "external");
                if (role == Role.EDGE || role == Role.PROXY) {
                    values.put("EDGE", "external");
                    values.put("EDGE_CLIENT_IP_HEADER", "X-Real-IP");
                }

                // When
                SiteConf.Result result = check(values);

                // Then
                assertThat(result.problems()).as(role.key())
                        .isEmpty();
                assertThat(result.notices()).as(role.key())
                        .anyMatch(notice -> notice.startsWith(role.key() + "=external")
                                && notice.contains(role.document()));
            }
        }

        @Test
        @DisplayName("예전 마스터 키와 예전 페퍼의 라벨은 소문자와 숫자만 받고, 겹치면 알린다")
        void check_previousKeyLabels_validated() {
            // Given
            Map<String, String> values = createValues();
            List<List<String>> problems = new ArrayList<>();

            // When
            for (String labels : List.of("20261224 b", "2026-12", "a a")) {
                values.put("PREVIOUS_MASTER_KEYS", labels);
                problems.add(check(values).problems());
            }
            values.put("PREVIOUS_MASTER_KEYS", "");
            values.put("MEMBER_PREVIOUS_PEPPERS", "2026-12");
            problems.add(check(values).problems());

            // Then
            assertThat(problems.get(0)).isEmpty();
            assertThat(problems.get(1)).singleElement()
                    .asString()
                    .startsWith("PREVIOUS_MASTER_KEYS에는 예전 키의 라벨");
            assertThat(problems.get(2)).containsExactly("PREVIOUS_MASTER_KEYS에 같은 라벨이 두 번 있습니다");
            assertThat(problems.get(3)).singleElement()
                    .asString()
                    .startsWith("MEMBER_PREVIOUS_PEPPERS에는 예전 키의 라벨");
        }

        @Test
        @DisplayName("서버 호출자(API_CALLERS)는 이름만 받고, 교체 중인 이름은 등록한 호출자여야 하며, 적힌 글자를 내지 않는다")
        void check_apiCallers_validated() {
            // Given
            Map<String, String> values = createValues();
            String pasted = "PastedSecretValue0123456789abcdef";
            List<List<String>> problems = new ArrayList<>();

            // When
            for (String[] pair : new String[][]{{"partner second", "partner"}, {pasted, ""}, {"a a", ""}, {"a", "b"}}) {
                values.put("API_CALLERS", pair[0]);
                values.put("API_CALLERS_ROTATING", pair[1]);
                problems.add(check(values).problems());
            }

            // Then
            assertThat(problems.get(0)).isEmpty();
            assertThat(problems.get(1)).singleElement()
                    .asString()
                    .startsWith("API_CALLERS에는 서버 호출자의 이름")
                    .doesNotContain(pasted);
            assertThat(problems.get(2)).containsExactly("API_CALLERS에 같은 이름이 두 번 있습니다");
            assertThat(problems.get(3)).containsExactly("API_CALLERS_ROTATING에는 API_CALLERS에 있는 이름만 기재할 수 있습니다");
        }

        @Test
        @DisplayName("비밀 값으로 확인하는 외부 서버(INBOUND_CALLERS)도 이름만 받고, 교체 중인 이름은 등록한 호출자여야 한다")
        void check_inboundCallers_validated() {
            // Given
            Map<String, String> values = createValues();
            List<List<String>> problems = new ArrayList<>();

            // When
            for (String[] pair : new String[][]{{"partner", "partner"}, {"A_b", ""}, {"a", "b"}}) {
                values.put("INBOUND_CALLERS", pair[0]);
                values.put("INBOUND_CALLERS_ROTATING", pair[1]);
                problems.add(check(values).problems());
            }

            // Then
            assertThat(problems.get(0)).isEmpty();
            assertThat(problems.get(1)).singleElement()
                    .asString()
                    .startsWith("INBOUND_CALLERS에는 서버 호출자의 이름");
            assertThat(problems.get(2)).containsExactly(
                    "INBOUND_CALLERS_ROTATING에는 INBOUND_CALLERS에 있는 이름만 기재할 수 있습니다");
        }

        @Test
        @DisplayName("서버 호출자의 이름이 앱 설정과 다르면 알린다: 다르면 서버에서 앱이 시작하지 않는다")
        void checkApp_differentCallers_reported() {
            // Given
            Map<String, String> yaml = Map.of("kasl.security.rate-limit.callers.partner.limit", "1000",
                    "kasl.security.rate-limit.callers.partner.search-limit", "60");
            List<String> same = new ArrayList<>();
            List<String> different = new ArrayList<>();

            // When
            ApiCallerNames.checkApp(Map.of("API_CALLERS", "partner"), yaml, same);
            ApiCallerNames.checkApp(Map.of(), yaml, different);

            // Then
            assertThat(same).isEmpty();
            assertThat(different).singleElement()
                    .asString()
                    .startsWith("API_CALLERS(없음)가")
                    .contains("(partner)");
        }

        @Test
        @DisplayName("본인인증 연동(MEMBER_IDENTITY)은 yes·no·빈 값만 받고, yes면 회원 모듈이 있어야 한다")
        void check_memberIdentity_validated() {
            // Given
            Map<String, String> values = createValues();
            List<List<String>> problems = new ArrayList<>();

            // When
            for (String identity : List.of("", "no", "true", "yes")) {
                values.put("MODULES", "");
                values.put("MEMBER_IDENTITY", identity);
                problems.add(check(values).problems());
            }

            // Then
            assertThat(problems.get(0)).isEmpty();
            assertThat(problems.get(1)).isEmpty();
            assertThat(problems.get(2)).singleElement()
                    .asString()
                    .startsWith("MEMBER_IDENTITY는 yes 또는 no여야 합니다");
            assertThat(problems.get(3)).singleElement()
                    .asString()
                    .startsWith("MEMBER_IDENTITY=yes는 회원 모듈을 활성화한 사이트에서만");
        }

        @Test
        @DisplayName("사이트 기능의 비밀 값(SITE_SECRETS)은 이름만 받고 예약된 이름과 겹치는 이름을 거부하며, 적힌 글자를 내지 않는다")
        void check_siteSecrets_validated() {
            // Given
            Map<String, String> values = createValues();
            List<List<String>> problems = new ArrayList<>();

            // When
            for (String names : List.of("", "site.sms.api-key pay.secret-key", "site.sms.api-key=Leaked1",
                    "site.a leaked", "site.a b-ackup.restic-password", "site.a site.a")) {
                values.put("SITE_SECRETS", names);
                problems.add(check(values).problems());
            }

            // Then
            assertThat(problems.get(0)).isEmpty();
            assertThat(problems.get(1)).isEmpty();
            assertThat(problems.get(2)).singleElement()
                    .asString()
                    .startsWith("SITE_SECRETS에는 비밀 값의 이름")
                    .doesNotContain("Leaked1");
            assertThat(problems.get(3)).singleElement()
                    .asString()
                    .startsWith("SITE_SECRETS의 2번째 이름의 형식이 올바르지 않습니다")
                    .doesNotContain("leaked");
            assertThat(problems.get(4)).singleElement()
                    .asString()
                    .startsWith("SITE_SECRETS의 2번째 이름은 사용할 수 없습니다: backup.");
            assertThat(problems.get(5)).containsExactly("SITE_SECRETS에 같은 이름이 두 번 있습니다(2번째 이름)");
        }

        @Test
        @DisplayName("산출물 폴더와 추가 호스트를 지정하면 KASL이 보증하지 않는 것을 알리고, KASL의 폴더와 앱을 대상으로 지정하는 값을 거부한다")
        void check_siteExtensions_noticesAndRules() {
            // Given
            Map<String, String> values = createValues();
            values.put("SITE_CACHE_VOLUMES", "reports thumbnails");
            values.put("EXTRA_HOSTS", "files.example.kr=ext-viewer:8080");

            // When
            SiteConf.Result result = check(values);

            // Then
            assertThat(result.problems()).isEmpty();
            assertThat(result.notices()).containsExactly(SiteCacheVolumes.NOTICE, ExtraHosts.NOTICE);
            assertThat(problemsWith(Map.of("SITE_CACHE_VOLUMES", "reports uploads")))
                    .containsExactly("SITE_CACHE_VOLUMES의 2번째 이름은 KASL이 사용하는 폴더의 이름입니다. 다른 이름을 사용하세요");
            assertThat(problemsWith(Map.of("EXTRA_HOSTS", "files.example.kr=app:8080"))).singleElement()
                    .asString()
                    .startsWith("EXTRA_HOSTS의 1번째 항목의 대상이 올바르지 않습니다");
            assertThat(problemsWith(Map.of("EXTRA_HOSTS", values.get("SITE_DOMAIN") + "=ext-viewer:8080")))
                    .singleElement()
                    .asString()
                    .contains("이 사이트가 사용하는 도메인입니다");
            assertThat(problemsWith(Map.of("EXTRA_HOSTS", "files.example.kr=ext-viewer:8080", "EDGE", "direct")))
                    .anyMatch(p -> p.contains("인증서를 발급하지 않습니다"));
        }

        @Test
        @DisplayName("EDGE=direct는 앞단 보호가 없다고 알리고, 앞단 장비의 값(헤더·주소)과 PROXY=external을 받지 않는다")
        void check_edgeDirect_noticeAndCombinations() {
            // Given
            Map<String, String> values = createValues();
            values.put("EDGE", "direct");

            // When
            SiteConf.Result result = check(values);

            // Then
            assertThat(result.problems()).isEmpty();
            assertThat(result.notices()).containsExactly(Role.DIRECT_NOTICE);
            assertThat(Role.DIRECT_NOTICE).contains("CDN·웹 방화벽 보호 없음: 서비스 거부 공격 흡수·웹 방화벽·CDN 캐시가 없습니다");
            assertThat(problemsWith(Map.of("EDGE", "direct", "EDGE_CLIENT_IP_HEADER", "X-Real-IP"))).anyMatch(
                    p -> p.startsWith("EDGE=direct에는 EDGE_CLIENT_IP_HEADER"));
            assertThat(problemsWith(Map.of("EDGE", "direct", "PROXY", "external"))).anyMatch(
                    p -> p.contains("EDGE=external일 때만"));
            assertThat(SiteConf.checkServerConf(values, Map.of())
                    .problems()).isEmpty();
            assertThat(SiteConf.checkServerConf(values, Map.of("EDGE_LISTEN", "192.0.2.5:8443"))
                    .problems()).anyMatch(p -> p.startsWith("EDGE=direct에는 server.conf의"));
        }

        @Test
        @DisplayName("무중단 배포는 PROXY=recommended에서만 받고 서버 규모의 조건을 알린다. 모르는 방식은 거부한다")
        void check_deployStrategy_rules() {
            // Given
            Map<String, String> values = createValues();
            values.put("DEPLOY_STRATEGY", "blue-green");

            // When
            SiteConf.Result result = check(values);

            // Then
            assertThat(result.problems()).isEmpty();
            assertThat(result.notices()).containsExactly(SiteConf.BLUE_GREEN_NOTICE);
            assertThat(check(createValues()).notices()).isEmpty();
            assertThat(problemsWith(Map.of("DEPLOY_STRATEGY", "blue-green", "EDGE", "external",
                    "EDGE_CLIENT_IP_HEADER", "X-Real-IP", "PROXY", "external")))
                    .anyMatch(p -> p.startsWith("DEPLOY_STRATEGY=blue-green은 PROXY=recommended일 때만"));
            assertThat(problemsWith(Map.of("DEPLOY_STRATEGY", "rolling")))
                    .anyMatch(p -> p.equals("DEPLOY_STRATEGY는 single 또는 blue-green이어야 합니다: rolling"));
        }

        @Test
        @DisplayName("EDGE=external이면 server.conf의 EDGE_TRUSTED가 꼭 있어야 하고, 전체 대역·틀린 모양은 문제, 넓은 대역은 경고다")
        void checkServerConf_edgeTrusted_rules() {
            // Given
            Map<String, String> values = createValues();
            values.put("EDGE", "external");
            values.put("EDGE_CLIENT_IP_HEADER", "X-Real-IP");

            // When & Then
            SiteConf.Result fine = SiteConf.checkServerConf(values,
                    Map.of("EDGE_LISTEN", "192.0.2.5:8443", "EDGE_TRUSTED", "192.0.2.10,192.0.2.16/28"));
            assertThat(fine.problems()).isEmpty();
            assertThat(fine.notices()).isEmpty();
            assertThat(SiteConf.checkServerConf(values, Map.of("EDGE_LISTEN", "192.0.2.5:8443"))
                    .problems()).anyMatch(p -> p.contains("EDGE_TRUSTED") && p.endsWith("필요합니다: 없음"));
            assertThat(SiteConf.checkServerConf(values, Map.of("EDGE_TRUSTED", "192.0.2.10"))
                    .problems()).anyMatch(p -> p.contains("EDGE_LISTEN"));
            for (String rejected : List.of("0.0.0.0/0", "10.0.0.0/7", "::/0", "192.0.2.300", "192.0.2.1,,192.0.2.2",
                    "192.0.2.1/33", "192.0.2.5/24", "192.0.2.1, 192.0.2.2", "edge.example.org")) {
                assertThat(SiteConf.checkServerConf(values,
                        Map.of("EDGE_LISTEN", "192.0.2.5:8443", "EDGE_TRUSTED", rejected))
                        .problems()).as(rejected)
                        .anyMatch(p -> p.startsWith("EDGE_TRUSTED가 올바르지 않습니다"));
            }
            SiteConf.Result wide = SiteConf.checkServerConf(values,
                    Map.of("EDGE_LISTEN", "192.0.2.5:8443", "EDGE_TRUSTED", "10.0.0.0/8,172.16.0.0/16,192.0.2.10"));
            assertThat(wide.problems()).isEmpty();
            assertThat(wide.notices()).singleElement()
                    .asString()
                    .startsWith("경고: EDGE_TRUSTED의 10.0.0.0/8 ");
        }

        @Test
        @DisplayName("PROXY=external이면 server.conf의 PROXY_LISTEN·PROXY_TRUSTED가 꼭 있어야 하고 값의 규칙은 EDGE_TRUSTED와 같다")
        void checkServerConf_proxyTrusted_rules() {
            // Given
            Map<String, String> values = createValues();
            values.put("EDGE", "external");
            values.put("EDGE_CLIENT_IP_HEADER", "X-Real-IP");
            values.put("PROXY", "external");

            // When & Then
            SiteConf.Result fine = SiteConf.checkServerConf(values,
                    Map.of("PROXY_LISTEN", "192.0.2.5:8080", "PROXY_TRUSTED", "192.0.2.10"));
            assertThat(fine.problems()).isEmpty();
            assertThat(fine.notices()).isEmpty();
            assertThat(SiteConf.checkServerConf(values, Map.of("PROXY_LISTEN", "192.0.2.5:8080"))
                    .problems()).anyMatch(p -> p.contains("PROXY_TRUSTED") && p.endsWith("필요합니다: 없음"));
            assertThat(SiteConf.checkServerConf(values, Map.of("PROXY_TRUSTED", "192.0.2.10"))
                    .problems()).anyMatch(p -> p.contains("PROXY_LISTEN"));
            for (String rejected : List.of("0.0.0.0/0", "10.0.0.0/7", "::/0", "192.0.2.300", "192.0.2.5/24",
                    "proxy.example.org")) {
                assertThat(SiteConf.checkServerConf(values,
                        Map.of("PROXY_LISTEN", "192.0.2.5:8080", "PROXY_TRUSTED", rejected))
                        .problems()).as(rejected)
                        .anyMatch(p -> p.startsWith("PROXY_TRUSTED가 올바르지 않습니다"));
            }
            SiteConf.Result wide = SiteConf.checkServerConf(values,
                    Map.of("PROXY_LISTEN", "192.0.2.5:8080", "PROXY_TRUSTED", "10.0.0.0/8,192.0.2.10"));
            assertThat(wide.problems()).isEmpty();
            assertThat(wide.notices()).singleElement()
                    .asString()
                    .startsWith("경고: PROXY_TRUSTED의 10.0.0.0/8 ");
        }

        @Test
        @DisplayName("EDGE=recommended이거나 PROXY=external이면 server.conf에 EDGE_LISTEN·EDGE_TRUSTED를 두지 않는다")
        void checkServerConf_notEdgeExternal_rejectsEdgeValues() {
            // Given
            Map<String, String> recommended = createValues();
            Map<String, String> proxyExternal = createValues();
            proxyExternal.put("EDGE", "external");
            proxyExternal.put("EDGE_CLIENT_IP_HEADER", "X-Real-IP");
            proxyExternal.put("PROXY", "external");
            Map<String, String> server = Map.of("EDGE_TRUSTED", "192.0.2.10");

            // When & Then
            assertThat(SiteConf.checkServerConf(recommended, Map.of())
                    .problems()).isEmpty();
            assertThat(SiteConf.checkServerConf(recommended, server)
                    .problems()).anyMatch(p -> p.startsWith("EDGE=recommended인데"));
            assertThat(SiteConf.checkServerConf(proxyExternal, server)
                    .problems()).anyMatch(p -> p.startsWith("PROXY=external이면"));
        }

        @Test
        @DisplayName("ops check site-conf --server-conf는 그 파일의 EDGE_TRUSTED를 보고, 주지 않으면 EDGE=external에 필요한 값을 알린다")
        void check_serverConf_file(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);
            setValue(root, "EDGE", "external");
            setValue(root, "EDGE_CLIENT_IP_HEADER", "X-Real-IP");
            Path serverConf = dir.resolve("server.conf");
            Files.writeString(serverConf, "# 서버 값\nEDGE_LISTEN=192.0.2.5:8443\nEDGE_TRUSTED=0.0.0.0/0\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            String without = run(root);
            int code = InfraCommand.check(root, serverConf, new PrintStream(out, true, StandardCharsets.UTF_8));

            // Then
            assertThat(without).startsWith("0\n")
                    .contains("[알림] EDGE=external: 서버의 server.conf에 EDGE_LISTEN과 EDGE_TRUSTED");
            assertThat(code).isEqualTo(1);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("[문제] EDGE_TRUSTED가 올바르지 않습니다: 전체 대역이거나");
        }

        @Test
        @DisplayName("PROXY=external의 알림은 실제 서버 확인 전임을 밝힌다")
        void check_proxyExternal_marksUnverified() {
            // Given
            Map<String, String> values = createValues();
            values.put("EDGE", "external");
            values.put("EDGE_CLIENT_IP_HEADER", "X-Real-IP");
            values.put("PROXY", "external");

            // When
            SiteConf.Result result = check(values);

            // Then
            assertThat(result.notices()).anyMatch(notice -> notice.startsWith("PROXY=external (확인 전"));
        }

        @Test
        @DisplayName("모르는 값, 모르는 이름, 맞지 않는 조합은 문제다")
        void check_badCombinations_problems() {
            assertThat(problemsWith(Map.of("EDGE", "cloudflare")))
                    .anyMatch(p -> p.startsWith("EDGE는 recommended, external 또는 direct여야 합니다"));
            assertThat(problemsWith(Map.of("BACKUP", "direct"))).anyMatch(p -> p.startsWith("BACKUP는 recommended 또는"));
            assertThat(problemsWith(Map.of("EGDE", "external"))).anyMatch(p -> p.startsWith("알 수 없는 이름: EGDE"));
            assertThat(problemsWith(Map.of("PROXY", "external"))).anyMatch(p -> p.contains("EDGE=external일 때만"));
            assertThat(problemsWith(Map.of("EDGE", "external"))).anyMatch(p -> p.contains("EDGE_CLIENT_IP_HEADER"));
            assertThat(problemsWith(Map.of("EDGE_CLIENT_IP_HEADER", "X-Real-IP"))).anyMatch(
                    p -> p.startsWith("EDGE=recommended인데"));
            assertThat(problemsWith(Map.of("DB_DUMP", "dba"))).anyMatch(p -> p.contains("DB_MODE=container에서는"));
            assertThat(problemsWith(Map.of("SERVER_SIZE", "standard"))).anyMatch(
                    p -> p.startsWith("알 수 없는 이름: SERVER_SIZE") && p.contains("deploy/servers/<별칭>.conf의 SIZE"));
            assertThat(problemsWith(Map.of("MODULES", "membre"))).anyMatch(p -> p.contains("알 수 없는 모듈"));
            assertThat(problemsWith(Map.of("MODULES", "member commerce"))).noneMatch(p -> p.contains("알 수 없는 모듈"));
            assertThat(problemsWith(Map.of("MEDIA_DOMAIN", "church.example.org"))).anyMatch(
                    p -> p.contains("다른 호스트"));
            assertThat(problemsWith(Map.of("SITE", "other"))).anyMatch(p -> p.contains("kasl.site.code"));
        }

        private List<String> problemsWith(Map<String, String> changes) {
            Map<String, String> values = createValues();
            values.putAll(changes);
            return check(values).problems();
        }

        @Test
        @DisplayName("파일을 읽어 문제가 있으면 1로 끝나고 줄마다 알린다")
        void check_fileWithProblem_exitOne(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);
            Path conf = root.resolve("deploy/site.conf");
            Files.writeString(conf, Files.readString(conf)
                    .replace("\nPROXY=recommended\n", "\nPROXY=external\n") + "이름 없는 줄\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = InfraCommand.check(root, new PrintStream(out, true, StandardCharsets.UTF_8));

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("[문제] PROXY=external은 EDGE=external일 때만",
                    "번째 줄을 읽을 수 없습니다", "문제 2건");
        }

        @Test
        @DisplayName("MODULES가 백엔드 의존성과 다르면(빠뜨림, 남음) 실패하고, 차례만 다르면 통과한다")
        void check_modulesDiffer_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, YAML, "board member");
            createSiteConf(root);

            // When, Then: 빠뜨림
            setValue(root, "MODULES", "board");
            assertThat(run(root)).startsWith("1\n")
                    .contains("[문제] MODULES(board)가 백엔드 의존성의 선택 모듈(board member)과 다릅니다", "MODULES=board member로 수정하세요");
            // 남음
            setValue(root, "MODULES", "board member ai");
            assertThat(run(root)).startsWith("1\n");
            // 차례
            setValue(root, "MODULES", "member  board");
            assertThat(run(root)).startsWith("0\n");
            // 모듈을 뺀 백엔드
            Files.writeString(root.resolve(InfraCommand.MODULES_FILE), "\n");
            assertThat(run(root)).startsWith("1\n")
                    .contains("백엔드 의존성의 선택 모듈((없음))");
        }

        @Test
        @DisplayName("SITE_DOMAIN·MEDIA_DOMAIN이 application.yaml의 두 base-url 호스트와 다르면 실패한다")
        void check_domainsDifferFromApplicationYaml_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            createSiteConf(root);

            // When, Then: 사이트 도메인
            setValue(root, "SITE_DOMAIN", "www.church.example.org");
            assertThat(run(root)).startsWith("1\n")
                    .contains("[문제] SITE_DOMAIN(www.church.example.org)이 application.yaml의 kasl.site.base-url 호스트"
                            + "(church.example.org)와 다릅니다");
            setValue(root, "SITE_DOMAIN", "church.example.org");
            // 미디어 도메인
            setValue(root, "MEDIA_DOMAIN", "img.church.example.org");
            assertThat(run(root)).startsWith("1\n")
                    .contains("MEDIA_DOMAIN(img.church.example.org)이 application.yaml의 kasl.media.base-url 호스트");
            setValue(root, "MEDIA_DOMAIN", "media.church.example.org");
            assertThat(run(root)).startsWith("0\n");
        }

        @Test
        @DisplayName("앞단 업로드 한도가 앱의 요청 한도(코어 기본값 27MB 또는 application.yaml의 값)보다 작으면 실패한다")
        void check_uploadBelowApp_fails(@TempDir Path dir) throws IOException {
            // Given: 앱은 코어 기본값(27MB = 27MiB)
            Path root = createSite(dir);
            createSiteConf(root);

            // When, Then
            setValue(root, "UPLOAD_MAX_MIB", "26");
            assertThat(run(root)).startsWith("1\n")
                    .contains(
                            "[문제] UPLOAD_MAX_MIB(26MiB, 27262976바이트)가 앱의 요청 한도(spring.servlet.multipart.max-request-size=27MB",
                            "UPLOAD_MAX_MIB=27 이상");
            // 적지 않으면 기본 27이다
            setValue(root, "UPLOAD_MAX_MIB", "");
            assertThat(run(root)).startsWith("0\n");

            // 사이트가 앱의 한도를 올렸다
            Files.writeString(root.resolve("backend/src/main/resources/application.yaml"), YAML
                    + "spring:\n  servlet:\n    multipart:\n      max-request-size: \"50MB\"\n");
            assertThat(run(root)).startsWith("1\n")
                    .contains("UPLOAD_MAX_MIB=50 이상");
            setValue(root, "UPLOAD_MAX_MIB", "50");
            assertThat(run(root)).startsWith("0\n");
            // 앞단이 더 큰 것은 괜찮다
            setValue(root, "UPLOAD_MAX_MIB", "60");
            assertThat(run(root)).startsWith("0\n");
        }

        @Test
        @DisplayName("UPLOAD_MAX_MIB는 1~100의 정수만 받고, 앱의 한도를 읽지 못하면 문제다")
        void check_uploadBadValues_problems() {
            for (String value : List.of("abc", "0", "101", "027", "27MiB", "-1", " 27")) {
                assertThat(uploadProblems(value, "27MB")).as(value)
                        .anyMatch(p -> p.startsWith("UPLOAD_MAX_MIB는 1~100 사이의 정수"));
            }
            assertThat(uploadProblems("100", "100MB")).isEmpty();
            assertThat(uploadProblems("27", "-1")).anyMatch(p -> p.startsWith("앱의 요청 한도를 리버스 프록시 한도와 비교할 수 없습니다"));
            assertThat(uploadProblems("27", "27mb")).anyMatch(p -> p.startsWith("앱의 요청 한도를 리버스 프록시 한도와 비교할 수 없습니다"));
            // 스프링의 MB는 1024의 제곱이다: 27MiB = 27MB, 28311552바이트
            assertThat(uploadProblems("27", "28311552")).isEmpty();
            assertThat(uploadProblems("27", "28311553B")).anyMatch(p -> p.startsWith("UPLOAD_MAX_MIB(27MiB"));
        }

        private List<String> uploadProblems(String uploadMaxMib, String appMaxRequestSize) {
            Map<String, String> values = createValues();
            values.put("UPLOAD_MAX_MIB", uploadMaxMib);
            return SiteConf.check(values, "church", null, appMaxRequestSize)
                    .problems();
        }

        @Test
        @DisplayName("자체 프록시(PROXY=external)면 앞단 한도를 비교하지 않고 자체 장비에 둘 한도를 알린다. 자체 외부 진입 장비에도 알린다")
        void check_uploadExternal_notices() {
            // Given
            Map<String, String> values = createValues();
            values.put("EDGE", "external");
            values.put("EDGE_CLIENT_IP_HEADER", "X-Real-IP");
            values.put("UPLOAD_MAX_MIB", "30");

            // When
            SiteConf.Result edge = SiteConf.check(values, "church", null, "27MB");
            values.put("PROXY", "external");
            values.put("UPLOAD_MAX_MIB", "1");
            SiteConf.Result proxy = SiteConf.check(values, "church", null, "27MB");

            // Then
            assertThat(edge.problems()).isEmpty();
            assertThat(edge.notices()).anyMatch(n -> n.contains("EDGE=external): 그 장비도") && n.contains("30MiB"));
            assertThat(proxy.problems()).isEmpty();
            assertThat(proxy.notices()).anyMatch(n -> n.contains("PROXY=external)") && n.contains("28311552바이트"));
        }
    }
}
