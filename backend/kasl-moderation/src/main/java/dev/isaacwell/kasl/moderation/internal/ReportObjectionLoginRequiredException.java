package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 회원 게시자에게 보낸 의견 제출 링크를 로그인하지 않고 사용했다(422). 링크가 유효한지는 알리지 않는다: 로그인하기 전에는 확인하지 않는다.
 */
public class ReportObjectionLoginRequiredException extends ApiException {

    /** 응답의 {@code code}. */
    public static final String CODE = "report-objection-login-required";

    /**
     * 만든다.
     */
    public ReportObjectionLoginRequiredException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, CODE, "kasl.report.error.objection-login");
    }
}
