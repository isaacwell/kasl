package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminLink;
import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * {@code issue-reset-link --username=<아이디> --reason=<사유>}: 재설정 링크를 발급한다
 * ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * 첫 관리자의 설정 링크와, 유일한 최고관리자가 패스키를 모두 잃었을 때의 비상 복구에 쓴다. 발급하는 즉시 그 계정의 기존 패스키와 세션이 무효가 된다. 링크는 <b>표준 출력에만</b> 쓴다(로거로 내보내지
 * 않는다). DB에는 토큰의 해시만 남는다. 상태를 바꾸는 명령이라 사유가 필수이고 실행이 감사 로그에 {@code channel = SYSTEM}으로 남는다.
 */
public class IssueResetLinkOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "issue-reset-link";

    private static final String USERNAME = "username";

    private final AdminAccounts accounts;

    /**
     * @param accounts
     *            계정 관리
     */
    public IssueResetLinkOpsCommand(AdminAccounts accounts) {
        this.accounts = accounts;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.issue-reset-link.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public List<OpsOption> options() {
        return List.of(OpsOption.required(USERNAME, "kasl.ops.issue-reset-link.option.username"));
    }

    @Override
    public int run(OpsInvocation invocation) {
        String username = String.valueOf(invocation.option(USERNAME))
                .strip();
        String reason = invocation.reason();
        Optional<AdminAccount> account = accounts.findByUsername(username);
        if (account.isEmpty() && accounts.list()
                .isEmpty()) {
            invocation.println("kasl.ops.issue-reset-link.no-accounts");
            return OpsExitCode.FAILED;
        }
        if (account.isEmpty() || reason == null) {
            invocation.println("kasl.ops.issue-reset-link.unknown-account", username);
            return OpsExitCode.FAILED;
        }
        AdminLink link;
        try {
            link = accounts.issueResetLink(account.get()
                    .id(), reason);
        } catch (ApiException e) {
            invocation.println(e.messageKey(), e.messageArguments());
            return OpsExitCode.FAILED;
        }
        invocation.println("kasl.ops.issue-reset-link.issued", link.username(),
                KstTime.formatWithZone(link.expiresAt(), Locale.KOREAN));
        invocation.out()
                .println(link.url());
        invocation.println("kasl.ops.issue-reset-link.notice");
        return OpsExitCode.OK;
    }
}
