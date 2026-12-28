package dev.isaacwell.kasl.settings.internal;

import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.settings.SettingKey;
import org.springframework.http.HttpStatus;

/**
 * 사이트 설정 API로는 바꿀 수 없는 키({@link SettingKey#readOnly()})를 바꾸려 했다. 응답은 409, {@code code}는 {@code setting-read-only}다. 그
 * 값은 전용 API가 자기 검사를 거쳐 바꾼다.
 */
public class SettingReadOnlyException extends ApiException {

    /** 오류 종류의 고정된 이름. */
    public static final String CODE = "setting-read-only";

    private static final long serialVersionUID = 1L;

    public SettingReadOnlyException() {
        super(HttpStatus.CONFLICT, CODE, "kasl.settings.error.read-only");
    }
}
