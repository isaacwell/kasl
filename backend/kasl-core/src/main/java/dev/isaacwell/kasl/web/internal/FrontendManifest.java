package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.core.internal.Json;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * 프론트 빌드 산출물 {@code kasl-manifest.json}을 읽은 값. 모양은 프론트의 {@code @isaacwell/kasl/vite}가 정한다({@code KaslManifest}).
 *
 * <p>
 * 지금 쓰는 것은 CSP에 넣을 인라인 스크립트 해시 둘(공개 화면용, 관리자 화면용)과 빌드 때의 언어 설정이다. 라우트 목록과 템플릿 파일은 첫 HTML을 만드는 단계가 {@link #raw()}에서 읽어
 * 쓴다.
 *
 * <p>
 * 파일은 jar의 {@code kasl-frontend/kasl-manifest.json}에 있다({@code kasl.frontend.manifest}). 운영 환경에서 없으면 앱이 시작하지 않는다. 개발
 * 환경에서는 없어도 뜬다(프론트는 Vite 개발 서버가 내주고, 해시 없는 정책이 나간다).
 *
 * @param present
 *            파일이 있었는지
 * @param defaultLocale
 *            빌드 때의 기본 언어. 파일이 없으면 {@code null}
 * @param locales
 *            빌드 때의 언어 목록(프리렌더한 언어). 파일이 없으면 빈 목록
 * @param publicInlineScriptHash
 *            공개 화면의 인라인 스크립트 해시({@code sha256-…}). 인라인 스크립트가 없으면 {@code null}
 * @param adminInlineScriptHash
 *            관리자 화면의 인라인 스크립트 해시. 관리자 화면 번들이 없거나 인라인 스크립트가 없으면 {@code null}
 * @param raw
 *            파일 전체(라우트 목록, 템플릿 파일 이름, 폴더)
 */
public record FrontendManifest(boolean present, @Nullable String defaultLocale, List<String> locales,
        @Nullable String publicInlineScriptHash, @Nullable String adminInlineScriptHash, Map<String, Object> raw) {

    /** 읽을 수 있는 형식 버전. */
    public static final int SUPPORTED_VERSION = 1;

    /** 파일의 기본 위치. 빌드가 프론트 산출물({@code dist/})을 jar의 이 폴더에 넣는다. */
    public static final String DEFAULT_LOCATION = "classpath:kasl-frontend/kasl-manifest.json";

    /**
     * 목록과 맵을 바뀌지 않게 복사한다.
     */
    public FrontendManifest {
        locales = List.copyOf(locales);
        // JSON의 null 값이 있을 수 있어 Map.copyOf를 쓰지 않는다.
        raw = Collections.unmodifiableMap(new LinkedHashMap<>(raw));
    }

    /**
     * 파일이 없을 때의 값(개발 환경).
     */
    public static FrontendManifest absent() {
        return new FrontendManifest(false, null, List.of(), null, null, Map.of());
    }

    /**
     * 파일 내용을 읽는다.
     *
     * @throws IllegalArgumentException
     *             JSON이 아니거나, 모르는 형식 버전이거나, 꼭 있어야 하는 항목이 없을 때
     */
    public static FrontendManifest parse(String json) {
        Map<String, Object> root = Json.readObject(json);
        if (!(root.get("version") instanceof Number version) || version.intValue() != SUPPORTED_VERSION) {
            throw new IllegalArgumentException(
                    "kasl-manifest.json의 version이 " + SUPPORTED_VERSION + "이 아닙니다. 코어와 프론트 패키지의 버전을 맞추세요");
        }
        Map<String, Object> site = object(root, "site");
        Map<String, Object> hashes = object(root, "inlineScriptHashes");
        if (!(site.get("defaultLocale") instanceof String defaultLocale)) {
            throw new IllegalArgumentException("kasl-manifest.json에 site.defaultLocale이 없습니다");
        }
        if (!(site.get("locales") instanceof List<?> localeValues)) {
            throw new IllegalArgumentException("kasl-manifest.json에 site.locales가 없습니다");
        }
        List<String> locales = localeValues.stream()
                .map(String::valueOf)
                .toList();
        return new FrontendManifest(true, defaultLocale, locales, hash(hashes.get("public")),
                hash(hashes.get("admin")), root);
    }

    /**
     * 빌드 때의 언어 설정이 실행 설정과 같은지 확인한다. 다르면 프리렌더된 언어와 서버가 아는 언어가 어긋난다.
     *
     * @param runtimeDefaultLocale
     *            실행 설정의 기본 언어(BCP 47)
     * @param runtimeLocales
     *            실행 설정의 언어 목록(BCP 47)
     * @throws IllegalStateException
     *             다를 때. 앱이 시작하지 않는다
     */
    public void requireSameLocales(String runtimeDefaultLocale, List<String> runtimeLocales) {
        if (!present) {
            return;
        }
        if (!runtimeDefaultLocale.equals(defaultLocale) || !runtimeLocales.equals(locales)) {
            throw new IllegalStateException("프론트를 빌드할 때의 언어 설정(기본 " + defaultLocale + ", 목록 " + locales
                    + ")이 실행 설정(기본 " + runtimeDefaultLocale + ", 목록 " + runtimeLocales
                    + ")과 다릅니다. kasl.i18n.*는 환경별 설정으로 변경할 수 없습니다");
        }
    }

    /**
     * 빌드 때의 공개 다크 모드({@code site.themeDark}: {@code off}·{@code system}·{@code system-with-toggle})가 실행 설정과 같은지 확인한다.
     * 다르면 빌드가 검사하지 않은 테마가 나가거나(대비 검사 범위), 본문의 어두운 테마용 글자 색이 빠진다. 빌드 산출물에 이 값이 글자로 없으면 확인하지 않는다.
     *
     * @param runtimeThemeDark
     *            실행 설정의 값({@code kasl.theme.dark})
     * @throws IllegalStateException
     *             다를 때. 앱이 시작하지 않는다
     */
    public void requireSameThemeDark(String runtimeThemeDark) {
        if (!present || !(raw.get("site") instanceof Map<?, ?> site)
                || !(site.get("themeDark") instanceof String built)) {
            return;
        }
        if (!built.equals(runtimeThemeDark)) {
            throw new IllegalStateException(
                    "프론트를 빌드할 때의 공개 다크 모드(" + built + ")가 실행 설정(kasl.theme.dark=" + runtimeThemeDark
                            + ")과 다릅니다. kasl.theme.dark는 환경별 설정으로 변경할 수 없습니다");
        }
    }

    /**
     * 물건이나 유료 서비스를 파는 사이트이면 프론트도 파는 사이트로 빌드했는지({@code site.sells}) 확인한다. 아니면 모든 공개 화면에서 사업자 정보가 빠진다. 파는 사이트로 빌드한 것을 팔지
     * 않는 설정으로 실행하는 것은 막지 않는다: 서버가 사업자 정보를 싣지 않아 아무것도 표시되지 않는다.
     *
     * @param runtimeSells
     *            실행 설정({@code kasl.legal.sales.kinds})의 사이트가 파는지
     * @throws IllegalStateException
     *             파는데 프론트를 팔지 않는 사이트로 빌드했을 때. 앱이 시작하지 않는다
     */
    public void requireSells(boolean runtimeSells) {
        if (!present || !runtimeSells
                || (raw.get("site") instanceof Map<?, ?> site && Boolean.TRUE.equals(site.get("sells")))) {
            return;
        }
        throw new IllegalStateException(
                "물건이나 유료 서비스를 파는 사이트로 설정했는데(kasl.legal.sales.kinds) 프론트는 팔지 않는 사이트로 빌드했습니다. 공개 화면에 "
                        + "사업자 정보가 표시되지 않습니다. kasl.legal.sales.kinds를 application.yaml에 지정하고 다시 빌드하세요. 환경별 설정으로 변경할 수 없습니다");
    }

    /**
     * 빌드 때의 이미지 슬롯 요약({@code site.imageSlots}: 이름 → {@code { displayWidth, variants, aspect }})이 실행 설정과 같은지 확인한다. 다르면
     * 공개 화면의 {@code <Image>}가 서버에 없는 사본 폭이나 틀린 비율로 그린다. 빌드 산출물에 이 항목이 없으면 확인하지 않는다.
     *
     * @param runtimeSlots
     *            실행 설정의 슬롯 요약({@code ImageSlots.siteConfigSummary()})
     * @throws IllegalStateException
     *             다를 때. 앱이 시작하지 않는다
     */
    public void requireSameImageSlots(Map<String, ? extends Map<String, ?>> runtimeSlots) {
        if (!present || !(raw.get("site") instanceof Map<?, ?> site)
                || !(site.get("imageSlots") instanceof Map<?, ?> built)) {
            return;
        }
        String expected = canonicalSlots(runtimeSlots);
        String actual = canonicalSlots(built);
        if (!expected.equals(actual)) {
            throw new IllegalStateException("프론트를 빌드할 때의 이미지 슬롯 설정이 실행 설정과 다릅니다. kasl.image-slots.*는 환경별 설정으로 변경할 "
                    + "수 없습니다. 빌드: " + actual + ", 실행: " + expected);
        }
    }

    /**
     * 선택 모듈이 프론트 빌드 설정에 더한 절({@code site.<이름>})이 실행 설정과 같은지 확인한다. 빌드 산출물에 이 항목이 없으면 확인하지 않는다.
     *
     * @param name
     *            {@code site} 안의 이름(예: {@code boards})
     * @param settingName
     *            오류 문구에 적을 설정의 이름(예: {@code kasl.board.boards})
     * @param runtimeValue
     *            실행 설정의 값(글자와 그것을 담은 목록·지도)
     * @throws IllegalStateException
     *             다를 때. 앱이 시작하지 않는다
     */
    public void requireSameSection(String name, String settingName, Object runtimeValue) {
        if (!present || !(raw.get("site") instanceof Map<?, ?> site) || !site.containsKey(name)) {
            return;
        }
        Object built = site.get(name);
        if (!runtimeValue.equals(built)) {
            throw new IllegalStateException("프론트를 빌드할 때의 설정(" + settingName + ")이 실행 설정과 다릅니다. " + settingName
                    + "는 환경별 설정으로 변경할 수 없습니다. 빌드: " + built + ", 실행: " + runtimeValue);
        }
    }

    /**
     * 라우트 목록(언어마다 펼친 것). 서버는 이 목록으로 없는 주소의 404 판정, 고정 페이지의 메타 주입, {@code PublicPageProvider}와의 대조를 한다.
     *
     * @throws IllegalArgumentException
     *             항목의 모양이 맞지 않을 때
     */
    public List<FrontendRoute> routes() {
        if (!(raw.get("routes") instanceof List<?> values)) {
            return List.of();
        }
        List<FrontendRoute> routes = new ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof Map<?, ?> route) || !(route.get("pattern") instanceof String pattern)
                    || !(route.get("locale") instanceof String locale)
                    || !(route.get("render") instanceof String render)) {
                throw new IllegalArgumentException("kasl-manifest.json의 routes 항목에 pattern, locale, render가 있어야 합니다");
            }
            if (!render.equals("server") && !render.equals("prerender")) {
                throw new IllegalArgumentException("kasl-manifest.json에 알 수 없는 render 값이 있습니다: " + render);
            }
            routes.add(new FrontendRoute(pattern, locale, render.equals("prerender"), text(route.get("title")),
                    text(route.get("description")), text(route.get("file")),
                    Boolean.TRUE.equals(route.get("noindex"))));
        }
        return List.copyOf(routes);
    }

    /**
     * 메뉴와 푸터 링크에 있는 페이지의 주소(언어 접두어 제외). 이 가운데 내용이 없는 주소의 404 첫 HTML은 "준비 중" 문구다.
     *
     * @throws IllegalArgumentException
     *             항목이 {@code /}로 시작하는 글자가 아닐 때
     */
    public List<String> menuPaths() {
        if (!(raw.get("menuPaths") instanceof List<?> values)) {
            return List.of();
        }
        List<String> paths = new ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof String path) || !path.startsWith("/")) {
                throw new IllegalArgumentException("kasl-manifest.json의 menuPaths 항목은 /로 시작하는 주소여야 합니다: " + value);
            }
            paths.add(path);
        }
        return List.copyOf(paths);
    }

    /**
     * 공개 화면의 진입 HTML(템플릿) 파일 이름(번들 폴더 기준). 파일이 없었으면 {@code null}.
     */
    public @Nullable String publicTemplate() {
        return raw.get("templates") instanceof Map<?, ?> templates ? text(templates.get("public")) : null;
    }

    /**
     * 관리자 화면의 진입 HTML 파일 이름(번들 폴더 기준). 관리자 화면 번들이 없으면 {@code null}.
     */
    public @Nullable String adminTemplate() {
        return raw.get("templates") instanceof Map<?, ?> templates ? text(templates.get("admin")) : null;
    }

    /**
     * 번들 폴더(이 파일 기준). 기본 {@code client}.
     */
    public String clientDir() {
        String dir = text(raw.get("clientDir"));
        return dir == null ? "client" : dir;
    }

    /**
     * 프리렌더 폴더(이 파일 기준). 기본 {@code prerendered}.
     */
    public String prerenderDir() {
        String dir = text(raw.get("prerenderDir"));
        return dir == null ? "prerendered" : dir;
    }

    private static @Nullable String text(@Nullable Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }

    /** 슬롯 요약을 이름 순서로, 숫자 표기를 맞춰 한 줄로 적는다. */
    private static String canonicalSlots(Map<?, ?> slots) {
        Map<String, String> sorted = new TreeMap<>();
        for (Map.Entry<?, ?> entry : slots.entrySet()) {
            StringBuilder text = new StringBuilder();
            if (entry.getValue() instanceof Map<?, ?> slot) {
                text.append(number(slot.get("displayWidth")))
                        .append('/');
                if (slot.get("variants") instanceof List<?> variants) {
                    for (Object width : variants) {
                        text.append(number(width))
                                .append(',');
                    }
                }
                text.append('/')
                        .append(slot.get("aspect") == null ? "-" : String.valueOf(slot.get("aspect")));
            }
            sorted.put(String.valueOf(entry.getKey()), text.toString());
        }
        return sorted.toString();
    }

    private static String number(@Nullable Object value) {
        return value instanceof Number number ? String.valueOf(number.longValue()) : String.valueOf(value);
    }

    private static Map<String, Object> object(Map<String, Object> parent, String name) {
        if (!(parent.get(name) instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("kasl-manifest.json에 " + name + "이 없습니다");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> typed = (Map<String, Object>) map;
        return typed;
    }

    /** 인라인 스크립트가 없는 빌드는 빈 글자나 null을 적는다. */
    private static @Nullable String hash(@Nullable Object value) {
        if (value instanceof String text && !text.isBlank()) {
            return text;
        }
        return null;
    }
}
