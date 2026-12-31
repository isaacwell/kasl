package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.ReportLocationHosts;
import dev.isaacwell.kasl.moderation.ReportTarget;
import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 신고된 글의 게시 위치: 사이트 안의 경로({@link ReportTarget#publicPath})나 다른 도메인의 전체 주소({@link ReportTarget#publicAddress}).
 *
 * <p>
 * 전체 주소는 신고 기록과 메일에 남으므로 허용한 호스트의 {@code https} 주소만 받는다. 호스트는 소문자의 퓨니코드로 맞춰 비교한다. 사용자 정보({@code user@})와 조각({@code #})이
 * 있거나 2,000자를 넘거나, 운영 환경에서 포트가 있으면 받지 않는다. 운영 환경이 아니면 {@code http}와 포트를 허용한다.
 */
public class ReportLocations {

    private static final Logger log = LoggerFactory.getLogger(ReportLocations.class);

    private static final int MAX_LENGTH = 2000;

    private static final Pattern AUTHORITY = Pattern.compile("([^:@\\[\\]%]+)(:[0-9]{1,5})?");

    private final String baseUrl;

    private final ReportLocationHosts hosts;

    private final boolean production;

    /**
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음). 사이트 안의 경로에 붙인다
     * @param hosts
     *            허용하는 호스트
     * @param production
     *            운영 환경인지
     */
    public ReportLocations(String baseUrl, ReportLocationHosts hosts, boolean production) {
        this.baseUrl = baseUrl;
        this.hosts = hosts;
        this.production = production;
    }

    /**
     * 설정에 적은 호스트의 목록으로 만든다.
     *
     * @throws IllegalStateException
     *             호스트 이름이 아닌 값이 있을 때
     */
    public static ReportLocationHosts listed(List<String> names) {
        Set<String> allowed = names.stream()
                .map(name -> {
                    String host = name.contains(":") || name.contains("/") ? null : ascii(name.strip());
                    if (host == null) {
                        throw new IllegalStateException(
                                "kasl.report.location-hosts에는 호스트 이름만 적습니다(예: shop.example.com): "
                                        + name);
                    }
                    return host;
                })
                .collect(Collectors.toUnmodifiableSet());
        return allowed::contains;
    }

    /**
     * 이 글의 게시 위치.
     */
    Location of(ReportTarget target, long targetId) {
        URI address = target.publicAddress(targetId);
        if (address != null) {
            String accepted = accept(address);
            if (accepted == null) {
                log.error("신고 대상 {}:{}의 전체 주소(publicAddress)를 게시 위치로 기록하지 않습니다. 허용한 호스트(kasl.report.location-hosts나 "
                        + "ReportLocationHosts 빈)의 https 주소여야 하고 사용자 정보, 조각, 포트가 없어야 합니다", target.type(), targetId);
            }
            return new Location(accepted, accepted == null);
        }
        String path = target.publicPath(targetId);
        String full = path == null || !path.startsWith("/") ? null : baseUrl + path;
        return new Location(full != null && full.length() <= MAX_LENGTH ? full : null, false);
    }

    /**
     * 관리자가 등록하거나 조치하는 글의 게시 위치.
     *
     * @throws ReportLocationRejectedException
     *             기능이 준 전체 주소를 받지 않을 때
     */
    Location require(ReportTarget target, long targetId) {
        Location location = of(target, targetId);
        if (location.rejected()) {
            throw new ReportLocationRejectedException();
        }
        return location;
    }

    private @Nullable String accept(URI address) {
        String scheme = address.getScheme() == null
                ? ""
                : address.getScheme()
                        .toLowerCase(Locale.ROOT);
        boolean secure = "https".equals(scheme);
        if (!secure && (production || !"http".equals(scheme))) {
            return null;
        }
        String authority = address.getRawAuthority();
        if (authority == null || address.getRawFragment() != null) {
            return null;
        }
        Matcher parts = AUTHORITY.matcher(authority);
        if (!parts.matches()) {
            return null;
        }
        String port = parts.group(2) == null ? "" : parts.group(2);
        String host = ascii(parts.group(1));
        if (host == null || (production && !port.isEmpty()) || !hosts.allowed(host)) {
            return null;
        }
        try {
            String path = address.getRawPath() == null ? "" : address.getRawPath();
            String query = address.getRawQuery() == null ? "" : "?" + address.getRawQuery();
            String accepted = new URI(scheme + "://" + host + port + path + query).toASCIIString();
            return accepted.length() <= MAX_LENGTH ? accepted : null;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /** 소문자의 퓨니코드로 바꾼 호스트. 호스트 이름이 아니면 {@code null}. */
    private static @Nullable String ascii(String host) {
        try {
            String ascii = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
                    .toLowerCase(Locale.ROOT);
            return ascii.isEmpty() ? null : ascii;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 게시 위치.
     *
     * @param url
     *            전체 주소. 모르거나 받지 않았으면 {@code null}
     * @param rejected
     *            기능이 준 전체 주소를 받지 않았는지
     */
    record Location(@Nullable String url, boolean rejected) {
    }
}
