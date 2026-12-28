package dev.isaacwell.kasl.repotools.newsite;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code build packages}: 새 사이트가 쓰는 KASL 패키지를 이 작업 트리에서 만든다({@link LocalPackages}). 이어서 릴리스 첨부 파일(Maven 저장소 zip, npm
 * 패키지 파일 둘, 생성기 jar, {@code SHA256SUMS})을 {@value ReleaseAttachments#DIR}에 만든다({@link ReleaseAttachments}). 릴리스 워크플로가
 * 같은 명령을 쓴다. 만든 사이트에서 KASL의 바뀐 코드를 받으려면 이 명령 뒤 그 사이트에서 {@code ./kasl update dependency-locks frontend}를 실행한다.
 */
public final class BuildPackagesCommand implements Command {

    /** 만든 뒤의 안내. */
    static final String NEXT = "이 패키지로 만든 사이트가 새 패키지를 쓰게 하려면 그 사이트에서 ./kasl update dependency-locks frontend를 실행하세요"
            + "(백엔드는 다음 ./kasl build가 build/repo에서 받습니다)";

    @Override
    public String name() {
        return "build packages";
    }

    @Override
    public String summary() {
        return "새 사이트가 쓸 KASL 패키지와 릴리스 첨부 파일을 만듭니다(build/repo, build/npm, build/release)";
    }

    @Override
    public String usage() {
        return """
                사용법: ./kasl-repo build packages
                ./kasl-repo new site로 만든 사이트가 받는 패키지를 이 작업 트리에서 만듭니다(new site는 쓰기 전에 같은 일을 합니다).
                  build/repo     Maven 모듈과 Gradle 플러그인(폴더 저장소)
                  build/npm      npm 패키지 파일
                  build/release  릴리스 첨부 파일: Maven 저장소 묶음(kasl-maven-repo-<버전>.zip, 이 버전의 파일만), npm 패키지 파일 둘,
                                 새 사이트 생성기(kasl-new-site-<버전>.jar), 그 sha256을 적은 SHA256SUMS
                환경 변수 KASL_SIGNING_KEY(ASCII armor 비밀 키)와 KASL_SIGNING_PASSWORD가 있으면 Maven 파일에 서명(.asc)을 붙입니다.
                ./kasl-repo test new-site가 같은 폴더를 쓰는 동안에는 바로 멈춥니다. 기록은 build/local-packages에 남습니다.""";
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
        if (!args.isEmpty()) {
            context.err()
                    .println("인자를 받지 않습니다: " + String.join(" ", args));
            context.err()
                    .println(usage());
            return Exit.USAGE;
        }
        int code = LocalPackages.prepare(context.root(), context.out(), context.err(), true, true);
        if (code != Exit.OK) {
            return code;
        }
        context.out()
                .println(new GuideText().line("KASL 패키지를 만들었습니다.")
                        .item("Maven 저장소", LocalPackages.REPO)
                        .item("npm 패키지", LocalPackages.NPM));
        List<Path> attachments;
        try {
            attachments = ReleaseAttachments.create(context.root(), context.out());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (IllegalStateException e) {
            context.err()
                    .println("릴리스 첨부 파일을 만들지 못했습니다: " + e.getMessage());
            return Exit.FAIL;
        }
        context.out()
                .println("릴리스 첨부 파일을 만들었습니다: " + ReleaseAttachments.DIR);
        for (Path file : attachments) {
            context.out()
                    .println("  " + file.getFileName());
        }
        context.out()
                .println(NEXT);
        return Exit.OK;
    }
}
