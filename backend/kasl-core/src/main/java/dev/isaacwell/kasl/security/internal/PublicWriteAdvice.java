package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.publishing.internal.ReadOnlyDatabase;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.PublicWriteData;
import java.lang.reflect.Method;
import java.sql.SQLException;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * {@link PublicWrite} 처리기의 호출을 감싼다.
 *
 * <ul>
 * <li>{@link PublicWriteFilter}가 이 처리기의 요청으로 받아들인 것이 아니면 거부한다(403). 다른 처리기가 서버 안에서 넘긴 요청(forward)은 필터를 다시 거치지 않으므로, 받아
 * 주면 이 처리기의 횟수 제한과 본문 한도를 건너뛴다.
 * <li>{@link PublicWriteData#NOT_STORED}면 처리하는 동안 DB 쓰기를 막는다({@link ReadOnlyDatabase}).
 * </ul>
 */
public final class PublicWriteAdvice implements MethodInterceptor {

    private static final Logger log = LoggerFactory.getLogger(PublicWriteAdvice.class);

    @Override
    public @Nullable Object invoke(MethodInvocation invocation) throws Throwable {
        PublicWrite declared = AnnotatedElementUtils.findMergedAnnotation(handlerMethod(invocation),
                PublicWrite.class);
        if (declared == null) {
            return invocation.proceed();
        }
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null && !declared.kind()
                .equals(request.getAttribute(PublicWriteFilter.ADMITTED_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST))) {
            log.error("비회원이 호출하는 처리기 {}에 다른 처리기가 요청을 넘겨 거부했습니다. 공통 코드는 서비스로 옮겨 함께 호출하세요", describe(invocation));
            throw new AccessDeniedException("비회원 쓰기 API로 직접 온 요청이 아닙니다");
        }
        if (declared.data() != PublicWriteData.NOT_STORED) {
            return invocation.proceed();
        }
        ReadOnlyDatabase.enter();
        try {
            Object result = invocation.proceed();
            if (PublicWriteRules.isDeferred(result instanceof HttpEntity<?> entity ? entity.getBody() : result)) {
                throw new IllegalStateException("저장하지 않는 비회원 쓰기 API는 처리를 마친 결과를 돌려주어야 합니다(나중에 실행되는 코드의 저장은 막지 못합니다): "
                        + describe(invocation));
            }
            return result;
        } catch (Throwable e) {
            if (isWriteRefused(e)) {
                log.error("{}은(는) 받은 값을 저장하지 않는다고 선언했는데(@PublicWrite의 NOT_STORED) DB에 쓰려고 해서 막았습니다. "
                        + "저장해야 하면 NO_PERSONAL_DATA나 공개 폼(PublicForm)을 쓰세요", describe(invocation));
            }
            throw e;
        } finally {
            ReadOnlyDatabase.exit();
        }
    }

    /** 처리기가 인터페이스를 구현해 그 메소드로 불렸어도 선언이 붙은 메소드. */
    private static Method handlerMethod(MethodInvocation invocation) {
        Object target = invocation.getThis();
        return AopUtils.getMostSpecificMethod(invocation.getMethod(), target == null ? null : target.getClass());
    }

    private static boolean isWriteRefused(Throwable error) {
        int depth = 0;
        for (Throwable cause = error; cause != null && depth < 20; cause = cause.getCause(), depth++) {
            if (cause instanceof SQLException sql && ReadOnlyDatabase.SQL_STATE.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private static String describe(MethodInvocation invocation) {
        return invocation.getMethod()
                .getDeclaringClass()
                .getSimpleName() + "#"
                + invocation.getMethod()
                        .getName();
    }
}
