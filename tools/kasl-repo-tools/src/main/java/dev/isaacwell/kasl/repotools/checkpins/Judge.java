package dev.isaacwell.kasl.repotools.checkpins;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 새 버전 판정. 정규식에 맞고 지금보다 높은 버전 가운데 배포 뒤 {@link #WAIT}이 지난 것은 올릴 것, 지나지 않은 것은 기다릴 것이다. 배포일을 모르는 버전은 지났는지 확인할 수 없으므로 기다릴
 * 것으로 둔다.
 */
public final class Judge {

    /** 새 버전을 기다리는 기간. */
    public static final Duration WAIT = Duration.ofDays(7);

    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private Judge() {
    }

    /**
     * 출처가 아는 버전 하나.
     *
     * @param version
     *            버전(이미지는 태그)
     * @param released
     *            배포 시각. 모르면 null
     */
    public record Release(String version, @Nullable Instant released) {
    }

    /**
     * 판정.
     *
     * @param ready
     *            올릴 버전(대기가 끝난 것 가운데 가장 높은 것). 없으면 null
     * @param waiting
     *            올릴 버전보다 높지만 아직 기다려야 하는 버전(가장 높은 것). 없으면 null
     */
    public record Verdict(@Nullable Release ready, @Nullable Release waiting) {
    }

    /**
     * 지금보다 높은 버전을 올릴 것과 기다릴 것으로 나눈다.
     *
     * @param current
     *            지금 버전
     * @param allowed
     *            새 버전으로 볼 태그
     * @param releases
     *            출처가 아는 버전
     * @param now
     *            지금
     */
    public static Verdict judge(String current, Pattern allowed, List<Release> releases, Instant now) {
        List<Release> newer = new ArrayList<>();
        for (Release release : releases) {
            if (allowed.matcher(release.version())
                    .matches() && compare(release.version(), current) > 0) {
                newer.add(release);
            }
        }
        newer.sort(Comparator.comparing(Release::version, Judge::compare)
                .reversed());
        Release ready = null;
        Release waiting = null;
        for (Release release : newer) {
            if (waited(release.released(), now)) {
                if (ready == null) {
                    ready = release;
                }
            } else if (waiting == null && ready == null) {
                waiting = release;
            }
        }
        return new Verdict(ready, waiting);
    }

    /** 배포 뒤 {@link #WAIT}이 지났는가. 배포 시각을 모르면(null) false. */
    public static boolean waited(@Nullable Instant released, Instant now) {
        return released != null && !released.plus(WAIT)
                .isAfter(now);
    }

    /** 기다림이 끝나는 시각. */
    public static Instant until(Instant released) {
        return released.plus(WAIT);
    }

    /**
     * 버전을 비교한다. 들어 있는 숫자를 앞에서부터 하나씩 비교한다({@code 3.4.10-alpine3.23} &gt; {@code 3.4.9-alpine3.24}). 앞쪽 숫자가 모두 같으면 숫자가 더
     * 많은 쪽이 높고, 개수까지 같으면 문자열로 비교한다.
     */
    public static int compare(String left, String right) {
        List<Long> a = numbers(left);
        List<Long> b = numbers(right);
        for (int index = 0; index < Math.min(a.size(), b.size()); index++) {
            int compared = Long.compare(a.get(index), b.get(index));
            if (compared != 0) {
                return compared;
            }
        }
        if (a.size() != b.size()) {
            return Integer.compare(a.size(), b.size());
        }
        return left.compareTo(right);
    }

    private static List<Long> numbers(String version) {
        List<Long> numbers = new ArrayList<>();
        Matcher matcher = DIGITS.matcher(version);
        while (matcher.find()) {
            String digits = matcher.group();
            // 아주 긴 숫자(날짜·시각을 붙인 태그)도 넘치지 않게 앞 18자리만
            numbers.add(Long.parseLong(digits.length() > 18 ? digits.substring(0, 18) : digits));
        }
        return numbers;
    }
}
