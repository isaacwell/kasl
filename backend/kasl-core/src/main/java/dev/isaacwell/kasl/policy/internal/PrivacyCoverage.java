package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PrivacyPolicyGap;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 처리방침의 한 버전이 개인정보를 받는 기능을 다루는지.
 *
 * <p>
 * 본문을 읽지 않고 그 버전에 저장된 사이트 설정으로 판정한다. 시행할 때 달라진 설정을 본문에 반영했는지 확인받고 그때의 설정으로 다시 적으므로 저장된 값이 곧 본문이 다루는 구성이고, 직접 쓴 처리방침도
 * 같다.
 */
public final class PrivacyCoverage {

    /**
     * 방문자 AI가 질문을 보내는 곳의 사실: 개인정보가 이전되는 국가와 이전받는 자(보호법 제28조의8 ② 2·3호)와 그것을 정하는 공급자. 항목·보유 기간·학습 사용이 달라진 것은 막지 않고 "갱신
     * 필요"로 알린다.
     */
    private static final List<String> AI_DESTINATION = List.of(PolicyTemplates.AI_PROVIDER,
            PolicyTemplates.AI_TRANSFER_RECIPIENT, PolicyTemplates.AI_TRANSFER_COUNTRY);

    private PrivacyCoverage() {
    }

    /** 그 버전이 비회원 댓글을 다루는지. */
    public static boolean guestComments(Map<String, String> stored) {
        return PolicyTemplates.guestCommentsEnabled(stored);
    }

    /**
     * 그 버전이 지금의 방문자 AI를 다루는지: 방문자 AI를 켠 설정으로 시행했고 질문을 보내는 곳이 지금과 같다.
     *
     * @param stored
     *            버전에 저장된 사실
     * @param now
     *            지금의 사실
     */
    public static boolean visitorAi(Map<String, String> stored, Map<String, String> now) {
        return PolicyTemplates.visitorAiEnabled(stored) && AI_DESTINATION.stream()
                .allMatch(key -> Objects.equals(stored.get(key), now.get(key)));
    }

    /** 지금 켠 기능 가운데 그 버전이 다루지 않는 것(선언한 순서). */
    public static Set<PrivacyPolicyGap> gaps(Map<String, String> stored, Map<String, String> now) {
        Set<PrivacyPolicyGap> gaps = EnumSet.noneOf(PrivacyPolicyGap.class);
        if (PolicyTemplates.guestCommentsEnabled(now) && !guestComments(stored)) {
            gaps.add(PrivacyPolicyGap.GUEST_COMMENTS);
        }
        if (PolicyTemplates.visitorAiEnabled(now) && !visitorAi(stored, now)) {
            gaps.add(PrivacyPolicyGap.VISITOR_AI);
        }
        return Collections.unmodifiableSet(gaps);
    }
}
