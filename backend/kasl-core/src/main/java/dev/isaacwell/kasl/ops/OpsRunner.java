package dev.isaacwell.kasl.ops;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.CoreAuditAction;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.MessageSource;

/**
 * 서버 명령을 찾아 실행한다.
 *
 * <ul>
 * <li>모르는 명령이면 명령 목록을 보여 주고 {@link OpsExitCode#USAGE}로 끝낸다.
 * <li>상태를 바꾸는 명령은 {@code --reason}이 없으면 실행하지 않는다.
 * <li>상태를 바꾸는 명령은 실행하기 <b>전에</b> 감사 로그에 기록한다(별도 트랜잭션, {@code channel = SYSTEM}). 기록하지 못하면 실행하지 않는다. 기록 없는 실행을 만들지 않기
 * 위해서다. 끝나면 종료 코드를 한 번 더 기록한다.
 * <li>인자 이름에 점이 있으면({@code --spring.datasource.url=…}, {@code --kasl.ops=…}) Spring 설정으로 보고 명령 인자에서 뺀다. 그 밖에 명령이 정의하지
 * 않은 인자가 있으면 오타로 보고 거부한다. 값 없이 쓰는 인자({@code --dry-run})에 값을 붙인 것도 거부한다.
 * </ul>
 *
 * <p>
 * 누가 실행했는지는 앱이 알 수 없다. 실행 스크립트({@code kasl-cmd})가 실행한 사람·명령·사유를 서버 접속기록에 남긴다.
 */
@ModuleApi
public class OpsRunner {

    /** 사유 인자의 이름. */
    public static final String REASON_OPTION = "reason";

    /** 감사 로그에 남는 행위자 이름. */
    public static final String ACTOR_NAME = "kasl-cmd";

    private static final Logger log = LoggerFactory.getLogger(OpsRunner.class);

    private final Map<String, OpsCommand> commands;

    private final AuditLog auditLog;

    private final MessageSource messages;

    /**
     * @param commands
     *            등록된 명령
     * @param auditLog
     *            실행을 기록할 감사 로그
     * @param messages
     *            설명과 결과 문장의 출처
     */
    public OpsRunner(List<OpsCommand> commands, AuditLog auditLog, MessageSource messages) {
        Map<String, OpsCommand> byName = new TreeMap<>();
        for (OpsCommand command : commands) {
            if (byName.putIfAbsent(command.name(), command) != null) {
                throw new IllegalStateException("같은 이름의 서버 명령이 두 번 등록됐습니다: " + command.name());
            }
        }
        this.commands = byName;
        this.auditLog = auditLog;
        this.messages = messages;
    }

    /**
     * 등록된 명령(이름 순서).
     */
    public List<OpsCommand> commands() {
        return commands.values()
                .stream()
                .sorted(Comparator.comparing(OpsCommand::name))
                .toList();
    }

    /**
     * 명령 하나를 실행한다.
     *
     * @param commandName
     *            명령 이름({@code kasl.ops}의 값)
     * @param out
     *            결과를 쓸 곳(운영에서는 표준 출력)
     * @param args
     *            {@code main}이 받은 인자
     * @return 종료 코드
     */
    public int run(String commandName, PrintStream out, String... args) {
        Locale locale = Locale.KOREAN;
        OpsCommand command = commands.get(commandName);
        if (command == null) {
            out.println(text("kasl.ops.unknown-command", locale, commandName));
            printCommands(out, locale);
            return OpsExitCode.USAGE;
        }
        Map<String, List<String>> options = parse(args);
        List<String> reasons = options.remove(REASON_OPTION);
        String reason = reasons == null || reasons.isEmpty()
                ? null
                : reasons.get(0)
                        .strip();
        String usageError = checkUsage(command, options, reason, locale);
        if (usageError != null) {
            out.println(usageError);
            return OpsExitCode.USAGE;
        }
        OpsInvocation invocation = new OpsInvocation(command.name(), reason, options, out, messages, locale);
        if (!command.mutating()) {
            return execute(command, invocation, out, locale);
        }
        auditLog.recordInNewTransaction(entry(CoreAuditAction.OPS_COMMAND_START, command).detail("reason", reason)
                .detail("options", recordableOptions(command, options))
                .build());
        int exitCode = execute(command, invocation, out, locale);
        auditLog.recordInNewTransaction(entry(CoreAuditAction.OPS_COMMAND_FINISH, command).detail("exit_code", exitCode)
                .build());
        return exitCode;
    }

