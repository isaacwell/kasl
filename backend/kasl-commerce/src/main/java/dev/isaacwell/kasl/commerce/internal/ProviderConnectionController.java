package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * 결제창과 결제 수단의 등록 창으로 이동하고 돌아오는 주소. 다른 사이트에서 오는 요청에는 세션이 없으므로 주소의 토큰으로만 구분하고, 응답은 항상 이 사이트의 정해진 경로로 이동한다. 화면이 호출하는 API가
 * 아니라 브라우저가 직접 여는 주소다.
 */
@RestController
public class ProviderConnectionController {

    /** 결제창의 연결. */
    public static final String PAYMENTS = CommerceFeature.CONNECTION_API + "/payments/{token}";

    /** 등록 창의 연결. */
    public static final String ENROLLMENTS = CommerceFeature.CONNECTION_API + "/enrollments/{token}";

    /** 연결 페이지의 스크립트. */
    public static final String SCRIPTS = CommerceFeature.CONNECTION_API + "/payment-scripts/{providerKey}";

    private static final int MAX_TOKEN = 100;

    private final Supplier<ProviderConnections.@Nullable Payments> payments;

    private final Supplier<ProviderConnections.@Nullable Enrollments> enrollments;

    /**
     * @param payments
     *            결제창의 연결
     * @param enrollments
     *            등록 창의 연결
     */
    public ProviderConnectionController(Supplier<ProviderConnections.@Nullable Payments> payments,
            Supplier<ProviderConnections.@Nullable Enrollments> enrollments) {
        this.payments = payments;
        this.enrollments = enrollments;
    }

    /** 결제창으로 이동한다. */
    @GetMapping(PAYMENTS + "/launch")
    ResponseEntity<String> launchPayment(@PathVariable String token, HttpServletRequest request, Locale locale) {
        return Operations.require(payments)
                .launch(checked(token), request, locale);
    }

    /** 결제창에서 돌아온다. */
    @RequestMapping(path = PAYMENTS + "/return", method = {RequestMethod.GET, RequestMethod.POST})
    ResponseEntity<String> returnFromPayment(@PathVariable String token, HttpServletRequest request) {
        return Operations.require(payments)
                .returned(checked(token), parameters(request));
    }

    /** 결제창에서 취소하고 돌아온다. */
    @RequestMapping(path = PAYMENTS + "/cancel", method = {RequestMethod.GET, RequestMethod.POST})
    ResponseEntity<String> cancelPayment(@PathVariable String token, HttpServletRequest request) {
        return Operations.require(payments)
                .cancelled(checked(token), parameters(request));
    }

    /** 연결 페이지의 스크립트. */
    @GetMapping(SCRIPTS)
    ResponseEntity<byte[]> script(@PathVariable String providerKey) {
        return Operations.require(payments)
                .script(providerKey);
    }

    /** 등록 창으로 이동한다. */
    @GetMapping(ENROLLMENTS + "/launch")
    ResponseEntity<String> launchEnrollment(@PathVariable String token, HttpServletRequest request, Locale locale) {
        return Operations.require(enrollments)
                .launch(checked(token), request, locale);
    }

    /** 등록 창에서 돌아온다. */
    @RequestMapping(path = ENROLLMENTS + "/return", method = {RequestMethod.GET, RequestMethod.POST})
    ResponseEntity<String> returnFromEnrollment(@PathVariable String token, HttpServletRequest request) {
        return Operations.require(enrollments)
                .returned(checked(token), parameters(request));
    }

    /** 등록 창에서 취소하고 돌아온다. */
    @RequestMapping(path = ENROLLMENTS + "/cancel", method = {RequestMethod.GET, RequestMethod.POST})
    ResponseEntity<String> cancelEnrollment(@PathVariable String token, HttpServletRequest request) {
        return Operations.require(enrollments)
                .cancelled(checked(token), parameters(request));
    }

    private static String checked(String token) {
        if (token.length() > MAX_TOKEN) {
            throw new NotFoundException();
        }
        return token;
    }

    private static Map<String, List<String>> parameters(HttpServletRequest request) {
        Map<String, List<String>> parameters = new LinkedHashMap<>();
        request.getParameterMap()
                .forEach((name, values) -> parameters.put(name, Arrays.stream(values)
                        .toList()));
        return parameters;
    }
}
