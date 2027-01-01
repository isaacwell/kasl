package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;

/**
 * 질문 {@link SiteQuestions#THEME_DARK}의 답에 따라 달라지는 글.
 *
 * <ul>
 * <li>{@code application.yaml}의 {@code kasl.theme.dark}: 템플릿 값 {@code theme_dark}
 * <li>프론트의 빌드 설정 {@code src/generated/build-settings.ts}: Gradle 플러그인이 만드는 파일이라 {@code .tmpl}로 두지 않는다. 템플릿 원본에는 다크 모드를
 * 끈 사이트의 것이 있고, 켜면 다크 모드 한 줄만 바꾼다({@link #buildSettings}). 파는 사이트에는 한 줄을 더한다({@link #sells})
 * </ul>
 */
final class SiteTheme {

    private static final String OFF_CONFIG = "theme: { dark: 'off' }";

    private SiteTheme() {
    }

    /**
     * 빌드 설정 파일에 물건이나 유료 서비스를 판매한다는 줄을 답에 맞춰 더한다. 앱의 {@code BuildSettingsExport}가 만드는 것과 같다. 팔지 않으면 그대로 둔다.
     */
    static byte[] sells(byte[] content, boolean sells) {
        if (!sells) {
            return content;
        }
        String text = new String(content, StandardCharsets.UTF_8);
        String slots = "  imageSlots: {\n";
        String keys = "kasl.image-slots에서";
        if (!text.contains(slots) || !text.contains(keys)) {
            throw new TemplateException(SiteLocales.BUILD_SETTINGS + ": 판매 설정을 추가할 자리를 찾지 못했습니다");
        }
        return text.replace(slots, "  sells: true,\n" + slots)
                .replace(keys, "kasl.image-slots, kasl.legal.sales.kinds에서")
                .getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 빌드 설정 파일의 다크 모드를 답에 맞춘다. 끄면 그대로 둔다.
     *
     * @throws TemplateException
     *             템플릿 원본의 다크 모드가 {@code off}가 아닐 때
     */
    static byte[] buildSettings(byte[] content, String themeDark) {
        if (SiteQuestions.THEME_DARK_OFF.equals(themeDark)) {
            return content;
        }
        String text = new String(content, StandardCharsets.UTF_8);
        int index = text.indexOf(OFF_CONFIG);
        if (index < 0 || text.indexOf(OFF_CONFIG, index + 1) >= 0) {
            throw new TemplateException(SiteLocales.BUILD_SETTINGS + ": 다크 모드(" + OFF_CONFIG + ")를 한 번 찾지 못했습니다");
        }
        return text.replace(OFF_CONFIG, "theme: { dark: '" + themeDark + "' }")
                .getBytes(StandardCharsets.UTF_8);
    }
}
