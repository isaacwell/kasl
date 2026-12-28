package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.security.internal.IpRange;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 많은 대역에서 주소 하나를 빨리 찾는 표: 시작 주소로 정렬한 배열과 이진 탐색.
 *
 * <p>
 * 국내 IP 목록은 IPv4 수천 줄, IPv6 수백 줄이다. 대역마다 시작과 끝 주소(바이트 배열)를 두고, 겹치거나 품는 대역은 합쳐 서로 겹치지 않게 만든다. 찾을 때는 "시작이 이 주소보다 크지 않은
 * 마지막 대역"을 이진 탐색으로 찾아 그 끝과 비교한다. IPv4와 IPv6는 표를 따로 둔다. 한 번 만들면 바뀌지 않는다.
 */
public final class IpRangeTable {

    private static final int IPV4_BYTES = 4;

    private final Family ipv4;

    private final Family ipv6;

    private IpRangeTable(Family ipv4, Family ipv6) {
        this.ipv4 = ipv4;
        this.ipv6 = ipv6;
    }

    /**
     * 한 줄에 대역 하나인 글에서 표를 만든다. {@code #}으로 시작하는 줄과 빈 줄은 건너뛴다.
     *
     * @throws IllegalArgumentException
     *             대역으로 읽을 수 없는 줄이 있을 때. 일부만 맞는 목록을 반쯤 적용하지 않게 통째로 거부한다
     */
    public static IpRangeTable parse(List<String> lines) {
        List<byte[][]> v4 = new ArrayList<>();
        List<byte[][]> v6 = new ArrayList<>();
        for (String line : lines) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                continue;
            }
            byte[][] bounds = bounds(text);
            if (bounds[0].length == IPV4_BYTES) {
                v4.add(bounds);
            } else {
                v6.add(bounds);
            }
        }
        return new IpRangeTable(Family.of(v4), Family.of(v6));
    }

    /**
     * 주소가 어느 대역에든 드는지.
     */
    public boolean contains(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == IPV4_BYTES ? ipv4.contains(bytes) : ipv6.contains(bytes);
    }

    /**
     * 합친 뒤의 IPv4 대역 수.
     */
    public int ipv4Count() {
        return ipv4.starts.length;
    }

    /**
     * 합친 뒤의 IPv6 대역 수.
     */
    public int ipv6Count() {
        return ipv6.starts.length;
    }

    /** 대역 표기를 시작 주소와 끝 주소로 바꾼다. */
    private static byte[][] bounds(String text) {
        // 표기 검사는 IpRange에 맡긴다(숫자 표기만, 길이 범위 확인).
        IpRange.parse(text);
        int slash = text.indexOf('/');
        Optional<InetAddress> address = IpRange.parseAddress(slash < 0 ? text : text.substring(0, slash));
        byte[] start = address.orElseThrow(() -> new IllegalArgumentException("IP 대역이 아닙니다"))
                .getAddress();
        int prefix = slash < 0 ? start.length * 8 : Integer.parseInt(text.substring(slash + 1));
        byte[] end = start.clone();
        for (int index = 0; index < start.length; index++) {
            int bitsBefore = index * 8;
            int hostMask;
            if (bitsBefore >= prefix) {
                hostMask = 0xFF;
            } else if (prefix - bitsBefore < 8) {
                hostMask = 0xFF >>> (prefix - bitsBefore);
            } else {
                hostMask = 0;
            }
            start[index] = (byte) (start[index] & ~hostMask);
            end[index] = (byte) (end[index] | hostMask);
        }
        return new byte[][]{start, end};
    }

    /** 한 주소 체계(IPv4나 IPv6)의 표. */
    private static final class Family {

        private final byte[][] starts;

        private final byte[][] ends;

        private Family(byte[][] starts, byte[][] ends) {
            this.starts = starts;
            this.ends = ends;
        }

        static Family of(List<byte[][]> ranges) {
            List<byte[][]> sorted = new ArrayList<>(ranges);
            sorted.sort((left, right) -> Arrays.compareUnsigned(left[0], right[0]));
            List<byte[][]> merged = new ArrayList<>();
            for (byte[][] range : sorted) {
                if (!merged.isEmpty() && Arrays.compareUnsigned(range[0], merged.getLast()[1]) <= 0) {
                    // 앞 대역과 겹치거나 그 안에 든다. 끝이 더 멀면 앞 대역을 늘린다.
                    if (Arrays.compareUnsigned(range[1], merged.getLast()[1]) > 0) {
                        merged.getLast()[1] = range[1];
                    }
                } else {
                    merged.add(range);
                }
            }
            byte[][] starts = new byte[merged.size()][];
            byte[][] ends = new byte[merged.size()][];
            for (int index = 0; index < merged.size(); index++) {
                starts[index] = merged.get(index)[0];
                ends[index] = merged.get(index)[1];
            }
            return new Family(starts, ends);
        }

        boolean contains(byte[] address) {
            int low = 0;
            int high = starts.length - 1;
            int found = -1;
            while (low <= high) {
                int middle = (low + high) >>> 1;
                if (Arrays.compareUnsigned(starts[middle], address) <= 0) {
                    found = middle;
                    low = middle + 1;
                } else {
                    high = middle - 1;
                }
            }
            return found >= 0 && Arrays.compareUnsigned(address, ends[found]) <= 0;
        }
    }
}
