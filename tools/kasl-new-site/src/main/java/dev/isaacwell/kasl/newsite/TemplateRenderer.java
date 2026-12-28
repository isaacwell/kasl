package dev.isaacwell.kasl.newsite;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 템플릿 파일을 채운다. 하는 일은 둘뿐이다(조건문, 반복, 필터가 없다):
 *
 * <ul>
 * <li>이름이 {@code .tmpl}로 끝나는 파일의 {@code {{이름}}}을 값으로 바꾸고 {@code .tmpl}을 뗀다. 다른 파일은 그대로 둔다(CI 워크플로의 {@code ${{ … }}}도
 * 그대로다).</li>
 * <li>경로의 세그먼트 {@code __package__}를 Java 패키지의 폴더({@code kr/or/example})로 바꾼다.</li>
 * </ul>
 *
 * 모르는 이름이나 {@code {{이름}}} 형식이 아닌 <code>{{</code>가 있으면 실패한다({@link TemplateException}): 템플릿 파일의 오타가 사이트에 그대로 들어가지 않게 한다.
 */
public final class TemplateRenderer {

    /** 템플릿 파일의 접미어. */
    public static final String SUFFIX = ".tmpl";

    /** 패키지 폴더로 바뀌는 경로의 세그먼트. */
    public static final String PACKAGE_SEGMENT = "__package__";

    private static final Pattern VARIABLE = Pattern.compile("\\{\\{([a-z][a-z0-9_]*)\\}\\}");

    private TemplateRenderer() {
    }

    /** 템플릿 파일인가. */
    public static boolean isTemplate(String path) {
        return path.endsWith(SUFFIX);
    }

    /**
     * {@code {{이름}}}을 값으로 바꾼다.
     *
     * @param path
     *            오류 문구에 쓸 파일 경로
     * @throws TemplateException
     *             모르는 이름이 있거나 {@code {{이름}}} 형식이 아닌 <code>{{</code>가 있을 때. 채운 값 안의 <code>{{</code>는 보지 않는다
     */
    public static String render(String path, String text, Map<String, String> values) {
        StringBuilder out = new StringBuilder(text.length());
        Matcher matcher = VARIABLE.matcher(text);
        int last = 0;
        while (matcher.find()) {
            checkLiteral(path, text, last, matcher.start());
            String name = matcher.group(1);
            String value = values.get(name);
            if (value == null) {
                throw new TemplateException(path + ": 모르는 이름 {{" + name + "}} (줄 " + line(text, matcher.start()) + ")");
            }
            out.append(text, last, matcher.start())
                    .append(value);
            last = matcher.end();
        }
        checkLiteral(path, text, last, text.length());
        out.append(text, last, text.length());
        return out.toString();
    }

    /** 템플릿 파일의 경로를 사이트의 경로로: {@code __package__} 세그먼트를 패키지 폴더로, 접미어 {@code .tmpl}을 뗀다. 경로 구분자는 {@code /}다. */
    public static String renderPath(String path, String packageName) {
        String packagePath = packageName.replace('.', '/');
        StringBuilder out = new StringBuilder();
        for (String segment : path.split("/", -1)) {
            if (!out.isEmpty()) {
                out.append('/');
            }
            out.append(segment.equals(PACKAGE_SEGMENT) ? packagePath : segment);
        }
        String result = out.toString();
        return isTemplate(result) ? result.substring(0, result.length() - SUFFIX.length()) : result;
    }

    private static void checkLiteral(String path, String text, int from, int to) {
        int index = text.indexOf("{{", from);
        if (index >= 0 && index < to) {
            throw new TemplateException(path + ": {{이름}} 모양이 아닌 {{가 남았습니다 (줄 " + line(text, index) + ")");
        }
    }

    private static int line(String text, int index) {
        int line = 1;
        for (int i = 0; i < index; i++) {
            if (text.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }
}
