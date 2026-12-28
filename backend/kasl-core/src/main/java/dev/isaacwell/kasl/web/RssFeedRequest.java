package dev.isaacwell.kasl.web;

import java.util.Locale;
import java.util.Map;

/**
 * 피드 요청 하나 ({@link RssFeedProvider}).
 *
 * @param pattern
 *            맞은 목록 주소 패턴(언어 접두어 제외)
 * @param params
 *            주소의 자리 값(풀린 글자). 예: {@code /boards/:slug}의 {@code slug}
 * @param locale
 *            주소의 언어
 */
public record RssFeedRequest(String pattern, Map<String, String> params, Locale locale) {

    public RssFeedRequest {
        params = Map.copyOf(params);
    }

    /**
     * 자리 값. 없으면 빈 글자.
     */
    public String param(String name) {
        return params.getOrDefault(name, "");
    }
}
