package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * {@code allow-ip --ip=<주소나 대역> --until=<만료> --reason=<사유>}: 막힌 관리자의 IP를 임시로 허용한다
 * ({@code docs/manual/operator/05-server-commands.md}).
 *
 * <p>
 * 그 IP가 실제로 관리자 영역에 들어올 수 있게 예외 허용 목록에 넣고, 전용 허용 목록이 있으면 거기에도 같은 만료일로 넣는다. 다른 규칙은 그대로 둔다. 그 IP를 막는 차단 규칙이 있으면 풀지 않고 알려
 * 준다. 상태를 바꾸는 명령이라 사유가 필수이고 실행이 감사 로그에 {@code channel = SYSTEM}으로 남는다.
 */
public class AllowIpOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "allow-ip";

    private static final String IP = "ip";

    private static final String UNTIL = "until";

    private final IpAccess ipAccess;

    private final Clock clock;

    /**
     * @param ipAccess
     *            IP 접근 제어
     * @param clock
     *            현재 시각의 출처
     */
    public AllowIpOpsCommand(IpAccess ipAccess, Clock clock) {
        this.ipAccess = ipAccess;
        this.clock = clock;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.allow-ip.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public List<OpsOption> options() {
        return List.of(OpsOption.required(IP, "kasl.ops.allow-ip.option.ip"),
                OpsOption.required(UNTIL, "kasl.ops.allow-ip.option.until"));
    }

    @Override
    public int run(OpsInvocation invocation) {
        String ip = String.valueOf(invocation.option(IP))
                .strip();
        String untilText = String.valueOf(invocation.option(UNTIL))
                .strip();
        Instant until;
        try {
            until = parseUntil(untilText);
        } catch (DateTimeParseException e) {
            invocation.println("kasl.ops.allow-ip.bad-until", untilText);
            return OpsExitCode.USAGE;
        }
        ServerAllowance allowance;
        try {
            allowance = ipAccess.allowFromServer(ip, until, String.valueOf(invocation.reason()));
        } catch (ApiException e) {
            for (FieldMessage field : e.fieldMessages()) {
                invocation.out()
                        .println("--" + optionOf(field.field()) + ": "
                                + invocation.message(field.messageKey(), field.arguments()
                                        .toArray()));
            }
            if (e.fieldMessages()
                    .isEmpty()) {
                invocation.println(e.messageKey(), e.messageArguments());
            }
            return OpsExitCode.USAGE;
        }
        Instant now = clock.instant();
        for (IpAccessRule rule : allowance.added()) {
            invocation.println("kasl.ops.allow-ip.added", ListIpRulesOpsCommand.describe(invocation, rule, now));
        }
        for (IpAccessRule rule : allowance.kept()) {
            invocation.println("kasl.ops.allow-ip.kept", ListIpRulesOpsCommand.describe(invocation, rule, now));
        }
        if (!allowance.blocking()
                .isEmpty()) {
            invocation.println("kasl.ops.allow-ip.blocked-notice");
            for (IpAccessRule rule : allowance.blocking()) {
                invocation.out()
                        .println(ListIpRulesOpsCommand.describe(invocation, rule, now));
            }
        }
        return OpsExitCode.OK;
    }

    /** 만료: 시각({@code 2026-12-05T18:00:00+09:00})이나 날짜({@code 2026-12-05}, 한국 시간으로 그날이 끝날 때). */
    static Instant parseUntil(String text) {
        if (text.length() == "2026-12-05".length()) {
            return KstTime.startOfDay(LocalDate.parse(text)
                    .plusDays(1));
        }
        return OffsetDateTime.parse(text)
                .toInstant();
    }

    private static String optionOf(String field) {
        return switch (field) {
            case "range" -> IP;
            case "expiresAt" -> UNTIL;
            default -> field;
        };
    }
}
