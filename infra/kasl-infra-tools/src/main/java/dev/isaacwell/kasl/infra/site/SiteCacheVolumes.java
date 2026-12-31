package dev.isaacwell.kasl.infra.site;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 앱이 다시 생성할 수 있는 산출물을 저장하는 폴더의 이름({@code site.conf}의 {@code SITE_CACHE_VOLUMES}, 공백으로 나눔). 서버의 {@code kasl-render}가
 * 이름마다 {@code /srv/<사이트>/site-cache/<이름>}을 앱 컨테이너의 {@code /data/site-cache/<이름>}에 연결한다. 경로는 받지 않는다: 호스트의 다른 폴더나 비밀 값을
 * 연결하지 못하게 한다.
 *
 * <p>
 * 서버의 {@code common.sh}({@code kasl_site_cache_problem})와 같은 규칙이고 문구도 같다(KASL 저장소의 {@code check deploy}가 비교한다).
 */
public final class SiteCacheVolumes {

    /** {@code site.conf}의 이름. */
    public static final String KEY = "SITE_CACHE_VOLUMES";

    /** 지정할 수 있는 폴더의 수. */
    public static final int MAX = 4;

    /** KASL이 사용하는 폴더의 이름. 같은 이름의 폴더를 혼동하지 않게 받지 않는다. */
    public static final List<String> RESERVED = List.of("uploads", "replay", "export", "status", "maint", "site-data",
            "log-preserve");

    /** 폴더를 지정했을 때 알리는 한 줄. */
    public static final String NOTICE = "SITE_CACHE_VOLUMES의 폴더는 백업하지 않고 복원하지 않습니다. 복원한 뒤에는 비어 있거나 DB와 맞지 않을 수 있으므로,"
            + " 앱이 다시 생성할 수 있는 산출물만 저장하세요. 정보주체의 삭제 요구, 보관 기간, 법적 보류가 이 폴더에는 적용되지 않습니다."
            + " 개인정보와 원본 파일은 업로드 기능으로 저장하세요. 용량 제한이 없으므로 이 폴더가 디스크를 채우면 업로드와 DB도 영향을 받습니다";

    private static final Pattern NAME = Pattern.compile("[a-z0-9]([a-z0-9-]{0,28}[a-z0-9])?");

    private SiteCacheVolumes() {
    }

    /**
     * 올바르지 않은 이유.
     *
     * @param value
     *            {@code SITE_CACHE_VOLUMES}의 값
     * @return 올바르면 null
     */
    public static @Nullable String problem(String value) {
        List<String> names = SiteConf.words(value);
        if (names.size() > MAX) {
            return "SITE_CACHE_VOLUMES는 " + MAX + "개까지 기재할 수 있습니다";
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            String nth = (i + 1) + "번째 이름";
            if (!NAME.matcher(name)
                    .matches()) {
                return "SITE_CACHE_VOLUMES의 " + nth
                        + "의 형식이 올바르지 않습니다: 폴더의 이름만 소문자, 숫자, 하이픈 30자 이하로 기재하세요. 경로는 기재하지 않습니다(예: reports)";
            }
            if (RESERVED.contains(name)) {
                return "SITE_CACHE_VOLUMES의 " + nth + "은 KASL이 사용하는 폴더의 이름입니다. 다른 이름을 사용하세요";
            }
            if (!seen.add(name)) {
                return "SITE_CACHE_VOLUMES에 같은 이름이 두 번 있습니다(" + nth + ")";
            }
        }
        return null;
    }
}
