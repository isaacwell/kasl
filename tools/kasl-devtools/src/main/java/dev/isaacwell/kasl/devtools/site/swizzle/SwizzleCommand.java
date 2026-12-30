package dev.isaacwell.kasl.devtools.site.swizzle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code site customize <부품> --wrap|--copy} — KASL의 기본 화면 부품을 사이트로 꺼낸다.
 *
 * <pre>
 *   ./kasl site customize                    # 꺼낼 수 있는 부품의 목록
 *   ./kasl site customize layout --wrap      # 감싸기(권장): 부품의 wrapTemplate을 대상 자리에 둔다. 기본 부품을 감싸 쓴다
 *   ./kasl site customize layout --copy     # 전체 복사: 부품의 원본을 대상 자리에 둔다. 이 뒤로 KASL의 변경을 따라오지 않는다
 * </pre>
 *
 * 목록은 {@code frontend/node_modules/@isaacwell/kasl/swizzle.json}({@link SwizzleManifest})이다. 만든 파일의 첫 줄에
 * {@code // kasl-swizzled <부품> <방식> from <버전>}({@link SwizzleHeader})을 넣는다. 대상 파일이 이미 있으면 덮어쓰지 않고 멈춘다.
 */
public final class SwizzleCommand implements Command {

    static final String USAGE = "사용법: ./kasl site customize [<부품> --wrap|--copy]   (인자가 없으면 추출할 수 있는 부품의 목록)";

    @Override
    public String name() {
        return "site customize";
    }

    @Override
    public String summary() {
        return "KASL의 기본 화면 부품을 사이트로 복사합니다";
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
        SwizzleManifest manifest = SwizzleManifest.read(context.root());
        if (args.isEmpty() || args.equals(List.of("--list"))) {
            list(context, manifest);
            return Exit.OK;
        }
        String id = null;
        String mode = null;
        for (String arg : args) {
            if (arg.equals("--wrap") || arg.equals("--copy")) {
                if (mode != null) {
                    throw DevToolException.usage(USAGE);
                }
                mode = arg.substring(2);
            } else if (!arg.startsWith("-") && id == null) {
                id = arg;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        if (id == null || mode == null) {
            throw DevToolException.usage(USAGE);
        }
        Path target = swizzle(context.root(), manifest, id, mode);
        context.out()
                .println("화면 부품을 사이트로 복사했습니다: " + context.root()
                        .relativize(target)
                        .toString()
                        .replace('\\', '/') + " (" + id + " " + mode + ", KASL " + manifest.version() + ")");
        context.out()
                .println(GuideText
                        .fold("첫 줄의 kasl-swizzled 표시는 삭제하지 마세요: ./kasl upgrade가 추출한 버전과 새 버전의 차이를 표시할 때 사용합니다"));
        return Exit.OK;
    }

    /** 부품을 꺼내 대상 파일을 만든다. */
    static Path swizzle(Path root, SwizzleManifest manifest, String id, String mode) throws IOException {
        SwizzleManifest.Entry entry = manifest.find(id);
        if (entry == null) {
            throw DevToolException.fail("모르는 부품입니다: " + id + " (목록: ./kasl site customize)");
        }
        if (!entry.modes()
                .contains(mode)) {
            throw DevToolException
                    .fail(id + "은 --" + mode + "로 복사할 수 없습니다 (사용할 수 있는 것: " + String.join(", ", entry.modes())
                            + ")");
        }
        String sourcePath = mode.equals("wrap") ? entry.wrapTemplate() : entry.source();
        if (sourcePath == null) {
            throw DevToolException.fail(id + "의 swizzle.json 항목에 wrapTemplate이 없습니다");
        }
        Path source = manifest.resolve(sourcePath);
        if (!Files.isRegularFile(source)) {
            throw DevToolException.fail("원본이 패키지에 없습니다: " + source);
        }
        Path target = root.resolve(entry.target())
                .normalize();
        if (!target.startsWith(root.resolve("frontend")
                .normalize())) {
            throw DevToolException.fail("swizzle.json의 대상이 frontend/ 밖입니다: " + entry.target());
        }
        if (Files.exists(target)) {
            throw DevToolException.fail("이미 있습니다: " + entry.target() + " (다시 복사하려면 먼저 삭제하거나 이동하세요)");
        }
        String content = Files.readString(source, StandardCharsets.UTF_8)
                .replace("\r\n", "\n");
        String header = new SwizzleHeader(id, mode, manifest.version()).line(entry.target());
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(target, header + "\n" + content, StandardCharsets.UTF_8);
        return target;
    }

    private static void list(Context context, SwizzleManifest manifest) {
        context.out()
                .println("추출할 수 있는 부품 (KASL " + manifest.version() + "):");
        for (SwizzleManifest.Entry entry : manifest.entries()) {
            context.out()
                    .println("  " + entry.id() + "  --" + String.join("|--", entry.modes()) + "  → " + entry.target());
        }
    }
}
