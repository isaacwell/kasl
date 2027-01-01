package dev.isaacwell.kasl.infra.servertools;

import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/**
 * {@code ops install server-tools}의 인자. {@code server-setup}의 인자는 사람이 적지 않는다: 서버 파일과 {@code site.conf}로
 * 만든다({@link SetupArgs}).
 *
 * @param alias
 *            서버 별칭({@code deploy/servers/<별칭>.conf})
 * @param yes
 *            {@code --yes}: 묻지 않는다(운영 서버와 서버의 기록이 다른 때는 받지 않는다)
 * @param bundle
 *            {@code --bundle}의 값(작업 폴더에 대해 푼다). 없으면 null(기본 자리)
 */
record InstallArgs(String alias, boolean yes, @Nullable String bundle) {

    static final String USAGE = "사용법: ./kasl ops install server-tools <서버 별칭> [--bundle <번들 파일>] [--yes]";

    static InstallArgs parse(List<String> args) {
        if (args.isEmpty() || args.getFirst()
                .startsWith("-")) {
            throw DevToolException.usage(USAGE);
        }
        String alias = args.getFirst();
        boolean yes = false;
        String bundle = null;
        for (int i = 1; i < args.size(); i++) {
            String arg = args.get(i);
            switch (arg) {
                case "--yes" -> yes = true;
                case "--bundle" -> {
                    if (i + 1 >= args.size() || args.get(i + 1)
                            .isEmpty()) {
                        throw die("--bundle에 번들 파일이 없습니다");
                    }
                    bundle = args.get(++i);
                }
                default -> throw DevToolException.usage("모르는 인자: " + arg
                        + " (server-setup의 인자는 서버 파일 deploy/servers/<별칭>.conf와 deploy/site.conf로 만듭니다. 값을 변경하려면 그 파일을 수정하세요)\n"
                        + USAGE);
            }
        }
        return new InstallArgs(alias, yes, bundle);
    }

    static DevToolException die(String message) {
        return DevToolException.fail("오류: " + message);
    }

    /** 번들 파일. {@code --bundle}이 없으면 {@code defaultBundle}. */
    Path bundlePath(Path cwd, Path defaultBundle) {
        return bundle == null ? defaultBundle : cwd.resolve(bundle);
    }

    /** 서버의 홈 폴더에 번들을 푸는 명령(표준 입력이 번들). 옛 폴더를 지우고 푼다. */
    static final String EXTRACT = "rm -rf kasl-infra-server && tar -xzf -";
}
