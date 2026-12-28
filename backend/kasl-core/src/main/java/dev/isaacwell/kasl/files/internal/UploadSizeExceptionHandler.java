package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter.Problem;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 멀티파트 한도({@code spring.servlet.multipart.max-file-size}, 기본 26MB)를 넘은 요청의 오류 응답을 올리기 거부와 같은 {@code code}로 맞춘다.
 *
 * <p>
 * 이 한도는 서비스의 용량 검사(문서 20MB, 이미지 25MB)보다 조금 크다. 이를 넘는 요청은 컨트롤러에 닿기 전에 Spring이 413으로 끊는다. 그대로 두면 {@code code}가
 * {@code payload-too-large}라 화면이 "파일이 너무 큽니다"로 안내하지 못한다. 그래서 문서 올리기와 같은 {@code tooLarge}로, 이미지 올리기 주소에서는
 * {@code overLimit}으로 낸다(화면이 [줄여서 올리기]를 보인다).
 */
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class UploadSizeExceptionHandler {

    private final ProblemResponseWriter problems;

    /**
     * @param problems
     *            오류 응답을 쓰는 곳
     */
    public UploadSizeExceptionHandler(ProblemResponseWriter problems) {
        this.problems = problems;
    }

    /**
     * 멀티파트 한도를 넘은 요청: 413과 올리기 거부의 {@code code}.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public void handle(MaxUploadSizeExceededException exception, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        String path = RequestPaths.of(request);
        Reason reason = AdminImageController.IMAGES_PATH.equals(path) ? Reason.OVER_LIMIT : Reason.TOO_LARGE;
        problems.write(request, response,
                Problem.of(HttpStatus.CONTENT_TOO_LARGE, reason.code(), reason.messageKey()));
    }
}
