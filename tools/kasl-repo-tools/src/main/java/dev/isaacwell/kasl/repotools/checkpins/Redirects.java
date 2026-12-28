package dev.isaacwell.kasl.repotools.checkpins;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** 넘겨주기(3xx)의 다음 주소. */
final class Redirects {

    private Redirects() {
    }

    /**
     * 다음 주소. 요청 주소와 이동 주소에는 인증 값이 들 수 있어, 거절할 때 호스트만 적고 원인 예외를 붙이지 않는다(그 메시지에 주소가 든다).
     *
     * @throws Http.Unreachable
     *             이동 주소가 http(s) 주소가 아니거나, https에서 http로 내려감
     */
    static String next(String target, String location) {
        URI from = URI.create(target);
        URI next;
        try {
            next = from.resolve(location);
        } catch (IllegalArgumentException e) {
            throw new Http.Unreachable(from.getHost() + ": 이동할 주소가 잘못되었습니다");
        }
        String scheme = String.valueOf(next.getScheme())
                .toLowerCase(Locale.ROOT);
        if (next.getHost() == null || !Set.of("http", "https")
                .contains(scheme)) {
            throw new Http.Unreachable(from.getHost() + ": 이동할 주소가 잘못되었습니다");
        }
        if (scheme.equals("http") && "https".equalsIgnoreCase(from.getScheme())) {
            throw new Http.Unreachable(from.getHost() + ": https에서 http로 이동하라는 응답이라 따라가지 않았습니다");
        }
        return next.toString();
    }
}
