package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 서버 명령 {@code list-ip-rules}, {@code allow-ip}, {@code clear-ip-rules}를 실제 인자로 실행해 확인한다. 규칙은 테스트 앱에서 만들고, 명령은 같은 DB에
 * 별도의 서버 명령 모드로 띄워 실행한다(그 앱의 시계는 실제 시각이라 만료일은 먼 미래로 준다).
 */
@KaslIntegrationTest(classes = TestApplication.class)
@ExtendWith(OutputCaptureExtension.class)
class IpRuleOpsCommandsTest {

    /** 서버 명령으로 띄우는 앱이 업로드 폴더와 내장 Tomcat 작업 폴더로 쓴다. 테스트가 끝나면 지워진다. */
    @TempDir
    static Path opsTempDir;

    private static final String LOCKED_OUT = "203.0.113.5";

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    private static int runCommand(String command, String... commandArgs) {
        List<String> args = new ArrayList<>();
        args.add("--kasl.ops=" + command);
        args.addAll(KaslPostgres.shared()
                .database().commandLineArgs(opsTempDir));
        args.addAll(List.of(commandArgs));
        return KaslApplication.ops(TestApplication.class, args.toArray(String[]::new));
    }

    private void createRule(IpRuleKind kind, String range, IpRuleScope scope) {
        ipAccess.addRule(new IpRuleDraft(kind, range, scope, null), "시험", null);
    }

