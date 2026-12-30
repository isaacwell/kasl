package dev.isaacwell.kasl.devtools.site.rundev;

import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Ports;

/**
 * {@code ./kasl dev}의 인자.
 *
 * @param setupLink
 *            첫 관리자 설정 링크를 새로 발급한다
 * @param skipBuild
 *            빌드를 건너뛰고 이미 만든 jar를 쓴다
 * @param appPort
 *            사용자가 정한 백엔드 포트. 없으면 null(빈 포트를 고른다)
 * @param webPort
 *            사용자가 정한 화면(Vite) 포트. 없으면 null
 * @param noApp
 *            백엔드를 실행하지 않는다(IDE가 실행한다). 개발용 컨테이너, 스키마 변경, 설정 링크, Vite는 그대로 한다
 */
public record RunDevOptions(boolean setupLink, boolean skipBuild, @Nullable Integer appPort,
        @Nullable Integer webPort, boolean noApp) {

    /** 사용법의 템플릿. {@code {dev}} 자리에 명령({@code ./kasl dev}, {@code ./kasl-repo demo dev})이 들어간다. */
    private static final String USAGE_TEMPLATE = """
            사용법: {dev} [--setup-link] [--skip-build] [--app-port N] [--web-port N] [--no-app]
              개발용 컨테이너, 백엔드, Vite 개발 서버를 함께 실행합니다. Ctrl+C로 모두 끝냅니다(컨테이너와 데이터는 남습니다).
              --setup-link   첫 관리자 설정 링크를 새로 발급합니다(없거나 DB를 새로 만들었으면 자동으로 발급합니다)
              --skip-build   빌드를 건너뛰고 이미 만든 jar를 사용합니다
              --app-port N   백엔드 포트를 정합니다(사용되고 있으면 실패합니다). 없으면 빈 포트를 선택합니다
              --web-port N   화면(Vite) 포트를 정합니다(사용되고 있으면 실패합니다). 없으면 빈 포트를 선택합니다
              --no-app       백엔드를 실행하지 않습니다. 백엔드는 IDE에서 실행하세요(포트는 --app-port, 기본 8080).
                             IDE에 줄 환경 변수는 build/run-dev/ide.env에 저장합니다. 개발용 컨테이너, 스키마 변경, Vite는 그대로 실행합니다.
                             스키마 변경 파일을 수정했으면 Ctrl+C 뒤 다시 실행하세요""";

    /** {@code devCommand}(예: 사이트 {@code ./kasl dev}, 저장소 {@code ./kasl-repo demo dev})로 적은 사용법. */
    public static String usage(String devCommand) {
        return USAGE_TEMPLATE.replace("{dev}", devCommand);
    }

    /** 인자를 읽는다. 사용법 오류에는 사이트의 사용법을 붙인다. */
    public static RunDevOptions parse(List<String> args) {
        return parse(args, usage(KaslDevtools.PROGRAM + " dev"));
    }

    /** 인자를 읽는다. 모르는 인자, 값이 없거나 숫자가 아닌 포트는 사용법 오류이고 {@code usage}를 붙인다. */
    public static RunDevOptions parse(List<String> args, String usage) {
        boolean setupLink = false;
        boolean skipBuild = false;
        boolean noApp = false;
        Integer appPort = null;
        Integer webPort = null;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--setup-link" -> setupLink = true;
                case "--skip-build" -> skipBuild = true;
                case "--no-app" -> noApp = true;
                case "--app-port", "--web-port" -> {
                    if (i + 1 >= args.size()) {
                        throw DevToolException.usage(arg + " 뒤에 포트 번호를 입력하세요\n" + usage);
                    }
                    i++;
                    int port = port(arg, args.get(i), usage);
                    if (arg.equals("--app-port")) {
                        appPort = port;
                    } else {
                        webPort = port;
                    }
                }
                default -> {
                    if (arg.startsWith("--app-port=")) {
                        appPort = port("--app-port", arg.substring("--app-port=".length()), usage);
                    } else if (arg.startsWith("--web-port=")) {
                        webPort = port("--web-port", arg.substring("--web-port=".length()), usage);
                    } else {
                        throw DevToolException.usage("모르는 인자입니다: " + arg + "\n" + usage);
                    }
                }
            }
        }
        if (appPort != null && appPort.equals(webPort)) {
            throw DevToolException.usage("--app-port와 --web-port는 서로 달라야 합니다\n" + usage);
        }
        return new RunDevOptions(setupLink, skipBuild, appPort, webPort, noApp);
    }

    private static int port(String option, String value, String usage) {
        int port;
        try {
            port = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw DevToolException.usage(option + "의 값이 포트 번호가 아닙니다: " + value + "\n" + usage);
        }
        if (port < 1024 || port >= Ports.MAX) {
            throw DevToolException.usage(option + "의 값은 1024~" + (Ports.MAX - 1) + "여야 합니다: " + value + "\n" + usage);
        }
        return port;
    }
}
