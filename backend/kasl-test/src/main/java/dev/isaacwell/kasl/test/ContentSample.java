package dev.isaacwell.kasl.test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

/**
 * 계약 테스트가 기능에 넣는 견본 글 하나: 제목, 본문(에디터가 보내는 모양), 언어. 기능의 테스트는 이 값을 자기 요청 모양으로 옮기는 방법만 알려 준다.
 *
 * <p>
 * 값은 모두 가상이다(운영 데이터를 쓰지 않는다). 제목에는 한글, 이모지, 아주 긴 글을 일부러 넣는다.
 *
 * @param title
 *            제목. 테스트끼리 겹치지 않게 끝에 순번이 붙는다
 * @param body
 *            본문({@code BodyRequest}의 JSON 모양: {@code html}, {@code images}). 본문이 없는 기능은 쓰지 않는다
 * @param locale
 *            글의 언어. {@code null}이면 기본 언어
 */
public record ContentSample(String title, Map<String, Object> body, @Nullable String locale) {

    private static final AtomicLong SEQUENCE = new AtomicLong();

    /** 한글 제목. */
    public static ContentSample korean() {
        return titled("하반기 사업 설명회 안내");
    }

    /** 이모지와 기호가 든 제목. */
    public static ContentSample emoji() {
        return titled("🎉 개관 10주년 <행사> & \"초대\"");
    }

    /** 아주 긴 제목(150자 안팎). */
    public static ContentSample veryLong() {
        return titled("아주 긴 제목 ".repeat(20)
                .strip());
    }

    /**
     * 이 제목으로 시작하는 견본. 본문은 문단 하나다.
     */
    public static ContentSample titled(String title) {
        return new ContentSample(title + " " + SEQUENCE.incrementAndGet() + "번", body("<p>본문입니다.</p>", List.of()),
                null);
    }

    /** 본문을 바꾼다. */
    public ContentSample withBody(String html) {
        return new ContentSample(title, body(html, List.of()), locale);
    }

    /**
     * 본문에 이미지 하나를 넣고 그 설명을 함께 보낸다.
     *
     * @param altState
     *            {@code DESCRIBED}, {@code DECORATIVE}, {@code REQUESTED}
     * @param alt
     *            대체 텍스트({@code DESCRIBED}일 때)
     */
    public ContentSample withImage(String fileId, String altState, @Nullable String alt) {
        Map<String, Object> image = new LinkedHashMap<>();
        image.put("fileId", fileId);
        image.put("altState", altState);
        if (alt != null) {
            image.put("alt", alt);
        }
        return new ContentSample(title, body("<p>사진이 있는 글</p><img data-kasl-file=\"" + fileId + "\">", List.of(image)),
                locale);
    }

    /** 언어를 바꾼다. */
    public ContentSample inLocale(String tag) {
        return new ContentSample(title, body, tag);
    }

    /** 제목만 바꾼다(순번은 새로 붙는다). */
    public ContentSample retitled(String newTitle) {
        return new ContentSample(newTitle + " " + SEQUENCE.incrementAndGet() + "번", body, locale);
    }

    private static Map<String, Object> body(String html, List<Map<String, Object>> images) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("html", html);
        body.put("images", new ArrayList<>(images));
        return body;
    }
}
