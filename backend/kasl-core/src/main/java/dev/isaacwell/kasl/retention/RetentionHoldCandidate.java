package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.i18n.KaslLocales;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 찾은 글·기록 하나. 관리자가 대상을 고르는 데 필요한 것만 담는다. 화면은 칸마다 표의 열로 보이고, 그 종류가 주지 않는 것({@code null})은 열을 두지 않는다.
 *
 * @param id
 *            대상의 id. 보류 등록 요청의 {@code targetId}가 된다
 * @param label
 *            대상을 알아볼 이름(글의 제목, 회원의 닉네임, 댓글의 앞부분 등). 없으면 빈 문자열
 * @param author
 *            글쓴이의 이름. 없으면 {@code null}
 * @param date
 *            작성·가입·접수한 날(한국 날짜). 없으면 {@code null}
 * @param statusKey
 *            상태의 메시지 키("공개", "승인 대기", "숨김" 등). 없으면 {@code null}
 * @param detail
 *            그 밖에 함께 보일 것(가린 이메일, 본문 앞부분 등). 없으면 {@code null}
 */
public record RetentionHoldCandidate(long id, String label, @Nullable String author, @Nullable LocalDate date,
        @Nullable String statusKey, @Nullable String detail) {

    /** 본문을 결과에 보일 때 자르는 길이. */
    public static final int EXCERPT_LENGTH = 60;

    /**
     * 긴 글의 앞부분. 줄바꿈을 공백으로 바꾸고 {@link #EXCERPT_LENGTH}자에서 자른다.
     */
    public static @Nullable String excerpt(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String flat = text.strip()
                .replaceAll("\\s+", " ");
        return flat.length() <= EXCERPT_LENGTH ? flat : flat.substring(0, EXCERPT_LENGTH) + "…";
    }

    /** 상태의 글(관리자 언어). 상태가 없으면 {@code null}. */
    public @Nullable String status(MessageSource messages) {
        return statusKey == null ? null : messages.getMessage(statusKey, null, statusKey, KaslLocales.ADMIN_LOCALE);
    }
}