    /**
     * 명령 목록을 이름, 설명, 인자와 함께 쓴다.
     */
    public void printCommands(PrintStream out, Locale locale) {
        out.println(text("kasl.ops.commands-header", locale));
        for (OpsCommand command : commands()) {
            String mark = command.mutating() ? " " + text("kasl.ops.mutating-mark", locale) : "";
            out.println("  " + command.name() + mark + "  " + text(command.descriptionKey(), locale));
            for (OpsOption option : command.options()) {
                String form = option.flag() ? "--" + option.name() : "--" + option.name() + "=…";
                String required = option.required() ? " " + text("kasl.ops.required-mark", locale) : "";
                out.println("      " + form + required + "  " + text(option.descriptionKey(), locale));
            }
        }
    }

    private int execute(OpsCommand command, OpsInvocation invocation, PrintStream out, Locale locale) {
        try {
            return command.run(invocation);
        } catch (RuntimeException e) {
            // 예외 글에는 비밀 값을 넣지 않는 것이 규칙이지만, 터미널 출력은 종류만 보이고 자세한 것은 로그로 보낸다.
            log.error("서버 명령 실패: {}", command.name(), e);
            out.println(text("kasl.ops.failed", locale, command.name(), e.getClass()
                    .getSimpleName()));
            return OpsExitCode.FAILED;
        }
    }

    private @Nullable String checkUsage(OpsCommand command, Map<String, List<String>> options,
            @Nullable String reason, Locale locale) {
        if (command.mutating() && (reason == null || reason.isEmpty())) {
            return text("kasl.ops.reason-required", locale, command.name());
        }
        Map<String, OpsOption> defined = new LinkedHashMap<>();
        for (OpsOption option : command.options()) {
            defined.put(option.name(), option);
        }
        for (String name : options.keySet()) {
            if (!defined.containsKey(name)) {
                return text("kasl.ops.unknown-option", locale, command.name(), name);
            }
        }
        for (OpsOption option : command.options()) {
            List<String> values = options.get(option.name());
            if (option.required() && values == null) {
                return text("kasl.ops.missing-option", locale, command.name(), option.name());
            }
            if (option.flag() && values != null && !values.isEmpty()) {
                // 값 없는 인자는 한 가지 모양(--이름)만 받는다. --dry-run=false, --dry-run --dry-run=false처럼
                // 실행 스크립트와 앱이 다르게 읽을 수 있는 모양을 없앤다
                return text("kasl.ops.flag-with-value", locale, command.name(), option.name());
            }
            if (!option.flag() && values != null && values.isEmpty()) {
                return text("kasl.ops.missing-option-value", locale, command.name(), option.name());
            }
        }
        return null;
    }

    private static Map<String, List<String>> parse(String... args) {
        ApplicationArguments arguments = new DefaultApplicationArguments(args);
        Map<String, List<String>> options = new LinkedHashMap<>();
        for (String name : arguments.getOptionNames()) {
            if (name.contains(".")) {
                continue;
            }
            List<String> values = arguments.getOptionValues(name);
            options.put(name, values == null ? List.of() : new ArrayList<>(values));
        }
        return options;
    }

    private static Map<String, Object> recordableOptions(OpsCommand command, Map<String, List<String>> options) {
        Map<String, Object> recordable = new LinkedHashMap<>();
        for (OpsOption option : command.options()) {
            List<String> values = options.get(option.name());
            if (values == null) {
                continue;
            }
            recordable.put(option.name(), option.sensitive() ? "****" : values);
        }
        return recordable;
    }

    private AuditEntry.Builder entry(CoreAuditAction action, OpsCommand command) {
        return AuditEntry.builder(action)
                .actor(AuditActor.system(ACTOR_NAME))
                .channel(AuditChannel.SYSTEM)
                .target("ops-command", command.name(), commandLabel(command))
                .detail("command", command.name());
    }

    /**
     * 감사 로그의 대상 이름: 명령 설명의 첫 문장(관리자 언어). 감사 로그 화면이 명령 이름(예: {@code issue-reset-link}) 대신 하는 일을 보이게 한다. 설명이 없으면 명령 이름을
     * 쓴다.
     */
    private String commandLabel(OpsCommand command) {
        String description = messages.getMessage(command.descriptionKey(), null, null, KaslLocales.ADMIN_LOCALE);
        if (description == null || description.isBlank()) {
            return command.name();
        }
        int end = description.indexOf(". ");
        return end < 0 ? description.strip() : description.substring(0, end + 1);
    }

    private String text(String key, Locale locale, Object... args) {
        String text = messages.getMessage(key, args, key, locale);
        return text == null ? key : text;
    }
}
