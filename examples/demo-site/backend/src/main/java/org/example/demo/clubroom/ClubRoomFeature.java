package org.example.demo.clubroom;

import dev.isaacwell.kasl.ai.AiTaskPermission;
import dev.isaacwell.kasl.ai.AiTool;
import dev.isaacwell.kasl.ai.AiToolAudience;
import dev.isaacwell.kasl.ai.AiTools;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 모임방 견본을 코어에 알리는 등록.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ClubRoomProperties.class)
public class ClubRoomFeature {

    /** 이 견본을 켜는 설정. */
    public static final String ENABLED = "demo.club-room.enabled";

    /** 공개 준비 단계의 이름. */
    static final String LAUNCH_STEP = "club-room-guide";

    /** 코어의 단계(100~1000) 뒤에 둔다. */
    private static final int LAUNCH_ORDER = 1100;

    /** 설정 키는 기능을 꺼도 등록하고, 지금 사용하는 키인지를 함께 알린다. 등록하지 않으면 그 키를 읽는 코드가 실패한다. */
    @Bean
    SettingDefinitions clubRoomSettingDefinitions(ClubRoomProperties properties) {
        return SettingDefinitions.of(ClubRoomSettings.all(), key -> properties.enabled());
    }

    /** 이용 안내를 적었는지는 설정의 값으로 판단한다. 완료 표시를 따로 저장하지 않는다. */
    @Bean
    LaunchStepProvider clubRoomLaunchSteps(ClubRoomProperties properties, Settings settings) {
        return () -> properties.enabled()
                ? List.of(new LaunchStep(LAUNCH_STEP, LAUNCH_ORDER, LaunchStepDuty.RECOMMENDED,
                        "site.club-room.launch.guide", null, "site-settings", List.of(),
                        () -> settings.get(ClubRoomSettings.GUIDE)
                                .isBlank() ? LaunchStepStatus.open() : LaunchStepStatus.done()))
                : List.of();
    }

    @Bean
    Sealer clubRoomCodeSealer(ServerKeys keys) {
        return ClubRoomCodes.sealer(keys);
    }

    @Bean
    RekeyTargetProvider clubRoomRekeyTargets(@Qualifier("clubRoomCodeSealer") Sealer clubRoomCodeSealer,
            JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        return () -> List.of(ClubRoomCodes.rekeyTarget(clubRoomCodeSealer, jdbcClient, transactionManager));
    }

    @Bean
    ClubRoomCodes clubRoomCodes(JdbcClient jdbcClient, @Qualifier("clubRoomCodeSealer") Sealer clubRoomCodeSealer,
            Settings settings, Clock clock) {
        return new ClubRoomCodes(jdbcClient, clubRoomCodeSealer, settings, clock);
    }

    /** 기능을 꺼도 등록한다: 켰을 때 저장한 번호가 기간이 지나면 삭제된다. */
    @Bean
    ClubRoomJobs clubRoomJobs(ClubRoomCodes codes) {
        return new ClubRoomJobs(codes);
    }

    @Bean
    RetentionTables clubRoomRetentionTables() {
        return RetentionTables.notHeld("모임방의 출입 번호와 사용 기간만 있다. 개인정보와 글이 없다", ClubRoomCodes.TABLE);
    }

    /**
     * 방문자 AI의 도구: 이용 안내를 답한다. 도구의 결과는 외부 AI 업체로 전송되고 누구나 볼 수 있으므로 출입 번호는 돌려주지 않는다.
     */
    @Bean
    @ConditionalOnBooleanProperty(ENABLED)
    AiTool clubRoomGuideTool(Settings settings) {
        return AiTools.read("club_room_guide", AiToolAudience.VISITOR,
                "동호회 모임방의 이용 안내를 돌려준다. 모임방의 이용 시간이나 예약 방법을 묻는 질문에 사용한다. 출입 번호는 알려 주지 않는다.", """
                        {"type":"object","properties":{},"additionalProperties":false}""",
                "site.club-room.tool.guide", AiTaskPermission.anyAdmin(), (context, arguments) -> {
                    String guide = settings.get(ClubRoomSettings.GUIDE, context.locale()
                            .toLanguageTag());
                    return guide.isBlank() ? "등록된 모임방 이용 안내가 없습니다." : guide;
                });
    }
}
