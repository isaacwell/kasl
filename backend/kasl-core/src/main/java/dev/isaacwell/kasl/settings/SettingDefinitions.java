package dev.isaacwell.kasl.settings;

import java.util.List;
import java.util.function.Predicate;

/**
 * 설정 키를 등록하는 자리. 코어의 각 영역, 선택 모듈, 사이트가 자기 키 목록을 빈으로 내놓는다.
 *
 * <pre>
 * &#64;Bean
 * SettingDefinitions siteSettingDefinitions() {
 *     return () -&gt; List.of(SiteSettings.FOOTER_TEXT, SiteSettings.CONTACT_PHONE);
 * }
 * </pre>
 *
 * <p>
 * 같은 이름의 키가 두 번 등록되면 앱이 시작하지 않는다.
 *
 * <p>
 * 설정 파일로 끌 수 있는 기능의 키는 꺼져 있어도 등록하고, 지금 쓰는지를 {@link #used(SettingKey)}로 알린다({@link #of(List, Predicate)}). 쓰지 않는 키는 사이트
 * 설정 화면과 그 API에 나오지 않는다. 등록을 빼면 그 키를 읽는 코드가 실패하므로 빼지 않는다.
 */
@FunctionalInterface
public interface SettingDefinitions {

    /**
     * 등록할 키.
     */
    List<SettingKey<?>> settingKeys();

    /**
     * 이 사이트가 지금 쓰는 키인지. 거짓이면 사이트 설정 화면과 그 API가 없는 키로 다룬다. 코드에서 읽고 쓰는 것과 저장된 값은 그대로라, 기능을 다시 켜면 전에 정한 값으로 나온다. 목록을 만들
     * 때마다 묻는다. 기본은 늘 참이다.
     *
     * @param key
     *            {@link #settingKeys()}가 내놓은 키
     */
    default boolean used(SettingKey<?> key) {
        return true;
    }

    /**
     * 끌 수 있는 기능의 키.
     *
     * @param keys
     *            등록할 키
     * @param used
     *            지금 쓰는 키인지({@link #used(SettingKey)})
     */
    static SettingDefinitions of(List<SettingKey<?>> keys, Predicate<SettingKey<?>> used) {
        List<SettingKey<?>> registered = List.copyOf(keys);
        return new SettingDefinitions() {

            @Override
            public List<SettingKey<?>> settingKeys() {
                return registered;
            }

            @Override
            public boolean used(SettingKey<?> key) {
                return used.test(key);
            }
        };
    }
}
