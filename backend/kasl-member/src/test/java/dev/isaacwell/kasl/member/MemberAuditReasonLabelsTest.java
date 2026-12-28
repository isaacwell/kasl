package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.PasskeyVerificationException;
import dev.isaacwell.kasl.member.internal.MemberStatus;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 회원 로그인 실패의 사유 코드가 감사 로그 화면에 코드 그대로("사유: bad-current-password") 보이지 않게, 모든 코드에 이름
 * ({@code kasl.audit.value.member.reason.<코드>})이 있는지 본다. 코드는 소스에서, 변수로 넘기는 패스키 검증의 코드는 코어의
 * {@link PasskeyVerificationException.Reason}에서 찾으므로 새 코드를 더하면 이름도 더해야 한다.
 */
class MemberAuditReasonLabelsTest {

    /**
     * {@code recordFailure(…, "코드")}, {@code recordLoginFailure(…, "코드")}, {@code failure(…, "코드")}, 재설정 다시 안내의
     * {@code detail("reason", "코드")}에서 코드를 찾는다.
     */
    private static final Pattern LITERAL = Pattern.compile(
            "(?:recordFailure|recordLoginFailure|failure|failed)\\([^,\"]+,\\s*\"([a-z-]+)\"\\)|detail\\(\"reason\",\\s*\"([a-z-]+)\"\\)");

    /** 회원 모듈이 스스로 정한 패스키 로그인 실패의 코드. 기록할 때 앞에 {@code passkey-}를 붙인다. */
    private static final Pattern PASSKEY_LITERAL = Pattern.compile("\\bfailed\\([^,\"]+,\\s*\"([a-z-]+)\"\\)");

    @Test
    @DisplayName("회원 로그인 실패의 사유 코드에는 모두 감사 로그의 이름이 있다")
    void loginFailureReasons_allHaveLabels() throws IOException {
        // Given
        TreeSet<String> codes = new TreeSet<>();
        for (String name : List.of("MemberAccounts.java", "MemberSocials.java", "MemberTwoSteps.java")) {
            String source = Files.readString(Path.of("src/main/java/dev/isaacwell/kasl/member/internal", name));
            Matcher matcher = LITERAL.matcher(source);
            while (matcher.find()) {
                codes.add(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
            }
        }
        for (MemberStatus status : MemberStatus.values()) {
            if (status != MemberStatus.ACTIVE) {
                codes.add("status-" + status.name()
                        .toLowerCase(Locale.ROOT));
            }
        }
        for (PasskeyVerificationException.Reason reason : PasskeyVerificationException.Reason.values()) {
            codes.add("passkey-" + reason.code());
        }
        String passkeys = Files.readString(Path.of("src/main/java/dev/isaacwell/kasl/member/internal",
                "MemberPasskeys.java"));
        Matcher own = PASSKEY_LITERAL.matcher(passkeys);
        while (own.find()) {
            codes.add("passkey-" + own.group(1));
        }
        Matcher direct = LITERAL.matcher(passkeys);
        while (direct.find()) {
            String code = direct.group(1);
            if (code != null && (code.startsWith("passkey-") || code.startsWith("two-step-"))) {
                codes.add(code);
            }
        }
        Properties messages = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/messages/kasl-member.properties")) {
            assertThat(in).isNotNull();
            messages.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }

        // When
        List<String> missing = new ArrayList<>();
        for (String code : codes) {
            // 코어가 이미 이름을 둔 공통 코드(없는 계정 등)는 코어의 이름을 쓴다
            if (!messages.containsKey("kasl.audit.value.member.reason." + code) && !code.equals("unknown-account")) {
                missing.add(code);
            }
        }

        // Then
        assertThat(codes).contains("bad-current-password", "self-check-limit", "status-suspended",
                "social-not-linked", "passkey-sign-count", "passkey-no-challenge", "passkey-unknown-key", "two-step",
                "two-step-bad-code", "two-step-expired", "two-step-other-member");
        assertThat(missing).isEmpty();
    }
}
