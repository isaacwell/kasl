package dev.isaacwell.kasl.devtools;

import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandProvider;
import dev.isaacwell.kasl.devtools.release.ImageCommand;
import dev.isaacwell.kasl.devtools.release.ReleaseCommand;
import dev.isaacwell.kasl.devtools.release.SbomCommand;
import dev.isaacwell.kasl.devtools.release.SiteScan;
import dev.isaacwell.kasl.devtools.site.SiteCommands;

/**
 * 프레임워크의 명령 제공자: 사이트 개발 명령(site)과 릴리스·이미지·정적 분석(release). 권장 인프라를 쓰든 쓰지 않든 모든 사이트가 받는다. 등록은
 * {@code META-INF/services/dev.isaacwell.kasl.devtools.core.CommandProvider}. 이 목록의 차례가 {@code --list}의 차례이고
 * {@code help}의 구역 안 차례다.
 */
public final class FrameworkCommands implements CommandProvider {

    @Override
    public List<Command> commands() {
        List<Command> commands = new ArrayList<>(SiteCommands.buildAndRun());
        commands.addAll(ImageCommand.commands());
        commands.addAll(SiteScan.commands());
        commands.add(SiteCheckAll.command());
        commands.addAll(SiteCommands.management());
        commands.addAll(ReleaseCommand.commands());
        commands.addAll(SbomCommand.commands());
        return List.copyOf(commands);
    }

    @Override
    public int order() {
        return 0;
    }
}
