package dev.isaacwell.kasl.html;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 본문 저장본(정화된 HTML)의 글자. 본문을 검색하거나 발췌하는 곳이 모두 이 규칙을 쓴다: 태그를 걷고, 저장할 때 {@code HtmlWriter}가 이름으로 바꿔 적은 글자(앤드 기호, 꺾쇠, 줄바꿈
 * 없는 공백)를 되돌리고, 이어진 공백을 하나로 모은다(검색어도 {@code SearchPattern}이 그렇게 다듬는다). 되돌리지 않으면 {@code R&D}를 찾지 못하고, "nbsp"나 태그 이름으로
 * 찾으면 그 글자가 없는 글이 나온다.
 *
 * <p>
 * DB에서 비교할 때는 {@link #sql}(SQL 글)이나 {@link #expression}(Criteria), 이미 읽은 글에는 {@link #of}를 쓴다. 셋은 같은 결과를 낸다.
 */
@ModuleApi
public final class BodyText {

    private static final String TAG = "<[^>]*>";

    private static final Pattern TAGS = Pattern.compile(TAG);

    private static final String SPACE = "\\s+";

    private static final Pattern SPACES = Pattern.compile(SPACE);

    /** 되돌릴 글자. 앤드 기호는 마지막에 되돌린다: 먼저 되돌리면 본문에 글자로 적은 꺾쇠 참조까지 꺾쇠가 된다. */
    private static final List<Reference> REFERENCES = List.of(new Reference("&nbsp;", " "),
            new Reference("&lt;", "<"), new Reference("&gt;", ">"), new Reference("&amp;", "&"));

    private BodyText() {
    }

    private record Reference(String name, String character) {
    }

    /** 저장본의 글자. 태그가 있던 자리는 공백이다. */
    public static String of(String html) {
        String text = TAGS.matcher(html)
                .replaceAll(" ");
        for (Reference reference : REFERENCES) {
            text = text.replace(reference.name(), reference.character());
        }
        return SPACES.matcher(text)
                .replaceAll(" ");
    }

    /**
     * 저장본 열의 글자를 내는 SQL.
     *
     * @param column
     *            저장본 열({@code t.body}). 코드에 적은 이름만 준다(그대로 SQL에 들어간다)
     */
    public static String sql(String column) {
        String text = "regexp_replace(" + column + ", '" + TAG + "', ' ', 'g')";
        for (Reference reference : REFERENCES) {
            text = "replace(" + text + ", '" + reference.name() + "', '" + reference.character() + "')";
        }
        return "regexp_replace(" + text + ", '" + SPACE + "', ' ', 'g')";
    }

    /** 저장본 열의 글자를 내는 Criteria 식. */
    public static Expression<String> expression(CriteriaBuilder builder, Expression<String> column) {
        Expression<String> text = builder.function("regexp_replace", String.class, column, builder.literal(TAG),
                builder.literal(" "), builder.literal("g"));
        for (Reference reference : REFERENCES) {
            text = builder.function("replace", String.class, text, builder.literal(reference.name()), builder.literal(
                    reference.character()));
        }
        return builder.function("regexp_replace", String.class, text, builder.literal(SPACE), builder.literal(" "),
                builder
                        .literal("g"));
    }
}
