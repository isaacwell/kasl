package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 관리자가 등록하거나 조치하는 글의 게시 위치를 기록할 수 없다(422): 기능이 준 전체 주소가 허용한 호스트의 주소가 아니다. 방문자의 신고는 거절하지 않고 위치 없이 접수한다.
 */
public class ReportLocationRejectedException extends ApiException {

    /** 응답의 {@code code}. */
    public static final String CODE = "report-location-rejected";

    /**
     * 만든다.
     */
    public ReportLocationRejectedException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, CODE, "kasl.report.error.location-rejected");
    }
}
