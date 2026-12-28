package dev.isaacwell.kasl.web;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * sitemap의 주소 하나.
 *
 * @param path
 *            주소(언어 접두어 제외, 예: {@code /notices/12}). 코어가 사이트 주소와 언어 접두어를 붙인다
 * @param lastModified
 *            마지막으로 고친 시각. 모르면 {@code null}
 * @param translationKey
 *            번역 묶음의 값. 같은 값을 가진 다른 언어의 주소끼리 {@code hreflang} 대체 주소로 묶는다. 번역이 없으면 {@code null}
 */
public record SitemapEntry(String path, @Nullable Instant lastModified, @Nullable String translationKey) {

    /**
     * 사이트 안의 주소만 받는다.
     */
    public SitemapEntry {
        if (!path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalArgumentException("sitemap의 주소는 /로 시작해야 합니다: " + path);
        }
    }

    /**
     * 번역 묶음이 없는 주소.
     */
    public static SitemapEntry of(String path, @Nullable Instant lastModified) {
        return new SitemapEntry(path, lastModified, null);
    }
}
