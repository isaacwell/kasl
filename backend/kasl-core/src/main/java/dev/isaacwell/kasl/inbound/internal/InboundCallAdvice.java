package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.inbound.internal.InboundAdmission.Outcome;
import java.lang.reflect.Method;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * {@link InboundCall} 처리 메소드의 호출을 감싼다.
 *
 * <ul>
 * <li>{@link InboundCallFilter}가 이 호출자의 요청으로 확인한 것이 아니면 거부한다(403). 다른 처리기가 서버 안에서 넘긴 요청(forward)과 다른 코드의 직접 호출은 확인을 거치지
 * 않는다.
 * <li>이벤트의 기록과 처리를 한 트랜잭션에서 실행한다. 이미 처리한 이벤트면 실행하지 않는다.
 * <li>처리 중에 발생한 예외는 메시지를 제외하고 전달한다({@link InboundHandlingException}).
 * </ul>
 */
public final class InboundCallAdvice implements MethodInterceptor {

    private static final Logger log = LoggerFactory.getLogger(InboundCallAdvice.class);

    private final ObjectProvider<InboundEventRepository> events;

    private final ObjectProvider<PlatformTransactionManager> transactions;

    /**
     * @param events
     *            처리한 이벤트의 저장소
     * @param transactions
     *            트랜잭션
     */
    public InboundCallAdvice(ObjectProvider<InboundEventRepository> events,
            ObjectProvider<PlatformTransactionManager> transactions) {
        this.events = events;
        this.transactions = transactions;
    }

    @Override
    public @Nullable Object invoke(MethodInvocation invocation) throws Throwable {
        Object target = invocation.getThis();
        Method method = AopUtils.getMostSpecificMethod(invocation.getMethod(), target == null
                ? null
                : target.getClass());
        InboundCall call = AnnotatedElementUtils.findMergedAnnotation(method, InboundCall.class);
        if (call == null) {
            return invocation.proceed();
        }
        InboundAdmission admission = RequestContextHolder
                .getRequestAttributes() instanceof ServletRequestAttributes servlet
                        ? InboundAdmission.of(servlet.getRequest())
                        : null;
        @Nullable
        Object[] arguments = invocation.getArguments();
        if (admission == null || !admission.claim(call.caller(), arguments.length == 1 ? arguments[0] : null)) {
            log.error("외부 서버가 호출하는 처리기 {}#{}을(를) 확인을 거치지 않고 호출해 거부했습니다. 공통 코드는 서비스로 옮겨 함께 호출하세요",
                    method.getDeclaringClass()
                            .getSimpleName(),
                    method.getName());
            throw new AccessDeniedException("외부 서버의 요청으로 확인한 호출이 아닙니다");
        }
        try {
            admission.finish(handle(invocation, admission.message()));
        } catch (ApiException e) {
            // 메시지 키와 상태 코드만 있는 예외다
            throw e;
        } catch (Throwable e) {
            throw InboundHandlingException.of(e);
        }
        return null;
    }

    private Outcome handle(MethodInvocation invocation, InboundMessage message) throws Throwable {
        PlatformTransactionManager manager = transactions.getObject();
        // 바깥 트랜잭션에 참여하면 여기서 커밋해도 저장되지 않은 채 성공으로 답할 수 있다
        TransactionStatus status = manager.getTransaction(
                new DefaultTransactionDefinition(TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        Outcome outcome;
        try {
            outcome = events.getObject()
                    .record(message);
            if (outcome == Outcome.PROCESSED) {
                invocation.proceed();
            }
        } catch (Throwable e) {
            rollback(manager, status, e);
            throw e;
        }
        manager.commit(status);
        return outcome;
    }

    private static void rollback(PlatformTransactionManager manager, TransactionStatus status, Throwable cause) {
        try {
            manager.rollback(status);
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
        }
    }
}
