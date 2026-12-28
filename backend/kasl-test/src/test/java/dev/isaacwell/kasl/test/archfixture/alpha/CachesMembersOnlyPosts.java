package dev.isaacwell.kasl.test.archfixture.alpha;

import java.util.List;
import org.springframework.cache.annotation.Cacheable;

/**
 * 규칙을 어긴 견본: 회원 영역에서 읽은 글을 Spring Cache에 담는다(공개 경로가 그 값을 내면 코어가 막지 못한다).
 */
public class CachesMembersOnlyPosts {

    @Cacheable("member-posts")
    public List<String> titles() {
        return List.of("회원 글");
    }
}
