package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 관리자 화면의 주소({@code kasl.admin.path})가 이미 쓰는 주소와 겹치는지 보는 시작 검사.
 *
 * <p>
 * 관리자 주소는 한 구간({@code /mgr-…})이고 {@link PublicPageHandler}가 그 아래의 모든 주소에 관리자 화면의 HTML 템플릿을 내준다. 그래서 이 값이 공개 라우트의 첫 구간이나
 * 정적 파일의 폴더와 같으면 그 주소들이 관리자 화면에 가려지고, API·상태 확인 주소와 같으면 관리자 화면이 뜨지 않는다. 어느 쪽이든 조용히 어긋나므로 시작을 막는다. 사이트를 만들 때의 검증 (새 사이트
 * 생성기 {@code kasl-new-site}의 {@code SiteQuestions.RESERVED_ADMIN_PATHS})은 코어가 정한 이름만 알고, 사이트가 더한 라우트와 켠 언어는 여기서만 볼 수
 * 있다.
 */
public final class AdminPathConflicts {

    /**
     * 코어가 쓰는 첫 구간. 새 사이트 생성기의 {@code SiteQuestions.RESERVED_ADMIN_PATHS}에 같은 이름이 있다. KASL의
     * {@code ./kasl-repo test new-site}가 이 줄을 글자 그대로 읽어 생성기의 목록과 비교하므로 글자로 적는다. 코어의 상수({@code RequestPaths.API},
     * {@code HealthController.PATH}, {@code MediaUrls.LOCAL_PREFIX})와 같은지는 {@code AdminPathConflictsTest}가 본다.
     */
    public static final List<String> RESERVED = List.of("/api", "/assets", "/health", "/uploads", "/error");

    private AdminPathConflicts() {
    }

    /**
     * 겹치면 시작을 막는다. 대소문자는 가리지 않고 비교한다(주소는 대소문자를 가리지만, 글자만 다른 주소를 관리자 주소로 두는 것은 실수다).
     *
     * @param adminPath
     *            관리자 화면의 주소
     * @param routes
     *            공개 라우트 표(언어 접두어가 붙은 패턴)
     * @param locales
     *            켠 언어
     * @param bundle
     *            프론트 빌드 산출물
     * @throws IllegalStateException
     *             관리자 주소가 이미 쓰는 주소와 겹칠 때
     */
    public static void require(String adminPath, RouteTable routes, KaslLocales locales, FrontendBundle bundle) {
        Map<String, String> taken = new LinkedHashMap<>();
        for (String reserved : RESERVED) {
            taken.putIfAbsent(key(reserved), "코어가 사용하는 주소 " + reserved);
        }
        for (Locale locale : locales.locales()) {
            String prefix = locales.pathPrefix(locale);
            if (!prefix.isEmpty()) {
                taken.putIfAbsent(key(prefix), "언어 접두어 " + prefix);
            }
        }
        for (RouteTable.Entry entry : routes.entries()) {
            String pattern = entry.route()
                    .pattern();
            String first = firstSegment(pattern);
            // 자리 값(:id)이나 나머지 전부(*)로 시작하는 라우트는 어떤 관리자 주소와도 겹친다: 관리자 주소가 먼저다.
            if (first.length() > 1 && !first.startsWith("/:") && !first.equals("/*")) {
                taken.putIfAbsent(key(first), "공개 라우트 " + pattern);
            }
        }
        String conflict = taken.get(key(adminPath));
        if (conflict == null && bundle.hasStaticDirectory(adminPath.substring(1))) {
            conflict = "프론트 빌드 산출물의 폴더 " + adminPath;
        }
        if (conflict != null) {
            throw new IllegalStateException(
                    "kasl.admin.path(" + adminPath + ")가 " + conflict + "와 겹칩니다. 다른 값으로 변경하세요");
        }
    }

    private static String firstSegment(String pattern) {
        int next = pattern.indexOf('/', 1);
        return next < 0 ? pattern : pattern.substring(0, next);
    }

    private static String key(String path) {
        return path.toLowerCase(Locale.ROOT);
    }
}
