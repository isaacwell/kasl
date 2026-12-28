package dev.isaacwell.kasl.ops.internal;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsRunner;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;

/**
 * {@code list-commands}: 쓸 수 있는 서버 명령을 보여 준다.
 */
public class ListCommandsOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "list-commands";

    private final ObjectProvider<OpsRunner> runner;

    /**
     * @param runner
     *            명령 목록을 가진 실행기. 실행기가 이 명령을 포함하므로 늦게 찾는다
     */
    public ListCommandsOpsCommand(ObjectProvider<OpsRunner> runner) {
        this.runner = runner;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.list-commands.description";
    }

    @Override
    public boolean mutating() {
        return false;
    }

    @Override
    public int run(OpsInvocation invocation) {
        runner.getObject()
                .printCommands(invocation.out(), Locale.KOREAN);
        return OpsExitCode.OK;
    }
}
