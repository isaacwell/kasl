package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.CachePurger;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 캐시를 지우지 않는 구현. 개발 PC와, 앞단에 캐시가 없다고 명시한 사이트({@code kasl.cache-purge.provider=none})가 쓴다.
 */
public final class NoopCachePurger implements CachePurger {

    private static final Logger log = LoggerFactory.getLogger(NoopCachePurger.class);

    @Override
    public void purge(List<String> urls) {
        log.debug("캐시 퍼지 건너뜀(kasl.cache-purge.provider=none): 주소 {}개", urls.size());
    }

    @Override
    public void purgeAll() {
        log.debug("전체 캐시 퍼지 건너뜀(kasl.cache-purge.provider=none)");
    }
}
