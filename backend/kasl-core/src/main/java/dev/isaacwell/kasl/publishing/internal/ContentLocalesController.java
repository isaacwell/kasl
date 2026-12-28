package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.security.AuthenticatedOnly;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 목록의 언어 표시와 언어 필터가 쓰는 언어 목록. 사이트 언어와, 사이트 언어 목록에 없는데 글이 남은 언어(꺼진 언어)다. 언어 표기만 내주므로 로그인한 관리자 누구나 읽는다.
 */
@RestController
public class ContentLocalesController {

    /** 주소. */
    public static final String PATH = "/api/admin/content-locales";

    private final ContentLocales contentLocales;

    public ContentLocalesController(ContentLocales contentLocales) {
        this.contentLocales = contentLocales;
    }

    @GetMapping(PATH)
    @AuthenticatedOnly
    ContentLocales.ContentLocalesView view() {
        return contentLocales.view();
    }
}
