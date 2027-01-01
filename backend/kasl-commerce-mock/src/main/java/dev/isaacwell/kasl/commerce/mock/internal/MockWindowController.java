package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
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

/** 모의 결제창. 실제 결제가 아님을 표시하고 카드 번호를 받지 않으며, 구매자가 겪을 수 있는 결과를 선택하게 한다. */
@RestController
public class MockWindowController {

    private static final String BASE = "/api/public/commerce-mock/window/";

    /** 결제창의 주소. */
    public static final String WINDOW = BASE + "{windowKey}";

    private static final int[] INSTALLMENTS = {0, 2, 3, 6, 12};

    private static final int DEFAULT_DELAY = 30;

    private static final int MAX_DELAY = 600;

    private final MockPaymentProvider provider;

    private final MockPaymentStore store;

    private final MockWindowPages pages;

    /**
     * @param provider
     *            모의 결제
     * @param store
     *            저장
     * @param pages
     *            화면의 틀
     */
    public MockWindowController(MockPaymentProvider provider, MockPaymentStore store, MockWindowPages pages) {
        this.provider = provider;
        this.store = store;
        this.pages = pages;
    }

    static String path(String windowKey) {
        return BASE + windowKey;
    }

    @GetMapping(WINDOW)
    ResponseEntity<String> open(@PathVariable String windowKey, HttpServletRequest request) {
        MockPayment payment = find(windowKey);
        return page(request, payment, payment.status() == MockPayment.Status.READY
                ? form(payment)
                : "<p role=\"status\">" + text("finished") + "</p>");
    }

    @PostMapping(path = WINDOW, consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<String> choose(@PathVariable String windowKey, @RequestParam String scenario,
            @RequestParam(defaultValue = "0") int installments,
            @RequestParam(defaultValue = "" + DEFAULT_DELAY) int delay,
            @RequestParam(defaultValue = "NORMAL") NextRefund nextRefund, HttpServletRequest request) {
        MockPayment payment = find(windowKey);
        MockScenario chosen = MockScenario.ofCode(scenario)
                .orElseThrow(NotFoundException::new);
        URI location = provider.choose(payment, chosen, Math.clamp(installments, 0, 12), nextRefund, Math.clamp(delay,
                0, MAX_DELAY))
                .orElse(null);
        if (location == null) {
            return page(request, payment, "<p role=\"status\">" + text("not-returned") + "</p>");
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(location)
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private MockPayment find(String windowKey) {
        return store.findByWindow(windowKey)
                .orElseThrow(NotFoundException::new);
    }

    private String form(MockPayment payment) {
        StringBuilder html = new StringBuilder("<dl><dt>").append(text("item"))
                .append("</dt><dd>")
                .append(HtmlUtils.htmlEscape(payment.title()))
                .append("</dd><dt>")
                .append(text("amount"))
                .append("</dt><dd>")
                .append(text("won", payment.amountWon()))
                .append("</dd></dl><form method=\"post\"><fieldset><legend>")
                .append(text("result"))
                .append("</legend>");
        for (MockScenario scenario : MockScenario.values()) {
            html.append("<label><input type=\"radio\" name=\"scenario\" value=\"")
                    .append(scenario.code())
                    .append(scenario == MockScenario.APPROVE ? "\" checked> " : "\"> ")
                    .append(text("scenario." + scenario.code()))
                    .append("</label>");
        }
        html.append("</fieldset><p><label>")
                .append(text("installments"))
                .append(" <select name=\"installments\">");
        for (int months : INSTALLMENTS) {
            html.append(option(String.valueOf(months), months == 0
                    ? text("installments.once")
                    : text("installments.months", months)));
        }
        html.append("</select></label><label>")
                .append(text("delay"))
                .append(" <input type=\"number\" name=\"delay\" min=\"0\" max=\"" + MAX_DELAY + "\" value=\""
                        + DEFAULT_DELAY + "\"></label><label>")
                .append(text("next-refund"))
                .append(" <select name=\"nextRefund\">");
        for (NextRefund next : NextRefund.values()) {
            html.append(option(next.name(), text("next-refund." + next.name()
                    .toLowerCase(Locale.ROOT))));
        }
        return html.append("</select></label></p><button type=\"submit\">")
                .append(text("submit"))
                .append("</button></form>")
                .toString();
    }

    private static String option(String value, String label) {
        return "<option value=\"" + value + "\">" + label + "</option>";
    }

    private ResponseEntity<String> page(HttpServletRequest request, MockPayment payment, String content) {
        return pages.page(request, payment.returnUrl(), content);
    }

    private String text(String name, Object... arguments) {
        return pages.text(name, arguments);
    }
}
