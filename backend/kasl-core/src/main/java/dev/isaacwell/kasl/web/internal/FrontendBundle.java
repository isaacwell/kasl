package dev.isaacwell.kasl.web.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * 프론트 빌드 산출물의 파일들: 진입 HTML(템플릿), 프리렌더한 고정 페이지, 정적 파일.
 *
 * <p>
 * HTML 템플릿({@code index.html}, {@code admin.html})은 서버가 자리 표시를 채워 내보내는 것이라 <b>정적 파일로 내주지 않는다.</b> 프리렌더 파일은 jar 안에서 바뀌지
 * 않으므로 한 번 읽어 메모리에 둔다.
 *
 * <p>
 * 산출물이 없는 개발 환경(프론트는 Vite 개발 서버가 내준다)과 사이트의 테스트에서는 코어에 든 최소 HTML 템플릿을 쓴다. 스크립트가 없어 화면은 뜨지 않지만 서버 본문·메타·초기 데이터는 그대로 나오므로
 * 첫 HTML을 프론트 빌드 없이 확인하고 테스트할 수 있다.
 */
public final class FrontendBundle {

    /** 서버가 {@code <head>} 메타를 넣는 자리. */
    public static final String HEAD_MARK = "<!--kasl:head-->";

    /** 서버 본문이 들어가는 자리. */
    public static final String BODY_MARK = "<!--kasl:body-->";

    /** 서버가 초기 데이터를 넣는 자리. */
    public static final String DATA_MARK = "<!--kasl:data-->";

    /** 산출물이 없을 때 쓰는 최소 HTML 템플릿. 스크립트와 스타일이 없다. */
    static final String DEVELOPMENT_TEMPLATE = """
            <!doctype html>
            <html lang="ko">
              <head>
                <meta charset="utf-8" />
                <meta name="viewport" content="width=device-width, initial-scale=1" />
                <meta name="color-scheme" content="light dark" />
                <!--kasl:head-->
              </head>
              <body>
                <div id="root"><!--kasl:body--></div>
                <!--kasl:data-->
              </body>
            </html>
            """;

    private static final Pattern HTML_LANG = Pattern.compile("<html\\s+lang=\"[^\"]*\"");

    private final boolean built;

    private final String publicTemplate;

    private final @Nullable String adminTemplate;

    private final @Nullable String clientBase;

    private final @Nullable String prerenderBase;

    private final List<String> templateNames;

    private final Set<String> menuPaths;

    private final @Nullable ResourceLoader resourceLoader;

    private final Map<String, String> prerendered = new ConcurrentHashMap<>();

    private FrontendBundle(boolean built, String publicTemplate, @Nullable String adminTemplate,
            @Nullable String clientBase, @Nullable String prerenderBase, List<String> templateNames,
            Set<String> menuPaths, @Nullable ResourceLoader resourceLoader) {
        this.built = built;
        this.publicTemplate = publicTemplate;
        this.adminTemplate = adminTemplate;
        this.clientBase = clientBase;
        this.prerenderBase = prerenderBase;
        this.templateNames = templateNames;
        this.menuPaths = menuPaths;
        this.resourceLoader = resourceLoader;
    }

    /**
     * 산출물이 없을 때의 값(개발 환경, 사이트의 테스트).
     */
    public static FrontendBundle development() {
        return new FrontendBundle(false, DEVELOPMENT_TEMPLATE, null, null, null, List.of(), Set.of(), null);
    }

    /**
     * 산출물을 읽는다. HTML 템플릿과 프리렌더 파일이 모두 있는지, HTML 템플릿에 서버가 채울 자리가 있는지 여기서 확인한다.
     *
     * @param manifest
     *            빌드 산출물의 목록 파일
     * @param manifestLocation
     *            그 파일의 위치({@code kasl.frontend.manifest}). 번들 폴더와 프리렌더 폴더는 이 파일 옆에 있다
     * @throws IllegalStateException
     *             파일이 없거나 HTML 템플릿의 모양이 맞지 않을 때. 앱이 시작하지 않는다
     */
    public static FrontendBundle load(FrontendManifest manifest, String manifestLocation,
            ResourceLoader resourceLoader) {
        if (!manifest.present()) {
            return development();
        }
        String base = manifestLocation.substring(0, manifestLocation.lastIndexOf('/') + 1);
        String clientBase = base + requireSafe(manifest.clientDir()) + "/";
        String prerenderBase = base + requireSafe(manifest.prerenderDir()) + "/";
        String publicName = manifest.publicTemplate();
        if (publicName == null) {
            throw new IllegalStateException("kasl-manifest.json에 templates.public이 없습니다");
        }
        String publicTemplate = read(resourceLoader, clientBase + requireSafe(publicName));
        for (String mark : List.of(HEAD_MARK, BODY_MARK, DATA_MARK)) {
            if (!publicTemplate.contains(mark)) {
                throw new IllegalStateException("공개 화면의 진입 HTML(" + publicName + ")에 " + mark + " 자리가 없습니다");
            }
        }
        if (!HTML_LANG.matcher(publicTemplate)
                .find()) {
            throw new IllegalStateException("공개 화면의 진입 HTML(" + publicName + ")에 <html lang=\"…\">이 없습니다");
        }
        String adminName = manifest.adminTemplate();
        String adminTemplate = null;
        if (adminName != null) {
            adminTemplate = read(resourceLoader, clientBase + requireSafe(adminName));
            if (!adminTemplate.contains(HEAD_MARK)) {
                throw new IllegalStateException("관리자 화면의 진입 HTML(" + adminName + ")에 " + HEAD_MARK + " 자리가 없습니다");
            }
        }
        FrontendBundle bundle = new FrontendBundle(true, publicTemplate, adminTemplate, clientBase, prerenderBase,
                adminName == null ? List.of(publicName) : List.of(publicName, adminName),
                Set.copyOf(manifest.menuPaths()), resourceLoader);
        for (FrontendRoute route : manifest.routes()) {
            String file = route.file();
            if (route.prerender() && file != null) {
                bundle.prerendered(file);
            }
        }
        return bundle;
    }

