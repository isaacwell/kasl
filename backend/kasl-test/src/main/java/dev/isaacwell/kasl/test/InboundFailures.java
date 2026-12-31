package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.inbound.InboundCall;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.core.Ordered;

/**
 * 외부 서버의 이벤트를 처리한 직후에 실패하게 만든다. 처리 메소드의 DB 변경이 이벤트의 기록과 함께 취소되는지 확인하는 데 사용한다.
 */
public final class InboundFailures {

    private final AtomicBoolean armed = new AtomicBoolean();

    InboundFailures() {
    }

    /** 다음에 실행되는 {@link InboundCall} 처리 메소드를 끝낸 직후에 예외를 던진다. 한 번만 적용한다. */
    public void failNext() {
        armed.set(true);
    }

    void reset() {
        armed.set(false);
    }

    /** 코어가 시작한 트랜잭션 안에서 실행되도록 가장 안쪽에 둔다. */
    static Advisor advisor(InboundFailures failures) {
        DefaultPointcutAdvisor advisor = new DefaultPointcutAdvisor(
                new AnnotationMatchingPointcut(null, InboundCall.class, true),
                (MethodInterceptor) invocation -> {
                    Object result = invocation.proceed();
                    if (failures.armed.compareAndSet(true, false)) {
                        throw new IllegalStateException("테스트가 처리를 실패하게 했습니다");
                    }
                    return result;
                });
        advisor.setOrder(Ordered.LOWEST_PRECEDENCE);
        return advisor;
    }
}
