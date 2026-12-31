package org.example.demo.openpost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.util.Locale;
import org.example.demo.openpost.OpenPostDtos.OpenPostDetail;
import org.example.demo.openpost.OpenPostDtos.OpenPostItem;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 이야기 견본의 공개 API(조회만). 로그인한 회원에게도 같은 응답을 보낸다. 작성자의 응답은 {@link OpenPostMemberController}에 있다.
 */
@RestController
public class OpenPostPublicController {

    /** 공개 API의 주소. */
    public static final String BASE = "/api/public/open-posts";

    private final OpenPostService service;

    OpenPostPublicController(OpenPostService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    PageResponse<OpenPostItem> list(PageRequestParams page) {
        return service.list(page);
    }

    @GetMapping(BASE + "/{id}")
    OpenPostDetail get(@PathVariable long id, Locale locale) {
        return service.get(id, locale);
    }
}
