package dev.isaacwell.kasl.i18n.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.LocaleResolver;

/**
 * Spring MVC가 요청의 언어를 {@link KaslLocales#resolve(HttpServletRequest)}로 정하게 한다. 검증 오류와 오류 응답의 문구가 이 언어로 나간다.
 */
public class KaslLocaleResolver implements LocaleResolver {

    private final KaslLocales locales;

    /**
     * @param locales
     *            켠 언어와 판정 규칙
     */
    public KaslLocaleResolver(KaslLocales locales) {
        this.locales = locales;
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        return locales.resolve(request);
    }

    /**
     * 언어는 주소가 정하므로 바꿀 수 없다.
     */
    @Override
    public void setLocale(HttpServletRequest request, @Nullable HttpServletResponse response,
            @Nullable Locale locale) {
        throw new UnsupportedOperationException("요청의 언어는 주소가 정합니다");
    }
}
