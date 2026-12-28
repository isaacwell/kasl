package dev.isaacwell.kasl.repotools.manual;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code build manual operator}와 {@code check manual operator}. 운영자 설명서 원고({@code docs/manual/operator/})로 PDF를 만들거나
 * 원고만 검사한다 (docs/manual/README.md).
 *
 * <pre>
 *   ./kasl-repo build manual operator [--site &lt;사이트 값 파일&gt;] [--out &lt;폴더&gt;]
 *       PDF를 만든다: build/manual/operator.pdf (같은 폴더에 확인용 operator.html)
 *   ./kasl-repo check manual operator
 *       브라우저 없이 원고만 검사한다(전체 검사 ./kasl-repo check all의 manual 단계)
 *   공통: --root &lt;원고 폴더&gt; (기본 docs/manual)
 * </pre>
 *
 * <p>
 * 설명서의 권(지금은 운영자 설명서 {@code operator} 하나)은 명령 경로에 적는다. 생략할 수 없다: 권이 늘어도 명령이 무엇을 만드는지 경로만 보고 알 수 있다.
 *
 * <p>
 * 사이트 값 파일(YAML)은 사이트 이름·도메인·관리자 주소·넣은 모듈·가입 방식·14세 미만 방식이다. 주지 않으면 데모 사이트 기준 {@code docs/manual/demo-site.yaml}을 쓴다.
 * 고객 사이트의 PDF는 이 파일을 복사해 값을 바꾼 뒤 {@code --site}로 준다.
 *
 * <p>
 * 머리말의 modules와 {@code <!-- if … -->} 조건으로 장·문단을 고르고 변수를 채운다. 모르는 변수·조건, 닫히지 않은 조건, 이미지(운영자 설명서는 화면 캡처 대신 터미널 출력만 쓴다)는
 * 오류로 멈춘다. PDF에는 표지(권 이름, 사이트 이름, 만든 날짜, KASL 버전), 목차(쪽 번호와 링크), 머리글·쪽 번호, 태그와 책갈피를 넣고, 만든 뒤 다시 읽어 태그, 문서 언어(ko), 제목,
 * 책갈피를 확인한다. 밖에서 아무것도 받지 않는다.
 *
 * <p>
 * PDF를 만드는 Chromium은 이 PC가 아니라 설명서용 브라우저 컨테이너({@link ManualBrowser}: Playwright 이미지에 한글 글꼴 Noto CJK와 한국어 UI 언어를 더한 것)에
 * 있다. 이 명령이 컨테이너를 띄우고({@link BrowserContainer}) 끝나면 지운다. 컨테이너는 이 PC의 파일을 보지 못하므로 문서는 Node 쪽이 Playwright의 요청 가로채기로 넘긴다.
 * 원고 검사({@code --check})는 브라우저를 띄우지 않는다.
 *
 * <p>
 * 이 명령은 얇은 래퍼다: 코드는 Node({@code frontend/scripts/manual/manual-pdf.js}, markdown-it, js-yaml, Playwright의 Chromium)에
 * 있다. 인자와 종료 코드는 그대로 넘긴다.
 */
public final class ManualPdfCommand implements CommandAction {

    static final String BUILD_USAGE = "사용법: ./kasl-repo build manual operator [--site <사이트 값 파일>] [--out <폴더>] [--root <원고 폴더>]";

    static final String CHECK_USAGE = "사용법: ./kasl-repo check manual operator [--root <원고 폴더>]";

    /** 운영자 설명서의 권 이름(manual-pdf.js의 권). */
    static final String OPERATOR = "operator";

    /** 등록할 경로: {@code build manual operator}(PDF), {@code check manual operator}(원고 검사, 고정 인자 {@code --check}). */
    public static List<Command> commands() {
        ManualPdfCommand manual = new ManualPdfCommand();
        Set<Workspace.Kind> kasl = EnumSet.of(Workspace.Kind.KASL);
        return List.of(
                new Alias("build manual operator", manual, List.of(OPERATOR),
                        "운영자 설명서 PDF를 만듭니다(build/manual/operator.pdf)",
                        BUILD_USAGE,
                        Section.REPO, kasl),
                new Alias("check manual operator", manual, List.of("--check", OPERATOR), "운영자 설명서 원고를 검사합니다(브라우저 없이)",
                        CHECK_USAGE,
                        Section.CHECK, kasl));
    }

    @Override
    public int run(Context context, List<String> args) {
        Path root = context.root();
        if (!Tools.has("node")) {
            throw DevToolException.fail("오류: node가 설치되어 있지 않습니다");
        }
        // 다른 프론트 명령처럼 frontend/node_modules가 없으면 잠금 파일대로 먼저 설치한다
        FrontendModules.ensureOrFail(root, root.resolve("frontend"), context.out());
        if (args.contains("--check") || args.contains("--help") || args.contains("-h")) {
            return run(root, args);
        }
        // PDF는 설명서용 브라우저 컨테이너의 Chromium으로 만든다. 띄우기 전에 Playwright 버전을 본다
        Path frontend = root.resolve("frontend");
        String problem = BrowserContainer.versionProblem(frontend, "frontend");
        if (problem != null) {
            throw DevToolException.fail(problem);
        }
        Proc proc = proc(root, args);
        String image = ManualBrowser.ensure(context, root.resolve("build/manual"));
        BrowserContainer browsers = BrowserContainer.start(ManualBrowser.using(context, image), frontend, "frontend");
        return proc.env(browsers.env())
                .stdinInherit()
                .run()
                .exitCode();
    }

    /** 브라우저 없이 node만 부른다(원고 검사, 사용법). */
    static int run(Path root, List<String> args) {
        return proc(root, args).stdinInherit()
                .run()
                .exitCode();
    }

    /** node로 manual-pdf.js를 부르는 명령. 설치된 frontend/node_modules가 오래되어 markdown-it이 없으면 멈춘다. */
    static Proc proc(Path root, List<String> args) {
        if (!Files.isDirectory(root.resolve("frontend/node_modules/markdown-it"))) {
            throw DevToolException.fail("오류: frontend/node_modules가 오래되었습니다(markdown-it이 없습니다). "
                    + FrontendModules.reinstallAdvice("frontend"));
        }
        List<String> command = new ArrayList<>(List.of("node", root.resolve("frontend/scripts/manual/manual-pdf.js")
                .toString()));
        command.addAll(args);
        return Proc.of(command);
    }
}
