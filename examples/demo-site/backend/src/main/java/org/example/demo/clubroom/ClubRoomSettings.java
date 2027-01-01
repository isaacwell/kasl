package org.example.demo.clubroom;

import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;

/**
 * 최고관리자가 "사이트 설정" 화면에서 변경하는 값. 입력란은 코어가 값의 형식을 보고 만들므로 화면을 따로 만들지 않는다. 이름과 안내는 문구 파일의
 * {@code kasl.settings.key.<키>.label}과 {@code .help}다.
 */
public final class ClubRoomSettings {

    /** 설정 화면의 탭. 코어의 탭(100~500) 뒤에 둔다. */
    public static final SettingGroup GROUP = new SettingGroup("club-room", "site.settings.group.club-room", 600);

    /** 모임방 이용 안내. 언어마다 따로 적는다. */
    public static final SettingKey<String> GUIDE = SettingKey.builder("club-room.guide", SettingTypes.STRING, "")
            .localized()
            .maxLength(500)
            .group(GROUP)
            .build();

    private static final long KEEP_DAYS_MIN = 1;

    private static final long KEEP_DAYS_MAX = 90;

    /** 사용 기간이 끝난 출입 번호를 삭제하기 전까지 두는 날 수. 범위의 검사는 {@code validator}가 하고, {@code range}는 화면에 범위를 알린다. */
    public static final SettingKey<Long> CODE_KEEP_DAYS = SettingKey
            .builder("club-room.code-keep-days", SettingTypes.LONG, 7L)
            .range(KEEP_DAYS_MIN, KEEP_DAYS_MAX)
            .validator(days -> days < KEEP_DAYS_MIN || days > KEEP_DAYS_MAX
                    ? "site.club-room.error.keep-days"
                    : null)
            .group(GROUP)
            .build();

    private ClubRoomSettings() {
    }

    static List<SettingKey<?>> all() {
        return List.of(GUIDE, CODE_KEEP_DAYS);
    }
}
