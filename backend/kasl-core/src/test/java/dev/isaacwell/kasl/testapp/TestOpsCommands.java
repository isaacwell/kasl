package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import java.util.List;
import java.util.function.ToIntFunction;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

/**
 * 테스트용 사이트가 등록하는 서버 명령.
 */
@Configuration(proxyBeanMethods = false)
public class TestOpsCommands {

    /** 상태를 바꾸는 명령이 실행됐을 때 출력하는 표시. */
    public static final String MUTATED_MARK = "TEST-MUTATE-EXECUTED";

    /**
     * 상태를 바꾸는 명령. 실행되면 표시를 출력한다.
     */
    @Bean
    OpsCommand testMutateCommand() {
        return command("test-mutate", true, List.of(OpsOption.optional("note", "test.ops.note"), OpsOption
                .optional("secret", "test.ops.secret")
                .asSensitive()), invocation -> {
                    invocation.out()
                            .println(MUTATED_MARK + " note=" + invocation.option("note"));
                    return OpsExitCode.OK;
                });
    }

    /**
     * 실행 중 예외를 던지는 명령.
     */
    @Bean
    OpsCommand testFailCommand() {
        return command("test-fail", true, List.of(), invocation -> {
            throw new IllegalStateException("시험용 실패");
        });
    }

    /**
     * 실행 환경을 출력하는 읽기 전용 명령: DB 계정과 예약 작업이 켜졌는지.
     */
    @Bean
    OpsCommand testProbeCommand(ApplicationContext context, JdbcClient jdbcClient) {
        return command("test-probe", false, List.of(), invocation -> {
            String user = jdbcClient.sql("SELECT current_user")
                    .query(String.class)
                    .single();
            int schedulers = context.getBeanNamesForType(ScheduledAnnotationBeanPostProcessor.class).length;
            invocation.out()
                    .println("PROBE user=" + user + " schedulers=" + schedulers);
            return OpsExitCode.OK;
        });
    }

    private static OpsCommand command(String name, boolean mutating, List<OpsOption> options,
            ToIntFunction<OpsInvocation> body) {
        return new OpsCommand() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public String descriptionKey() {
                return "test.ops." + name;
            }

            @Override
            public boolean mutating() {
                return mutating;
            }

            @Override
            public List<OpsOption> options() {
                return options;
            }

            @Override
            public int run(OpsInvocation invocation) {
                return body.applyAsInt(invocation);
            }
        };
    }
}
