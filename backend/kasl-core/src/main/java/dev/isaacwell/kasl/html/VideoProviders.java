package dev.isaacwell.kasl.html;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 지금 쓸 수 있는 동영상 출처: 등록된 출처 가운데 삽입 주소의 출처가 {@code kasl.html.embed-origins}에 있는 것.
 *
 * <p>
 * 정화기는 여기에 없는 출처의 동영상을 받지 않고, 출력 함수는 여기에 없는 출처의 {@code iframe}을 내지 않는다(설정에서 뺀 출처는 이미 저장된 글에서도 대본만 나온다).
 */
public final class VideoProviders {

    private static final List<VideoProvider> BUILT_IN = List.of(
            new VideoProvider("youtube", "YouTube", "https://www.youtube-nocookie.com", "/embed/{id}",
                    List.of("^https?://(?:www\\.|m\\.)?youtube\\.com/watch\\?(?:.*&)?v=([A-Za-z0-9_-]{6,20})",
                            "^https?://youtu\\.be/([A-Za-z0-9_-]{6,20})",
                            "^https?://(?:www\\.)?youtube(?:-nocookie)?\\.com/(?:embed|shorts|live)/([A-Za-z0-9_-]{6,20})")),
            new VideoProvider("vimeo", "Vimeo", "https://player.vimeo.com", "/video/{id}",
                    List.of("^https?://(?:www\\.)?vimeo\\.com/([0-9]{1,20})",
                            "^https?://player\\.vimeo\\.com/video/([0-9]{1,20})")));

    private final Map<String, VideoProvider> allowed = new LinkedHashMap<>();

    /**
     * @param registered
     *            사이트나 모듈이 더한 출처. 코어의 출처와 이름이 같으면 등록한 쪽이 이긴다
     * @param embedOrigins
     *            삽입을 허용하는 출처({@code kasl.html.embed-origins})
     */
    public VideoProviders(List<VideoProvider> registered, List<String> embedOrigins) {
        Map<String, VideoProvider> known = new LinkedHashMap<>();
        for (VideoProvider provider : BUILT_IN) {
            known.put(provider.id(), provider);
        }
        for (VideoProvider provider : registered) {
            known.put(provider.id(), provider);
        }
        List<String> origins = new ArrayList<>();
        for (String origin : embedOrigins) {
            origins.add(stripSlash(origin));
        }
        for (VideoProvider provider : known.values()) {
            if (origins.contains(stripSlash(provider.origin()))) {
                allowed.put(provider.id(), provider);
            }
        }
    }

    /**
     * 쓸 수 있는 출처 전부.
     */
    public List<VideoProvider> all() {
        return List.copyOf(allowed.values());
    }

    /**
     * 이름으로 찾는다. 허용하지 않는 출처면 빈 값.
     */
    public Optional<VideoProvider> find(String id) {
        return Optional.ofNullable(allowed.get(id));
    }

    private static String stripSlash(String origin) {
        return origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
    }
}
