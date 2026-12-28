package dev.isaacwell.kasl.policy;

import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * 등록된 {@link PolicyFactProvider}의 사실을 한데 모은다. 초안의 설정 요약과 "갱신 필요" 판정이 같은 값을 쓴다.
 */
public final class PolicyFacts {

    private static final String MODULE_PREFIX = "module.";

    private final List<PolicyFactProvider> providers;

    /**
     * @param providers
     *            등록된 제공자
     */
    public PolicyFacts(List<PolicyFactProvider> providers) {
        this.providers = List.copyOf(providers);
    }

    /**
     * 지금의 사실(이름 순). 꺼 둔 선택 모듈은 켠 모듈로 적지 않는다({@link PolicyFactProvider#disabledModules()}).
     *
     * @throws IllegalStateException
     *             두 제공자가 같은 이름의 사실을 냈을 때
     */
    public SortedMap<String, String> current() {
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
}
