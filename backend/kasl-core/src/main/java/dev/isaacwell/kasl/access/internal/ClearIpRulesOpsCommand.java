package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;

/**
 * {@code clear-ip-rules --reason=<사유>}: IP 규칙을 모두 비운다 ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * 규칙이 꼬여 {@code allow-ip}로도 풀 수 없을 때만 쓴다(예: 관리자의 IP를 막는 차단 규칙). 전용 허용·예외 허용·차단을 모두 지우고 "관리자 접속은 국내 IP만" 설정은 그대로 둔다. 상태를
 * 바꾸는 명령이라 사유가 필수이고 실행이 감사 로그에 {@code channel = SYSTEM}으로 남는다.
 */
public class ClearIpRulesOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "clear-ip-rules";

    private final IpAccess ipAccess;

    /**
     * @param ipAccess
     *            IP 접근 제어
     */
    public ClearIpRulesOpsCommand(IpAccess ipAccess) {
        this.ipAccess = ipAccess;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.clear-ip-rules.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public int run(OpsInvocation invocation) {
        int removed = ipAccess.clearAll(String.valueOf(invocation.reason()));
        invocation.println("kasl.ops.clear-ip-rules.done", removed);
        return OpsExitCode.OK;
    }
}
