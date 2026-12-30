package dev.isaacwell.kasl.infra.servers;

import java.io.InputStream;
import java.io.PrintStream;

import dev.isaacwell.kasl.devtools.core.Confirm;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 서버를 바꾸기 전의 확인. 운영 서버({@code PRODUCTION=yes})는 {@code [y/N]} 대신 별칭을 그대로 입력해야 진행한다: 습관적인 {@code y}로 엉뚱한 서버에 보내는 실수를
 * 막는다. 운영 서버에는 {@code --yes}를 받지 않고, 표준 입력이 터미널이 아니면 멈춘다(자동 배포는 두지 않는다). 끄는 설정은 두지 않는다. 운영 서버가 아니면 {@code [y/N]}으로 묻고
 * {@code --yes}를 받는다(검사·스크립트용).
 */
public final class ProductionConfirm {

    private ProductionConfirm() {
    }

    /**
     * 확인을 받는다.
     *
     * @param server
     *            대상 서버
     * @param site
     *            사이트 코드(묻는 줄에 함께 보인다)
     * @param domain
     *            사이트 도메인(묻는 줄에 함께 보인다. 별칭이 늘 같으면 입력이 습관이 되므로 무엇을 바꾸는지 함께 보인다)
     * @param action
     *            하는 일({@code 배포합니다} 등)
     * @param yes
     *            {@code --yes}를 받았는가
     * @param stdin
     *            답을 읽을 곳(한 바이트씩 읽어 그 뒤의 입력을 ssh에 남긴다)
     * @param terminal
     *            표준 입력이 터미널인가
     * @throws DevToolException
     *             그만둘 때(운영 서버의 {@code --yes}, 터미널이 아님, 별칭이 틀림, {@code y}가 아님)
     */
    public static void confirm(Context context, ServersConf.Server server, String site, String domain, String action,
            boolean yes, InputStream stdin, boolean terminal) {
        confirm(context, server.alias(), server.production(), site, domain, action, yes, stdin, terminal);
    }

    /**
     * 별칭과 운영 여부를 따로 받는 확인. 서버의 기록이 운영 서버라고 하면 PC의 파일과 상관없이 운영 서버로 묻고, 입력할 별칭은 서버에 기록된 것이다
     * ({@code ops install server-tools}).
     *
     * @param alias
     *            입력해야 하는 별칭
     * @param production
     *            운영 서버로 묻는가
     */
    public static void confirm(Context context, String alias, boolean production, String site, String domain,
            String action, boolean yes, InputStream stdin, boolean terminal) {
        if (!production) {
            if (!yes) {
                Confirm.ask(context, stdin, terminal, "오류: ");
            }
            return;
        }
        if (yes) {
            throw DevToolException.fail("오류: 운영 서버(" + alias + ")에는 --yes를 사용할 수 없습니다. 터미널에서 별칭을 입력해 확인하세요");
        }
        if (!terminal) {
            throw DevToolException.fail("오류: 운영 서버(" + alias + ")는 터미널에서 별칭을 입력해 확인해야 합니다(표준 입력이 터미널이 아닙니다)");
        }
        PrintStream err = context.err();
        err.println(new GuideText().blank()
                .line("운영 서버에 " + action)
                .item("사이트", site)
                .item("서버", alias)
                .item("도메인", domain)
                .blank());
        err.print("계속하려면 서버 별칭(" + alias + ")을 입력하세요: ");
        err.flush();
        String answer = Confirm.readAnswer(stdin);
        if (answer == null) {
            throw DevToolException.fail("");
        }
        if (!answer.equals(alias)) {
            throw DevToolException.fail("오류: 별칭이 다릅니다. 그만둡니다");
        }
    }
}
