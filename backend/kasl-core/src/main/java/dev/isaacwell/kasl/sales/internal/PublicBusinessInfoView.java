package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.sales.PublicBusinessInfo;
import org.jspecify.annotations.Nullable;

/**
 * 사업자 정보의 공개 응답.
 *
 * @param info
 *            표시할 정보. 관리자가 아직 적지 않았으면 {@code null}
 */
public record PublicBusinessInfoView(@Nullable PublicBusinessInfo info) {
}
