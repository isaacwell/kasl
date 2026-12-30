package dev.isaacwell.kasl.settings;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 여러 키를 한 번에 저장하는 사이트 설정의 묶음 폼. 키 정의에 {@link SettingKey.Builder#form(SettingForm)}으로 붙인다.
 *
 * <p>
 * 같은 폼의 키는 사이트 설정 화면에서 카드 하나에 함께 그려지고, 사유 칸이 하나이며, {@code PUT /api/admin/settings/forms/<id>}로 한 트랜잭션에 저장된다(하나라도 거부되면
 * 아무것도 바뀌지 않는다). 감사 기록은 키마다 남는다. 범용 단일 키 API({@code PUT /api/admin/settings/<키>})로는 볼 수만
 * 있다({@link SettingKey#readOnly()}).
 *
 * <pre>
 * public static final SettingForm LIMITS = SettingForm.of("worship-limits", "site.settings.form.worship-limits");
 * </pre>
 *
 * <p>
 * 같은 폼의 키는 같은 묶음(탭)에 있어야 하고 언어별 값을 갖지 않아야 한다. 같은 id에 다른 정의가 오면 앱이 시작하지 않는다.
 *
 * @param id
 *            폼 이름(소문자·숫자·붙임표). 저장 API의 주소에 쓰인다
 * @param titleKey
 *            폼 제목의 메시지 키
 * @param helpKey
 *            제목 아래 한두 줄 안내의 메시지 키. 없으면 {@code null}
 * @param basisKey
 *            참고 근거 목록의 메시지 키(줄마다 근거 하나, 화면은 접힌 목록으로 보인다). 없으면 {@code null}
 * @param inactiveKey
 *            이 사이트에서 폼이 다루는 기능을 쓰지 않을 때 폼 대신 보일 한 줄의 메시지 키(예: "방문자 AI가 비활성화되어 있습니다"). 쓰는 중이면 {@code null}
 */
public record SettingForm(String id, String titleKey, @Nullable String helpKey, @Nullable String basisKey,
        @Nullable String inactiveKey) {

    /** 폼 이름으로 쓸 수 있는 모양. */
    public static final Pattern ID_PATTERN = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)*");

    /**
     * 모양을 검사한다.
     *
     * @throws IllegalArgumentException
     *             id가 {@link #ID_PATTERN}에 맞지 않거나 제목 키가 비었을 때
     */
    public SettingForm {
        if (!ID_PATTERN.matcher(id)
                .matches()) {
            throw new IllegalArgumentException("설정 폼 이름은 소문자·숫자와 붙임표만 사용할 수 있습니다: " + id);
        }
        if (titleKey.isBlank()) {
            throw new IllegalArgumentException("설정 폼의 제목 키가 비었습니다: " + id);
        }
    }

    /**
     * 제목만 있는 폼.
     */
    public static SettingForm of(String id, String titleKey) {
        return new SettingForm(id, titleKey, null, null, null);
    }

    /**
     * 안내를 붙인 폼.
     */
    public SettingForm withHelp(String key) {
        return new SettingForm(id, titleKey, key, basisKey, inactiveKey);
    }

    /**
     * 참고 근거 목록을 붙인 폼.
     */
    public SettingForm withBasis(String key) {
        return new SettingForm(id, titleKey, helpKey, key, inactiveKey);
    }

    /**
     * 이 사이트에서 기능을 쓰지 않는 폼. 화면은 입력 칸 대신 이 문구 한 줄을 보인다.
     */
    public SettingForm inactive(String key) {
        return new SettingForm(id, titleKey, helpKey, basisKey, key);
    }
}
