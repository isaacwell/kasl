package org.example.demo.examplepost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.tags.TagCount;
import java.util.List;
import java.util.Locale;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostDetail;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostSummary;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostTagPage;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 견본 게시물의 공개 API. 조회만 있다: {@code /api/public/**}에서 사이트 코드가 열 수 있는 것은 GET(HEAD)뿐이고, 그 밖의 메소드는 코어가 거부한다. 언어는 쿼리
 * {@code locale}이 정하고 코어가 {@link Locale} 인자로 넘겨준다.
 */
@RestController
public class ExamplePostPublicController {

    /** 공개 API의 주소. */
    public static final String BASE = "/api/public/example-posts";

    /** 공개 태그 목록의 주소. 태그별 목록은 뒤에 태그가 붙는다. */
    public static final String TAGS = BASE + "/tags";

    private final ExamplePostService service;

    ExamplePostPublicController(ExamplePostService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    PageResponse<ExamplePostSummary> list(Locale locale,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return service.findPublished(locale, q, page);
    }

    /**
     * 공개 태그 목록: 그 언어의 공개 글에 붙은 태그와 글 수(많이 쓰인 것부터).
     */
    @GetMapping(TAGS)
    List<TagCount> tags(Locale locale) {
        return service.findPublishedTags(locale);
    }

    /**
     * 태그별 목록. 공개 글에 붙은 적이 없는 태그는 404다.
     */
    @GetMapping(TAGS + "/{tag}")
    ExamplePostTagPage byTag(@PathVariable String tag, Locale locale, PageRequestParams page) {
        return service.findPublishedByTag(locale, tag, page);
    }

    @GetMapping(BASE + "/{id}")
    ExamplePostDetail get(@PathVariable long id, Locale locale) {
        return service.getPublished(id, locale);
    }
}
