package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.access.IpAccessVerdict;
import dev.isaacwell.kasl.security.internal.IpRange;
import java.net.InetAddress;
import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * 한 시점의 규칙 묶음으로 내리는 판정. DB나 요청을 모르는 순수한 계산이라, 저장하기 전에 "이 변경을 적용하면 지금 내 IP가 막히는가"를 같은 코드로 미리 본다.
 *
 * <p>
 * 순서: ① 차단 → ② 전용 허용(적용 중인 규칙이 있으면 그 안에 있어야 한다) → ③ 국내만(국내 IP이거나 예외 허용이면 통과). 차단을 먼저 보아 넓은 허용 대역 안의 IP도 막는다. 예외 허용은 ③만
 * 통과시키고 ①·②는 통과시키지 않는다. ②와 ③은 관리자 영역에만 적용한다. 만료된 규칙은 보지 않는다.
 */
public final class IpAccessPolicy {

    private final List<Entry> entries;

    private final BooleanSupplier domesticOnly;

    private final Predicate<InetAddress> domestic;

    /**
     * @param rules
     *            규칙(만료된 것이 섞여 있어도 된다)
     * @param domesticOnly
     *            "관리자 접속은 국내 IP만"을 적용하는지. 설정이 켜져 있어도 국내 IP 목록을 읽지 못했으면 적용하지 않는다. 앞의 두 단계를 통과한 관리자 영역 요청에서만 묻는다
     * @param domestic
     *            국내 IP인지 판정
     */
    public IpAccessPolicy(List<IpAccessRule> rules, BooleanSupplier domesticOnly, Predicate<InetAddress> domestic) {
        this.entries = rules.stream()
                .map(rule -> new Entry(rule, IpRange.parse(rule.range())))
                .toList();
        this.domesticOnly = domesticOnly;
        this.domestic = domestic;
    }

    /**
     * 판정한다.
     *
     * @param address
     *            방문자 IP
     * @param adminArea
     *            관리자 영역의 요청인지
     * @param now
     *            지금 시각
     */
    public IpAccessDecision decide(InetAddress address, boolean adminArea, Instant now) {
        Long adminBlock = null;
        boolean allowOnlyExists = false;
        boolean allowListed = false;
        boolean excepted = false;
        for (Entry entry : entries) {
            IpAccessRule rule = entry.rule();
            if (!rule.activeAt(now)) {
                continue;
            }
            boolean matches = entry.range()
                    .contains(address);
            switch (rule.kind()) {
                case BLOCK -> {
                    if (matches && rule.scope() == IpRuleScope.SITE) {
                        return new IpAccessDecision(IpAccessVerdict.BLOCKED, rule.id(), true);
                    }
                    if (matches && adminBlock == null) {
                        adminBlock = rule.id();
                    }
                }
                case ALLOW_ONLY -> {
                    allowOnlyExists = true;
                    allowListed = allowListed || matches;
                }
                case ALLOW_EXCEPTION -> excepted = excepted || matches;
            }
        }
        if (!adminArea) {
            return IpAccessDecision.allow();
        }
        if (adminBlock != null) {
            return new IpAccessDecision(IpAccessVerdict.BLOCKED, adminBlock, false);
        }
        if (allowOnlyExists && !allowListed) {
            return new IpAccessDecision(IpAccessVerdict.NOT_ALLOW_LISTED, null, false);
        }
        if (!excepted && domesticOnly.getAsBoolean() && !domestic.test(address)) {
            return new IpAccessDecision(IpAccessVerdict.NOT_DOMESTIC, null, false);
        }
        return IpAccessDecision.allow();
    }

    /**
     * 그 주소를 막는 적용 중인 차단 규칙(관리자 영역 기준).
     */
    List<IpAccessRule> blocking(InetAddress address, Instant now) {
        return entries.stream()
                .filter(entry -> entry.rule()
                        .kind() == IpRuleKind.BLOCK
                        && entry.rule()
                                .activeAt(now)
                        && entry.range()
                                .contains(address))
                .map(Entry::rule)
                .toList();
    }

    /**
     * 적용 중인 전용 허용 규칙이 하나라도 있는지.
     */
    boolean hasAllowOnly(Instant now) {
        return entries.stream()
                .anyMatch(entry -> entry.rule()
                        .kind() == IpRuleKind.ALLOW_ONLY
                        && entry.rule()
                                .activeAt(now));
    }

    private record Entry(IpAccessRule rule, IpRange range) {
    }
}
