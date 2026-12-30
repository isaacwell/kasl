package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 질문 {@link SiteQuestions#LOCALES}의 답에 따라 달라지는 글. 템플릿 파일에는 조건문이 없으므로 달라지는 부분을 여기서 만든다.
 *
 * <ul>
 * <li>{@code application.yaml}의 {@code kasl.i18n.locales}: 템플릿 값 {@code kasl_locales}
 * <li>프론트 사전 {@code src/i18n.ts}의 가져오기 줄과 끝(영어 사전과 {@code createI18n}): 템플릿 값 {@code site_i18n_import},
 * {@code site_i18n_export}
 * <li>프론트의 빌드 설정 {@code src/generated/build-settings.ts}: Gradle 플러그인이 만드는 파일이라 {@code .tmpl}로 두지 않는다. 템플릿 원본에는 한국어만인
 * 사이트의 것이 있고, 영어를 더하면 언어 목록 한 줄만 바꾼다({@link #buildSettings})
 * <li>영어면 백엔드 사전 {@code messages/site_en.properties}를 더한다(앱이 시작할 때 켠 언어의 사전 파일이 없으면 WARN을 남긴다)
 * </ul>
 */
final class SiteLocales {

    /** 프론트의 빌드 설정 파일. */
    static final String BUILD_SETTINGS = "frontend/src/generated/build-settings.ts";

    /** 영어 백엔드 사전. */
    static final String SITE_EN_PROPERTIES = "backend/src/main/resources/messages/site_en.properties";

    private static final String KO_ONLY_CONFIG = "locales: ['ko'] }";

    private SiteLocales() {
    }

    /** 답을 언어 태그 목록으로. */
    static List<String> tags(String answer) {
        return List.of(answer.split(",", -1));
    }

    /** 영어를 함께 운영하는가. */
    static boolean english(List<String> locales) {
        return locales.contains("en");
    }

    /** YAML의 목록({@code [ko]}, {@code [ko, en]}). */
    static String yaml(List<String> locales) {
        return "[" + String.join(", ", locales) + "]";
    }

    /** 사전의 가져오기 줄. 영어면 사전의 타입({@code Dictionary})도 가져온다(Prettier의 100자에 맞춰 줄을 나눈다). */
    static String i18nImport(List<String> locales) {
        if (!english(locales)) {
            return "import { createI18n, defineMessages, mergeMessages } from '@isaacwell/kasl/headless';";
        }
        return """
                import {
                  type Dictionary,
                  createI18n,
                  defineMessages,
                  mergeMessages,
                } from '@isaacwell/kasl/headless';""";
    }

    /**
     * 사전의 끝: 영어면 영어 사전과 언어마다 합친 {@code createI18n}. 영어 사전의 키는 템플릿({@code src/i18n.ts.tmpl})의 한국어 사전과 같아야 한다. 다르면 사이트의
     * 타입 검사가 실패한다.
     *
     * @param siteNameTs
     *            작은따옴표 문자열로 이스케이프한 사이트 이름
     */
    static String i18nExport(List<String> locales, String siteNameTs) {
        if (!english(locales)) {
            return "export const i18n = createI18n('ko', mergeMessages(ko));";
        }
        return """
                // 영어 사전. 키는 위의 한국어 사전과 같아야 한다(누락되거나 남으면 타입 오류)
                const en: Dictionary<typeof ko> = {
                  // prettier-ignore
                  'site.name': '%s',
                  'site.nav.about': 'About',
                  'site.footer.address': 'Address: 1 Jungang-ro, Demo City (postal code 00000)',
                  'site.footer.phone': 'Phone: 02-0000-0000 (weekdays 9:00-18:00)',

                  'site.about.title': 'About this site',
                  'site.about.description': 'An introduction to this site.',
                  'site.about.lead': 'This page is a sample of a fixed page whose content lives in the code.',
                  'site.about.what.title': 'What this site is',
                  'site.about.what.body':
                    'Write the introduction here. To change the text, edit the dictionary and deploy again.',
                  'site.about.how.title': 'How the pages are made',
                  'site.about.how.prerender':
                    'This page and the home page are rendered to HTML for each language at build time. Changing the text needs a new deployment.',
                  'site.about.how.server':
                    'Content written by administrators is filled into the first HTML by the server on each request.',
                  'site.about.how.popupZone':
                    'Notices appear in the notice zone on the home page instead of pop-ups that open by themselves.',
                };

                export const i18n = createI18n('ko', mergeMessages(ko), { en: mergeMessages(en) });"""
                .formatted(siteNameTs);
    }

    /**
     * 빌드 설정 파일의 언어 목록을 답에 맞춘다. 한국어만이면 그대로 둔다.
     *
     * @throws TemplateException
     *             템플릿 원본의 언어 목록이 한국어만인 형태가 아닐 때
     */
    static byte[] buildSettings(byte[] content, List<String> locales) {
        if (!english(locales)) {
            return content;
        }
        String text = new String(content, StandardCharsets.UTF_8);
        int index = text.indexOf(KO_ONLY_CONFIG);
        if (index < 0 || text.indexOf(KO_ONLY_CONFIG, index + 1) >= 0) {
            throw new TemplateException(BUILD_SETTINGS + ": 언어 목록(" + KO_ONLY_CONFIG + ")을 한 번 찾지 못했습니다");
        }
        return text.replace(KO_ONLY_CONFIG, "locales: ['ko', 'en'] }")
                .getBytes(StandardCharsets.UTF_8);
    }

    /** 영어 백엔드 사전의 내용. */
    static byte[] siteEnProperties() {
        return """
                # 사이트 전체 문구의 영어 번역(site.properties와 같은 키)과 코어·선택 모듈 문구의 영어 덮어쓰기.
                # 기능의 문구는 기능마다 messages/site/<기능>_en.properties에 둔다. 추가한 언어의 사전 파일이 없으면 앱이 시작할 때 WARN을 남긴다.
                """.getBytes(StandardCharsets.UTF_8);
    }
}
