package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.PaymentBridge;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentPages;
import dev.isaacwell.kasl.i18n.KaslLocales;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Locale;
import java.util.function.Supplier;
import org.springframework.http.ResponseEntity;

/** 등록 창을 오가는 응답. 이동과 연결 페이지는 결제창과 같은 것을 사용한다. */
class EnrollmentPages {

    private final Supplier<PaymentPages> pages;

    private final KaslLocales locales;

    EnrollmentPages(Supplier<PaymentPages> pages, KaslLocales locales) {
        this.pages = pages;
        this.locales = locales;
    }

    /** 등록 창을 오가는 주소의 경로. */
    static String path(String token, String step) {
        return CommerceFeature.CONNECTION_API + "/enrollments/" + token + "/" + step;
    }

    /** 업체에 전달하는 전체 주소. */
    URI url(String token, String step) {
        return pages.get()
                .absolute(path(token, step));
    }

    /** 첫 주문의 화면. */
    String order(StoredOrder order, String screen) {
        return prefix(order.locale()) + CommerceFeature.PAGES + "/" + order.orderNumber() + screen;
    }

    /** 정기 결제의 화면. */
    String subscription(long subscriptionId, Locale locale) {
        return prefix(locale) + SubscriptionMails.path(subscriptionId);
    }

    private String prefix(Locale locale) {
        return locales.pathPrefix(locales.find(locale.toLanguageTag())
                .orElse(locales.defaultLocale()));
    }

    ResponseEntity<String> redirect(String path) {
        return pages.get()
                .redirect(URI.create(path));
    }

    /** 등록 창을 연다: 업체의 주소로 이동하거나, 업체의 스크립트를 불러오는 연결 페이지를 표시한다. */
    ResponseEntity<String> open(HttpServletRequest request, Locale locale, String back, PaymentProvider provider,
            PaymentLaunch launch) {
        URI redirect = launch.redirect();
        if (redirect != null) {
            return pages.get()
                    .redirect(redirect);
        }
        PaymentBridge bridge = provider.bridge()
                .orElseThrow(() -> new IllegalStateException("결제대행 업체의 구현이 연결 페이지의 내용(bridge)을 선언하지 않았습니다: "
                        + provider.key()));
        return pages.get()
                .bridge(request, locale, back, provider.key(), bridge, launch);
    }
}
