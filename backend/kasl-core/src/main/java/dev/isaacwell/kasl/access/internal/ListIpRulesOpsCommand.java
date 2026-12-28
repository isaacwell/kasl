package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * {@code list-ip-rules}: 지금의 IP 규칙과 "관리자 접속은 국내 IP만" 설정, 국내 IP 목록의 상태를 보여 준다
 * ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * 관리자가 모두 막혔을 때 무엇이 막고 있는지 서버에서 본다. 읽기만 하므로 사유가 필요 없다.
 */
public class ListIpRulesOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "list-ip-rules";

    private final IpAccess ipAccess;

    private final KrIpRanges krIpRanges;

    private final Clock clock;

    /**
     * @param ipAccess
     *            IP 접근 제어
     * @param krIpRanges
     *            국내 IP 목록
     * @param clock
     *            현재 시각의 출처
     */
    public ListIpRulesOpsCommand(IpAccess ipAccess, KrIpRanges krIpRanges, Clock clock) {
        this.ipAccess = ipAccess;
        this.krIpRanges = krIpRanges;
        this.clock = clock;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.list-ip-rules.description";
    }

    @Override
    public boolean mutating() {
        return false;
    }

    @Override
    public int run(OpsInvocation invocation) {
        Instant now = clock.instant();
        KrIpListStatus list = krIpRanges.status();
        invocation.println("kasl.ops.list-ip-rules.domestic-only",
                invocation.message(ipAccess.domesticOnly() ? "kasl.ops.ip-rules.on" : "kasl.ops.ip-rules.off"),
                invocation.message(ipAccess.domesticOnlyEnforced()
                        ? "kasl.ops.list-ip-rules.enforced"
                        : "kasl.ops.list-ip-rules.not-enforced"));
        if (list.available()) {
            invocation.println("kasl.ops.list-ip-rules.kr-list", list.ipv4Ranges(), list.ipv6Ranges());
        } else {
            invocation.println("kasl.ops.list-ip-rules.kr-list-unavailable", String.valueOf(list.problem()));
        }
        List<IpAccessRule> rules = ipAccess.allRules();
        if (rules.isEmpty()) {
            invocation.println("kasl.ops.list-ip-rules.empty");
            return OpsExitCode.OK;
        }
        for (IpAccessRule rule : rules) {
            invocation.out()
                    .println(describe(invocation, rule, now));
        }
        return OpsExitCode.OK;
    }

    /** 규칙 한 줄: {@code [id] 종류 대역 범위 만료 사유}. */
    static String describe(OpsInvocation invocation, IpAccessRule rule, Instant now) {
        Instant expiresAt = rule.expiresAt();
        String until = expiresAt == null
                ? invocation.message("kasl.ops.ip-rules.no-expiry")
                : invocation.message("kasl.ops.ip-rules.until", IpRuleExpiry.lastDayOrTime(expiresAt, Locale.KOREAN));
        String expired = rule.activeAt(now) ? "" : " " + invocation.message("kasl.ops.ip-rules.expired");
        return invocation.message("kasl.ops.ip-rules.line", Long.toString(rule.id()),
                invocation.message("kasl.ops.ip-rules.kind." + rule.kind()
                        .name()),
                rule.range(), invocation.message("kasl.ops.ip-rules.scope." + rule.scope()
                        .name()),
                until, rule.reason()) + expired;
    }
}
