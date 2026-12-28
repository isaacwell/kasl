package dev.isaacwell.kasl.repotools;

import java.nio.file.Path;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.site.services.ServicesCommand;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

/**
 * KASL 저장소의 개발용 컨테이너(데모 사이트). {@code demo start --no-app}·{@code demo stop}·{@code demo reset}과 {@code demo dev}, 실제 서버
 * E2E, 업그레이드 테스트가 같은 프로세스에서 부른다. 명령으로 등록하지 않는다.
 *
 * <p>
 * 사이트의 {@code services}와 같은 코드를 기본값만 바꿔 쓴다. 바꾸는 법은 {@link ServicesSettings}의 환경 변수다. 기본값은 다음과 같다.
 * <ul>
 * <li>사이트 코드: {@code demo}
 * <li>이미지: 사이트와 같은 kasl-devtools의 개발 이미지 목록({@code kasl/dev-images.env})
 * <li>상태 파일: {@code build/dev-services/demo.env}
 * <li>부트스트랩 SQL: kasl-core의 원본
 * </ul>
 *
 * <p>
 * 컨테이너·볼륨 이름은 사이트 코드 뒤에 작업 트리 id를 붙인다({@code demo-<id>-dev-db}, {@link CheckoutId}). 같은 PC의 다른 작업 트리가 같은 사이트 코드(demo,
 * demoe2e, demoupg)로 함께 띄워도 겹치지 않는다. DB 이름과 상태 파일 이름은 사이트 코드 그대로다. 같은 작업 트리에서 같은 사이트 코드로 둘 이상을 띄울 때는
 * {@code KASL_DEV_NAME_SUFFIX}로 이름을 더 나눈다(실제 서버 E2E의 엔진별 스택: {@code demoe2e-<id>-webkit-dev-db}).
 */
public final class DevServicesCommand {

    /** 하위 명령({@code up}, {@code down [--purge]}, {@code status}, {@code env})을 돌린다. */
    public int run(Context context, List<String> args) {
        return ServicesCommand.run(context, args, DevServicesCommand::settings);
    }

    public static ServicesSettings settings(Context context) {
        Path root = context.root();
        String site = ServicesSettings.validSite(context.env("KASL_DEV_SITE", "demo"));
        return ServicesSettings
                .withDefaults(context, site,
                        root.resolve("backend/kasl-core/src/main/resources/db/bootstrap/bootstrap.sql"))
                .withNames(names(CheckoutId.names(site, root), context.env("KASL_DEV_NAME_SUFFIX", "")));
    }

    /** 이름 접두어에 접미어를 붙인다. 접미어는 영문 소문자·숫자·붙임표 20글자까지다(컨테이너 이름에 들어간다). */
    static String names(String prefix, String suffix) {
        if (suffix.isEmpty()) {
            return prefix;
        }
        if (!suffix.matches("[a-z0-9][a-z0-9-]{0,19}")) {
            throw DevToolException.usage("KASL_DEV_NAME_SUFFIX의 모양이 틀렸습니다");
        }
        return prefix + "-" + suffix;
    }
}
