package dev.isaacwell.kasl.privacy.internal;

import org.jspecify.annotations.Nullable;

/**
 * 파기 후보의 한 행: 기록 id와 이어진 보류. 보류가 덮는지는 부르는 쪽이 {@code PrivacyHoldLinks}에 묻는다.
 *
 * @param id
 *            기록 id
 * @param holdId
 *            이어진 보류. 없으면 {@code null}
 */
public record HoldLinkedRow(long id, @Nullable Long holdId) {
}
