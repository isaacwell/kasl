package org.example.demo;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 첫 HTML을 읽는 테스트 도우미: 서버가 넣은 초기 데이터({@code <script id="kasl-data">})를 꺼낸다.
 */
public final class DemoFirstHtml {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final Pattern INITIAL_DATA = Pattern
            .compile("<script type=\"application/json\" id=\"kasl-data\">(.*?)</script>", Pattern.DOTALL);

    private DemoFirstHtml() {
    }

    /**
     * 첫 HTML의 초기 데이터에서 그 API 주소의 응답을 꺼낸다. 없으면 {@code null}.
     */
    public static @Nullable JsonNode initialData(String html, String apiUrl) {
        Matcher matcher = INITIAL_DATA.matcher(html);
        if (!matcher.find()) {
            return null;
        }
        for (JsonNode query : JSON.readTree(matcher.group(1))
                .path("queries")) {
            if (apiUrl.equals(query.path("url")
                    .asString(""))) {
                return query.get("data");
            }
        }
        return null;
    }
}
