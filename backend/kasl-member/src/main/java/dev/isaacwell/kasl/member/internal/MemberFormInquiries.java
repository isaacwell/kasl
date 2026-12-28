package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.forms.FormMembers;
import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 코어의 1:1 문의(답변하는 공개 폼)와 회원을 잇는다.
 *
 * <ul>
 * <li>{@link FormMembers}: 로그인한 회원이 낸 문의에 회원을 적고, 답변 알림을 회원의 계정 주소로 보낸다(활성 회원만. 아니면 코어가 문의에 적은 주소로 링크를 보낸다).
 * <li>{@link MemberContentHandler}: 회원을 파기할 때 문의와의 연결을 끊는다. 문의는 공개 글이 아니라 가리거나 정리할 것이 없고, 폼의 보유 기간까지 남는다.
 * </ul>
 */
public class MemberFormInquiries implements FormMembers, MemberContentHandler {

    private final MemberRepository members;

    private final FormReplies replies;

    private final MemberMails mails;

    /**
     * @param members
     *            회원 저장소
     * @param replies
     *            코어의 답변 서비스
     * @param mails
     *            회원 메일(회원이 고른 언어)
     */
    public MemberFormInquiries(MemberRepository members, FormReplies replies, MemberMails mails) {
        this.members = members;
        this.replies = replies;
        this.mails = mails;
    }

    @Override
    public @Nullable Long currentMemberId(HttpServletRequest request) {
        MemberPrincipal principal = MemberSessions.current(request);
        return principal == null ? null : principal.id();
    }

    @Override
    public Optional<Contact> contact(long memberId) {
        return members.findById(memberId)
                .filter(row -> row.status() == MemberStatus.ACTIVE)
                .map(row -> new Contact(row.email(), mails.locale(row.locale())));
    }

    @Override
    public String key() {
        return "form-inquiries";
    }

    @Override
    public void detach(long memberId, MemberContentChoice choice) {
        replies.detachMember(memberId);
    }

    @Override
    public void hideAuthorContent(long memberId) {
        // 문의는 늘 비공개라 가릴 것이 없다.
    }

    @Override
    public void showAuthorContent(long memberId) {
        // 문의는 늘 비공개라 다시 보일 것이 없다.
    }

    @Override
    public int purgeDetached() {
        // 문의는 폼의 보유 기간이 지나면 코어가 파기한다.
        return 0;
    }

    @Override
    public String ownContentNameKey() {
        return "kasl.member.own-content.inquiries";
    }

    /**
     * 문의는 게시물이 아니라 운영자에게 보낸 신청이고 폼의 보유 기간에 따라 파기한다. 본인이 지우는 기능이 없으므로 늘 비어 있다.
     */
    @Override
    public List<OwnContent> ownContent(long memberId, int offset, int limit) {
        return List.of();
    }

    /** 본인이 지울 수 있는 문의는 없다({@link #ownContent}). */
    @Override
    public void deleteOwn(long memberId, long id) {
        throw new NotFoundException();
    }
}
