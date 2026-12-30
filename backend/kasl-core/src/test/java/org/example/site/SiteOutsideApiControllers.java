package org.example.site;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사이트가 {@code /api} 밖에 둔 컨트롤러들.
 */
public final class SiteOutsideApiControllers {

    private SiteOutsideApiControllers() {
    }

    /** 쓰기를 받는다. */
    @RestController
    public static class Write {

        @PostMapping("/callback")
        String callback() {
            return "";
        }
    }

    /** 메소드를 정하지 않아 모든 메소드를 받는다. */
    @RestController
    public static class AnyMethod {

        @RequestMapping("/export")
        String export() {
            return "";
        }
    }

    /** 읽기만 받는다. */
    @RestController
    public static class Read {

        @GetMapping("/export")
        String export() {
            return "";
        }
    }
}
