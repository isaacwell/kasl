package dev.isaacwell.kasl.legal;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 앱이 시작할 때 감사 로그에 남기는 보관 기간 설정을 내놓는 곳. 코어가 정보주체 기록과 접속 로그의 값을, 신고 모듈이 신고 기록의 값을 내놓는다. 앱은 직전에 적용한 값
 * ({@code kasl.retention_setting_applied})과 비교해 처음이면 "처음 값"을, 바뀌었으면 옛 값과 새 값을 감사 로그에 남긴다. 값은 설정 파일에만 있어 누가 바꿨는지는 앱이
 * 모른다.
 */
@FunctionalInterface
@ModuleApi
public interface RetentionSettingSource {

    /** 지금 적용하는 설정. */
    List<Setting> retentionSettings();

    /**
     * 설정 하나.
     *
     * @param name
     *            설정 이름(예: {@code kasl.legal.records-retention-years}, 100자까지)
     * @param value
     *            적용한 값(해·날은 숫자, 이유는 글, 300자까지). 적지 않은 이유처럼 값이 없으면 {@code null}
     */
    record Setting(String name, @Nullable String value) {

        /**
         * 이름과 값의 길이를 본다.
         */
        public Setting {
            if (name.isEmpty() || name.length() > 100) {
                throw new IllegalArgumentException("설정 이름은 1~100자여야 합니다: " + name);
            }
            if (value != null && value.length() > 300) {
                throw new IllegalArgumentException("설정 값은 300자 이하여야 합니다: " + name);
            }
        }
    }
}
