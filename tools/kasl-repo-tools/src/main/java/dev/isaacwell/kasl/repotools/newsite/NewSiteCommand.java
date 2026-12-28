package dev.isaacwell.kasl.repotools.newsite;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.KaslNewSiteVersion;
import dev.isaacwell.kasl.newsite.NewSiteCli;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code new site}: KASL 저장소에서 새 사이트를 만든다. KASL 패키지가 Maven Central과 npm 레지스트리에 없어도 이 저장소에서 만든 패키지로
 * {@code kasl-new-site}의 생성기를 돌린다.
 *
 * <pre>
 *   ./kasl-repo new site &lt;폴더&gt; [--set 이름=값 …] [--answers &lt;파일&gt;] [--yes] [--kasl-repo &lt;폴더&gt;] [--npm-dir &lt;폴더&gt;] [--no-git] [--skip-build]
 * </pre>
 *
 * 인자와 종료 코드는 jar({@link NewSiteCli})와 같다. 다른 것은 다음과 같다.
 * <ul>
 * <li>{@code --kasl-repo}를 주지 않으면 이 저장소의 {@code build/repo}, {@code --npm-dir}를 주지 않으면 {@code build/npm}을 쓴다.
 * <li>질문을 마친 뒤 파일을 쓰기 전에 그 기본 폴더를 이 작업 트리에서 만든다({@link LocalPackages#prepare}). 준 폴더는 만들지 않는다.
 * <li>{@code --skip-build}면 만들지 않고, 기본 폴더가 없으면 질문 전에 멈춘다.
 * </ul>
 */
public final class NewSiteCommand implements Command {

    /** 패키지를 만들지 않는 옵션. */
    static final String SKIP_BUILD = "--skip-build";

    /** 기본 폴더를 만든다. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    interface Preparer {

        /**
         * 만든다.
         *
         * @return 종료 코드
         */
        int prepare(Context context, boolean gradle, boolean npm);
    }

    private final InputStream in;
    private final Preparer preparer;

    public NewSiteCommand() {
        this(System.in, (context, gradle, npm) -> LocalPackages.prepare(context.root(), context.out(), context.err(),
                gradle, npm));
    }

    NewSiteCommand(InputStream in, Preparer preparer) {
        this.in = in;
        this.preparer = preparer;
    }

    @Override
    public String name() {
        return "new site";
    }

    @Override
    public String summary() {
        return "새 사이트를 만듭니다(패키지 배포 전, 이 작업 트리의 KASL 패키지를 만들어 씁니다)";
    }

    @Override
    public String usage() {
        return "사용법: ./kasl-repo new site <폴더> [--set 이름=값 …] [--answers <파일>] [--yes] [--no-git] [--skip-build] …\n"
                + "       ./kasl-repo new site --answers-template <파일>   (모든 질문의 설명·값·기본값을 답변 파일 견본으로 씁니다)\n"
                + "  질문을 마친 뒤 파일을 쓰기 전에 이 작업 트리의 KASL 패키지를 만듭니다(./kasl-repo build packages와 같습니다. "
                + "build/repo는 --kasl-repo, build/npm은 --npm-dir를 주면 만들지 않습니다). 이 작업 트리를 빌드한 뒤라면 30초쯤, 처음 빌드하는 작업 트리는 몇 분 걸립니다.\n"
                + "  --skip-build   패키지를 만들지 않고 지금의 build/repo·build/npm을 씁니다(없으면 멈춥니다)\n"
                + "  Windows에서는 명령줄이 ANSI 코드 페이지로 전달되어 그 밖의 글자가 ?로 바뀝니다. 그런 글자가 든 값은 --answers 파일(UTF-8)로 주세요";
    }

    @Override
    public Section section() {
        return Section.REPO;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        List<String> rest = new ArrayList<>(args);
        boolean skipBuild = rest.remove(SKIP_BUILD);
        boolean passThrough = rest.contains("--answers-template") || rest.contains("-h") || rest.contains("--help");
        boolean gradle = !passThrough && !rest.contains("--kasl-repo");
        boolean npm = !passThrough && !rest.contains("--npm-dir");
        NewSiteCli.BeforeWrite beforeWrite = NewSiteCli.BeforeWrite.NONE;
        if (skipBuild) {
            for (String folder : missing(context.root(), gradle, npm)) {
                context.err()
                        .println(GuideText
                                .fold(folder + "가 없습니다. --skip-build 없이 실행하거나 ./kasl-repo build packages를 먼저 실행하세요"));
                return Exit.FAIL;
            }
        } else if (gradle || npm) {
            beforeWrite = new NewSiteCli.BeforeWrite() {
                @Override
                public int run() {
                    return preparer.prepare(context, gradle, npm);
                }

                @Override
                public boolean fills(Path dir) {
                    return true;
                }
            };
        }
        return new NewSiteCli(in, context.out(), context.err(), context.cwd(), beforeWrite).run(withDefaults(context,
                rest), KaslNewSiteVersion.current());
    }

    /** 만들 기본 폴더 중 없는 것(저장소 루트 기준). */
    static List<String> missing(Path root, boolean gradle, boolean npm) {
        List<String> result = new ArrayList<>();
        if (gradle && !Files.isDirectory(root.resolve(LocalPackages.REPO))) {
            result.add(LocalPackages.REPO);
        }
        if (npm && !Files.isDirectory(root.resolve(LocalPackages.NPM))) {
            result.add(LocalPackages.NPM);
        }
        return result;
    }

    /**
     * {@code --kasl-repo}, {@code --npm-dir}가 없으면 이 저장소의 {@code build/repo}, {@code build/npm}을
     * 더한다({@code --answers-template}이면 더하지 않는다).
     */
    static List<String> withDefaults(Context context, List<String> args) {
        List<String> result = new ArrayList<>(args);
        if (args.contains("--answers-template")) {
            // 견본만 쓴다: 다른 인자를 더하면 사용법 오류다
            return result;
        }
        if (!args.contains("--kasl-repo")) {
            result.add("--kasl-repo");
            result.add(context.root()
                    .resolve(LocalPackages.REPO)
                    .toString());
        }
        if (!args.contains("--npm-dir")) {
            result.add("--npm-dir");
            result.add(context.root()
                    .resolve(LocalPackages.NPM)
                    .toString());
        }
        return result;
    }
}
