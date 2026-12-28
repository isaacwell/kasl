package dev.isaacwell.kasl.review;

/**
 * 사이트 공개 준비 단계 하나의 판정. 대시보드를 열 때마다 불리므로 가볍게 만든다. 점검 알림이 쓰는 것과 같은 판정 메소드를 부른다(판정이 둘로 갈리지 않게).
 *
 * <p>
 * 예외를 던지면 그 단계는 {@link LaunchStepState#UNKNOWN}이 된다(완료로 세지 않는다).
 */
@FunctionalInterface
public interface LaunchStepCheck {

    /**
     * 지금 상태.
     */
    LaunchStepStatus check();
}
