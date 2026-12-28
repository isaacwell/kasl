package dev.isaacwell.kasl.html;

import dev.isaacwell.kasl.html.internal.HtmlCleaner;
import dev.isaacwell.kasl.html.internal.HtmlWriter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 본문 HTML 정화. 에디터가 보낸 본문을 <b>저장하기 전에 반드시</b> 거친다. 화면의 정리(붙여넣기, 에디터의 문서 구조)는 편의일 뿐이고 보안 경계는 여기다.
 *
 * <ul>
 * <li>허용 목록의 태그 22개와 그 속성만 남는다. {@code style}·{@code id}·{@code class}, 이벤트 속성, 스크립트, {@code iframe}은 결과에 쓸 길이 없다(지우는
 * 것이 아니라 허용한 것만으로 다시 만든다).
 * <li>링크는 {@code http(s)}, {@code mailto}, {@code tel}, 사이트 안 경로, 같은 페이지 안의 위치({@code #…})만. 그 밖의 주소는 글자만 남긴다. 새 창 링크에는
 * 언제나 {@code rel="noopener noreferrer"}가 붙는다.
 * <li>이미지는 파일 id만 가진다({@code <img data-kasl-file="…">}). 주소가 든 이미지는 뺀다. 그 파일을 이 글에 붙여도 되는지는 저장하는 쪽({@code HtmlBodies})이
 * 본다.
 * <li>글자 색은 {@code #rrggbb}만 받고, 본문 배경과의 대비가 기준(제목 2·3은 3:1, 그 밖은 4.5:1)에 못 미치면 빼고 문제로 알린다.
 * <li>글자는 버리지 않는다(숨긴 요소와 워드의 지운 글자는 뺀다). 에디터가 낸 저장본은 정화해도 달라지지 않는다.
 * </ul>
 *
 * <p>
 * HTML을 읽는 일은 jsoup(브라우저와 같은 규칙의 파서)에 맡기고 규칙은 직접 구현한다. 규칙이 태그 목록만이 아니라 구조(블록이 올 자리, 표의 모양)까지 정하기 때문이다.
 */
public final class HtmlSanitizer {

    /**
     * 정화 규칙 버전. 규칙을 바꿔 이미 저장된 글을 다시 정화해야 할 때 올린다. 글은 저장할 때의 값을 {@code html_sanitizer_version} 열에 적는다.
     */
    public static final int VERSION = 1;

    /** 받는 본문의 최대 길이(글자 수). 넘으면 정화하지 않고 거부한다. */
    public static final int MAX_LENGTH = 1_000_000;

    private static final Pattern IMAGE = Pattern.compile("<img data-kasl-file=\"([A-Za-z0-9_-]{1,64})\">");

    private final HtmlCleaner cleaner;

    /**
     * @param videoProviders
     *            허용하는 동영상 출처
     * @param lightBackground
     *            밝은 테마의 본문 배경({@code #rrggbb})
     */
    public HtmlSanitizer(VideoProviders videoProviders, String lightBackground) {
        this.cleaner = new HtmlCleaner(videoProviders, lightBackground);
    }

    /**
     * HTML을 정화한다.
     *
     * @param html
     *            에디터가 보낸 본문. {@code null}은 빈 본문이다
     * @throws IllegalArgumentException
     *             {@link #MAX_LENGTH}보다 길 때
     */
    public SanitizedHtml sanitize(@Nullable String html) {
        if (html == null || html.isBlank()) {
            return new SanitizedHtml("", VERSION, Map.of(), List.of(), 0);
        }
        if (html.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("본문이 너무 깁니다: " + html.length());
        }
        HtmlCleaner.Cleaned cleaned = cleaner.clean(html);
        return new SanitizedHtml(HtmlWriter.write(cleaned.nodes()), VERSION, cleaned.issues(), cleaned.fileIds(),
                cleaned.droppedImages());
    }

    /**
     * 정화된 저장본에 쓰인 이미지의 파일 id(나온 순서, 겹치지 않게). 정화하지 않은 HTML을 넘기면 안 된다: 저장본의 모양({@code <img data-kasl-file="…">})만 찾는다.
     */
    public static List<String> fileIds(String sanitizedHtml) {
        Set<String> ids = new LinkedHashSet<>();
        Matcher matcher = IMAGE.matcher(sanitizedHtml);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return new ArrayList<>(ids);
    }
}
