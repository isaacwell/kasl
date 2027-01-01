package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.autoconfigure.internal.OnAppModeCondition;
import dev.isaacwell.kasl.autoconfigure.internal.ServerDirectories;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.internal.ReplayAppStartMarker;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.internal.ReplayOpsCommand;
import dev.isaacwell.kasl.replay.internal.ReplayReview;
import dev.isaacwell.kasl.replay.internal.ReplayRuns;
import jakarta.persistence.EntityManagerFactory;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Path;
import java.time.Clock;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 다시 적용 기록의 자동 구성.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, HibernateJpaAutoConfiguration.class,
        TransactionAutoConfiguration.class})
@ConditionalOnBean(PlatformTransactionManager.class)
public class KaslReplayAutoConfiguration {

    /**
     * 운영 환경에서 기록 폴더 설정이 없으면 여기서 시작을 막는다.
     */
    @Bean
    ReplayLog replayLog(Clock clock, KaslProperties properties,
            ObjectProvider<EntityManagerFactory> entityManagerFactory) {
        EntityManagerFactory factory = entityManagerFactory.getIfAvailable();
        return new ReplayLog(clock, replayDir(properties), instanceId(properties),
                factory == null ? null : SharedEntityManagerCreator.createSharedEntityManager(factory));
    }

    @Bean
    ReplayRunner replayRunner(KaslProperties properties, ObjectProvider<ReplayHandler> handlers,
            ObjectProvider<ReplayFinisher> finishers, PlatformTransactionManager transactionManager,
            ObjectProvider<JdbcClient> jdbcClient, Clock clock) {
        JdbcClient client = jdbcClient.getIfAvailable();
        return new ReplayRunner(replayDir(properties), handlers.orderedStream()
                .toList(),
                finishers.orderedStream()
                        .toList(),
                transactionManager, client == null ? null : new ReplayRuns(client), clock);
    }

    /**
     * 앱이 일반(웹) 모드로 가동을 시작한 시각을 DB에 적는다. 스키마 변경 모드와 서버 명령 모드에는 없다.
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Conditional(OnAppModeCondition.class)
    ReplayAppStartMarker replayAppStartMarker(ObjectProvider<JdbcClient> jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        // 조건으로 거르지 않는다: DB 연결을 찾지 못해 표시가 조용히 빠지면 그 뒤의 다시 적용이 막히지 않는다.
        JdbcClient client = jdbcClient.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("앱 가동 표시를 기록할 DB 연결(JdbcClient)이 없습니다");
        }
        return new ReplayAppStartMarker(new ReplayRuns(client), new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    ReplayOpsCommand replayOpsCommand(ReplayRunner runner, KaslProperties properties,
            ObjectProvider<ReplayReview> reviews) {
        return new ReplayOpsCommand(runner, properties.maintenance()
                .marker(),
                reviews.orderedStream()
                        .toList());
    }

    static @Nullable Path replayDir(KaslProperties properties) {
        return ServerDirectories.resolve("kasl.replay.dir", properties.replay()
                .dir(), properties.environment());
    }

    private static String instanceId(KaslProperties properties) {
        String configured = properties.instanceId();
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        try {
            return InetAddress.getLocalHost()
                    .getHostName();
        } catch (UnknownHostException e) {
            return "app";
        }
    }
}
