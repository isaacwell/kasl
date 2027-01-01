package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * 커밋한 뒤 따로 실행되는 일이 모두 끝났는지 알 수 있게 센다. 끝나기 전에 테이블을 비우면 서로 잠금을 기다리고, 복원하면 복원 전의 처리가 복원한 뒤에 섞인다. 여러 컨텍스트가 같은 DB를 사용하므로 모두
 * 합쳐서 센다.
 */
final class TrackedPaymentTasks extends PaymentTasks {

    private static final AtomicInteger RUNNING = new AtomicInteger();

    private final PaymentTasks tasks;

    private TrackedPaymentTasks(PaymentTasks tasks) {
        super(true);
        this.tasks = tasks;
    }

    /** 등록한 일이 모두 끝났는지. 일을 커밋한 스레드에서 등록하고, 이어지는 일은 앞의 일이 끝나기 전에 등록하므로 그 사이에 비어 보이지 않는다. */
    static boolean idle() {
        return RUNNING.get() == 0;
    }

    static void awaitIdle() {
        PaymentTestSupport.await(TrackedPaymentTasks::idle, () -> "끝나지 않은 일 " + RUNNING.get() + "개");
    }

    @Override
    public void submit(Runnable task) {
        RUNNING.incrementAndGet();
        tasks.submit(() -> {
            try {
                task.run();
            } finally {
                RUNNING.decrementAndGet();
            }
        });
    }

    @Override
    public void destroy() {
        super.destroy();
        tasks.destroy();
    }

    /** 앱의 것만 대신한다. 서버 명령의 것은 일을 실행하지 않으므로 세지 않는다. */
    static final class Tracker implements BeanPostProcessor {

        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) {
            return bean instanceof PaymentTasks tasks && beanName.equals("commercePaymentTasks")
                    ? new TrackedPaymentTasks(tasks)
                    : bean;
        }
    }
}
