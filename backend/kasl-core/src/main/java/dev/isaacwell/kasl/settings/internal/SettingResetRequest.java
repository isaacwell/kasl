package dev.isaacwell.kasl.settings.internal;

import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * 설정 값을 기본값으로 되돌리는 요청. 본문 없이 보내도 된다.
 *
 * @param locale
 *            언어 코드. 언어별 값을 갖는 키에만 준다(없으면 기본 언어)
 * @param reason
 *            되돌리는 사유. 사유가 필요한 키에는 꼭 있어야 한다
 * @param version
 *            화면이 읽었던 버전. 그 사이에 바뀌었으면 409다. 확인하지 않으려면 비운다
 */
public record SettingResetRequest(@Nullable String locale,
        @Nullable @Size(max = SettingUpdateRequest.MAX_REASON_LENGTH) String reason, @Nullable Long version) {
}
