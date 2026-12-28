package dev.isaacwell.kasl.i18n;

import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 사이트가 켠 언어 목록({@code kasl.i18n.locales})과 요청의 언어를 정하는 규칙.
 *
 * <p>
 * 언어는 <b>주소</b>가 정한다. 브라우저의 {@code Accept-Language}는 보지 않는다. 검색 봇이 한 언어만 보게 되고, 주소가 같은데 응답이 달라지면 Cloudflare 캐시에 다른 언어의
 * 응답이 섞이기 때문이다.
 *
 * <ul>
 * <li>화면 주소: 첫 구간이 기본 언어가 아닌 언어의 소문자 표기이면 그 언어({@code /en/notices/12}, {@code /zh-hans/…}), 아니면 기본 언어.
 * <li>관리자 API({@code /api/admin/**}): 언제나 한국어.
 * <li>그 밖의 API: 쿼리 {@code locale}이 켠 언어이면 그 언어, 없거나 모르는 값이면 기본 언어. 프론트의 쿼리 키(주소)에 언어가 들어가는 것과 같은 값이다.
 * </ul>
 */
public final class KaslLocales {

    /** API 요청이 언어를 알리는 쿼리 이름. */
    public static final String LOCALE_PARAMETER = "locale";

    /** 관리자 화면과 관리자 API의 언어. */
    public static final Locale ADMIN_LOCALE = Locale.KOREAN;

    private static final String API_PREFIX = "/api/";

    private static final String ADMIN_API_PREFIX = "/api/admin/";

    private final Locale defaultLocale;

    private final List<Locale> locales;

    /**
     * @param defaultTag
     *            기본 언어(BCP 47)
     * @param tags
     *            켠 언어 목록(BCP 47). 기본 언어가 들어 있어야 한다
     * @throws IllegalArgumentException
     *             언어 표기가 틀렸거나, 겹치거나, 기본 언어가 목록에 없을 때. 앱이 시작하지 않는다
     */
    public KaslLocales(String defaultTag, List<String> tags) {
        this.defaultLocale = parse("kasl.i18n.default-locale", defaultTag);
        List<Locale> parsed = new ArrayList<>();
        for (String tag : tags) {
            Locale locale = parse("kasl.i18n.locales", tag);
            if (parsed.contains(locale)) {
                throw new IllegalArgumentException("kasl.i18n.locales에 같은 언어가 두 번 있습니다: " + tag);
            }
            parsed.add(locale);
        }
        if (!parsed.contains(defaultLocale)) {
            throw new IllegalArgumentException(
                    "kasl.i18n.locales에 기본 언어(kasl.i18n.default-locale=" + defaultTag + ")가 없습니다");
        }
        this.locales = List.copyOf(parsed);
    }

    /**
     * 기본 언어. 주소에 접두어가 없다.
     */
    public Locale defaultLocale() {
        return defaultLocale;
    }

    /**
     * 켠 언어 목록(설정에 적은 순서).
     */
    public List<Locale> locales() {
        return locales;
    }

    /**
     * 켠 언어의 BCP 47 표기 목록(예: {@code zh-Hans}).
     */
    public List<String> tags() {
        return locales.stream()
                .map(Locale::toLanguageTag)
                .toList();
    }

    /**
     * 표기(대소문자 무관)에 맞는 켠 언어를 찾는다.
     */
    public Optional<Locale> find(@Nullable String tag) {
        if (tag == null || tag.isBlank()) {
            return Optional.empty();
        }
        for (Locale locale : locales) {
            if (locale.toLanguageTag()
                    .equalsIgnoreCase(tag.strip())) {
                return Optional.of(locale);
            }
        }
        return Optional.empty();
    }

    /**
     * 화면 주소의 언어 접두어. 기본 언어는 빈 글자, 다른 언어는 소문자 표기 앞에 빗금을 붙인 값({@code /zh-hans}).
     */
    public String pathPrefix(Locale locale) {
        if (locale.equals(defaultLocale)) {
            return "";
        }
        return "/" + locale.toLanguageTag()
                .toLowerCase(Locale.ROOT);
    }

    /**
     * 화면 주소(컨텍스트 경로를 뺀 경로)의 언어. 접두어는 소문자만 인정한다(주소는 대소문자를 구분한다).
     */
    public Locale fromPath(String path) {
        for (Locale locale : locales) {
            if (locale.equals(defaultLocale)) {
                continue;
            }
            String prefix = pathPrefix(locale);
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return locale;
            }
        }
        return defaultLocale;
    }

    /**
     * 요청의 언어를 정한다. 규칙은 클래스 설명을 본다.
     */
    public Locale resolve(HttpServletRequest request) {
        String path = RequestPaths.of(request);
        if (path.startsWith(ADMIN_API_PREFIX)) {
            return ADMIN_LOCALE;
        }
        if (path.startsWith(API_PREFIX)) {
            return find(request.getParameter(LOCALE_PARAMETER)).orElse(defaultLocale);
        }
        return fromPath(path);
    }

    /**
     * 관리자 목록의 언어 필터 값({@code locale} 쿼리)을 글의 {@code locale} 열과 같은 표기로 바꾼다. 켠 언어인지는 보지 않는다: 꺼진 언어의 글도 찾을 수 있어야 한다.
     *
     * @return 빈 값이면 {@code null}(모든 언어). BCP 47이 아니면 앞뒤 공백만 걷은 값(맞는 글이 없다)
     */
    public static @Nullable String filterTag(@Nullable String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        try {
            return new Locale.Builder().setLanguageTag(tag.strip())
                    .build()
                    .toLanguageTag();
        } catch (IllformedLocaleException e) {
            return tag.strip();
        }
    }

    private static Locale parse(String property, String tag) {
        try {
            Locale locale = new Locale.Builder().setLanguageTag(tag.strip())
                    .build();
            if (locale.getLanguage()
                    .isEmpty()) {
                throw new IllegalArgumentException(property + "의 언어 표기가 비어 있습니다");
            }
            return locale;
        } catch (IllformedLocaleException e) {
            throw new IllegalArgumentException(property + "의 언어 표기가 BCP 47이 아닙니다: " + tag, e);
        }
    }
}
