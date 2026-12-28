package dev.isaacwell.kasl.html.internal;

import dev.isaacwell.kasl.html.VideoProvider;
import dev.isaacwell.kasl.html.VideoProviders;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 에디터가 쓰는 관리자 API: 본문에 넣을 수 있는 동영상 출처 목록. 로그인한 관리자면 부를 수 있다.
 */
@RestController
public class EditorController {

    /** 동영상 출처 목록의 주소. */
    public static final String VIDEO_PROVIDERS = "/api/admin/editor/video-providers";

    private final VideoProviders providers;

    public EditorController(VideoProviders providers) {
        this.providers = providers;
    }

    /**
     * 동영상 출처 하나. 에디터의 {@code EditorVideoProvider}와 같은 모양이다.
     *
     * @param id
     *            저장본의 {@code data-kasl-video} 값
     * @param label
     *            화면에 보일 이름
     * @param urlPatterns
     *            동영상 주소에서 id를 뽑는 정규식(첫 번째 묶음이 id)
     */
    public record VideoProviderView(String id, String label, List<String> urlPatterns) {
    }

    /**
     * 지금 쓸 수 있는 동영상 출처({@code kasl.html.embed-origins}에 있는 것).
     */
    @GetMapping(VIDEO_PROVIDERS)
    @AuthenticatedOnly
    List<VideoProviderView> videoProviders() {
        return providers.all()
                .stream()
                .map(EditorController::view)
                .toList();
    }

    private static VideoProviderView view(VideoProvider provider) {
        return new VideoProviderView(provider.id(), provider.label(), provider.urlPatterns());
    }
}
