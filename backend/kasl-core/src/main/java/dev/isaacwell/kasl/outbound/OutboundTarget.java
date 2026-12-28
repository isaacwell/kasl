package dev.isaacwell.kasl.outbound;

import java.net.URI;
import java.util.Locale;

/**
 * 앱이 설정에서 아는 바깥 목적지 하나. 앱 시작 때 짧게 이어 보는 대상이다.
 *
 * @param labelKey
 *            쓰임의 메시지 키(예: {@code kasl.review.alert.outbound-unreachable.target.mail}). 알림의 글에 들어간다. 문구 사전에 없으면 웹 앱이
 *            시작하지 않는다
 * @param host
 *            호스트(소문자)
 * @param port
 *            포트
 */
public record OutboundTarget(String labelKey, String host, int port) {

    /**
     * 호스트를 소문자로 둔다.
     */
    public OutboundTarget {
        host = host.toLowerCase(Locale.ROOT);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("포트는 1~65535여야 합니다: " + port);
        }
    }

    /**
     * 주소({@code https://호스트[:포트]/…})의 호스트와 포트. 포트가 없으면 https는 443, http는 80이다.
     *
     * @throws IllegalArgumentException
     *             호스트가 없거나 https·http가 아니면
     */
    public static OutboundTarget of(String labelKey, URI uri) {
        String host = uri.getHost();
        String scheme = uri.getScheme();
        if (host == null || scheme == null) {
            throw new IllegalArgumentException("호스트가 있는 주소여야 합니다: " + uri);
        }
        int port = uri.getPort();
        if (port < 0) {
            if ("https".equalsIgnoreCase(scheme)) {
                port = 443;
            } else if ("http".equalsIgnoreCase(scheme)) {
                port = 80;
            } else {
                throw new IllegalArgumentException("https나 http 주소여야 합니다: " + uri);
            }
        }
        return new OutboundTarget(labelKey, host, port);
    }

    /** {@code 호스트:포트}. */
    public String address() {
        return host + ":" + port;
    }
}
