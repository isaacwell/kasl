package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.net.URI;
import java.util.Locale;
import java.util.function.BiFunction;

/** 메일에 넣는 공개 화면의 주소. */
final class CommerceUrls {

    private static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    private CommerceUrls() {
    }

    /** 화면의 경로와 언어로 주소를 만드는 방법. */
    static BiFunction<String, Locale, String> of(KaslProperties properties, KaslLocales locales) {
        URI configured = properties.site()
                .baseUrl();
        String url = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
        String base = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        return (path, locale) -> base + locales.pathPrefix(locale) + path;
    }
}
