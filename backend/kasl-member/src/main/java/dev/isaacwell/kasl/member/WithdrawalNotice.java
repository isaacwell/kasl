package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import java.util.Objects;

/**
 * 회원이 탈퇴하기 전에 화면에 표시할 기능의 안내 하나. {@link MemberContentHandler#withdrawalNotices}가 돌려준다.
 *
 * <p>
 * 회원은 탈퇴할 때 자신이 작성한 글을 남길지 모두 삭제할지 선택한다. 단체의 이름으로 게시한 글처럼 회원 개인의 글이 아니어서 "모두 삭제"를 선택해도 남는 것이 있으면
 * {@link #keptRegardless}로 선언한다. 선언하지 않고 남기면 화면의 안내와 실제 처리가 다르다.
 */
public final class WithdrawalNotice {

    private final String messageKey;

    private final boolean kept;

    private final long count;

    private final List<Object> arguments;

    private WithdrawalNotice(String messageKey, boolean kept, long count, List<Object> arguments) {
        this.messageKey = Objects.requireNonNull(messageKey, "messageKey");
        this.kept = kept;
        this.count = count;
        this.arguments = arguments;
    }

    /**
     * 안내만 한다. 회원이 선택한 처리는 그대로 적용된다.
     *
     * @param messageKey
     *            안내 문구의 메시지 키. {@link MemberContentHandler#withdrawalNoticeKeys}에도 있어야 한다
     */
    public static WithdrawalNotice info(String messageKey) {
        return new WithdrawalNotice(messageKey, false, 0, List.of());
    }

    /**
     * 회원마다 다른 값(건수, 금액)을 넣어 안내만 한다.
     *
     * @param messageKey
     *            안내 문구의 메시지 키. {@link MemberContentHandler#withdrawalNoticeKeys}에도 있어야 한다
     * @param arguments
     *            문구의 {@code {0}}부터 순서대로 들어가는 값
     */
    @ModuleApi
    public static WithdrawalNotice info(String messageKey, Object... arguments) {
        return new WithdrawalNotice(messageKey, false, 0, List.of(arguments));
    }

    /**
     * 회원의 선택과 관계없이 남는 것을 안내한다. 화면은 건수와 문구를 선택 항목 아래와 마지막 확인 대화상자에 표시하고, "모두 삭제합니다"를 "아래에 안내한 것을 제외하고 모두 삭제합니다"로 변경한다.
     * 탈퇴의 감사 기록에는 기능의 이름과 건수가 남는다.
     *
     * <p>
     * 문구에는 <b>남는 이유와, 삭제를 원하면 탈퇴하기 전에 요청할 곳</b>을 적는다. 작성자 정보까지 남기는 것은 아니다: {@link MemberContentHandler#detach}는 이때도
     * 회원과의 연결을 끊어야 한다(회원 파기 검사가 확인한다).
     *
     * @param messageKey
     *            안내 문구의 메시지 키. {@code {0}}에는 건수가 들어간다. {@link MemberContentHandler#withdrawalNoticeKeys}에도 있어야 한다
     * @param count
     *            남는 것의 수. 0이면 표시하지 않는다
     */
    public static WithdrawalNotice keptRegardless(String messageKey, long count) {
        if (count < 0) {
            throw new IllegalArgumentException("남는 것의 수는 0 이상이어야 합니다: " + count);
        }
        return new WithdrawalNotice(messageKey, true, count, List.of(count));
    }

    /** 안내 문구의 메시지 키. */
    public String messageKey() {
        return messageKey;
    }

    /** 회원의 선택과 관계없이 남는 것의 안내인지. */
    public boolean kept() {
        return kept;
    }

    /** 문구에 넣는 값. */
    @ModuleApi
    public List<Object> arguments() {
        return arguments;
    }

    /** 남는 것의 수. {@link #kept}가 거짓이면 0. */
    public long count() {
        return count;
    }

    @Override
    public String toString() {
        return "WithdrawalNotice[" + messageKey + ", kept=" + kept + ", count=" + count + "]";
    }
}
