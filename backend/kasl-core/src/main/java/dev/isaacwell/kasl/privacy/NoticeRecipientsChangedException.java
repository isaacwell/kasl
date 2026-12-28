package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ModuleApi;

/** 관리자가 확인한 받는 사람의 수와 지금 보낼 수가 다르다(그 뒤에 가입·제출·탈퇴가 있었다). 메일도 기록도 남기지 않는다. 화면은 새 수로 다시 확인하게 한다. */
@ModuleApi
public class NoticeRecipientsChangedException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "recipients-changed";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.privacy.error.recipients-changed";

    /** 만든다. */
    public NoticeRecipientsChangedException() {
        super(CODE, MESSAGE_KEY, new Object[0]);
    }
}
