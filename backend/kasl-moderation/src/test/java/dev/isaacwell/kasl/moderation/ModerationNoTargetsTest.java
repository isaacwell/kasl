package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.moderation.internal.CopyrightSettings;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 신고 모듈은 있지만 신고를 받는 콘텐츠가 없는 사이트: 신고 처리 메뉴와 신고의 설정이 관리자 화면에 없다.
 */
@KaslIntegrationTest(classes = ModerationTestApplication.class)
class ModerationNoTargetsTest {

    @Autowired
    private Settings settings;

    @Autowired
    private AdminMenus menus;

    @Nested
    @DisplayName("keys 테스트")
    class KeysTest {

        @Test
        @DisplayName("신고를 받는 콘텐츠가 없으면 신고 처리의 설정과 메뉴가 없고, 저작권 수령인 설정은 남는다")
        void keys_noReportTargets_hideReportSettings() {
            // Given, When
            List<String> names = settings.keys()
                    .stream()
                    .map(SettingKey::name)
                    .toList();

            // Then
            assertThat(names).doesNotContainAnyElementsOf(ReportSettings.all()
                    .stream()
                    .map(SettingKey::name)
                    .toList())
                    .contains(CopyrightSettings.all()
                            .getFirst()
                            .name());
            assertThat(menus.find("reports")).isEmpty();
        }
    }
}
