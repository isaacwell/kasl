package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.access.IpAccessVerdict;
import org.jspecify.annotations.Nullable;

/**
 * 요청 하나에 대한 IP 접근 제어의 판정.
 *
 * @param verdict
 *            결과
 * @param ruleId
 *            막은 차단 규칙의 id. 차단 규칙에 걸린 것이 아니면 {@code null}
 * @param siteWide
 *            사이트 전체 차단에 걸렸는지. 이때만 403 안내로 답하고, 그 밖의 거부는 관리자 영역을 404로 숨긴다
 */
public record IpAccessDecision(IpAccessVerdict verdict, @Nullable Long ruleId, boolean siteWide) {

    private static final IpAccessDecision ALLOWED = new IpAccessDecision(IpAccessVerdict.ALLOWED, null, false);

    /**
     * 통과.
     */
    public static IpAccessDecision allow() {
        return ALLOWED;
    }

    /**
     * 통과했는지.
     */
    public boolean allowed() {
        return verdict == IpAccessVerdict.ALLOWED;
    }
}
