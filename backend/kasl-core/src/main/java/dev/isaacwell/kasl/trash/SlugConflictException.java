package dev.isaacwell.kasl.trash;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 휴지통의 글을 되돌리려는데 그사이 같은 slug의 글이 생겼다. 응답은 409, {@code code}는 {@code slug-conflict}이고 겹친 값이 {@code slug}로 실린다. 화면은 새
 * slug를 받아 복구를 다시 부른다.
 */
@ModuleApi
public class SlugConflictException extends ApiException {

    /** 오류 종류의 고정된 이름. */
    public static final String CODE = "slug-conflict";

    private static final long serialVersionUID = 1L;

    private final String slug;

    /**
     * @param slug
     *            겹친 slug
     */
    public SlugConflictException(String slug) {
        super(HttpStatus.CONFLICT, CODE, "kasl.trash.error.slug-conflict", slug);
        this.slug = slug;
    }

    /**
     * 겹친 slug.
     */
    public String slug() {
        return slug;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("slug", slug);
    }
}
