package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.MemberContentHandler.OwnContent;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSuspendedContent;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSuspendedContentGroup;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSuspendedContentItem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 회원이 쓴 글을 기능별로 모아 보이고 지운다. 이용이 정지되어 기능의 화면을 쓸 수 없는 회원의 화면이 쓴다. 읽기와 삭제는 기능({@link MemberContentHandler})이 한다.
 */
public class MemberOwnContents {

    /** 한 쪽의 글 수. */
    public static final int PAGE_SIZE = 20;

    /** 받는 가장 큰 쪽 번호(건너뛸 수의 계산이 넘치지 않게). */
    private static final int MAX_PAGE = 100_000;

    private final List<MemberContentHandler> handlers;

    private final MessageSource messages;

    /**
     * @param handlers
     *            회원 콘텐츠를 가진 기능들
     * @param messages
     *            기능 이름
     * @throws IllegalStateException
     *             기능의 이름이 겹칠 때. 회원이 지우려는 글이 아니라 다른 기능의 글이 지워질 수 있어 시작하지 않는다
     */
    public MemberOwnContents(List<MemberContentHandler> handlers, MessageSource messages) {
        Set<String> keys = new HashSet<>();
        for (MemberContentHandler handler : handlers) {
            if (!keys.add(handler.key())) {
                throw new IllegalStateException("같은 이름의 회원 콘텐츠 기능이 두 번 등록됐습니다: " + handler.key()
                        + ". MemberContentHandler 빈마다 key()가 다른 이름을 돌려주게 하세요");
            }
        }
        this.handlers = List.copyOf(handlers);
        this.messages = messages;
    }

    /**
     * 그 회원이 쓴 글.
     *
     * @param handler
     *            한 기능만 볼 때 그 이름. {@code null}이면 글이 있는 모든 기능의 첫 쪽
     * @throws NotFoundException
     *             그런 기능이 없을 때
     */
    MemberSuspendedContent list(long memberId, @Nullable String handler, int page, Locale locale) {
        if (handler != null) {
            return new MemberSuspendedContent(List.of(group(find(handler), memberId, Math.clamp(page, 1, MAX_PAGE),
                    locale)));
        }
        List<MemberSuspendedContentGroup> groups = new ArrayList<>();
        for (MemberContentHandler candidate : handlers) {
            MemberSuspendedContentGroup group = group(candidate, memberId, 1, locale);
            if (!group.items()
                    .isEmpty()) {
                groups.add(group);
            }
        }
        return new MemberSuspendedContent(groups);
    }

    /**
     * 그 회원의 글 하나를 지운다.
     *
     * @throws NotFoundException
     *             그런 기능이나 글이 없거나 남의 글일 때
     */
    void delete(long memberId, String handler, long id) {
        find(handler).deleteOwn(memberId, id);
    }

    private MemberContentHandler find(String key) {
        return handlers.stream()
                .filter(handler -> handler.key()
                        .equals(key))
                .findFirst()
                .orElseThrow(NotFoundException::new);
    }

    private MemberSuspendedContentGroup group(MemberContentHandler handler, long memberId, int page, Locale locale) {
        // 하나 더 읽어 다음 쪽이 있는지 본다
        List<OwnContent> found = handler.ownContent(memberId, (page - 1) * PAGE_SIZE, PAGE_SIZE + 1);
        String nameKey = handler.ownContentNameKey();
        return new MemberSuspendedContentGroup(handler.key(), Objects.requireNonNullElse(messages.getMessage(nameKey,
                null, nameKey, locale), nameKey), found.stream()
                        .limit(PAGE_SIZE)
                        .map(own -> new MemberSuspendedContentItem(own.id(), own.summary(), own.writtenAt()))
                        .toList(),
                page, found.size() > PAGE_SIZE);
    }
}
