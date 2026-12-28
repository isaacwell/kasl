package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.List;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.io.support.SpringFactoriesLoader;

/**
 * 선택 모듈이 프론트 빌드 설정({@code build-settings.ts}의 {@code SiteConfig})에 더하는 절 하나. {@code META-INF/spring.factories}에 적어 두면
 * 빌드할 때({@link BuildSettingsExport})와 앱이 시작할 때 같은 코드로 값을 읽는다.
 *
 * <p>
 * 앱은 시작할 때 이 값과 빌드 산출물({@code kasl-manifest.json}의 {@code site.<이름>})을 비교해 다르면 시작하지 않는다. 그래서 여기에 넣는 설정은 환경별로 바꿀 수 없다.
 */
public interface BuildSettingsSection {

    /** {@code SiteConfig}의 이름(예: {@code boards}). */
    String name();

    /** 값을 읽는 설정의 이름(예: {@code kasl.board.boards}). 생성 파일의 첫 줄과 오류 문구에 쓴다. */
    String settingName();

    /**
     * 값. 글자({@code String})와 그것을 담은 {@code List}·{@code Map}만 쓴다.
     *
     * @throws RuntimeException
     *             설정이 규칙을 어길 때. 빌드도 앱의 시작도 멈춘다
     */
    Object value(Binder binder, KaslLocales locales);

    /** 클래스패스에 있는 모듈들의 절. */
    static List<BuildSettingsSection> discover() {
        return SpringFactoriesLoader
                .forDefaultResourceLocation(BuildSettingsSection.class.getClassLoader())
                .load(BuildSettingsSection.class);
    }
}
