package dev.isaacwell.kasl.review;

import java.time.Instant;

/**
 * 사이트 공개 준비의 단계를 [나중에 하기]로 미룬 기록 하나.
 *
 * @param at
 *            미룬 시각
 * @param byName
 *            미룬 관리자의 그때 표시 이름
 */
public record LaunchStepDeferral(Instant at, String byName) {
}
