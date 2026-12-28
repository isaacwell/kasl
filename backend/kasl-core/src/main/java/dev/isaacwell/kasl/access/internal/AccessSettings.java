package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;

/**
 * IP 접근 제어의 설정 키.
 */
public final class AccessSettings {

    /**
     * "관리자 접속은 국내 IP만". 새 사이트는 켠 상태로 시작한다(저장된 값이 없으면 켬). 보안 설정이라 최고관리자 전용이고 재인증과 사유가 필요하다. 바꾸는 API는
     * {@code /api/admin/access-rules/domestic-only}이고, 끄고 켤 때도 지금 접속한 IP가 막히지 않는지 먼저 검사한다. 범용 설정 API는 이 검사를 하지 않으므로 그
     * API로는 조회만 된다({@code readOnly}).
     */
    public static final SettingKey<Boolean> ADMIN_DOMESTIC_ONLY = SettingKey
            .builder("kasl.access.admin-domestic-only", SettingTypes.BOOLEAN, Boolean.TRUE)
            .group(SettingGroup.SECURITY)
            .access(SettingAccess.superAdmin())
            .requiresReauthentication()
            .requiresReason()
            .readOnly()
            .build();

    private AccessSettings() {
    }

    /**
     * 이 영역이 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(ADMIN_DOMESTIC_ONLY);
    }
}
