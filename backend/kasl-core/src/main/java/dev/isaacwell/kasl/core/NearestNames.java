package dev.isaacwell.kasl.core;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * 잘못 적은 이름과 가까운 등록된 이름 찾기. 시작 검사가 무엇을 고칠지 알릴 때 쓴다.
 */
@ModuleApi
public final class NearestNames {

    private NearestNames() {
    }

    /**
     * 편집 거리가 가까운 순(같으면 이름 순)으로 고른다.
     *
     * @param name
     *            잘못 적은 이름
     * @param known
     *            등록된 이름
     * @param limit
     *            고를 수
     */
    public static List<String> find(String name, Collection<String> known, int limit) {
        return known.stream()
                .sorted(Comparator.comparingInt((String candidate) -> distance(name, candidate))
                        .thenComparing(Comparator.naturalOrder()))
                .limit(limit)
                .toList();
    }

    /** 두 글의 편집 거리(레벤슈타인). */
    private static int distance(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }
}
