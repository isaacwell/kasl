package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsRunner;
import dev.isaacwell.kasl.ops.internal.ListCommandsOpsCommand;
import dev.isaacwell.kasl.release.internal.ReleaseInfo;
import dev.isaacwell.kasl.release.internal.SbomOpsCommand;
import dev.isaacwell.kasl.release.internal.SoftwareInventory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;

/**
 * 서버 명령의 자동 구성. 실행기는 앱 모드에서도 빈으로 있지만 {@code --kasl.ops=…}로 시작했을 때만 쓰인다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslReplayAutoConfiguration.class})
@ConditionalOnBean(AuditLog.class)
class KaslOpsAutoConfiguration {

    @Bean
    ListCommandsOpsCommand listCommandsOpsCommand(ObjectProvider<OpsRunner> runner) {
        return new ListCommandsOpsCommand(runner);
    }

    /**
     * 실행 jar의 버전·릴리스 정보. 관리자 화면의 버전 정보와 서버 명령 {@code sbom}이 쓴다.
     */
    @Bean
    ReleaseInfo kaslReleaseInfo(ResourceLoader resourceLoader) {
        return ReleaseInfo.load(resourceLoader);
    }

    /**
     * 실행 jar의 SBOM과 고지 파일.
     */
    @Bean
    SoftwareInventory softwareInventory(ResourceLoader resourceLoader, KaslProperties properties) {
        return new SoftwareInventory(resourceLoader, properties.frontend()
                .manifest());
    }

    @Bean
    SbomOpsCommand sbomOpsCommand(SoftwareInventory inventory, ReleaseInfo release) {
        return new SbomOpsCommand(inventory, release);
    }

    @Bean
    OpsRunner opsRunner(ObjectProvider<OpsCommand> commands, AuditLog auditLog, MessageSource messageSource) {
        return new OpsRunner(commands.orderedStream()
                .toList(), auditLog, messageSource);
    }
}
