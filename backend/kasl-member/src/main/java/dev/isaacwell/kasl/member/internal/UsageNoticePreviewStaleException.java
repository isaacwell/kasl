package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.ConflictException;

/** 관리자가 미리보기로 확인한 통지 메일과 지금 보낼 메일이 다르다. 메일도 기록도 남기지 않는다. */
public class UsageNoticePreviewStaleException extends ConflictException {

    /** 응답의 {@code code}. 유출 통지의 것과 같다. */
    public static final String CODE = "preview-stale";

    /** 만든다. */
    public UsageNoticePreviewStaleException() {
        super(CODE, "kasl.member.error.usage-notice-preview-stale", new Object[0]);
    }
}
