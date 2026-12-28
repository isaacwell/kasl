package dev.isaacwell.kasl.outbound;

import dev.isaacwell.kasl.outbound.internal.OutboundProbe;
import java.util.List;

/**
 * 앱이 설정에서 아는 바깥 목적지를 내놓는 인터페이스. 코어(메일, 캐시 퍼지 API)와 선택 모듈(AI 공급자)이 빈으로 등록하면 {@link OutboundProbe}가 앱 시작 때 짧게 이어 보고, 닿지
 * 않으면 점검 알림을 낸다. 사이트도 자기가 부르는 바깥 API를 더할 수 있다.
 *
 * <pre>
 * &#64;Bean
 * OutboundTargetProvider identityOutbound() {
 *     return () -&gt; List.of(OutboundTarget.of("site.outbound.identity", URI.create("https://id.example.org")));
 * }
 * </pre>
 */
@FunctionalInterface
public interface OutboundTargetProvider {

    /**
     * 이어 볼 목적지들. 쓰지 않는 기능이면 빈 목록.
     */
    List<OutboundTarget> outboundTargets();
}
