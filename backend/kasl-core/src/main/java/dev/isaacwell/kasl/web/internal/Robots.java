package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.web.AiCrawlerPolicy;
import java.util.List;

/**
 * {@code robots.txt}의 내용을 만든다.
 *
 * <p>
 * <b>관리자 화면의 주소는 적지 않는다.</b> 누구나 읽는 파일이라 주소가 드러난다. 관리자 화면은 {@code X-Robots-Tag: noindex}로 색인을 막는다. JS와 CSS는 막지
 * 않는다(검색엔진이 화면을 그리는 데 필요하다).
 */
public final class Robots {

    /**
     * 알려진 AI 크롤러의 User-Agent 이름. 학습용 수집 봇과, AI 검색이나 사용자의 요청으로 페이지를 읽는 봇({@code OAI-SearchBot}, {@code ChatGPT-User} 등)이
     * 함께 있다. 코어가 관리하고 릴리스 때 갱신한다. {@code Google-Extended}와 {@code Applebot-Extended}는 AI 학습 사용 여부만 정하고 검색 색인에는 영향이 없다.
     *
     * <p>
     * 이름을 각 회사의 공식 문서로 확인했다(2026-12-26).
     * <ul>
     * <li>OpenAI: https://developers.openai.com/api/docs/bots
     * <li>Anthropic: https://support.claude.com/en/articles/8896518
     * <li>Google: https://developers.google.com/crawling/docs/crawlers-fetchers/google-common-crawlers
     * <li>Meta: https://developers.facebook.com/docs/sharing/webmasters/web-crawlers
     * <li>Amazon: https://developer.amazon.com/amazonbot
     * <li>Apple: https://support.apple.com/en-us/119829
     * <li>Perplexity: https://docs.perplexity.ai/guides/bots
     * <li>Mistral AI: https://docs.mistral.ai/robots
     * <li>DuckDuckGo: https://duckduckgo.com/duckduckgo-help-pages/results/duckassistbot
     * <li>Common Crawl: https://commoncrawl.org/ccbot
     * <li>Webz.io: https://webz.io/bot.html ({@code Omgilibot}의 뒤를 {@code Webzio}와 {@code Webzio-extended}가 잇는다)
     * </ul>
     * {@code anthropic-ai}, {@code cohere-ai}, {@code Bytespider}, {@code Diffbot}, {@code ImagesiftBot},
     * {@code Timpibot}, {@code YouBot}은 이름을 적은 공식 문서를 찾지 못했다. 남겨도 해가 없어 둔다.
     *
     * <p>
     * 일부러 넣지 않은 이름: 검색엔진의 봇({@code Googlebot}, {@code Applebot} 등. 막으면 검색에서 빠진다), 링크 미리
     * 보기({@code facebookexternalhit}), 광고주가 신청한 광고 페이지를 보는 {@code OAI-AdsBot}과 {@code meta-externalads}, 사이트 주인이 요청해야
     * 오는 {@code Google-CloudVertexBot}, 사용자를 대신해 화면을 조작하는 브라우저 {@code Claude-Agent}(문서에 robots.txt를 따른다는 말이 없다).
     */
    public static final List<String> AI_CRAWLERS = List.of("GPTBot", "ChatGPT-User", "OAI-SearchBot", "ClaudeBot",
            "Claude-User", "Claude-SearchBot", "anthropic-ai", "CCBot", "Google-Extended", "Applebot-Extended",
            "Bytespider", "PerplexityBot", "Perplexity-User", "meta-externalagent", "meta-externalfetcher",
            "meta-webindexer", "Amazonbot", "Amzn-SearchBot", "Amzn-User", "MistralAI-Training", "MistralAI-Index",
            "MistralAI-User", "DuckAssistBot", "cohere-ai", "Diffbot", "ImagesiftBot", "Omgilibot", "Webzio",
            "Webzio-extended", "Timpibot", "YouBot");

    private Robots() {
    }

    /**
     * {@code robots.txt}의 글자.
     *
     * @param indexing
     *            검색엔진 색인을 받는지. 받지 않으면(운영 전 임시 도메인) 모두 막는다
     * @param aiCrawlers
     *            AI 크롤러를 어떻게 대할지
     * @param baseUrl
     *            사이트 주소(끝의 빗금 없이)
     */
    public static String text(boolean indexing, AiCrawlerPolicy aiCrawlers, String baseUrl) {
        StringBuilder text = new StringBuilder();
        if (!indexing) {
            return text.append("User-agent: *\nDisallow: /\n")
                    .toString();
        }
        text.append("User-agent: *\nDisallow: /api/\n");
        if (aiCrawlers == AiCrawlerPolicy.BLOCK) {
            text.append('\n');
            for (String crawler : AI_CRAWLERS) {
                text.append("User-agent: ")
                        .append(crawler)
                        .append('\n');
            }
            text.append("Disallow: /\n");
        }
        return text.append("\nSitemap: ")
                .append(baseUrl)
                .append("/sitemap.xml\n")
                .toString();
    }
}
