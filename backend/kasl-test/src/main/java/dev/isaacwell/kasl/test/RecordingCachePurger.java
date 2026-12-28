package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.files.CachePurger;
import java.util.ArrayList;
import java.util.List;

/**
 * 테스트용 캐시 퍼지: 실제로 지우지 않고 지우라고 받은 주소를 모아 둔다. {@code @KaslIntegrationTest}가 {@link CachePurger} 빈으로 등록한다.
 *
 * <p>
 * 캐시 퍼지(Cloudflare)는 외부 서비스 경계라 테스트가 대신 세워도 되는 곳이다({@code docs/recipes/README.md} "테스트"). 커밋 직후 실행, 실패 시 재시도 같은 코어의 동작은
 * 실제 코드가 그대로 돈다.
 *
 * <pre>
 * &#64;Autowired
 * RecordingCachePurger purger;
 *
 * purger.clear();
 * // … 공개 글을 숨긴다 …
 * assertThat(purger.urls()).containsExactly(mediaUrls.url(file.storageKey()));
 * </pre>
 */
public final class RecordingCachePurger implements CachePurger {

    private final List<String> urls = new ArrayList<>();

    private int purgeAllCount;

    private boolean failing;

    @Override
    public synchronized void purge(List<String> requested) {
        if (failing) {
            throw new CachePurgeException("테스트가 캐시 퍼지를 실패하게 했습니다");
        }
        urls.addAll(requested);
    }

    @Override
    public synchronized void purgeAll() {
        if (failing) {
            throw new CachePurgeException("테스트가 캐시 퍼지를 실패하게 했습니다");
        }
        purgeAllCount++;
    }

    /**
     * 퍼지를 실패하게 하거나 다시 되게 한다(Cloudflare 장애 테스트).
     */
    public synchronized RecordingCachePurger failing(boolean fail) {
        this.failing = fail;
        return this;
    }

    /**
     * 지우라고 받은 주소 전부(받은 순서).
     */
    public synchronized List<String> urls() {
        return List.copyOf(urls);
    }

    /**
     * 전체 퍼지를 받은 횟수.
     */
    public synchronized int purgeAllCount() {
        return purgeAllCount;
    }

    /**
     * 기록을 지우고 퍼지가 다시 되게 한다.
     */
    public synchronized void clear() {
        urls.clear();
        purgeAllCount = 0;
        failing = false;
    }
}
