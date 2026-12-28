package dev.isaacwell.kasl.repotools.publictree;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code ./kasl-repo build public-tree [<폴더>] [--message-file <파일>]}: 공개 저장소에 커밋 하나로 올릴 트리를 꺼낸다({@link PublicTree}). 기본
 * 폴더는 {@code build/public-tree}이고 이미 있으면 지우고 다시 만든다. 다른 폴더를 주면 없거나 비어 있어야 한다(다른 용도의 폴더를 지우지 않는다). 저장소 안이면
 * {@code build/} 아래만 받는다: 다른 곳이면 꺼낸 트리가 다음 커밋에 섞인다.
 */
public final class BuildPublicTreeCommand implements Command {

    static final String DEFAULT_DIR = "build/public-tree";

    private static final String USAGE = "사용법: ./kasl-repo build public-tree [<폴더>(기본 " + DEFAULT_DIR
            + ")] [--message-file <공개 커밋 메시지 파일>]";

    @Override
    public String name() {
        return "build public-tree";
    }

    @Override
    public String summary() {
        return "공개 저장소에 올릴 트리를 지금 커밋에서 꺼냅니다(내부 문서를 빼고 금지 단어·자리 표시·NOTICE를 확인)";
    }

    @Override
    public String usage() {
        return USAGE;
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
        String folder = null;
        String message = null;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("-h") || arg.equals("--help")) {
                context.out()
                        .println(USAGE);
                context.out()
                        .println(GuideText.fold(
                                "내부 문서(scripts/public/exclude.txt)를 뺀 지금 커밋을 꺼냅니다. 규칙 검사(금지 단어 포함), 자리 표시, NOTICE의 저작권자, "
                                        + "제외 경로 가운데 하나라도 걸리면 폴더를 만들지 않습니다. 커밋과 push는 사람이 합니다"));
                return Exit.OK;
            } else if (arg.equals("--message-file")) {
                if (i + 1 >= args.size()) {
                    throw DevToolException.usage(USAGE + "\nbuild public-tree: --message-file에 파일을 주세요");
                }
                message = args.get(++i);
            } else if (arg.startsWith("-") || folder != null) {
                throw DevToolException.usage(USAGE + "\nbuild public-tree: 모르는 인자: " + arg);
            } else {
                folder = arg;
            }
        }
        Path root = context.root()
                .toAbsolutePath()
                .normalize();
        Path dest = folder == null
                ? root.resolve(DEFAULT_DIR)
                : context.cwd()
                        .resolve(folder)
                        .toAbsolutePath()
                        .normalize();
        String refused = refuse(root, dest, folder == null);
        if (refused != null) {
            context.err()
                    .println("build public-tree: " + refused);
            return Exit.USAGE;
        }
        if (folder == null) {
            FileOps.deleteRecursively(dest);
        }
        Path messageFile = message == null
                ? null
                : context.cwd()
                        .resolve(message);
        int code = new PublicTree(root, context.out()).export(dest, messageFile);
        if (code == Exit.OK) {
            context.out()
                    .println(new GuideText().line("공개 트리를 만들었습니다.")
                            .blank()
                            .item("폴더", dest.toString())
                            .item("전체 검사", "./kasl-repo check all --public-tree --strict")
                            .blank()
                            .text("전체 검사는 같은 트리를 따로 꺼내 그 안에서 실행합니다.")
                            .text("커밋과 push는 사람이 합니다(이력 없이 커밋 하나).")
                            .text("이 명령은 git 저장소를 만들지 않습니다."));
        }
        return code;
    }

    /**
     * 받을 수 없는 결과 폴더면 그 이유.
     *
     * @param byDefault
     *            기본 폴더인가(이미 있으면 지우고 다시 만든다)
     */
    static @Nullable String refuse(Path root, Path dest, boolean byDefault) {
        if ((dest.startsWith(root) && !dest.startsWith(root.resolve("build"))) || dest.equals(root.resolve("build"))) {
            return "저장소 안에서는 build/ 아래 폴더만 씁니다: " + dest;
        }
        if (root.startsWith(dest)) {
            return "저장소를 담은 폴더에는 꺼내지 않습니다: " + dest;
        }
        if (!byDefault && Files.exists(dest) && !emptyDirectory(dest)) {
            return "폴더가 비어 있지 않습니다(지우거나 다른 폴더를 주세요): " + dest;
        }
        return null;
    }

    private static boolean emptyDirectory(Path path) {
        if (!Files.isDirectory(path)) {
            return false;
        }
        try (Stream<Path> entries = Files.list(path)) {
            return entries.findAny()
                    .isEmpty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
