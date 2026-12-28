package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 정식 신고의 처리 결과 통지 기한을 더 연장할 수 없다(409, {@code code}는 {@value #CODE}): 사전조치의무사업자(질문 7이 "예")의 사이트에서 고시가 허용하는 한 차례를 이미 썼다
 * (유통방지 고시 제5조 ③). 처리와 결과 통지는 그대로 할 수 있다.
 */
public class ReportNoticeExtensionLimitException extends ApiException {

    /** 응답의 {@code code}. */
    public static final String CODE = "report-notice-extension-limit";

    private static final long serialVersionUID = 1L;

    /**
     * 기본 문구로 만든다.
     */
    public ReportNoticeExtensionLimitException() {
        super(HttpStatus.CONFLICT, CODE, "kasl.report.error.notice-extension-limit");
    }
}
