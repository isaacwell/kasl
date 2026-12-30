package dev.isaacwell.kasl.web;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 첫 HTML을 만들 주소 하나. 코어가 프론트의 라우트 목록으로 주소를 풀어 {@link PublicPageProvider}에 넘긴다.
 *
 * @param pattern
 *            맞은 주소 패턴(언어 접두어 제외, 예: {@code /notices/:id})
 * @param params
 *            패턴의 자리 값(예: {@code id} → {@code 12})
 * @param locale
 *            주소의 언어(접두어가 정한다)
 * @param defaultLocale
 *            그 언어가 기본 언어인지. 기본 언어가 아니면 API 주소에 {@code locale}이 붙는다
 * @param query
 *            주소의 쿼리(쪽 번호, 검색어)
 */
public record PublicPageRequest(String pattern, Map<String, String> params, Locale locale, boolean defaultLocale,
        Map<String, List<String>> query) {

    private static final int MAX_PAGE = 10_000;

    /**
     * 맵을 바뀌지 않게 복사한다.
     */
    public PublicPageRequest {
        params = Map.copyOf(params);
        query = Map.copyOf(query);
    }

    /**
     * 자리 값. 패턴에 없는 이름이면 빈 글자다.
     */
    public String param(String name) {
        return params.getOrDefault(name, "");
    }

    /**
     * 숫자인 자리 값(글의 id). 숫자가 아니면 빈 값이다(없는 주소로 답하면 된다).
     */
    public Optional<Long> longParam(String name) {
        String value = param(name);
        if (value.isEmpty() || value.length() > 18 || !value.chars()
                .allMatch(character -> character >= '0' && character <= '9')) {
            return Optional.empty();
        }
        return Optional.of(Long.parseLong(value));
    }

    /**
     * 쿼리의 첫 값.
     */
    public Optional<String> queryValue(String name) {
        List<String> values = query.get(name);
        if (values == null || values.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(values.get(0));
    }

    /**
     * 쿼리 {@code page}의 쪽 번호(1부터). 없거나 틀린 값이면 1이다.
     */
    public int pageNumber() {
        String value = queryValue("page").orElse("");
        if (value.isEmpty() || value.length() > 5 || !value.chars()
                .allMatch(character -> character >= '0' && character <= '9')) {
            return 1;
        }
        return Math.clamp(Integer.parseInt(value), 1, MAX_PAGE);
    }

    /**
     * 초기 데이터에 적을 공개 API 주소를 만든다. 화면의 {@code useQuery}가 같은 주소를 불러야 캐시를 함께 쓴다: 쿼리를 이름 순서로 정렬하고, 기본 언어가 아니면
     * {@code locale=<BCP 47>}을 붙인다(프론트의 {@code localizedApiUrl}·{@code apiKey}와 같은 규칙).
     *
     * @param path
     *            API 경로(예: {@code /api/public/notices/12}). 선택 모듈이 내주는 주소처럼 쿼리가 이미 붙어 있으면({@code ?board=notice}) 그 쿼리도
     *            함께 정렬한다
     * @param queryPairs
     *            쿼리의 이름과 값을 번갈아 적는다(예: {@code "page", "2"})
     */
    public String apiUrl(String path, String... queryPairs) {
        if (queryPairs.length % 2 != 0) {
            throw new IllegalArgumentException("쿼리는 이름과 값을 쌍으로 넘기세요");
        }
        Map<String, String> sorted = new TreeMap<>();
        int queryStart = path.indexOf('?');
        String base = queryStart < 0 ? path : path.substring(0, queryStart);
        if (queryStart >= 0) {
            for (String part : path.substring(queryStart + 1)
                    .split("&", -1)) {
                if (part.isEmpty()) {
                    continue;
                }
                String[] pair = part.split("=", 2);
                sorted.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        pair.length == 1 ? "" : URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
            }
        }
        for (int index = 0; index < queryPairs.length; index += 2) {
            sorted.put(queryPairs[index], queryPairs[index + 1]);
        }
        if (!defaultLocale) {
            sorted.put("locale", locale.toLanguageTag());
        }
        if (sorted.isEmpty()) {
            return base;
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            parts.add(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8) + "="
                    + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        return base + "?" + String.join("&", parts);
    }
}
