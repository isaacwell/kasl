package dev.isaacwell.kasl.devtools.site.e2ereal;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * 사이트 저장소의 {@code test e2e}. 하는 일은 {@link SiteE2eReal}. 개발용 실행({@code start} 등)과는 컨테이너·데이터가 따로다. KASL 저장소의 실제 서버 E2E는
 * {@code test e2e demo}다(KASL 저장소에서 {@code test e2e}는 그룹이다).
 */
public final class E2eRealCommand implements CommandAction {

    static final String TEST_USAGE = """
            사용법: ./kasl test e2e [--only-browser=chromium|firefox|webkit] [-- <playwright 인자>]
              사이트를 실행하고 Chromium·Firefox로 확인한 뒤 중지합니다(실패해도 중지합니다)
              --only-browser   브라우저 엔진 하나로만 확인합니다. 실행하지 않은 엔진은 끝에 표시합니다
              -- --project=webkit   기본 두 엔진에 WebKit을 추가합니다
              매번 빈 DB로 시작합니다. 같은 확인을 다시 하려면 ./kasl test e2e를 다시 실행합니다.""";

    /** 등록할 경로. {@code --only-browser} 말고는 그대로 Playwright 인자다({@code --}로 시작해도 된다). */
    public static List<Command> commands() {
        E2eRealCommand e2e = new E2eRealCommand();
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        return List.of(
                new Alias("test e2e", e2e, List.of(), "사이트를 실제로 실행하고 브라우저 E2E를 마친 뒤 중지합니다", TEST_USAGE,
                        Section.BUILD_TEST, site));
    }

    @Override
    public int run(Context context, List<String> args) throws InterruptedException {
        return SiteE2eReal.main(context, args);
    }
}
