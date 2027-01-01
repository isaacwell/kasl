package dev.isaacwell.kasl.devtools.site.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code extract samples} — 이 KASL 버전의 견본 기능(데모 사이트의 소스)을 사이트 저장소 안의 {@code build/kasl-samples/}에 꺼낸다.
 *
 * <pre>
 *   ./kasl extract samples     # build/kasl-samples/에 꺼낸다. 다시 실행하면 지우고 새로 꺼낸다
 * </pre>
 *
 * 레시피의 사본({@code .claude/kasl/docs/recipes/})이 가리키는 견본 파일이 이 폴더에 있다. 폴더는 git이 무시하는 {@code build/} 아래다(커밋하지 않는다). 사이트
 * 저장소 폴더 밖(홈 폴더, 캐시 폴더)에는 아무것도 두지 않는다: 사람이나 AI 에이전트의 권한을 저장소 폴더 안으로 막아도 견본을 읽을 수 있게 한다.
 */
public final class SamplesCommand implements Command {

    /** 꺼내는 자리(사이트 루트에 대한 경로). */
    public static final String TARGET = "build/kasl-samples";

    static final String USAGE = "사용법: ./kasl extract samples   (이 KASL 버전의 샘플 기능을 " + TARGET
            + "/에 추출합니다. 다시 실행하면 덮어씁니다)";

    @Override
    public String name() {
        return "extract samples";
    }

    @Override
    public String summary() {
        return "이 KASL 버전의 샘플 기능을 " + TARGET + "/에 추출합니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.SITE;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) throws IOException {
        if (!args.isEmpty()) {
            throw DevToolException.usage(USAGE);
        }
        int count = extract(context.root(), SampleBundle.bundled());
        context.out()
                .println(new GuideText().line("샘플 기능을 추출했습니다 (파일 " + count + "개, KASL " + KaslVersion.current() + ")")
                        .blank()
                        .item("추출한 폴더", TARGET + "/")
                        .item("레시피", ".claude/kasl/docs/recipes/")
                        .item("새 기능 만들기", "./kasl new feature <이름> --type post|ordered|page")
                        .blank()
                        .text("레시피가 가리키는 샘플 파일이 이 폴더에 있습니다. 이 폴더는 커밋하지 않습니다."));
        return Exit.OK;
    }

    /** 견본을 {@code <root>/build/kasl-samples/}에 꺼낸다. 있던 폴더는 지운다. 꺼낸 파일 수를 돌려준다. */
    static int extract(Path root, SampleBundle bundle) throws IOException {
        Path target = root.resolve(TARGET)
                .normalize();
        FileOps.deleteRecursively(target);
        int count = 0;
        for (Map.Entry<String, byte[]> entry : bundle.files()
                .entrySet()) {
            Path file = target.resolve(entry.getKey())
                    .normalize();
            if (!file.startsWith(target)) {
                throw DevToolException.fail("샘플의 경로가 추출할 폴더 밖을 가리킵니다: " + entry.getKey());
            }
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, entry.getValue());
            count++;
        }
        return count;
    }
}
