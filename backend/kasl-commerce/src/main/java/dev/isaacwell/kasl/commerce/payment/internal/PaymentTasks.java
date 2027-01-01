package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 커밋한 뒤 요청 처리 밖에서 실행하는 업체 호출. 실행하지 못하고 앱이 종료되어도 주기 작업이 이어서 처리하므로 여기서는 결과를 보장하지 않는다.
 *
 * <p>
 * 서버 명령에서는 실행하지 않는다. 백업에서 복원한 뒤의 다시 적용이 만든 환급을 명령이 바로 요청하면, 복원한 사실을 기록하기 전이라 이미 처리한 환급인지 확인하지 못하고 두 번 환급할 수 있다.
 */
public class PaymentTasks implements DisposableBean {

    private static final int CONCURRENT = 8;

    private static final int SHUTDOWN_SECONDS = 20;

    private static final Logger log = LoggerFactory.getLogger(PaymentTasks.class);

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    private final Semaphore slots = new Semaphore(CONCURRENT);

    private final boolean immediate;

    /**
     * @param immediate
     *            바로 실행하는지. 서버 명령에서는 거짓이고, 앱의 주기 작업이 처리한다
     */
    public PaymentTasks(boolean immediate) {
        this.immediate = immediate;
    }

    /** 지금 트랜잭션이 커밋된 뒤에 실행한다. 되돌리면 실행하지 않는다. 트랜잭션이 없으면 바로 등록한다. */
    public void afterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            submit(task);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                submit(task);
            }
        });
    }

    /** 다른 스레드에서 실행한다. */
    public void submit(Runnable task) {
        if (!immediate) {
            log.info("서버 명령에서는 결제대행 업체를 호출하지 않습니다. 앱의 주기 작업이 처리합니다");
            return;
        }
        try {
            executor.execute(() -> run(task));
        } catch (RejectedExecutionException e) {
            log.info("앱을 종료하는 중이라 결제대행 업체에 대한 요청을 주기 작업이 이어서 처리합니다");
        }
    }

    private void run(Runnable task) {
        slots.acquireUninterruptibly();
        try {
            task.run();
        } catch (RuntimeException e) {
            log.error("결제대행 업체에 대한 요청을 처리하지 못했습니다. 주기 작업이 다시 처리합니다: {}", FailureTexts.of(e));
        } finally {
            slots.release();
        }
    }

    @Override
    public void destroy() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_SECONDS, TimeUnit.SECONDS)) {
                log.warn("결제대행 업체의 응답을 기다리다가 종료합니다. 다시 시작하면 주기 작업이 조회해 결과를 반영합니다");
            }
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
        }
    }
}
