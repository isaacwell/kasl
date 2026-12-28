package dev.isaacwell.kasl.review;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 지금 필요한 점검 하나. 최고관리자가 로그인하면 "점검 알림" 창 하나에 모아 보여 준다.
 *
 * @param type
 *            종류
 * @param reason
 *            사유의 고정된 이름(소문자와 붙임표, 예: {@code date-passed}). 알림의 글은 메시지 키 {@code <type.messageKey()>.<reason>}으로 푼다
 * @param count
 *            건수(계정 수, 메뉴 수 등). 세는 것이 없으면 {@code null}
 * @param dueOn
 *            기한이나 기준 날짜(한국 시간). 없으면 {@code null}
 * @param messageArguments
 *            알림의 글에 끼워 넣을 값. 날짜는 {@code LocalDate} 그대로 준다: 글을 만들 때 화면과 같은 날짜 표기("2026. 12. 20.")로
 *            바뀐다({@code toString()}의 ISO 표기를 넣지 않는다)
 * @param menu
 *            이 알림 하나를 볼 메뉴 담당자의 메뉴 키. 종류의 메뉴({@link ReviewAlertType#menu()})와 다를 때만 준다: 폼마다 메뉴가 다른 폼 제출 알림처럼 대상에 따라 담당
 *            메뉴가 갈리는 알림이다. {@code null}이면 종류의 메뉴를 쓴다
 */
public record ReviewAlert(ReviewAlertType type, String reason, @Nullable Integer count, @Nullable LocalDate dueOn,
        List<Object> messageArguments, @Nullable String menu) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public ReviewAlert {
        messageArguments = List.copyOf(messageArguments);
    }

    /**
     * 종류의 메뉴를 쓰는 알림.
     */
    public ReviewAlert(ReviewAlertType type, String reason, @Nullable Integer count, @Nullable LocalDate dueOn,
            List<Object> messageArguments) {
        this(type, reason, count, dueOn, messageArguments, null);
    }

    /**
     * 이 알림을 볼 메뉴 담당자의 메뉴 키: 알림에 준 메뉴, 없으면 종류의 메뉴. 둘 다 없으면 {@code null}(최고관리자만 본다).
     */
    public @Nullable String effectiveMenu() {
        return menu != null ? menu : type.menu();
    }

    /**
     * 건수도 기한도 없는 알림.
     */
    public static ReviewAlert of(ReviewAlertType type, String reason) {
        return new ReviewAlert(type, reason, null, null, List.of());
    }

    /**
     * 건수가 있는 알림. 건수는 글의 첫 번째 값({@code {0}})으로도 들어간다.
     */
    public static ReviewAlert counted(ReviewAlertType type, String reason, int count) {
        return new ReviewAlert(type, reason, count, null, List.of(count));
    }

    /**
     * 기한이나 기준 날짜가 있는 알림. 화면이 날짜를 "기한:"으로 따로 보이므로 글에는 날짜를 쓰지 않는다. 날짜는 글의 첫 번째 값({@code {0}})으로도 들어가지만 지금 문구는 쓰지 않는다.
     */
    public static ReviewAlert dated(ReviewAlertType type, String reason, LocalDate dueOn) {
        return new ReviewAlert(type, reason, null, dueOn, List.of(dueOn));
    }
}
