package dev.isaacwell.kasl.core;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 사용자가 넣은 검색어를 SQL {@code LIKE} 패턴으로 바꾼다.
 *
 * <p>
 * 검색어의 {@code %}와 {@code _}를 그대로 넣으면 와일드카드로 동작해 {@code %%%%} 같은 값으로 DB에 무거운 검색을 시킬 수 있다. 이 클래스가 글자 그대로 찾도록 이스케이프하고 길이를
 * 제한한다. 쿼리에는 {@code ESCAPE '\'}를 함께 적는다.
 *
 * <pre>
 * &#64;Query("select n from Notice n where lower(n.title) like lower(:pattern) escape '\\'")
 * Page&lt;Notice&gt; search(String pattern, Pageable pageable);
 *
 * Optional&lt;String&gt; pattern = SearchPattern.contains(q);
 * </pre>
 *
 * <p>
 * 검색어를 받는 공개 API는 쿼리 이름을 {@value #PARAMETER}로 쓴다. 이 이름이 있는 요청에 검색용 횟수 제한이 걸린다.
 */
public final class SearchPattern {

    /** 검색어의 쿼리 이름. */
    public static final String PARAMETER = "q";

    /** 검색어의 최대 길이(글자 수). 넘는 부분은 잘라 낸다. */
    public static final int MAX_LENGTH = 100;

    /**
     * 검색 결과 목록의 제목에 넣는 검색어의 최대 길이(글자 수). 넘으면 잘라 "…"을 붙인다. 화면 쪽({@code searchTitleQuery})과 같은 값이다.
     */
    public static final int TITLE_LENGTH = 30;

    /** {@code LIKE}의 이스케이프 글자. */
    public static final char ESCAPE = '\\';

    private SearchPattern() {
    }

    /**
     * 검색어를 다듬는다: 앞뒤 공백을 떼고, 이어진 공백을 하나로 줄이고, {@value #MAX_LENGTH}자로 자른다. 남는 글자가 없으면 빈 값.
     */
    public static Optional<String> normalize(@Nullable String query) {
        if (query == null) {
            return Optional.empty();
        }
        String collapsed = query.strip()
                .replaceAll("\\s+", " ");
        if (collapsed.isEmpty()) {
            return Optional.empty();
        }
        if (collapsed.codePointCount(0, collapsed.length()) > MAX_LENGTH) {
            collapsed = collapsed.substring(0, collapsed.offsetByCodePoints(0, MAX_LENGTH))
                    .stripTrailing();
        }
        return Optional.of(collapsed);
    }

    /**
     * 제목에 넣을 검색어: {@link #normalize}로 다듬고 제어 문자({@code \p{Cc}})를 지워 앞뒤 공백을 다시 뗀 뒤 {@value #TITLE_LENGTH}자에서 잘라 "…"을
     * 붙인다. 남는 글자가 없으면 빈 값. HTML 이스케이프는 하지 않는다(첫 HTML이 넣을 때 한다). 화면의 {@code searchTitleQuery}와 같은 규칙이다.
     */
    public static Optional<String> forTitle(@Nullable String query) {
        return normalize(query).map(text -> text.replaceAll("\\p{Cc}", "")
                .strip())
                .filter(text -> !text.isEmpty())
                .map(text -> {
                    if (text.codePointCount(0, text.length()) <= TITLE_LENGTH) {
                        return text;
                    }
                    return text.substring(0, text.offsetByCodePoints(0, TITLE_LENGTH))
                            .stripTrailing() + "…";
                });
    }

    /**
     * "포함" 검색 패턴({@code %검색어%}). 검색어가 비어 있으면 빈 값이고, 그때는 검색 조건을 걸지 않는다.
     */
    public static Optional<String> contains(@Nullable String query) {
        return normalize(query).map(text -> "%" + escape(text) + "%");
    }

    /**
     * "시작" 검색 패턴({@code 검색어%}). 인덱스를 탈 수 있다.
     */
    public static Optional<String> startsWith(@Nullable String query) {
        return normalize(query).map(text -> escape(text) + "%");
    }

    /**
     * {@code LIKE}의 특수 글자({@code \}, {@code %}, {@code _})를 글자 그대로 찾도록 이스케이프한다.
     */
    public static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 8);
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == ESCAPE || character == '%' || character == '_') {
                escaped.append(ESCAPE);
            }
            escaped.append(character);
        }
        return escaped.toString();
    }
}
