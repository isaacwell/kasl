package dev.isaacwell.kasl.comment.internal;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 댓글 글자의 정규화와 링크 찾기. 저장은 글자 그대로이고 HTML로 해석하지 않는다.
 *
 * <p>
 * 링크 찾기는 화면의 함수({@code @isaacwell/kasl/comment}의 {@code findLinks})와 같은 규칙이고, 두 쪽의 테스트가 같은 테스트 표
 * ({@code frontend/packages/kasl/test/fixtures/comment-links.json})를 읽는다.
 */
public final class CommentTexts {

    /** 방향 바꿈 글자(U+202A~202E, U+2066~2069)와 줄바꿈·탭이 아닌 제어 글자. */
    private static final Pattern UNSAFE = Pattern.compile("[\\u202A-\\u202E\\u2066-\\u2069]|[\\p{Cc}&&[^\\n\\t]]");

    /** 닉네임에 쓸 수 없는 글자: 제어 글자, 방향 바꿈 글자, 폭 없는 글자. */
    private static final Pattern NICKNAME_UNSAFE = Pattern.compile("[\\p{Cc}\\p{Cf}]");

    private static final Pattern BLANK_LINES = Pattern.compile("\\n[ \\t]*\\n(?:[ \\t]*\\n)+");

    /** 링크 후보: http(s)://로 시작해 공백·꺾쇠·따옴표 앞까지. */
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"']+", Pattern.CASE_INSENSITIVE);

    /** 링크 끝에서 떼는 글자. */
    private static final String TRAILING = ".,)";

    private CommentTexts() {
    }

    /**
     * 본문을 정규화한다: NFC, 줄바꿈 통일, 줄바꿈·탭 밖의 제어 글자와 방향 바꿈 글자 제거, 이어진 빈 줄은 한 줄로, 앞뒤 공백 제거.
     */
    public static String body(String raw) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        text = UNSAFE.matcher(text)
                .replaceAll("");
        text = BLANK_LINES.matcher(text)
                .replaceAll("\n\n");
        return text.strip();
    }

    /**
     * 닉네임을 정규화한다(NFC, 앞뒤 공백 제거). 쓸 수 없는 글자가 있으면 빈 글자를 돌려준다(길이 검사에서 걸린다).
     */
    public static String nickname(String raw) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC)
                .strip();
        return NICKNAME_UNSAFE.matcher(text)
                .find() ? "" : text;
    }

    /**
     * 본문에서 링크로 그릴 주소들. http·https이고 호스트가 있는 것만, 끝의 {@code . , )}는 뺀다. {@code javascript:}, {@code data:}, 상대 주소,
     * {@code www.}만 있는 글은 링크가 아니다.
     */
    public static List<String> links(String body) {
        List<String> links = new ArrayList<>();
        Matcher matcher = LINK.matcher(body);
        while (matcher.find()) {
            String candidate = matcher.group();
            while (!candidate.isEmpty() && TRAILING.indexOf(candidate.charAt(candidate.length() - 1)) >= 0) {
                candidate = candidate.substring(0, candidate.length() - 1);
            }
            if (isWebLink(candidate)) {
                links.add(candidate);
            }
        }
        return links;
    }

    private static boolean isWebLink(String candidate) {
        try {
            URI uri = new URI(candidate);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    && host != null && !host.isEmpty();
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
