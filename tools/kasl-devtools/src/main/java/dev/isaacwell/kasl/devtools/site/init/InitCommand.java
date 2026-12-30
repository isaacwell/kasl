package dev.isaacwell.kasl.devtools.site.init;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.NewSiteException;
import dev.isaacwell.kasl.newsite.SiteInit;
import dev.isaacwell.kasl.newsite.SiteQuestions;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code site init} — 관리자 주소와 첫 관리자 아이디의 자리 표시가 남은 사이트에 두 값을 채운다.
 *
 * <pre>
 *   ./kasl site init [--set admin_path=/mgr-…] [--set admin_username=…]
 * </pre>
 *
 * 명령줄과 웹의 새 사이트 생성기는 두 값을 채워서 내주므로 그렇게 만든 사이트에는 할 일이 없다. 두 값 없이 {@code SiteGenerator}가 만든 파일을 그대로 쓴 사이트에만 자리
 * 표시({@code KASL-INIT-admin_path} 등)가 남는다. 값을 주지 않으면 운영체제의 암호용 난수로 만든다. 새 사이트 생성기({@code kasl-new-site})도 같은 코드
 * ({@link SiteInit})를 부른다. 채울 자리가 없으면(이미 채운 사이트) 그렇게 알리고 0으로 끝난다. 값 검증에 걸리면 4다.
 */
public final class InitCommand implements Command {

    static final String USAGE = "사용법: ./kasl site init [--set admin_path=<주소>] [--set admin_username=<이름>]";

    @Override
    public String name() {
        return "site init";
    }

    @Override
    public String summary() {
        return "관리자 주소와 첫 관리자 아이디가 비어 있는 사이트에 두 값을 채웁니다";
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
        String adminPath = null;
        String adminUsername = null;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            String pair;
            if (arg.equals("--set") && i + 1 < args.size()) {
                pair = args.get(++i);
            } else if (arg.startsWith("--set=")) {
                pair = arg.substring("--set=".length());
            } else {
                throw DevToolException.usage(USAGE);
            }
            int separator = pair.indexOf('=');
            String name = separator > 0 ? pair.substring(0, separator) : "";
            String value = pair.substring(separator + 1);
            switch (name) {
                case SiteQuestions.ADMIN_PATH -> adminPath = value;
                case SiteQuestions.ADMIN_USERNAME -> adminUsername = value;
                default -> throw DevToolException.usage(USAGE);
            }
        }
        return init(context, adminPath, adminUsername);
    }

    private static int init(Context context, @Nullable String adminPath, @Nullable String adminUsername)
            throws IOException {
        SiteInit.Result result;
        try {
            result = SiteInit.apply(context.root(), adminPath, adminUsername);
        } catch (NewSiteException e) {
            throw new DevToolException(e.exitCode(), String.valueOf(e.getMessage()));
        }
        if (result.alreadyDone()) {
            context.out()
                    .println(new GuideText().line("채울 자리가 없습니다. 관리자 주소와 첫 관리자 아이디는 이미 채워져 있습니다.")
                            .item("기재된 곳", "kasl.admin (backend/src/main/resources/application.yaml)"));
            return Exit.OK;
        }
        for (String file : result.changedFiles()) {
            context.out()
                    .println("관리자 주소와 첫 관리자 아이디를 채웠습니다: " + file);
        }
        if (result.adminPathGenerated() || result.adminUsernameGenerated()) {
            context.out()
                    .println(GuideText.fold("무작위 값은 이 PC에서 만들었습니다. 관리자 주소는 짐작하기 어려워야 하므로 다른 곳에 옮겨 적지 마세요"));
        }
        return Exit.OK;
    }
}
