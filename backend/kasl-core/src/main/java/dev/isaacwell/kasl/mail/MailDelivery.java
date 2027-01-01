package dev.isaacwell.kasl.mail;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 발송 대기에 넣은 메일 한 통의 결과({@link MailOutbox#delivery}). 받는 사람과 내용은 들어 있지 않다.
 *
 * @param status
 *            지금 상태
 * @param sentAt
 *            메일 서버가 메일을 받은 때. {@link Status#SENT}가 아니면 {@code null}
 */
@ModuleApi
public record MailDelivery(Status status, @Nullable Instant sentAt) {

    /** 메일 한 통의 상태. */
    public enum Status {

        /** 아직 보내지 않았거나 다시 시도하는 중. */
        PENDING,

        /** 메일 서버가 받았다. 받는 사람의 메일함에 들어갔다는 뜻은 아니다. */
        SENT,

        /** 끝내 보내지 못했다. 다시 시도하지 않는다. */
        FAILED
    }
}
