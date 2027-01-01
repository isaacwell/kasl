package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.retention.RetentionTables;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 기한 삭제 테스트의 테이블. 실제 설정으로 앱을 시작하는 테스트에만 보관 성격을 선언한다. 나머지 테스트는 테이블 검사를 비활성화하고, 기한 삭제 테스트는 보류 종류와 함께 직접 선언한다.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "kasl.retention.table-check", havingValue = "true", matchIfMissing = true)
public class TestCounselTable {

    @Bean
    RetentionTables testCounselRetention() {
        return RetentionTables.notHeld("테스트용 테이블", "site.test_counsel");
    }
}
