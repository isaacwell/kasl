package org.example.demo.examplepage;

import java.util.Locale;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 견본 페이지의 공개 API. 언어는 쿼리 {@code locale}이 정한다.
 */
@RestController
public class ExamplePagePublicController {

    /** 공개 API의 주소. */
    public static final String BASE = "/api/public/example-page";

    private final ExamplePageService service;

    ExamplePagePublicController(ExamplePageService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    ExamplePageView get(Locale locale) {
        return service.getPublic(locale);
    }
}
