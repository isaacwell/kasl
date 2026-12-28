package dev.isaacwell.kasl.settings.internal;

import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * 설정 값을 바꾸는 요청.
 *
 * @param value
 *            새 값(JSON 값). 형식은 키의 {@code format}을 따른다
 * @param locale
 *            언어 코드. 언어별 값을 갖는 키에만 준다(없으면 기본 언어)
 * @param reason
 *            바꾸는 사유. 사유가 필요한 키에는 꼭 있어야 한다
 * @param version
 *            화면이 읽었던 버전. 그 사이에 바뀌었으면 409다. 확인하지 않으려면 비운다
 */
public record SettingUpdateRequest(@Nullable Object value, @Nullable String locale,
        @Nullable @Size(max = SettingUpdateRequest.MAX_REASON_LENGTH) String reason, @Nullable Long version) {

    /** 사유의 최대 길이. */
    public static final int MAX_REASON_LENGTH = 500;
}
