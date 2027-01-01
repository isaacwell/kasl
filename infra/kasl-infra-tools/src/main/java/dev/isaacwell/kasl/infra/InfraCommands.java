package dev.isaacwell.kasl.infra;

import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandProvider;
import dev.isaacwell.kasl.infra.deploy.DeployCommand;
import dev.isaacwell.kasl.infra.secretspush.SecretsPushCommand;
import dev.isaacwell.kasl.infra.servers.AddServerCommand;
import dev.isaacwell.kasl.infra.servers.PrepareServerCommand;
import dev.isaacwell.kasl.infra.servertools.ServerToolsCommand;
import dev.isaacwell.kasl.infra.site.InfraCommand;

/**
 * 권장 인프라의 운영자 PC 명령(배포, 사이트 설정, 비밀 값 넣기, 서버 도구 올리기). 사이트가 {@code kaslInfra=recommended}일 때만 설치되고, kasl-devtools의 진입점이
 * {@code ServiceLoader}로 찾는다({@code META-INF/services/dev.isaacwell.kasl.devtools.core.CommandProvider}). 경로는 모두
 * {@code ops …}다({@code ./kasl ops deploy} 등). 새 명령은 여기에 한 줄 더한다(명령 이름 순).
 */
public final class InfraCommands implements CommandProvider {

    @Override
    public List<Command> commands() {
        List<Command> commands = new ArrayList<>();
        commands.add(new PrepareServerCommand());
        commands.add(new AddServerCommand());
        commands.add(new DeployCommand());
        commands.addAll(InfraCommand.commands());
        commands.add(new SecretsPushCommand());
        commands.add(new ServerToolsCommand());
        return List.copyOf(commands);
    }

    @Override
    public int order() {
        return 100;
    }
}
