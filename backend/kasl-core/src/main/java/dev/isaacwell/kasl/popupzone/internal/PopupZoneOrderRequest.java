package dev.isaacwell.kasl.popupzone.internal;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 팝업존 공지의 순서 바꾸기 요청.
 *
 * @param ids
 *            새 순서의 id 목록. 지금 있는 공지를 빠짐없이 한 번씩 담는다
 */
public record PopupZoneOrderRequest(@NotEmpty List<@NotNull Long> ids) {
}
