package dev.isaacwell.kasl.publishing;

/**
 * 번역할 글자.
 *
 * @param title
 *            제목(꾸밈 없는 글)
 * @param bodyHtml
 *            본문(저장본 HTML)
 */
public record TranslationText(String title, String bodyHtml) {
}
