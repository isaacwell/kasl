package dev.isaacwell.kasl.web.internal;

/**
 * 첫 HTML·sitemap에 DB 값을 끼워 넣을 때 쓰는 이스케이프.
 *
 * <p>
 * 서버가 값을 HTML 문자열에 직접 넣는 곳은 코어의 첫 HTML 템플릿 하나뿐이고, 그 HTML 템플릿은 값을 넣을 때 반드시 이 클래스의 메소드를 거친다. 한 군데라도 빠뜨리면 글 제목 하나가 모든 방문자의
 * 브라우저에서 스크립트로 실행된다(저장형 XSS).
 */
public final class HtmlEscape {

    private static final char LINE_SEPARATOR = (char) 0x2028;

    private static final char PARAGRAPH_SEPARATOR = (char) 0x2029;

    private HtmlEscape() {
    }

    /**
     * 요소 안의 글자와 속성 값에 함께 쓰는 이스케이프. 속성은 언제나 큰따옴표로 감싸 쓴다. 작은따옴표와 역따옴표까지 바꿔, 따옴표 종류를 잘못 쓴 HTML 템플릿에서도 속성이 닫히지 않게 한다.
     */
    public static String html(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                case '`' -> escaped.append("&#96;");
                default -> {
                    // XML과 HTML에 쓸 수 없는 제어 문자는 버린다(탭과 줄바꿈은 둔다).
                    if (character >= 0x20 || character == '\t' || character == '\n' || character == '\r') {
                        escaped.append(character);
                    }
                }
            }
        }
        return escaped.toString();
    }

    /**
     * {@code <script type="application/json">} 안에 넣을 JSON을 태그 밖으로 나가지 못하게 바꾼다. JSON으로는 문제없는 문자열
     * {@code </script><script>…}가 태그를 닫아 버리므로, {@code <}, {@code >}, {@code &}를 유니코드 이스케이프로 바꾼다. U+2028·U+2029도 바꾼다(일부
     * 처리기가 줄바꿈으로 읽는다). 이 글자들은 JSON에서 문자열 안에만 나오므로 바꿔도 값이 달라지지 않는다.
     *
     * @param json
     *            JSON 변환기가 쓴 글자
     */
    public static String jsonForScript(String json) {
        StringBuilder escaped = new StringBuilder(json.length() + 16);
        for (int index = 0; index < json.length(); index++) {
            char character = json.charAt(index);
            switch (character) {
                case '<' -> escaped.append("\\u003c");
                case '>' -> escaped.append("\\u003e");
                case '&' -> escaped.append("\\u0026");
                case LINE_SEPARATOR -> escaped.append("\\u2028");
                case PARAGRAPH_SEPARATOR -> escaped.append("\\u2029");
                default -> escaped.append(character);
            }
        }
        return escaped.toString();
    }
}
