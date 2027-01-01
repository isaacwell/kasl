package dev.isaacwell.kasl.infra.site;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 자체 외부 접속 장비의 주소({@code server.conf}의 {@code EDGE_TRUSTED}): IPv4 주소나 CIDR을 쉼표로 나눠(공백 없이) 적는다. 이 목록 밖에서 온 연결은 서버의
 * nftables와 앞단 프록시(Caddy)가 막는다. 앱은 앞단 프록시가 넘긴 방문자 IP 헤더를 믿으므로, 목록이 넓으면 그 안의 누구나 헤더를 지어낼 수 있다.
 *
 * <p>
 * 서버의 {@code common.sh}({@code kasl_edge_trusted_problem}·{@code kasl_edge_trusted_wide})와 같은 규칙이고 알림 문구도 같다(KASL 저장소의
 * {@code check deploy}가 값들을 비교한다).
 */
public final class EdgeTrusted {

    /** 이보다 넓은 대역(길이가 더 짧은 CIDR)과 전체 대역은 거부한다. */
    public static final int MIN_PREFIX = 8;

    /** 이보다 넓은 대역은 받되 경고한다. */
    public static final int WARN_PREFIX = 16;

    /** 적을 수 있는 주소·대역의 수. */
    public static final int MAX_ENTRIES = 32;

    private static final int MAX_LENGTH = 600;
    private static final Pattern SHAPE = Pattern.compile("^[0-9./]+(,[0-9./]+)*$");
    private static final Pattern ENTRY = Pattern
            .compile("^([0-9]{1,3})\\.([0-9]{1,3})\\.([0-9]{1,3})\\.([0-9]{1,3})(/([0-9]{1,2}))?$");

    private EdgeTrusted() {
    }

    /** 값이 틀렸으면 그 까닭(한 줄), 맞으면 null. */
    public static @Nullable String problem(String value) {
        if (value.length() > MAX_LENGTH || !SHAPE.matcher(value)
                .matches()) {
            return "IPv4 주소나 CIDR을 쉼표로 나눠 기재하세요(공백 없이, IPv6는 받지 않습니다. 예: 192.0.2.10,192.0.2.16/28)";
        }
        String[] entries = value.split(",", -1);
        if (entries.length > MAX_ENTRIES) {
            return MAX_ENTRIES + "개까지 기재할 수 있습니다(현재 " + entries.length + "개)";
        }
        for (String entry : entries) {
            Matcher matcher = ENTRY.matcher(entry);
            if (!matcher.matches()) {
                return "IPv4 주소나 CIDR 형식이 아닙니다: " + entry;
            }
            long address = 0;
            for (int index = 1; index <= 4; index++) {
                int octet = Integer.parseInt(matcher.group(index));
                if (octet > 255) {
                    return "IPv4 주소 형식이 아닙니다: " + entry;
                }
                address = address << 8 | octet;
            }
            int prefix = prefix(matcher);
            if (prefix > 32) {
                return "CIDR의 길이는 32까지입니다: " + entry;
            }
            if (prefix < MIN_PREFIX) {
                return "전체 대역이거나 /" + MIN_PREFIX + "보다 넓은 대역은 받지 않습니다(자체 장비의 주소만 기재하세요): " + entry;
            }
            long hostMask = (1L << (32 - prefix)) - 1;
            if ((address & hostMask) != 0) {
                return "CIDR은 대역의 첫 주소로 기재하세요(주소 하나면 /길이를 제외하세요): " + entry;
            }
        }
        return null;
    }

    /** 받기는 하지만 지나치게 넓은 대역({@code /16}보다 넓다). 값은 {@link #problem}을 지난 것이다. */
    public static List<String> wide(String value) {
        List<String> wide = new ArrayList<>();
        for (String entry : value.split(",", -1)) {
            Matcher matcher = ENTRY.matcher(entry);
            if (matcher.matches() && prefix(matcher) < WARN_PREFIX) {
                wide.add(entry);
            }
        }
        return List.copyOf(wide);
    }

    private static int prefix(Matcher matcher) {
        String prefix = matcher.group(6);
        return prefix == null ? 32 : Integer.parseInt(prefix);
    }
}
