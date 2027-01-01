package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.WithdrawalNotice;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberWithdrawalNotice;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 회원 콘텐츠를 가진 기능들이 탈퇴 화면에 표시할 안내({@link MemberContentHandler#withdrawalNotices})를 모은다.
 */
public class MemberWithdrawalNotices {

    private final List<MemberContentHandler> handlers;

    private final MessageSource messages;

    /**
     * @param handlers
     *            회원 콘텐츠를 가진 기능들
     * @param messages
     *            문구 사전
     * @param locales
     *            활성화한 언어
     * @throws IllegalStateException
     *             선언한 안내의 문구가 활성화한 언어에 없을 때. 탈퇴 화면에 메시지 키가 그대로 표시되면 회원이 무엇이 남는지 알 수 없다
     */
    public MemberWithdrawalNotices(List<MemberContentHandler> handlers, MessageSource messages, List<Locale> locales) {
        for (MemberContentHandler handler : handlers) {
            for (String key : handler.withdrawalNoticeKeys()) {
                for (Locale locale : locales) {
                    if (messages.getMessage(key, null, null, locale) == null) {
                        throw new IllegalStateException("회원 콘텐츠 기능 " + handler.key() + "의 탈퇴 안내 문구가 문구 사전에 없습니다("
                                + locale.toLanguageTag() + "). 사이트 사전(messages/site…)에 문구를 두세요: " + key);
                    }
                }
            }
        }
        this.handlers = List.copyOf(handlers);
        this.messages = messages;
    }

    /**
     * 그 회원의 탈퇴 화면에 표시할 안내.
     */
    List<MemberWithdrawalNotice> list(long memberId, Locale locale) {
        List<MemberWithdrawalNotice> notices = new ArrayList<>();
        for (MemberContentHandler handler : handlers) {
            for (WithdrawalNotice notice : notices(handler, memberId)) {
                notices.add(new MemberWithdrawalNotice(handler.key(), text(handler.ownContentNameKey(), null, locale),
                        text(notice.messageKey(), arguments(notice), locale), notice.kept(), notice.count()));
            }
        }
        return notices;
    }

    /**
     * 회원의 선택과 관계없이 남는 것의 수(기능의 이름마다). 탈퇴의 감사 기록에 남긴다. 연결을 끊기 전에 부른다.
     */
    Map<String, Long> kept(long memberId) {
        Map<String, Long> kept = new LinkedHashMap<>();
        for (MemberContentHandler handler : handlers) {
            for (WithdrawalNotice notice : notices(handler, memberId)) {
                if (notice.kept()) {
                    kept.merge(handler.key(), notice.count(), Long::sum);
                }
            }
        }
        return kept;
    }

    private static List<WithdrawalNotice> notices(MemberContentHandler handler, long memberId) {
        List<WithdrawalNotice> notices = handler.withdrawalNotices(memberId);
        for (WithdrawalNotice notice : notices) {
            if (!handler.withdrawalNoticeKeys()
                    .contains(notice.messageKey())) {
                throw new IllegalStateException("회원 콘텐츠 기능 " + handler.key() + "의 탈퇴 안내 " + notice.messageKey()
                        + "이(가) withdrawalNoticeKeys()에 없습니다. 시작할 때 문구가 있는지 확인할 수 있게 추가하세요");
            }
        }
        return notices.stream()
                .filter(notice -> !notice.kept() || notice.count() > 0)
                .toList();
    }

    /** 값이 없는 문구는 형식을 해석하지 않는다. 작은따옴표를 하나만 넣은 기존 문구가 그대로 표시된다. */
    private static Object @Nullable [] arguments(WithdrawalNotice notice) {
        return notice.arguments()
                .isEmpty()
                        ? null
                        : notice.arguments()
                                .toArray();
    }

    private String text(String key, Object @Nullable [] arguments, Locale locale) {
        return Objects.requireNonNullElse(messages.getMessage(key, arguments, key, locale), key);
    }
}
