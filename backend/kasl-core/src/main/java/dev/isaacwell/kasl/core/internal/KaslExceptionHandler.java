package dev.isaacwell.kasl.core.internal;

import dev.isaacwell.kasl.core.ConstraintMessages;
import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter.Problem;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter.ResolvedFieldError;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.settings.InvalidSettingValueException;
import dev.isaacwell.kasl.settings.SettingConflictException;
import dev.isaacwell.kasl.settings.UnknownSettingKeyException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.io.IOException;
import java.text.ParseException;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.catalina.connector.ClientAbortException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.validation.BindException;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * 컨트롤러에서 나온 예외를 오류 응답으로 바꾼다 ({@code docs/recipes/README.md} "기능 코드의 공통 규칙").
 *
 * <ul>
 * <li>{@link ApiException}(없음 404, 권한 없음 403, 충돌 409, 입력 오류 400): 예외가 가진 상태 코드와 메시지 키.
 * <li>입력 검증 오류(Bean Validation): 400과 {@code errors: [{ field, message }]}. {@code message}는 요청의 언어로 푼 글이다.
 * <li>낙관적 잠금 실패({@code BaseEntity}의 버전이 다름), 설정 저장소의 동시 수정: 409 "다른 곳에서 먼저 수정했습니다".
 * <li>Spring MVC의 표준 예외(없는 주소, 틀린 메소드, 읽을 수 없는 본문 등): 그 예외의 상태 코드와 기본 문구.
 * <li>형식이 다른 값: 주소 자리면 404, 쿼리 값이면 400.
 * <li>방문자가 응답을 받는 도중 연결을 끊은 예외: 받을 사람이 없으므로 응답을 작성하지 않고 DEBUG로만 남긴다.
 * <li>그 밖의 예외: 500. 응답에는 내용을 넣지 않고 추적 id만 넣는다. 같은 id로 로그에서 찾는다.
 * </ul>
 *
 * <p>
 * 예외의 메시지는 개발자용이라 어느 경우에도 응답에 넣지 않는다(쿼리, 내부 경로, 개인정보가 섞일 수 있다).
 */
@ControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class KaslExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(KaslExceptionHandler.class);

    private final ProblemResponseWriter problems;

    private final ConstraintMessages constraints;

    private final KaslLocales locales;

    /**
     * @param problems
     *            오류 응답을 쓰는 곳
     * @param messageSource
     *            문구 사전
     * @param locales
     *            요청의 언어를 정하는 규칙
     */
    public KaslExceptionHandler(ProblemResponseWriter problems, MessageSource messageSource, KaslLocales locales) {
        this.problems = problems;
        this.constraints = new ConstraintMessages(messageSource);
        this.locales = locales;
    }

    /**
     * 코어의 공통 예외.
     */
    @ExceptionHandler(ApiException.class)
    void handleApiException(ApiException exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Locale locale = locales.resolve(request);
        List<ResolvedFieldError> errors = new ArrayList<>();
        for (FieldMessage message : exception.fieldMessages()) {
            errors.add(new ResolvedFieldError(message.field(), problems.message(message.messageKey(),
                    message.arguments(), locale)));
        }
        if (exception instanceof RateLimitExceededException rateLimited) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(rateLimited.retryAfterSeconds()));
        }
        problems.write(request, response,
                Problem.of(exception.status(), exception.code(), exception.messageKey(), exception.messageArguments())
                        .withErrors(errors)
                        .withProperties(exception.properties()));
    }

    /**
     * 요청 본문과 폼 값의 검증 오류.
     */
    @ExceptionHandler(BindException.class)
    void handleBindException(BindException exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        writeValidation(request, response, fieldErrors(exception.getBindingResult(), locales.resolve(request)));
    }

    /**
     * 메소드 인자({@code @RequestParam}, {@code @PathVariable} 등)의 검증 오류.
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    void handleMethodValidation(HandlerMethodValidationException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        Locale locale = locales.resolve(request);
        List<ResolvedFieldError> errors = new ArrayList<>();
        for (ParameterValidationResult result : exception.getParameterValidationResults()) {
            if (result instanceof ParameterErrors parameterErrors) {
                errors.addAll(fieldErrors(parameterErrors, locale));
                continue;
            }
            String name = result.getMethodParameter()
                    .getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                errors.add(new ResolvedFieldError(name == null ? "" : name, constraints.message(error,
                        constraintOf(result, error), locale)));
            }
        }
        writeValidation(request, response, errors);
    }

    /**
     * 서비스 계층의 {@code @Validated} 검증 오류.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    void handleConstraintViolation(ConstraintViolationException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        Locale locale = locales.resolve(request);
        List<ResolvedFieldError> errors = new ArrayList<>();
        for (ConstraintViolation<?> violation : exception.getConstraintViolations()) {
            errors.add(new ResolvedFieldError(lastNode(violation.getPropertyPath()),
                    constraints.message(violation, locale)));
        }
        writeValidation(request, response, errors);
    }

    /**
     * 읽을 수 없는 본문(JSON 문법 오류, 모르는 속성, 형식이 다른 값).
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    void handleNotReadable(HttpMessageNotReadableException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        problems.write(request, response, HttpStatus.BAD_REQUEST);
    }

    /**
     * 형식이 다른 값: 번호 자리에 글자가 온 주소({@code /versions/abc})는 그런 자원이 없는 것이므로 404, 쿼리 값은 400이다. 로봇이 아무 주소나 열어도 오류 기록이 쌓이지 않게
     * 로그를 남기지 않는다. 값의 형식이 아니라 변환하던 코드가 실패한 것(DB 오류 등)이면 서버의 오류이므로 기록을 남기고 500으로 답한다.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    void handleTypeMismatch(MethodArgumentTypeMismatchException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        if (!isFormatError(NestedExceptionUtils.getMostSpecificCause(exception))) {
            handleOther(exception, request, response);
            return;
        }
        boolean inPath = exception.getParameter()
                .hasParameterAnnotation(PathVariable.class);
        problems.write(request, response, inPath ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST);
    }

    /**
     * 받지 않는 요청 값: 방화벽이 처리기 안에서 거부한 값(제어 문자가 든 매개변수 이름·헤더)과 본문으로 온 값의 U+0000. 필터 체인에서 거부한 요청과 같은 400이다.
     */
    @ExceptionHandler(RequestRejectedException.class)
    void handleRequestRejected(RequestRejectedException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        problems.write(request, response, HttpStatus.BAD_REQUEST);
    }

    /**
     * 동시 수정: 다른 사람이 먼저 저장했다.
     */
    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class,
            SettingConflictException.class})
    void handleConflict(Exception exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        problems.write(request, response, HttpStatus.CONFLICT);
    }

    /**
     * 받아들일 수 없는 설정 값. 이유의 메시지 키를 그대로 쓴다.
     */
    @ExceptionHandler(InvalidSettingValueException.class)
    void handleInvalidSetting(InvalidSettingValueException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        problems.write(request, response,
                Problem.of(HttpStatus.BAD_REQUEST, ProblemKind.VALIDATION.code(), exception.messageKey(), exception
                        .arguments()
                        .toArray()));
    }

    /**
     * 등록하지 않은 설정 키.
     */
    @ExceptionHandler(UnknownSettingKeyException.class)
    void handleUnknownSetting(UnknownSettingKeyException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        problems.write(request, response, HttpStatus.NOT_FOUND);
    }

    /**
     * 컨트롤러 안에서 던진 인증 실패. 필터 체인의 401과 같은 모양으로 답한다.
     */
    @ExceptionHandler(AuthenticationException.class)
    void handleAuthentication(AuthenticationException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        problems.write(request, response, HttpStatus.UNAUTHORIZED);
    }

    /**
     * 컨트롤러 안에서 던진 접근 거부.
     */
    @ExceptionHandler(AccessDeniedException.class)
    void handleAccessDenied(AccessDeniedException exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        problems.write(request, response, HttpStatus.FORBIDDEN);
    }

    /**
     * 그 밖의 모든 예외. Spring MVC의 표준 예외는 그 상태 코드로, 나머지는 내용을 숨긴 500으로 답한다. 방문자가 연결을 끊은 것은 서버의 오류가 아니므로 답하지 않는다.
     */
    @ExceptionHandler(Exception.class)
    void handleOther(Exception exception, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (isVisitorDisconnected(exception)) {
            log.debug("방문자가 연결을 끊었습니다 {} {} ({})", request.getMethod(), RequestPaths.of(request),
                    exception.getClass()
                            .getSimpleName());
            return;
        }
        if (exception instanceof ErrorResponse errorResponse && !errorResponse.getStatusCode()
                .is5xxServerError()) {
            HttpStatusCode status = errorResponse.getStatusCode();
            errorResponse.getHeaders()
                    .forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
            problems.write(request, response, status);
            return;
        }
        String traceId = ProblemResponseWriter.newTraceId();
        // 쿼리 문자열과 본문은 남기지 않는다(개인정보, 토큰이 있을 수 있다).
        log.error("처리하지 못한 오류 traceId={} {} {}", traceId, request.getMethod(), RequestPaths.of(request), exception);
        problems.write(request, response,
                Problem.of(HttpStatus.INTERNAL_SERVER_ERROR, ProblemKind.INTERNAL.code(),
                        ProblemKind.INTERNAL.messageKey())
                        .withTraceId(traceId));
    }

    /**
     * 방문자와의 연결이 끊긴 것인지. {@link DisconnectedClientHelper}는 "connection reset by peer" 같은 메시지와 {@code EOFException}만으로도
     * 그렇다고 답하고, 바깥 호출은 RestClient·DB 등 아는 예외만 제외한다. 앱이 메일 서버나 파일 저장소를 부르다 끊긴 오류까지 숨기지 않도록, 방문자 쪽 입출력에서만 나오는 예외(Tomcat과
     * Spring의 비동기 응답)가 원인에 있는지도 본다.
     */
    private static boolean isVisitorDisconnected(Throwable exception) {
        if (!DisconnectedClientHelper.isClientDisconnectedException(exception)) {
            return false;
        }
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ClientAbortException || cause instanceof AsyncRequestNotUsableException) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    /** 받은 값을 읽지 못한 것인지: 숫자·열거형·UUID({@code IllegalArgumentException})와 날짜. */
    private static boolean isFormatError(Throwable cause) {
        return cause instanceof IllegalArgumentException || cause instanceof DateTimeException
                || cause instanceof ParseException;
    }

    private void writeValidation(HttpServletRequest request, HttpServletResponse response,
            List<ResolvedFieldError> errors) throws IOException {
        problems.write(request, response,
                Problem.of(HttpStatus.BAD_REQUEST, ProblemKind.VALIDATION.code(), ProblemKind.VALIDATION.messageKey())
                        .withErrors(errors));
    }

    private List<ResolvedFieldError> fieldErrors(Errors result, Locale locale) {
        List<ResolvedFieldError> errors = new ArrayList<>();
        for (ObjectError error : result.getAllErrors()) {
            String field = error instanceof FieldError fieldError ? fieldError.getField() : "";
            if (error instanceof FieldError fieldError && fieldError.isBindingFailure()) {
                // 형식이 달라 값을 읽지 못한 경우의 기본 문구는 내부 타입 이름을 담고 있어 그대로 내보내지 않는다.
                errors.add(new ResolvedFieldError(field, problems
                        .message(PageRequestParamsArgumentResolver.TYPE_MISMATCH_KEY, List.of(), locale)));
                continue;
            }
            errors.add(new ResolvedFieldError(field, constraints.message(error,
                    error.contains(ConstraintViolation.class) ? error.unwrap(ConstraintViolation.class) : null,
                    locale)));
        }
        return errors;
    }

    private static @Nullable ConstraintViolation<?> constraintOf(ParameterValidationResult result,
            MessageSourceResolvable error) {
        try {
            return result.unwrap(error, ConstraintViolation.class);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String lastNode(Path path) {
        String name = "";
        for (Path.Node node : path) {
            if (node.getName() != null) {
                name = node.getName();
            }
        }
        return name;
    }
}
