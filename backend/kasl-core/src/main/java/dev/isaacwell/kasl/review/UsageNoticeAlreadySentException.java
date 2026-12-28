package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import java.util.Locale;

/**
 * 관리자가 확인한 뒤에 같은 경로로 통지가 이미 나갔다(같은 요청이 두 번 옴, 다른 창이나 다른 관리자가 먼저 보냄). 메일도 기록도 남기지 않는다. 화면은 앞서 보낸 통지를 보이고 새로 확인하게 한다.
 */
class UsageNoticeAlreadySentException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "usage-notice-already-sent";

    /** 문구의 메시지 키. 보낸 시각과 받는 사람의 수를 끼워 넣는다. */
    public static final String MESSAGE_KEY = "kasl.review.error.usage-notice-already-sent";

    /**
     * @param last
     *            먼저 나간 통지의 기록
     * @param locale
     *            보낸 시각을 적을 언어
     */
    public UsageNoticeAlreadySentException(UsageNoticeRecord last, Locale locale) {
        super(CODE, MESSAGE_KEY, new Object[]{KstTime.format(last.recordedAt(), locale), last.recipientCount()});
    }
}
