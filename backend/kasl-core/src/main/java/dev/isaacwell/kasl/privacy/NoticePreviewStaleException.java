package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ConflictException;

/** 관리자가 미리보기로 확인한 통지문과 지금 보낼 통지문이 다르다. 메일도 기록도 남기지 않는다. 화면은 미리보기를 새로 받아 다시 확인하게 한다. */
class NoticePreviewStaleException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "preview-stale";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.privacy.error.preview-stale";

    /** 만든다. */
    public NoticePreviewStaleException() {
        super(CODE, MESSAGE_KEY, new Object[0]);
    }
}
