package dev.isaacwell.kasl.web.internal;

import java.nio.charset.StandardCharsets;
import org.springframework.web.util.UriUtils;

/**
 * 지금 사이트에 있는 주소인지. 옛 주소 리다이렉트가 규칙을 넣을 때와 보일 때 묻는다. 경로는 퍼센트 인코딩을 푼 글자로 받는다.
 */
public interface LivePaths {

    /** 라우트 표가 없는 실행 모드(서버 명령 등): 아무 주소도 살아 있다고 보지 않고, 없는 주소라고도 하지 않는다. */
    LivePaths UNKNOWN = new LivePaths() {

        @Override
        public boolean fixed(String basePath) {
            return false;
        }

        @Override
        public boolean known(String path, boolean below) {
            return true;
        }
    };

    /**
     * 지금 쓰는 고정 주소인지(자리 값이 없는 라우트). 켠 언어 가운데 하나라도 그 주소가 있으면 참이다. 글 주소({@code /news/:slug})는 라우트에 맞아도 그 글이 있는지 알 수 없으므로
     * 거짓이다: 지운 글의 옛 주소가 리다이렉트의 가장 흔한 쓰임이다.
     *
     * @param basePath
     *            언어 접두어를 뺀 경로
     */
    boolean fixed(String basePath);

    /**
     * 사이트에 있을 수 있는 주소인지: 라우트(글 주소의 모양까지)나 정적 파일에 맞는다. 거짓이면 어디에도 없는 주소다.
     *
     * @param path
     *            경로(언어 접두어가 있을 수 있다)
     * @param below
     *            참이면 그 아래에만 주소가 있어도 있는 것으로 본다(접두 규칙의 새 경로)
     */
    boolean known(String path, boolean below);

    /**
     * 라우트 표와 번들의 정적 파일로 답하는 것. 프론트 빌드 산출물이 없으면(개발 환경) 고정 페이지의 라우트를 모르므로 없는 주소라고 하지 않는다.
     */
    static LivePaths of(RouteTable routes, FrontendBundle bundle) {
        return new LivePaths() {

            @Override
            public boolean fixed(String basePath) {
                return routes.fixed(encode(basePath));
            }

            @Override
            public boolean known(String path, boolean below) {
                String encoded = encode(path);
                return !bundle.built() || routes.match(encoded)
                        .isPresent()
                        || routes.unavailable(encoded)
                                .isPresent()
                        || (below && routes.hasBelow(encoded))
                        || bundle.staticFile(path)
                                .isPresent();
            }
        };
    }

    private static String encode(String path) {
        return UriUtils.encodePath(path, StandardCharsets.UTF_8);
    }
}
