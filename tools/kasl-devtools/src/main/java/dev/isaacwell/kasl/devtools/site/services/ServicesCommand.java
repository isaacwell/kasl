package dev.isaacwell.kasl.devtools.site.services;

import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Podman;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 개발용 컨테이너를 다루는 진입점(하는 일은 {@link Services}). 명령으로 등록하지 않는다: 사이트의 {@code start --no-app}·{@code stop}·
 * {@code status}·{@code reset}과 {@code dev}, KASL 저장소의 {@code demo …}, 실제 서버 E2E와 업그레이드 테스트가 같은 프로세스에서 부른다.
 */
public final class ServicesCommand {

    private ServicesCommand() {
    }

    /**
     * 하위 명령({@code up}, {@code down [--purge]}, {@code status}, {@code env})을 돌린다. 도구 확인, 사이트 코드, 하위 명령의 순서와 알림은 늘 같다.
     *
     * @param settingsOf
     *            설정을 만드는 쪽. 도구({@code podman})를 확인한 뒤에 부른다
     */
    public static int run(Context context, List<String> args, Function<Context, ServicesSettings> settingsOf) {
        return Services.main(context, args, settingsOf);
    }

    /** 개발용 컨테이너의 이름과 포트를 안내의 항목으로 더한다. */
    public static void describe(Context context, ServicesSettings settings, GuideText guide) {
        new Services(settings, Podman.require(), context.out(), context.err()).describe(guide);
    }

    /** 이메일 수신이 실행 중이면 받은 이메일을 보는 주소, 아니면 null. */
    public static @Nullable String mailUrl(Context context, ServicesSettings settings) {
        return new Services(settings, Podman.require(), context.out(), context.err()).mailUrl();
    }

    /** 그 아이디의 관리자가 이미 패스키를 등록했는지. DB에 묻지 못하면 {@code false}다. */
    public static boolean adminReady(Context context, ServicesSettings settings, String username) {
        return new Services(settings, Podman.require(), context.out(), context.err()).adminReady(username);
    }
}
