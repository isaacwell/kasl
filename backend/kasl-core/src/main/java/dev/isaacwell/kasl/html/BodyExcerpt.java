package dev.isaacwell.kasl.html;

import java.text.BreakIterator;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/**
 * 본문 저장본의 발췌. 목록의 요약, 검색 색인, 메일의 짧은 소개처럼 본문의 앞부분을 글자로만 사용할 때 호출한다.
 *
 * <p>
 * 사이트가 정규식으로 태그를 제거하면 저장할 때 변환된 기호(앰퍼샌드, 부등호)가 그대로 남고, 저장 형식이 변경되면 결과도 달라진다.
 */
public final class BodyExcerpt {

    private static final Pattern SPACES = Pattern.compile("\\s+");

    private static final String ELLIPSIS = "…";

    private BodyExcerpt() {
    }

    /**
     * 저장본의 앞부분을 글자로 반환한다. 태그를 제거하고(동영상의 제목·대본은 포함하지 않는다) 연속된 공백을 하나로 줄인다. 길면 잘라서 끝에 "…"을 붙이며, 이모지나 결합 문자를 사용한 글자의 중간에서는
     * 자르지 않는다.
     *
     * <p>
     * 결과는 <b>HTML이 아니라 글자</b>다. HTML에 넣을 때는 이스케이프한다(React와 코어의 메일 틀은 자동으로 이스케이프한다).
     *
     * @param savedHtml
     *            본문 저장본({@code bodies.save}가 반환한 값)
     * @param maxLength
     *            결과의 최대 길이. "…"을 포함한 {@link String#length()}가 이 값을 넘지 않는다. 1 이상
     * @return 발췌. 본문에 글자가 없으면(이미지만 있는 글 등) 빈 문자열
     * @throws IllegalArgumentException
     *             최대 길이가 1보다 작을 때
     */
    public static String of(String savedHtml, int maxLength) {
        if (maxLength < 1) {
            throw new IllegalArgumentException("발췌의 최대 길이는 1 이상이어야 합니다: " + maxLength);
        }
        Document document = Jsoup.parseBodyFragment(savedHtml);
        document.select("[data-kasl-video], script, style, template")
                .remove();
        String text = SPACES.matcher(document.body()
                .text())
                .replaceAll(" ")
                .strip();
        if (text.length() <= maxLength) {
            return text;
        }
        BreakIterator characters = BreakIterator.getCharacterInstance(Locale.ROOT);
        characters.setText(text);
        int limit = maxLength - ELLIPSIS.length();
        int end = characters.isBoundary(limit) ? limit : characters.preceding(limit);
        return text.substring(0, end)
                .stripTrailing() + ELLIPSIS;
    }
}
