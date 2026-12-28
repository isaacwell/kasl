package dev.isaacwell.kasl.web;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jspecify.annotations.Nullable;

/**
 * 피드의 글 하나 ({@link RssFeedProvider}).
 *
 * @param path
 *            글의 공개 주소(언어 접두어 제외, 예: {@code /notices/12}). 코어가 사이트 주소와 언어 접두어를 붙인다
 * @param title
 *            제목
 * @param summary
 *            요약(평문). 본문 전체를 싣지 않는다
 * @param publishedAt
 *            공개 시각({@code pubDate})
 * @param categories
 *            분류(태그). 없으면 빈 목록
 */
public record RssItem(String path, String title, String summary, @Nullable Instant publishedAt,
        List<String> categories) {

    /** 본문에서 만드는 요약의 최대 길이(코드 포인트). */
    public static final int SUMMARY_LENGTH = 200;

    private static final Pattern SPACES = Pattern.compile("\\s+");

    public RssItem {
        if (!path.startsWith("/")) {
            throw new IllegalArgumentException("글의 주소는 /로 시작해야 합니다: " + path);
        }
        categories = List.copyOf(categories);
    }

    /**
     * 저장된 본문 HTML의 앞부분을 평문 요약으로 만든다: 태그를 지우고(동영상 대본 등 본문 밖의 덧붙임은 뺀다), 공백을 줄이고, {@value #SUMMARY_LENGTH}자에서 잘라 "…"을 붙인다.
     */
    public static String summaryOf(String html) {
        Document document = Jsoup.parseBodyFragment(html);
        document.select("[data-kasl-video], script, style, template")
                .remove();
        String text = SPACES.matcher(document.body()
                .text())
                .replaceAll(" ")
                .strip();
        if (text.codePointCount(0, text.length()) <= SUMMARY_LENGTH) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, SUMMARY_LENGTH))
                .stripTrailing() + "…";
    }
}
