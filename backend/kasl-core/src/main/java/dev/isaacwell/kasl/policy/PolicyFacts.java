package dev.isaacwell.kasl.policy;

import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 등록된 {@link PolicyFactProvider}의 사실을 한데 모은다. 초안의 설정 요약과 "갱신 필요" 판정이 같은 값을 쓴다.
 */
public final class PolicyFacts {

    private static final String MODULE_PREFIX = "module.";

    private final ScopedValue<Reused> reused = ScopedValue.newInstance();

    private final List<PolicyFactProvider> providers;

    /**
     * @param providers
     *            등록된 제공자
     */
    public PolicyFacts(List<PolicyFactProvider> providers) {
        this.providers = List.copyOf(providers);
    }

    /**
     * 그 일을 하는 동안 {@link #current()}가 사실을 한 번만 모아 다시 쓰게 한다. 대시보드의 조회처럼 한 요청이 문서마다, 단계마다 사실을 묻는 곳에서 쓴다: 제공자들이 저마다 DB를
     * 읽으므로 물을 때마다 다시 모으면 짧은 조회가 수백 번 쌓인다.
     *
     * <p>
     * 사실이 되는 설정을 바꾸는 일에는 쓰지 않는다. 바꾼 뒤에도 앞의 값을 준다.
     *
     * @param task
     *            할 일
     * @return 그 일의 결과
     */
    public <T> T reusing(Supplier<T> task) {
        return reused.isBound()
                ? task.get()
                : ScopedValue.where(reused, new Reused())
                        .call(task::get);
    }

    /**
     * 지금의 사실(이름 순). 꺼 둔 선택 모듈은 켠 모듈로 적지 않는다({@link PolicyFactProvider#disabledModules()}).
     *
     * @throws IllegalStateException
     *             두 제공자가 같은 이름의 사실을 냈을 때
     */
    public SortedMap<String, String> current() {
        if (!reused.isBound()) {
            return collect();
        }
        Reused shared = reused.get();
        SortedMap<String, String> facts = shared.facts;
        if (facts == null) {
            facts = collect();
            shared.facts = facts;
        }
        // 부르는 쪽이 고쳐도 다음에 쓰는 곳에 남지 않게 복사해 준다
        return new TreeMap<>(facts);
    }

    private SortedMap<String, String> collect() {
        SortedMap<String, String> facts = new TreeMap<>();
        for (PolicyFactProvider provider : providers) {
            for (PolicyFact fact : provider.facts()) {
                if (facts.put(fact.key(), fact.value()) != null) {
                    throw new IllegalStateException(
                            "같은 이름의 사실이 두 번 등록됐습니다(PolicyFactProvider마다 다른 이름을 쓰세요): " + fact.key());
                }
            }
        }
        for (PolicyFactProvider provider : providers) {
            for (String module : provider.disabledModules()) {
                facts.remove(MODULE_PREFIX + module);
            }
        }
        return facts;
    }

    /** {@link #reusing}이 도는 동안 한 번 모아 둔 사실. 묶인 스레드 하나만 쓴다. */
    private static final class Reused {

        private @Nullable SortedMap<String, String> facts;
    }
}
