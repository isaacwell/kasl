package dev.isaacwell.kasl.devtools.site.sync;

import java.io.IOException;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.SiteCiSetting;
import dev.isaacwell.kasl.newsite.SiteCi;
import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.newsite.SiteTemplate;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code upgrade}의 앞 단계 — KASL이 관리하는 파일과 KASL이 관리하는 npm 버전을 {@code kaslVersion}의 원본으로 맞춘다.
 *
 * <pre>
 *   ./kasl upgrade            # 덮어쓴다. 합칠 일이 없다(KASL이 관리하는 파일은 사이트가 고치지 않는다)
 *   ./kasl upgrade --check    # 비교하기만 한다. 같으면 0, 다르면 1과 "./kasl upgrade" 안내 (Gradle 작업 checkKaslManagedFiles가 부른다)
 * </pre>
 *
 * KASL이 관리하는 파일: 개발용 명령의 실행 스크립트({@code kasl}, {@code kasl.cmd}), {@code gradle.properties}의 {@code kaslCi}가 고른 CI
 * 워크플로({@link SiteCi}. 고르지 않은 CI의 KASL 파일은 첫 줄에 표시가 있을 때만 지운다. {@code kaslCi}가 없거나 모르는 값이면 사용법 오류 2로 멈춘다),
 * {@code renovate.json}, {@code .claude/skills/}의 KASL 스킬, {@code .claude/kasl/KASL.md}, KASL 문서의 사본
 * {@code .claude/kasl/docs/}(레시피와 사이트 안내. 원본에 없는 파일은 지운다), Gradle wrapper 4개,
 * {@code gradle/gradle-daemon-jvm.properties}(Gradle 데몬 JVM), {@code frontend/src/kasl-env.d.ts}. 원본과 목록은
 * {@code kasl-new-site}의 템플릿 원본과 {@code ManagedFiles}다(새 사이트 생성기와 같은 원본). npm 버전은 {@link ManagedNpmVersions}.
 *
 * <p>
 * 버전은 이 도구의 버전이다. 사이트의 {@code kaslVersion}과 다르면 멈춘다(실행 스크립트 {@code kasl}은 {@code kaslVersion}의 도구를 설치해 부르므로 보통은 같다).
 */
public final class SyncCommand implements CommandAction {

    static final String HINT = "KASL이 관리하는 파일을 맞추려면 ./kasl upgrade를 실행하세요";

    static final String USAGE = UpgradeCommand.USAGE;

    @Override
    public int run(Context context, List<String> args) throws IOException {
        boolean check = false;
        for (String arg : args) {
            if (arg.equals("--check")) {
                check = true;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        String version = KaslVersion.requireSite(context.root());
        SiteCi ci = SiteCiSetting.require(context.root());
        SiteSync.Plan plan = SiteSync.plan(context.root(), version, SiteTemplate.bundled(), ci);
        if (plan.clean()) {
            context.out()
                    .println("KASL이 관리하는 파일과 KASL 관리 npm 버전이 KASL " + version + "의 원본과 같습니다");
            return Exit.OK;
        }
        if (check) {
            context.err()
                    .println("KASL이 관리하는 파일이 KASL " + version + "의 원본과 다릅니다:");
            for (SiteFile file : plan.files()) {
                context.err()
                        .println("  " + file.path());
            }
            for (String change : plan.npmChanges()) {
                context.err()
                        .println("  " + SiteSync.PACKAGE_JSON + " " + change);
            }
            for (String path : plan.removed()) {
                context.err()
                        .println("  " + path + " (이 버전의 원본에 없는 파일)");
            }
            for (String path : plan.otherCi()) {
                context.err()
                        .println("  " + path + " (" + SiteCi.PROPERTY + "=" + ci.value() + "과 맞지 않는 KASL CI 파일)");
            }
            context.err()
                    .println(HINT);
            return Exit.FAIL;
        }
        SiteSync.apply(context.root(), plan);
        for (SiteFile file : plan.files()) {
            context.out()
                    .println("KASL이 관리하는 파일을 덮어썼습니다: " + file.path());
        }
        for (String path : plan.removed()) {
            context.out()
                    .println("이 버전의 원본에 없는 KASL 문서의 사본을 삭제했습니다: " + path);
        }
        for (String path : plan.otherCi()) {
            context.out()
                    .println(SiteCi.PROPERTY + "=" + ci.value() + "과 맞지 않는 KASL CI 파일을 삭제했습니다: " + path);
        }
        for (String change : plan.npmChanges()) {
            context.out()
                    .println("KASL 관리 npm 버전을 맞췄습니다: " + SiteSync.PACKAGE_JSON + " " + change);
        }
        if (!plan.npmChanges()
                .isEmpty()) {
            context.out()
                    .println(
                            GuideText.fold("./kasl update dependency-locks frontend로 잠금 파일(package-lock.json)을 갱신하세요"));
        }
        return Exit.OK;
    }
}
