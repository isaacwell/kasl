package dev.isaacwell.kasl.security.internal;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * IP 주소 하나나 대역(CIDR). IPv4와 IPv6를 함께 다룬다.
 *
 * <p>
 * 글자를 주소로 읽을 때 이름 풀이(DNS)를 하지 않는다. 요청 헤더에서 온 값을 읽는 데 쓰기 때문에, 숫자 표기가 아닌 값은 주소가 아닌 것으로 본다.
 */
public final class IpRange {

    private static final int IPV6_BITS = 128;

    private static final Pattern DOTTED_QUAD = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");

    /** 횟수 제한과 차단에서 IPv6 사용자 하나로 보는 대역의 길이. 통신사는 가입자에게 /64를 준다. */
    public static final int IPV6_SUBNET_BITS = 64;

    private final byte[] network;

    private final int prefixLength;

    private IpRange(byte[] network, int prefixLength) {
        this.network = network;
        this.prefixLength = prefixLength;
    }

    /**
     * 숫자 표기 주소를 읽는다. 주소가 아니면 빈 값. IPv4를 감싼 IPv6 표기({@code ::ffff:1.2.3.4})는 IPv4로 읽는다.
     */
    public static Optional<InetAddress> parseAddress(@Nullable String text) {
        if (text == null) {
            return Optional.empty();
        }
        String stripped = text.strip();
        if (stripped.isEmpty() || stripped.length() > 45 || stripped.indexOf('%') >= 0) {
            return Optional.empty();
        }
        // "1"이나 "10.1"처럼 줄여 쓴 IPv4 표기는 받지 않는다.
        if (stripped.indexOf(':') < 0 && !DOTTED_QUAD.matcher(stripped)
                .matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(InetAddress.ofLiteral(stripped));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * 주소({@code 10.89.0.2}, {@code fd00::2})나 대역({@code 10.89.0.0/24}, {@code fd00::/64})을 읽는다.
     *
     * @throws IllegalArgumentException
     *             주소나 대역 표기가 아닐 때
     */
    public static IpRange parse(String text) {
        String stripped = text.strip();
        int slash = stripped.indexOf('/');
        String addressPart = slash < 0 ? stripped : stripped.substring(0, slash);
        InetAddress address = parseAddress(addressPart)
                .orElseThrow(() -> new IllegalArgumentException("IP 주소나 대역이 아닙니다: " + text));
        int bits = address.getAddress().length * 8;
        int prefix = bits;
        if (slash >= 0) {
            try {
                prefix = Integer.parseInt(stripped.substring(slash + 1));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("대역의 길이가 숫자가 아닙니다: " + text, e);
            }
            if (prefix < 0 || prefix > bits) {
                throw new IllegalArgumentException("대역의 길이가 범위를 벗어났습니다: " + text);
            }
        }
        return new IpRange(mask(address.getAddress(), prefix), prefix);
    }

    /**
     * 횟수 제한과 차단에서 방문자 하나로 묶는 단위: IPv4는 주소 그대로, IPv6는 /64 대역. IPv6 사용자는 대역 안에서 주소를 얼마든지 바꿀 수 있어서 주소 하나로 세면 제한이 무력해진다.
     */
    public static IpRange clientUnit(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (address instanceof Inet6Address) {
            return new IpRange(mask(bytes, IPV6_SUBNET_BITS), IPV6_SUBNET_BITS);
        }
        return new IpRange(bytes, bytes.length * 8);
    }

    /**
     * 주소가 이 대역에 드는지. IPv4 대역은 IPv4 주소만, IPv6 대역은 IPv6 주소만 품는다.
     */
    public boolean contains(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (bytes.length != network.length) {
            return false;
        }
        return Arrays.equals(mask(bytes, prefixLength), network);
    }

    /**
     * 표준 표기. 주소 하나이면 주소만({@code 203.0.113.7}), 대역이면 길이를 붙인다({@code 2001:db8:1:2::/64}).
     */
    @Override
    public String toString() {
        String address;
        try {
            address = InetAddress.getByAddress(network)
                    .getHostAddress();
        } catch (UnknownHostException e) {
            throw new IllegalStateException("주소의 길이가 잘못됐습니다", e);
        }
        if (prefixLength == network.length * 8) {
            return address;
        }
        if (network.length * 8 == IPV6_BITS) {
            return compressIpv6(address) + "/" + prefixLength;
        }
        return address + "/" + prefixLength;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof IpRange range && prefixLength == range.prefixLength
                && Arrays.equals(network, range.network);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(network) + prefixLength;
    }

    private static byte[] mask(byte[] address, int prefix) {
        byte[] masked = address.clone();
        for (int index = 0; index < masked.length; index++) {
            int bitsBefore = index * 8;
            if (bitsBefore >= prefix) {
                masked[index] = 0;
            } else if (prefix - bitsBefore < 8) {
                masked[index] = (byte) (masked[index] & (0xFF << (8 - (prefix - bitsBefore))));
            }
        }
        return masked;
    }

    /** {@code 2001:db8:1:2:0:0:0:0}의 끝에 이어진 0 묶음을 {@code ::}로 줄인다. 키로 쓰는 값이라 표기를 하나로 고정한다. */
    private static String compressIpv6(String address) {
        String trimmed = address.replaceAll("(:0)+$", "");
        if (trimmed.length() == address.length()) {
            return address;
        }
        return trimmed.equals("0") ? "::" : trimmed + "::";
    }
}
