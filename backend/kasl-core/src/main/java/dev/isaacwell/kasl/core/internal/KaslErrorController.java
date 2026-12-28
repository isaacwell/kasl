package dev.isaacwell.kasl.core.internal;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * 컨트롤러 밖에서 생긴 오류(서블릿 컨테이너와 필터가 {@code sendError}로 넘긴 것)의 응답.
 *
 * <p>
 * Spring Boot의 기본 오류 화면(Whitelabel)과 기본 JSON은 예외 이름, 메시지, 경로 같은 내부 정보를 담을 수 있어 쓰지 않는다. 컨트롤러의 예외 처리기와 같은 모양으로 답한다: API
 * 주소는 {@code application/problem+json}, 화면 주소는 짧은 HTML. API의 5xx 응답에는 내용 대신 추적 id만 넣는다.
 */
@Controller
public class KaslErrorController implements ErrorController {

    private static final Logger log = LoggerFactory.getLogger(KaslErrorController.class);

    private final ProblemResponseWriter problems;

    /**
     * @param problems
     *            오류 응답을 쓰는 곳
     */
    public KaslErrorController(ProblemResponseWriter problems) {
        this.problems = problems;
    }

    /**
     * 오류 화면으로 넘겨진 요청에 답한다. 직접 부른 요청(오류 정보 없음)은 404다.
     */
    @RequestMapping("${server.error.path:${error.path:/error}}")
    void error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = code instanceof Integer value ? HttpStatus.resolve(value) : HttpStatus.NOT_FOUND;
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        if (!status.is5xxServerError()) {
            problems.write(request, response, status);
            return;
        }
        String traceId = ProblemResponseWriter.newTraceId();
        Object exception = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        log.error("처리하지 못한 오류 traceId={} status={} {}", traceId, status.value(),
                request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI),
                exception instanceof Throwable throwable ? throwable : null);
        ProblemKind kind = ProblemKind.of(status);
        problems.write(request, response, ProblemResponseWriter.Problem.of(status, kind.code(), kind.messageKey())
                .withTraceId(traceId));
    }
}
