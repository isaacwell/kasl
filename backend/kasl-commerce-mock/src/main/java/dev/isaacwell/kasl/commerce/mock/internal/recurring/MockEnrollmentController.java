package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import dev.isaacwell.kasl.commerce.mock.internal.MockWindowPages;
import dev.isaacwell.kasl.core.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/** 모의 결제의 결제 수단 등록 창. 상품 이름, 회차의 금액, 주기를 표시하고 등록과 이후 회차의 결과를 선택하게 한다. */
@RestController
public class MockEnrollmentController {

    private static final String BASE = "/api/public/commerce-mock/enrollment/";

    /** 등록 창의 주소. */
    public static final String WINDOW = BASE + "{windowKey}";

    private static final String KEY = "enrollment.";

    private final MockRecurringProvider provider;

    private final MockEnrollmentStore store;

    private final MockWindowPages pages;

    /**
     * @param provider
     *            모의 결제
     * @param store
     *            등록의 저장
     * @param pages
     *            화면의 틀
     */
    public MockEnrollmentController(MockRecurringProvider provider, MockEnrollmentStore store,
            MockWindowPages pages) {
        this.provider = provider;
        this.store = store;
        this.pages = pages;
    }

    static String path(String windowKey) {
        return BASE + windowKey;
    }

    @GetMapping(WINDOW)
    ResponseEntity<String> open(@PathVariable String windowKey, HttpServletRequest request) {
        MockEnrollment enrollment = find(windowKey);
        return pages.page(request, enrollment.returnUrl(), enrollment.status() == MockEnrollment.Status.READY
                ? form(enrollment)
                : "<p role=\"status\">" + text("finished") + "</p>");
    }

    @PostMapping(path = WINDOW, consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<String> choose(@PathVariable String windowKey, @RequestParam String scenario,
            @RequestParam(defaultValue = "1") int skip) {
        RecurringScenario chosen = RecurringScenario.ofCode(scenario)
                .orElseThrow(NotFoundException::new);
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(provider.choose(find(windowKey), chosen, Math.clamp(skip, 0, 1)))
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private MockEnrollment find(String windowKey) {
        return store.findByWindow(windowKey)
                .orElseThrow(NotFoundException::new);
    }

    private String form(MockEnrollment enrollment) {
        StringBuilder html = new StringBuilder("<dl>").append(item("item", HtmlUtils.htmlEscape(enrollment.title())))
                .append(item("amount", pages.text("won", enrollment.amountWon())))
                .append(item("cycle", text("cycle." + enrollment.cycleUnit()
                        .name()
                        .toLowerCase(Locale.ROOT), enrollment.cycleCount())))
                .append("</dl><form method=\"post\"><fieldset><legend>")
                .append(text("result"))
                .append("</legend>");
        for (RecurringScenario scenario : RecurringScenario.values()) {
            html.append("<label><input type=\"radio\" name=\"scenario\" value=\"")
                    .append(scenario.code())
                    .append(scenario == RecurringScenario.ENROLL ? "\" checked> " : "\"> ")
                    .append(text("scenario." + scenario.code()))
                    .append("</label>");
        }
        return html.append("</fieldset><p><label>")
                .append(text("from"))
                .append(" <select name=\"skip\"><option value=\"1\">")
                .append(text("from.second"))
                .append("</option><option value=\"0\">")
                .append(text("from.first"))
                .append("</option></select></label></p><button type=\"submit\">")
                .append(pages.text("submit"))
                .append("</button></form>")
                .toString();
    }

    private String item(String name, String value) {
        return "<dt>" + text(name) + "</dt><dd>" + value + "</dd>";
    }

    private String text(String name, Object... arguments) {
        return pages.text(KEY + name, arguments);
    }
}