    /**
     * 프론트 빌드 산출물로 만든 값인지. 아니면 코어의 최소 HTML 템플릿이다.
     */
    public boolean built() {
        return built;
    }

    /**
     * 공개 화면의 HTML 템플릿.
     */
    public String publicTemplate() {
        return publicTemplate;
    }

    /**
     * 관리자 화면의 HTML 템플릿. 관리자 화면 번들이 없으면 {@code null}.
     */
    public @Nullable String adminTemplate() {
        return adminTemplate;
    }

    /**
     * 메뉴와 푸터 링크에 있는 페이지의 주소(언어 접두어 제외). 산출물이 없으면(개발 환경) 비어 있다.
     */
    public Set<String> menuPaths() {
        return menuPaths;
    }

    /**
     * 프리렌더한 고정 페이지의 HTML. 서버가 채울 {@code head}·{@code data} 자리가 남아 있다.
     *
     * @param file
     *            라우트 목록의 파일 이름(프리렌더 폴더 기준)
     * @throws IllegalStateException
     *             파일이 없거나 자리가 없을 때
     */
    public String prerendered(String file) {
        return prerendered.computeIfAbsent(file, name -> {
            if (resourceLoader == null || prerenderBase == null) {
                throw new IllegalStateException("프리렌더 파일이 없습니다: " + name);
            }
            String html = read(resourceLoader, prerenderBase + requireSafe(name));
            if (!html.contains(HEAD_MARK) || !html.contains(DATA_MARK)) {
                throw new IllegalStateException("프리렌더 파일(" + name + ")에 서버가 채울 자리가 없습니다");
            }
            return html;
        });
    }

    /**
     * 정적 파일(번들 폴더의 스크립트, 스타일, 글꼴, 이미지). HTML 템플릿과 폴더, 폴더 밖의 경로는 내주지 않는다.
     *
     * @param path
     *            요청 경로({@code /assets/index-abc.js})
     */
    public Optional<Resource> staticFile(String path) {
        if (resourceLoader == null || clientBase == null || !isSafeStaticPath(path)) {
            return Optional.empty();
        }
        String name = path.substring(1);
        if (templateNames.contains(name)) {
            return Optional.empty();
        }
        Resource resource = resourceLoader.getResource(clientBase + name);
        if (!resource.exists() || !resource.isReadable()) {
            return Optional.empty();
        }
        return Optional.of(resource);
    }

    /**
     * 번들 폴더 바로 아래에 그 이름의 폴더가 있는지({@code assets}, 사이트가 {@code public/}에 둔 폴더). 관리자 주소가 정적 파일을 가리는지 보는 시작 검사가 쓴다. 산출물이
     * 없으면 거짓이다.
     *
     * @param name
     *            폴더 이름(빗금 없이)
     */
    public boolean hasStaticDirectory(String name) {
        if (resourceLoader == null || clientBase == null || name.isEmpty() || name.contains("/")
                || name.startsWith(".")) {
            return false;
        }
        return resourceLoader.getResource(clientBase + name + "/")
                .exists();
    }

    /** 확장자가 있는 파일 이름으로 끝나고, 위로 올라가는 구간이나 숨김 파일이 없는 경로만 받는다. */
    static boolean isSafeStaticPath(String path) {
        if (!path.startsWith("/") || path.endsWith("/") || path.contains("\\") || path.contains("//")
                || path.contains("%") || path.contains(":")) {
            return false;
        }
        for (String segment : path.substring(1)
                .split("/", -1)) {
            if (segment.isEmpty() || segment.startsWith(".")) {
                return false;
            }
        }
        String last = path.substring(path.lastIndexOf('/') + 1);
        int dot = last.lastIndexOf('.');
        return dot > 0 && dot < last.length() - 1;
    }

    private static String requireSafe(String name) {
        if (name.startsWith("/") || name.contains("..") || name.contains("\\") || name.contains(":")) {
            throw new IllegalStateException("kasl-manifest.json의 파일 이름이 맞지 않습니다: " + name);
        }
        return name;
    }

    private static String read(ResourceLoader resourceLoader, String location) {
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            throw new IllegalStateException("프론트 빌드 산출물에 파일이 없습니다: " + location);
        }
        try (InputStream input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("프론트 빌드 산출물을 읽을 수 없습니다: " + location, e);
        }
    }
}
