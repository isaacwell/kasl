package dev.isaacwell.kasl.review;

import java.util.List;

/**
 * 사이트 공개 준비 단계를 내놓는 자리. 코어와 선택 모듈(신고 모듈의 저작권 수령인 등), 사이트 코드가 빈으로 등록하면 {@link LaunchChecklist}가 모아 대시보드의 "사이트 공개 준비"에
 * 차례대로 보인다. {@link ReviewAlertProvider}와 같은 방식이다.
 *
 * <pre>
 * &#64;Bean
 * LaunchStepProvider myLaunchSteps(MyService service) {
 *     return () -&gt; List.of(new LaunchStep("my-step", 1100, LaunchStepDuty.RECOMMENDED, "site.launch.step.my-step",
 *             null,
 *             "site-settings", List.of(), () -&gt; service.ready() ? LaunchStepStatus.done() : LaunchStepStatus.open()));
 * }
 * </pre>
 *
 * <p>
 * 이 사이트에 해당하는 단계만 준다(모듈이 없거나 답에 따라 해당하지 않는 단계는 빼고 준다). 판정은 단계마다의 {@link LaunchStep#check()}가 한다. 완료 표시를 따로 저장하지 않는다: 늘
 * 실제 상태에서 센다.
 */
@FunctionalInterface
public interface LaunchStepProvider {

    /**
     * 이 사이트에 해당하는 단계들.
     */
    List<LaunchStep> launchSteps();
}