    private static List<@Nullable String> channels(AccessAuditAction action) {
        return AccessTestSupport.db()
                .sql("SELECT channel FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action.code())
                .query(String.class)
                .list();
    }

    @Nested
    @DisplayName("allow-ip 명령 테스트")
    class AllowIpTest {

        @Test
        @DisplayName("사유 없이 실행하면 사용법 오류(2)로 끝난다")
        void run_withoutReason_returnsUsage() {
            // Given
            String ip = LOCKED_OUT;

            // When
            int exitCode = runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("사유 없이 실행하면 규칙을 넣지 않는다")
        void run_withoutReason_storesNothing() {
            // Given
            String ip = LOCKED_OUT;

            // When
            runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31");

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.ALLOW_EXCEPTION)).isEmpty();
        }

        @Test
        @DisplayName("그 IP를 예외 허용 목록에 넣는다")
        void run_validAddress_addsException() {
            // Given
            String ip = LOCKED_OUT;

            // When
            runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.ALLOW_EXCEPTION)).containsExactly(LOCKED_OUT);
        }

        @Test
        @DisplayName("성공하면 종료 코드 0이다")
        void run_validAddress_returnsOk() {
            // Given
            String ip = LOCKED_OUT;

            // When
            int exitCode = runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }

        @Test
        @DisplayName("전용 허용 목록이 없으면 전용 허용에는 넣지 않는다(넣으면 다른 관리자가 모두 막힌다)")
        void run_noAllowOnlyList_doesNotCreateAllowOnly() {
            // Given
            String ip = LOCKED_OUT;

            // When
            runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.ALLOW_ONLY)).isEmpty();
        }

        @Test
        @DisplayName("전용 허용 목록이 있으면 거기에도 넣고 기존 규칙은 그대로 둔다")
        void run_allowOnlyListExists_addsToAllowOnlyToo() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("allow-ip", "--ip=" + LOCKED_OUT, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.ALLOW_ONLY)).containsExactly("198.51.100.0/24",
                    LOCKED_OUT);
        }

        @Test
        @DisplayName("전용 허용에 넣은 규칙의 만료일은 예외 허용과 같다")
        void run_allowOnlyListExists_usesSameExpiry() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("allow-ip", "--ip=" + LOCKED_OUT, "--until=2099-12-31T18:00:00+09:00", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(AccessTestSupport.db()
                    .sql("SELECT to_char(expires_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI') "
                            + "FROM kasl.ip_access_rule WHERE cidr = :cidr ORDER BY kind")
                    .param("cidr", LOCKED_OUT)
                    .query(String.class)
                    .list()).containsExactly("2099-12-31T09:00", "2099-12-31T09:00");
        }

        @Test
        @DisplayName("날짜만 주면 한국 시간으로 그날이 끝날 때까지 허용한다")
        void run_dateOnlyUntil_expiresAtEndOfDayInKorea() {
            // Given
            String ip = LOCKED_OUT;

            // When
            runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(AccessTestSupport.db()
                    .sql("SELECT to_char(expires_at AT TIME ZONE 'UTC', 'YYYY-MM-DD\"T\"HH24:MI') "
                            + "FROM kasl.ip_access_rule WHERE cidr = :cidr")
                    .param("cidr", ip)
                    .query(String.class)
                    .list()).containsExactly("2099-12-31T15:00");
        }

        @Test
        @DisplayName("그 IP를 막는 차단 규칙이 있으면 풀지 않고 알려 준다")
        void run_blockedAddress_printsNotice(CapturedOutput output) {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("allow-ip", "--ip=" + LOCKED_OUT, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(output.getOut()).contains("이 IP를 차단하는 규칙이 있습니다", "203.0.113.0/24");
        }

        @Test
        @DisplayName("차단 규칙은 그대로 둔다")
        void run_blockedAddress_keepsBlock() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("allow-ip", "--ip=" + LOCKED_OUT, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)).containsExactly("203.0.113.0/24");
        }

        @Test
        @DisplayName("만료 값을 읽을 수 없으면 사용법 오류(2)로 끝나고 아무것도 넣지 않는다")
        void run_badUntil_returnsUsage() {
            // Given
            String until = "다음 주";

            // When
            int exitCode = runCommand("allow-ip", "--ip=" + LOCKED_OUT, "--until=" + until, "--reason=해외 출장 중 잠김");

            // Then
            assertThat(exitCode + " " + AccessTestSupport.ruleRanges(IpRuleKind.ALLOW_EXCEPTION)
                    .size()).isEqualTo(OpsExitCode.USAGE + " 0");
        }

        @Test
        @DisplayName("IP 표기가 틀리면 사용법 오류(2)로 끝난다")
        void run_badAddress_returnsUsage() {
            // Given
            String ip = "office-pc";

            // When
            int exitCode = runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("넣은 규칙은 감사 로그에 channel = SYSTEM으로 남는다")
        void run_validAddress_recordsAuditAsSystem() {
            // Given
            String ip = LOCKED_OUT;

            // When
            runCommand("allow-ip", "--ip=" + ip, "--until=2099-12-31", "--reason=해외 출장 중 잠김");

            // Then
            assertThat(channels(AccessAuditAction.RULE_ADD)).containsExactly("SYSTEM");
        }
    }

    @Nested
    @DisplayName("list-ip-rules 명령 테스트")
    class ListIpRulesTest {

        @Test
        @DisplayName("사유 없이 실행할 수 있다(읽기 전용)")
        void run_withoutReason_returnsOk() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE);

            // When
            int exitCode = runCommand("list-ip-rules");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }

        @Test
        @DisplayName("규칙의 종류, 대역, 적용 범위, 사유를 보여 준다")
        void run_withRules_printsRules(CapturedOutput output) {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE);

            // When
            runCommand("list-ip-rules");

            // Then
            assertThat(output.getOut()).contains("차단 203.0.113.0/24", "사이트 전체", "사유: 시험");
        }

        @Test
        @DisplayName("'관리자 접속은 국내 IP만' 설정과 실제 적용 여부를 보여 준다")
        void run_always_printsDomesticOnly(CapturedOutput output) {
            // Given: 설정은 켠 상태이고 서버 명령의 앱에는 국내 IP 목록이 없다
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.SITE);

            // When
            runCommand("list-ip-rules");

            // Then
            assertThat(output.getOut()).contains("관리자 접속은 국내 IP만: 사용 (적용되지 않음)");
        }
    }

    @Nested
    @DisplayName("clear-ip-rules 명령 테스트")
    class ClearIpRulesTest {

        @Test
        @DisplayName("사유 없이 실행하면 사용법 오류(2)로 끝나고 규칙을 지우지 않는다")
        void run_withoutReason_keepsRules() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN);

            // When
            int exitCode = runCommand("clear-ip-rules");

            // Then
            assertThat(exitCode + " " + AccessTestSupport.ruleRanges(IpRuleKind.BLOCK)
                    .size()).isEqualTo(OpsExitCode.USAGE + " 1");
        }

        @Test
        @DisplayName("모든 종류의 규칙을 지운다")
        void run_withReason_removesAllRules() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN);
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("clear-ip-rules", "--reason=규칙이 꼬여 관리자가 모두 막힘");

            // Then
            assertThat(AccessTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.ip_access_rule")
                    .query(Integer.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("비운 것은 사유와 함께 감사 로그에 channel = SYSTEM으로 남는다")
        void run_withReason_recordsAuditAsSystem() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("clear-ip-rules", "--reason=규칙이 꼬여 관리자가 모두 막힘");

            // Then
            assertThat(channels(AccessAuditAction.RULES_CLEAR)).containsExactly("SYSTEM");
        }

        @Test
        @DisplayName("'관리자 접속은 국내 IP만' 설정은 건드리지 않는다")
        void run_withReason_keepsDomesticOnly() {
            // Given
            createRule(IpRuleKind.BLOCK, "203.0.113.0/24", IpRuleScope.ADMIN);

            // When
            runCommand("clear-ip-rules", "--reason=규칙이 꼬여 관리자가 모두 막힘");

            // Then
            assertThat(AccessTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.setting WHERE key = 'kasl.access.admin-domestic-only'")
                    .query(Integer.class)
                    .single()).isZero();
        }
    }
}
