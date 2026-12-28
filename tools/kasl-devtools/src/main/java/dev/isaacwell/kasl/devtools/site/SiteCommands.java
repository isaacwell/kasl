package dev.isaacwell.kasl.devtools.site;

import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.site.conditions.ConditionsCommand;
import dev.isaacwell.kasl.devtools.site.dependencylocks.UpdateDependencyLocksCommand;
import dev.isaacwell.kasl.devtools.site.devrun.DevRunCommands;
import dev.isaacwell.kasl.devtools.site.e2ereal.E2eRealCommand;
import dev.isaacwell.kasl.devtools.site.init.InitCommand;
import dev.isaacwell.kasl.devtools.site.pullimages.PullImagesCommand;
import dev.isaacwell.kasl.devtools.site.samples.NewFeatureCommand;
import dev.isaacwell.kasl.devtools.site.samples.SamplesCommand;
import dev.isaacwell.kasl.devtools.site.sitebuild.SiteBuild;
import dev.isaacwell.kasl.devtools.site.swizzle.SwizzleCommand;
import dev.isaacwell.kasl.devtools.site.sync.SyncCommand;
import dev.isaacwell.kasl.devtools.site.sync.UpgradeCommand;
import dev.isaacwell.kasl.devtools.site.upgradecheck.UpgradeCheckCommand;

/**
 * 사이트 저장소의 개발자 명령(작업 트리 종류 SITE). 경로는 {@code ./kasl <동사> …}다. 새 명령은 여기에 한 줄 더한다(구역과 경로 순). 릴리스·이미지·CI 검사는
 * {@code FrameworkCommands}가 더한다.
 */
public final class SiteCommands {

    private SiteCommands() {
    }

    /** 빌드와 테스트, 실행 구역의 명령. */
    public static List<Command> buildAndRun() {
        List<Command> commands = new ArrayList<>(SiteBuild.commands());
        commands.addAll(E2eRealCommand.commands());
        commands.addAll(UpdateDependencyLocksCommand.commands());
        commands.addAll(DevRunCommands.commands());
        commands.add(new PullImagesCommand());
        return List.copyOf(commands);
    }

    /** 사이트 관리 구역의 명령. */
    public static List<Command> management() {
        SyncCommand sync = new SyncCommand();
        UpgradeCheckCommand check = new UpgradeCheckCommand();
        return List.of(new InitCommand(), new SwizzleCommand(), new ConditionsCommand(), new NewFeatureCommand(),
                new SamplesCommand(), new UpgradeCommand(sync, check));
    }

    /** 이 패키지의 명령 전부. */
    public static List<Command> all() {
        List<Command> commands = new ArrayList<>(buildAndRun());
        commands.addAll(management());
        return List.copyOf(commands);
    }
}
