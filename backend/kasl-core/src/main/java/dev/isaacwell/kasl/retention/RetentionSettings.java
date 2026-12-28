package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingSummary;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;

/**
 * 자동 삭제 보류가 쓰는 사이트 설정. 범용 설정 API로는 볼 수만 있고, 사이트 설정 "개인정보 처리방침" 탭의 "개인정보 열람 요구에 답변할 때 넣는 안내 문구" 구역에서 법 조문과 선택지마다의 장단점을
 * 보고 바꾼다(재인증, 감사 로그).
 */
@ModuleApi
public final class RetentionSettings {

    /** 안내 문구의 최대 길이. */
    public static final int MAX_NOTICE_TEXT = 500;

    /**
     * 개인정보 열람 요구에 대한 답변과 처리방침에 "법률이 공개를 금지하거나 제한하는 정보는 이 응답에 포함되지 않을 수 있다"는 안내 문구를 어떻게 표시할지. 법이 정하지 않은 자리라 기본값은
     * {@link RetentionAccessResponseNotice#UNDECIDED}(정하지 않음)이고 처리방침 초안에 작성할 자리가 남는다.
     */
    public static final SettingKey<RetentionAccessResponseNotice> ACCESS_RESPONSE_NOTICE = SettingKey
            .builder("kasl.retention.access-response-notice", SettingTypes.enumOf(RetentionAccessResponseNotice.class),
                    RetentionAccessResponseNotice.UNDECIDED)
            .group(SettingGroup.PRIVACY)
            .access(SettingAccess.superAdmin())
            .requiresReauthentication()
            .readOnly()
            .build();

    /**
     * 안내 문구(언어별). 비어 있으면 기본 문구(메시지 키 {@code kasl.retention.access-response-notice.default})를 쓴다.
     */
    public static final SettingKey<String> ACCESS_RESPONSE_NOTICE_TEXT = SettingKey
            .builder("kasl.retention.access-response-notice-text", SettingTypes.STRING, "")
            .group(SettingGroup.PRIVACY)
            .localized()
            .access(SettingAccess.superAdmin())
            .requiresReauthentication()
            .readOnly()
            // 빈 값은 "기본 문구를 쓴다"는 뜻이라 사이트 설정 화면에 "(빈 값)" 대신 그렇게 적는다
            .summary(value -> value.isEmpty()
                    ? SettingSummary.of("kasl.settings.key.kasl.retention.access-response-notice-text.summary.default")
                    : null)
            .validator(value -> value.length() > MAX_NOTICE_TEXT ? "kasl.retention.error.notice-text" : null)
            .build();

    private RetentionSettings() {
    }

    /**
     * 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(ACCESS_RESPONSE_NOTICE, ACCESS_RESPONSE_NOTICE_TEXT);
    }
}
