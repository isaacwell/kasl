package dev.isaacwell.kasl.repotools;

import java.util.ArrayList;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.repotools.repobuild.RepoBuild;
import dev.isaacwell.kasl.repotools.checkall.CheckAllCommand;
import dev.isaacwell.kasl.repotools.checkdeploy.CheckDeployCommand;
import dev.isaacwell.kasl.repotools.checkexpected.CheckExpectedCommand;
import dev.isaacwell.kasl.repotools.checkmigrations.CheckMigrationsCommand;
import dev.isaacwell.kasl.repotools.checkos.CheckOsCommand;
import dev.isaacwell.kasl.repotools.checklaws.CheckLawsCommand;
import dev.isaacwell.kasl.repotools.checkpins.CheckPinsCommand;
import dev.isaacwell.kasl.repotools.checkpublicapi.CheckPublicApiCommand;
import dev.isaacwell.kasl.repotools.checkpublicapi.UpdatePublicApiCommand;
import dev.isaacwell.kasl.repotools.checkcode.CheckCodeCommand;
import dev.isaacwell.kasl.repotools.checkleaks.CheckLeaksCommand;
import dev.isaacwell.kasl.repotools.checkschemasquash.CheckSchemaSquashCommand;
import dev.isaacwell.kasl.repotools.checktemplate.CheckTemplateCommand;
import dev.isaacwell.kasl.repotools.checkupgrade.CheckUpgradeCommand;
import dev.isaacwell.kasl.repotools.demo.DemoCommands;
import dev.isaacwell.kasl.repotools.dependencylocks.DependencyLocksCommand;
import dev.isaacwell.kasl.repotools.doctor.DoctorCommand;
import dev.isaacwell.kasl.repotools.e2econtainer.E2eContainerCommand;
import dev.isaacwell.kasl.repotools.e2ereal.E2eRealCommand;
import dev.isaacwell.kasl.repotools.manual.ManualPdfCommand;
import dev.isaacwell.kasl.repotools.newsite.BuildPackagesCommand;
import dev.isaacwell.kasl.repotools.newsite.NewSiteCommand;
import dev.isaacwell.kasl.repotools.releasefreeze.ReleaseFreezeCommand;
import dev.isaacwell.kasl.repotools.npmplan.NpmPlanCommand;
import dev.isaacwell.kasl.repotools.packageservertools.PackageServerToolsCommand;
import dev.isaacwell.kasl.repotools.passwordlist.PasswordListCommand;
import dev.isaacwell.kasl.repotools.publictree.BuildPublicTreeCommand;
import dev.isaacwell.kasl.repotools.styleguide.StyleguideCommand;

/**
 * KASL 저장소에서만 쓰는 명령(작업 트리 종류 KASL). 경로는 {@code ./kasl-repo <동사> …}다. 새 명령은 여기에 한 줄 더한다(구역과 경로 순). 목록의 내용은
 * {@code RepoCommandsTest}의 스냅숏이 고정한다.
 */
public final class RepoCommands {

    private RepoCommands() {
    }

    public static List<Command> all() {
        CheckAllCommand checkAll = new CheckAllCommand();
        List<Command> commands = new ArrayList<>();
        // 빌드와 테스트
        commands.addAll(RepoBuild.commands());
        commands.addAll(E2eContainerCommand.commands());
        commands.addAll(E2eRealCommand.commands());
        commands.addAll(DependencyLocksCommand.updateCommands());
        commands.add(new UpdatePublicApiCommand());
        commands.add(new CheckTemplateCommand());
        commands.add(new CheckUpgradeCommand());
        // 실행
        commands.addAll(DemoCommands.commands());
        commands.add(new StyleguideCommand());
        commands.add(new RepoPullImagesCommand());
        // 검사
        commands.add(checkAll);
        commands.add(new CheckOsCommand());
        commands.add(new CheckLeaksCommand());
        commands.add(new CheckCodeCommand());
        commands.add(new CheckDeployCommand());
        commands.add(new CheckMigrationsCommand());
        commands.add(new CheckPublicApiCommand());
        commands.addAll(DependencyLocksCommand.checkCommands());
        commands.add(new CheckPinsCommand());
        commands.add(new CheckLawsCommand());
        commands.add(new CheckSchemaSquashCommand());
        commands.add(new CheckExpectedCommand());
        // 저장소 관리(check manual operator는 ManualPdfCommand가 함께 등록한다)
        commands.add(new DoctorCommand());
        commands.add(new BuildPackagesCommand());
        commands.add(new BuildPublicTreeCommand());
        commands.add(new NewSiteCommand());
        commands.add(new ReleaseFreezeCommand());
        commands.add(new NpmPlanCommand());
        commands.addAll(ManualPdfCommand.commands());
        commands.add(new PackageServerToolsCommand());
        commands.add(new PasswordListCommand());
        return List.copyOf(commands);
    }
}
