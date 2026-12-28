package org.example.demo.exampleordered;

import java.util.List;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 견본 정렬 항목의 공개 API.
 */
@RestController
public class ExampleOrderedPublicController {

    /** 공개 API의 주소. */
    public static final String BASE = "/api/public/example-ordered-items";

    private final ExampleOrderedService service;

    ExampleOrderedPublicController(ExampleOrderedService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    List<ExampleOrderedView> list() {
        return service.findAllPublic();
    }
}
