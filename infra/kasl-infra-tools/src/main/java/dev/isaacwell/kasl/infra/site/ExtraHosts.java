package dev.isaacwell.kasl.infra.site;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 권장 인프라의 리버스 프록시가 사이트의 다른 컨테이너로 전달할 도메인({@code site.conf}의 {@code EXTRA_HOSTS}, {@code <도메인>=ext-<이름>:<포트>}를 공백으로 나눔).
 * 대상은 이 서버의 컨테이너 {@code <사이트>-ext-<이름>}뿐이다. 앱({@code app})은 대상으로 받지 않는다: 앱은 관리자 화면을 도메인으로 구분하지 않으므로, 전달하면 관리자 화면을 포함한
 * 사이트 전체가 그 도메인에서도 열린다.
 *
 * <p>
 * 서버의 {@code common.sh}({@code kasl_extra_hosts_problem})와 같은 규칙이고 문구도 같다(KASL 저장소의 {@code check deploy}가 비교한다).
 */
public final class ExtraHosts {

    /** {@code site.conf}의 이름. */
    public static final String KEY = "EXTRA_HOSTS";

    /** 지정할 수 있는 도메인의 수. */
    public static final int MAX = 8;

    /** 추가 호스트를 지정했을 때 알리는 한 줄. */
    public static final String NOTICE = "추가 호스트(EXTRA_HOSTS)의 컨테이너는 사이트가 직접 운영하며 KASL의 보안 헤더, 점검 모드, 관리자 접근 제한이 적용되지 않습니다."
            + " 추가 호스트가 본 사이트 도메인의 하위 도메인이면 브라우저가 같은 사이트로 취급하므로, 그 컨테이너의 화면에 취약점이 있을 때 본 사이트의 로그인 상태로 요청을 보낼 수 있습니다."
            + " 본 사이트와 다른 등록 도메인을 권장합니다. 추가 호스트의 접속 로그도 본 사이트와 같은 기간 동안 보관됩니다";

    private static final Pattern TARGET = Pattern.compile("ext-[a-z0-9]([a-z0-9-]{0,28}[a-z0-9])?:([1-9][0-9]{3,4})");

    private static final int MIN_PORT = 1024;
    private static final int MAX_PORT = 65_535;

    private ExtraHosts() {
    }

    /**
     * 올바르지 않은 이유.
     *
     * @param value
     *            {@code EXTRA_HOSTS}의 값
     * @param siteDomain
     *            {@code SITE_DOMAIN}의 값
     * @param mediaDomain
     *            {@code MEDIA_DOMAIN}의 값
     * @param edge
     *            {@code EDGE}의 값
     * @param proxy
     *            {@code PROXY}의 값
     * @return 올바르면 null
     */
    public static @Nullable String problem(String value, String siteDomain, String mediaDomain, String edge,
            String proxy) {
        List<String> entries = SiteConf.words(value);
        if (entries.isEmpty()) {
            return null;
        }
        if (edge.equals("direct") || proxy.equals("external")) {
            return "EXTRA_HOSTS는 PROXY=recommended이고 EDGE가 recommended 또는 external일 때만 사용할 수 있습니다"
                    + "(EDGE=direct에서는 추가 호스트의 인증서를 발급하지 않습니다)";
        }
        if (entries.size() > MAX) {
            return "EXTRA_HOSTS는 " + MAX + "개까지 기재할 수 있습니다";
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            String entry = entries.get(i);
            String nth = (i + 1) + "번째 항목";
            int eq = entry.indexOf('=');
            String host = eq < 0 ? entry : entry.substring(0, eq);
            if (eq < 0 || !SiteConf.isDomain(host)) {
                return "EXTRA_HOSTS의 " + nth
                        + "의 형식이 올바르지 않습니다: <소문자 도메인>=ext-<이름>:<포트>로 기재하세요(예: files.example.kr=ext-viewer:8080)";
            }
            Matcher target = TARGET.matcher(entry.substring(eq + 1));
            if (!target.matches() || Integer.parseInt(target.group(2)) < MIN_PORT
                    || Integer.parseInt(target.group(2)) > MAX_PORT) {
                return "EXTRA_HOSTS의 " + nth
                        + "의 대상이 올바르지 않습니다: 사이트가 운영하는 컨테이너만 ext-<이름>:<포트 1024~65535>로 지정할 수 있습니다. 앱(app)과 KASL의 컨테이너, IP 주소는 지정할 수 없습니다";
            }
            if (host.equals(siteDomain) || host.equals("www." + siteDomain) || host.equals(mediaDomain)) {
                return "EXTRA_HOSTS의 " + nth + "의 도메인은 이 사이트가 사용하는 도메인입니다(SITE_DOMAIN, www, MEDIA_DOMAIN)";
            }
            if (!seen.add(host)) {
                return "EXTRA_HOSTS에 같은 도메인이 두 번 있습니다(" + nth + ")";
            }
        }
        return null;
    }
}
