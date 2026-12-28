package dev.isaacwell.kasl.html;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 본문에 넣을 수 있는 동영상 출처 하나. 코어는 YouTube(쿠키 없는 주소)와 Vimeo를 알고, 사이트는 이 타입의 빈으로 출처를 더할 수 있다.
 *
 * <p>
 * 등록만으로 쓸 수 있는 것은 아니다. 삽입 주소의 출처가 {@code kasl.html.embed-origins}에 있어야 한다. 그 목록이 CSP의 {@code frame-src}와 같은 설정이기 때문이다.
 *
 * @param id
 *            저장본의 {@code data-kasl-video} 값 (예: {@code youtube})
 * @param label
 *            화면에 보일 이름
 * @param origin
 *            삽입 주소의 출처 (예: {@code https://www.youtube-nocookie.com})
 * @param embedPath
 *            삽입 주소의 경로. {@code {id}} 자리에 영상 id가 들어간다 (예: {@code /embed/{id}})
 * @param urlPatterns
 *            동영상 주소에서 id를 뽑는 정규식(첫 번째 묶음이 id). 에디터의 입력 칸이 쓴다
 */
public record VideoProvider(String id, String label, String origin, String embedPath, List<String> urlPatterns) {

    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9]{1,31}");

    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public VideoProvider {
        if (!ID.matcher(id)
                .matches()) {
            throw new IllegalArgumentException("동영상 출처 이름은 소문자로 시작하는 영문 소문자와 숫자 2~32자입니다: " + id);
        }
        if (!embedPath.startsWith("/") || !embedPath.contains("{id}")) {
            throw new IllegalArgumentException("삽입 경로는 /로 시작하고 {id}를 담아야 합니다: " + embedPath);
        }
        urlPatterns = List.copyOf(urlPatterns);
    }

    /**
     * 출처 이름의 형식이 맞는지.
     */
    public static boolean isProviderId(String value) {
        return ID.matcher(value)
                .matches();
    }

    /**
     * 영상 id의 형식이 맞는지. 주소에 그대로 들어가므로 영문·숫자·밑줄·붙임표만 받는다.
     */
    public static boolean isVideoId(String value) {
        return VIDEO_ID.matcher(value)
                .matches();
    }

    /**
     * 이 영상의 삽입 주소({@code iframe}의 {@code src}).
     *
     * @throws IllegalArgumentException
     *             영상 id의 형식이 맞지 않을 때
     */
    public String embedUrl(String videoId) {
        if (!isVideoId(videoId)) {
            throw new IllegalArgumentException("영상 id의 형식이 맞지 않습니다");
        }
        return origin + embedPath.replace("{id}", videoId);
    }
}
