package dev.isaacwell.kasl.access.internal;

import java.util.List;

/**
 * 서버 명령 {@code allow-ip}의 결과.
 *
 * @param added
 *            새로 넣은 허용 규칙(예외 허용, 전용 허용 목록이 있으면 전용 허용도)
 * @param kept
 *            이미 있어서 그대로 둔 허용 규칙(기한이 없거나 더 늦게 끝난다)
 * @param blocking
 *            그 IP를 막는 차단 규칙. 차단을 먼저 보므로 이 규칙이 있는 동안은 허용해도 들어오지 못한다
 */
public record ServerAllowance(List<IpAccessRule> added, List<IpAccessRule> kept, List<IpAccessRule> blocking) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public ServerAllowance {
        added = List.copyOf(added);
        kept = List.copyOf(kept);
        blocking = List.copyOf(blocking);
    }
}
