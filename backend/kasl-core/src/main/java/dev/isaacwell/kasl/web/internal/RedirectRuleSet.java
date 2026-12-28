package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.web.RedirectRule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * 옛 주소 리다이렉트 규칙 전부를 주소 판정에 쓰게 푼 것. 똑같은 주소의 규칙을 먼저 보고, 없으면 접두 규칙 가운데 옛 경로가 가장 긴 것을 쓴다.
 */
public final class RedirectRuleSet {

    /** 규칙을 따라가 보는 최대 횟수. 사슬은 넣을 때 정리하므로 보통 한 번에 끝난다. */
    private static final int MAX_HOPS = 8;

    private final Map<String, String> exact;

    private final List<RedirectRule> prefixes;

    private RedirectRuleSet(Map<String, String> exact, List<RedirectRule> prefixes) {
        this.exact = exact;
        this.prefixes = prefixes;
    }

    /**
     * 규칙 목록을 푼다.
     */
    public static RedirectRuleSet of(List<RedirectRule> rules) {
        Map<String, String> exact = new HashMap<>();
        List<RedirectRule> prefixes = new ArrayList<>();
        for (RedirectRule rule : rules) {
            if (rule.prefix()) {
                prefixes.add(rule);
            } else {
                exact.put(rule.oldPath(), rule.newPath());
            }
        }
        prefixes.sort(Comparator.comparingInt((RedirectRule rule) -> rule.oldPath()
                .length())
                .reversed());
        return new RedirectRuleSet(Map.copyOf(exact), List.copyOf(prefixes));
    }

    /**
     * 그 경로를 보낼 곳. 맞는 규칙이 없으면 {@code null}.
     *
     * @param path
     *            언어 접두어를 뺀, 퍼센트 인코딩을 푼 경로
     */
    public @Nullable String resolve(String path) {
        String target = exact.get(path);
        if (target != null) {
            return target;
        }
        for (RedirectRule rule : prefixes) {
            if (isUnder(path, rule.oldPath())) {
                String rest = path.substring(rule.oldPath()
                        .length());
                // 새 경로가 첫 화면이면 그대로 이을 때 "//"로 시작해 다른 사이트의 주소가 된다
                return rule.newPath()
                        .equals("/") && !rest.isEmpty() ? rest : rule.newPath() + rest;
            }
        }
        return null;
    }

    /**
     * 규칙을 끝까지 따라간 곳. 맞는 규칙이 없으면 받은 경로 그대로다.
     *
     * @return 끝까지 따라간 경로. 돌고 도는 규칙이면 {@code null}
     */
    public @Nullable String resolveFully(String path) {
        return resolveFully(path, current -> false);
    }

    /**
     * 규칙을 따라가되 살아 있는 주소에서 멈춘 곳. 살아 있는 페이지가 먼저 나오므로, 그 주소를 옛 경로로 둔 규칙은 아직 적용되지 않는다.
     *
     * @param live
     *            그 경로가 지금 쓰는 주소인지
     * @return 멈춘 경로. 돌고 도는 규칙이면 {@code null}
     */
    public @Nullable String resolveFully(String path, Predicate<String> live) {
        String current = path;
        for (int hop = 0; hop < MAX_HOPS; hop++) {
            String next = live.test(current) ? null : resolve(current);
            if (next == null) {
                return current;
            }
            current = next;
        }
        return null;
    }

    /**
     * {@code path}가 {@code base}와 같거나 그 아래의 경로인지.
     */
    public static boolean isUnder(String path, String base) {
        return path.equals(base) || path.startsWith(base + "/");
    }
}
