package dev.isaacwell.kasl.autoconfigure.internal;

import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.task.ThreadPoolTaskSchedulerCustomizer;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 앱을 내리기 시작하면 예약 작업이 새로 시작하지 않게 한다.
 *
 * <p>
 * 컨텍스트는 알림({@link ContextClosedEvent}) → 수명 주기 정지 → 빈 닫기(DB 연결 풀 등)의 순서로 닫힌다. 스케줄러의 기본값으로는 알림 뒤에도 작업이 시작할 수 있고, 그 작업은
 * 빈이 닫힌 뒤에 돌며 오류를 남긴다.
 *
 * <ul>
 * <li>이미 줄 서 있는 다음 실행(cron 작업은 매번 한 번짜리 지연 작업으로 다시 예약된다)을 스케줄러가 멈출 때 버린다. JDK 스케줄러의 기본값은 멈춘 뒤에도 그것을 돌린다.
 * <li>멈춰 둔 컨텍스트(수명 주기 정지)에서 시작을 기다리던 실행은 스케줄러를 닫을 때 풀려나 돈다. 그래서 실행마다 시작할 때 닫히는 중인지 보고 그렇다면 돌지 않는다.
 * <li>이미 도는 작업은 수명 주기 정지가 끝날 때까지 기다린다(Spring의 기본값, 빈을 닫기 전).
 * </ul>
 *
 * <p>
 * Spring Boot가 스케줄러에 적용하는 {@link TaskDecorator} 빈은 여기서도 그대로 적용한다. 사이트가 스케줄러를 직접 두면 이 설정은 쓰이지 않는다.
 */
public final class SchedulerCloseGuard
        implements
            ThreadPoolTaskSchedulerCustomizer,
            ApplicationListener<ContextClosedEvent>,
            ApplicationContextAware {

    private final Supplier<List<TaskDecorator>> decorators;

    private volatile boolean closing;

    private @Nullable ApplicationContext context;

    /**
     * @param decorators
     *            앱의 {@link TaskDecorator} 빈(순서대로). 스케줄러를 만들 때 꺼낸다
     */
    public SchedulerCloseGuard(Supplier<List<TaskDecorator>> decorators) {
        this.decorators = decorators;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.context = applicationContext;
    }

    @Override
    public void customize(ThreadPoolTaskScheduler scheduler) {
        scheduler.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        List<TaskDecorator> found = List.copyOf(decorators.get());
        scheduler.setTaskDecorator(task -> decorate(found, task));
    }

    /**
     * 작업에 앱의 {@link TaskDecorator}를 차례로 적용하고, 시작할 때 닫히는 중이면 돌지 않게 한다.
     */
    Runnable decorate(List<TaskDecorator> found, Runnable task) {
        Runnable decorated = task;
        for (TaskDecorator decorator : found) {
            decorated = decorator.decorate(decorated);
        }
        Runnable run = decorated;
        return () -> {
            if (!closing) {
                run.run();
            }
        };
    }

    /** 이 컨텍스트를 닫기 시작했다(다른 컨텍스트의 알림은 보지 않는다). */
    @Override
    public void onApplicationEvent(ContextClosedEvent event) {
        if (event.getApplicationContext().equals(context)) {
            closing = true;
        }
    }
}
