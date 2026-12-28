package dev.isaacwell.kasl.settings;

import org.jspecify.annotations.Nullable;

/**
 * 설정을 바꿀 때 함께 주는 정보.
 *
 * @param reason
 *            바꾸는 사유. 감사 로그에 남는다. 사유가 필요한 키인데 비어 있으면 거부한다
 * @param expectedVersion
 *            화면이 읽었던 버전. 그 사이에 다른 사람이 바꿨으면 거부한다. 확인하지 않으려면 {@code null}
 */
public record SettingChange(@Nullable String reason, @Nullable Long expectedVersion) {

    /**
     * 사유 없이 바꾼다.
     */
    public static SettingChange withoutReason() {
        return new SettingChange(null, null);
    }

    /**
     * 사유를 적어 바꾼다.
     */
    public static SettingChange because(String reason) {
        return new SettingChange(reason, null);
    }

    /**
     * 읽었던 버전을 확인하게 한다.
     */
    public SettingChange expectingVersion(long version) {
        return new SettingChange(reason, version);
    }
}
